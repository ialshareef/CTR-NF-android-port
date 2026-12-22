package dev.ctrnf.testapp;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Exports every save, and every backup of one, to a folder the user picks with Android's folder picker (SAF), so a
 *  copy can be kept off the phone. The saves and the app's own backups are in folders a computer cannot read
 *  (the main save in the app's private storage; the backups keep its owner-only permissions), so this is the way out.
 *
 *  Read only on the app's side: the originals are only opened for reading. On the picked side nothing is replaced:
 *  everything goes into a new folder CTRNF-saves-<date-time> (with -2, -3, ... if that name is taken) whose files are
 *  all new. Each file is hashed (SHA-256) as it is read, written, then read back from the picked folder and hashed
 *  again; any difference stops the export. SHA256SUMS.txt (sha256sum format, hashes of the originals) and SIZES.txt
 *  are written last, so a computer can check the copy with `sha256sum -c SHA256SUMS.txt`.
 *
 *  Also the Android side of SaveBackup (Export Save / Import / Restore Save of one edition): the picked folder as a
 *  SaveBackup.Sink or Source. */
final class SaveExport {
    interface Progress { void at(int done, int total, String name); }

    static final class Result {
        final String folder;
        final int files;
        final long bytes;
        Result(String folder, int files, long bytes) { this.folder = folder; this.files = files; this.bytes = bytes; }
    }

    private static final class Entry {
        final String rel;
        final File file;
        Entry(String rel, File file) { this.rel = rel; this.file = file; }
    }

    /** What is exported (path in the export -> folder on the phone): the main save with the runtime's own copies,
     *  the manual backups of every profile, and the mods' separate saves. Nothing else (no game files, no caches). */
    static List<String[]> sources(Context c) {
        File user = new File(c.getFilesDir(), "user"), ext = c.getExternalFilesDir(null);
        List<String[]> s = new ArrayList<>();
        s.add(new String[] {"main/savedata", new File(user, "savedata").getPath()});
        s.add(new String[] {"main/savedata_backups", new File(user, "savedata_backups").getPath()});
        if (ext != null) {
            s.add(new String[] {"save-backups", new File(ext, "save-backups").getPath()});
            s.add(new String[] {"mod-saves", new File(ext, "saves").getPath()});
        }
        return s;
    }

    static List<Entry> list(Context c) {
        List<Entry> out = new ArrayList<>();
        for (String[] s : sources(c)) walk(new File(s[1]), s[0], out);
        return out;
    }
    private static void walk(File f, String rel, List<Entry> out) {
        if (Files.isSymbolicLink(f.toPath())) return; // only real files and folders of the app
        if (Files.isRegularFile(f.toPath(), LinkOption.NOFOLLOW_LINKS)) { out.add(new Entry(rel, f)); return; }
        File[] k = f.listFiles();
        if (k == null) return;
        Arrays.sort(k);
        for (File x : k) walk(x, rel + "/" + x.getName(), out);
    }

    static Result export(Context c, Uri tree, Progress progress) throws Exception {
        if (Game.current != null && Game.current.running()) throw new IOException(L.t("أغلق اللعبة أولًا (الخروج من اللعبة)", "Close the game first (Exit Game)"));
        List<Entry> files = list(c);
        if (files.isEmpty()) throw new IOException(L.t("لا يوجد حفظ لتصديره", "There is no save to export"));
        ContentResolver cr = c.getContentResolver();
        String rootId = DocumentsContract.getTreeDocumentId(tree);
        Uri root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId);

        Set<String> taken = children(cr, tree, rootId);
        String base = "CTRNF-saves-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()), name = base;
        for (int n = 2; taken.contains(name); ++n) name = base + "-" + n;
        Uri top = create(cr, root, DocumentsContract.Document.MIME_TYPE_DIR, name);

        Map<String, Uri> dirs = new HashMap<>();
        dirs.put("", top);
        StringBuilder sums = new StringBuilder(), sizes = new StringBuilder();
        long bytes = 0;
        byte[] buf = new byte[1 << 16];
        for (int i = 0; i < files.size(); ++i) {
            Entry e = files.get(i);
            if (progress != null) progress.at(i, files.size(), e.rel);
            int slash = e.rel.lastIndexOf('/');
            Uri parent = dir(cr, dirs, slash < 0 ? "" : e.rel.substring(0, slash));
            Uri doc = create(cr, parent, "application/octet-stream", e.rel.substring(slash + 1));

            MessageDigest in = MessageDigest.getInstance("SHA-256");
            long n = 0, expected = e.file.length();
            try (InputStream is = new FileInputStream(e.file); OutputStream os = cr.openOutputStream(doc, "w")) {
                if (os == null) throw new IOException(L.t("لا يمكن الكتابة في ", "Cannot write to ") + e.rel);
                for (int r; (r = is.read(buf)) > 0; ) { in.update(buf, 0, r); os.write(buf, 0, r); n += r; }
            }
            if (n != expected) throw new IOException(e.rel + L.t(": تغيّر حجمه أثناء القراءة", ": its size changed while it was read") + " (" + expected + " → " + n + ")");
            String want = hex(in.digest());

            MessageDigest back = MessageDigest.getInstance("SHA-256");
            long m = 0;
            try (InputStream is = cr.openInputStream(doc)) {
                if (is == null) throw new IOException(L.t("لا يمكن قراءة النسخة ", "Cannot read the copy ") + e.rel);
                for (int r; (r = is.read(buf)) > 0; ) { back.update(buf, 0, r); m += r; }
            }
            if (m != n || !want.equals(hex(back.digest())))
                throw new IOException(e.rel + L.t(": النسخة لا تطابق الأصل (SHA-256)", ": the copy does not match the original (SHA-256)"));

            sums.append(want).append("  ").append(e.rel).append('\n');
            sizes.append(n).append("  ").append(e.rel).append('\n');
            bytes += n;
        }
        writeText(cr, top, "SHA256SUMS.txt", sums.toString());
        writeText(cr, top, "SIZES.txt", sizes.toString());
        if (progress != null) progress.at(files.size(), files.size(), "SHA256SUMS.txt");
        return new Result(name, files.size(), bytes);
    }

    // ---- one edition (SaveBackup): Export Save and Import / Restore Save ----

    /** Exports one edition's save of one progress folder into a new CTR-port-Save-Backup-<date> folder in the picked
     *  folder. Returns the folder's name and the manifest. */
    static Object[] exportEdition(Context c, Uri tree, Saves.Profile p, String title, String appVersion, SaveBackup.Progress progress) throws Exception {
        if (Game.current != null && Game.current.running()) throw new IOException(L.t("أغلق اللعبة أولًا (الخروج من اللعبة)", "Close the game first (Exit Game)"));
        if (!SaveBackup.busy.compareAndSet(false, true)) throw new IOException(L.t("عملية حفظ أخرى جارية", "Another save operation is running"));
        try {
            Map<String, File> files = SaveBackup.files(SaveBackup.sources(p.root, Saves.manualDir(c, p, title), p.id, title));
            ContentResolver cr = c.getContentResolver();
            String rootId = DocumentsContract.getTreeDocumentId(tree);
            Uri root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId);
            String name = SaveBackup.folderName(new Date(), children(cr, tree, rootId));
            boolean any = false;
            for (String rel : files.keySet()) if (rel.startsWith(SaveBackup.SAVE + "/")) any = true;
            if (!any) throw new IOException(L.t("لا يوجد حفظ لهذه النسخة", "There is no save for this edition"));
            Uri top = create(cr, root, DocumentsContract.Document.MIME_TYPE_DIR, name);
            Map<String, Uri> dirs = new HashMap<>(), docs = new HashMap<>();
            dirs.put("", top);
            SaveBackup.Sink sink = new SaveBackup.Sink() {
                public OutputStream create(String rel) throws IOException {
                    int slash = rel.lastIndexOf('/');
                    Uri doc = SaveExport.create(cr, dir(cr, dirs, slash < 0 ? "" : rel.substring(0, slash)), "application/octet-stream", rel.substring(slash + 1));
                    docs.put(rel, doc);
                    OutputStream os = cr.openOutputStream(doc, "w");
                    if (os == null) throw new IOException(L.t("لا يمكن الكتابة في ", "Cannot write to ") + rel);
                    return os;
                }
                public InputStream open(String rel) throws IOException { return cr.openInputStream(docs.get(rel)); }
            };
            SaveBackup.Manifest m = SaveBackup.export(files, title, appVersion, new Date(), sink, progress);
            return new Object[] {name, m};
        } finally { SaveBackup.busy.set(false); }
    }

    /** Reads a picked backup folder into the app's staging folder and checks it (nothing else changes). */
    static SaveBackup.Check checkBackup(Context c, Uri tree, String title) {
        if (!SaveBackup.busy.compareAndSet(false, true)) { SaveBackup.Check k = new SaveBackup.Check(); k.problems.add(L.t("عملية حفظ أخرى جارية", "Another save operation is running")); return k; }
        try {
            ContentResolver cr = c.getContentResolver();
            Map<String, Uri> found = new HashMap<>();
            String rootId = DocumentsContract.getTreeDocumentId(tree);
            SaveBackup.Source src = new SaveBackup.Source() {
                public List<String> list() throws IOException { found.clear(); listTree(cr, tree, rootId, "", found, 0); return new ArrayList<>(found.keySet()); }
                public InputStream open(String rel) throws IOException {
                    Uri u = found.get(rel);
                    InputStream is = u == null ? null : cr.openInputStream(u);
                    if (is == null) throw new IOException(L.t("لا يمكن قراءة ", "Cannot read ") + rel);
                    return is;
                }
            };
            return SaveBackup.stage(src, title, staging(c));
        } finally { SaveBackup.busy.set(false); }
    }

    /** Restores the checked staging folder into the profile's save of this edition (SaveBackup.restore). */
    static SaveBackup.Restored restoreChecked(Context c, Saves.Profile p, String title, SaveBackup.Manifest m) throws Exception {
        if (Game.current != null && Game.current.running()) throw new IOException(L.t("أغلق اللعبة أولًا (الخروج من اللعبة)", "Close the game first (Exit Game)"));
        if (!SaveBackup.busy.compareAndSet(false, true)) throw new IOException(L.t("عملية حفظ أخرى جارية", "Another save operation is running"));
        try { return SaveBackup.restore(p.root, Saves.manualDir(c, p, title), title, staging(c), m, new Date()); }
        finally { SaveBackup.busy.set(false); }
    }

    static File staging(Context c) { return new File(c.getFilesDir(), "restore-staging"); }

    private static void listTree(ContentResolver cr, Uri tree, String id, String rel, Map<String, Uri> out, int depth) throws IOException {
        if (depth > 12 || out.size() > 20000) throw new IOException(L.t("المجلد كبير جدًا: اختر مجلد النسخة نفسه", "The folder is too large: choose the backup folder itself"));
        Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        try (Cursor q = cr.query(kids, new String[] {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null)) {
            while (q != null && q.moveToNext()) {
                String path = rel.isEmpty() ? q.getString(1) : rel + "/" + q.getString(1);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(q.getString(2))) listTree(cr, tree, q.getString(0), path, out, depth + 1);
                else out.put(path, DocumentsContract.buildDocumentUriUsingTree(tree, q.getString(0)));
            }
        }
    }

    /** A new document with exactly this name; refused if the provider gave it another (so nothing is ever a
     *  renamed duplicate the manifest does not describe). */
    private static Uri create(ContentResolver cr, Uri parent, String mime, String name) throws IOException {
        Uri u = DocumentsContract.createDocument(cr, parent, mime, name);
        if (u == null) throw new IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + name);
        String got = displayName(cr, u);
        if (!name.equals(got)) throw new IOException(L.t("أُنشئ باسم آخر: ", "Created under another name: ") + name + " → " + got);
        return u;
    }
    private static Uri dir(ContentResolver cr, Map<String, Uri> dirs, String rel) throws IOException {
        Uri u = dirs.get(rel);
        if (u != null) return u;
        int slash = rel.lastIndexOf('/');
        Uri parent = dir(cr, dirs, slash < 0 ? "" : rel.substring(0, slash));
        u = create(cr, parent, DocumentsContract.Document.MIME_TYPE_DIR, rel.substring(slash + 1));
        dirs.put(rel, u);
        return u;
    }
    private static void writeText(ContentResolver cr, Uri dir, String name, String text) throws IOException {
        Uri u = create(cr, dir, "application/octet-stream", name);
        try (OutputStream os = cr.openOutputStream(u, "w")) {
            if (os == null) throw new IOException(L.t("لا يمكن الكتابة في ", "Cannot write to ") + name);
            os.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }
    private static String displayName(ContentResolver cr, Uri u) {
        try (Cursor q = cr.query(u, new String[] {DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            return q != null && q.moveToFirst() ? q.getString(0) : null;
        }
    }
    private static Set<String> children(ContentResolver cr, Uri tree, String id) {
        Set<String> out = new HashSet<>();
        Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id);
        try (Cursor q = cr.query(kids, new String[] {DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            while (q != null && q.moveToNext()) out.add(q.getString(0));
        }
        return out;
    }
    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x));
        return s.toString();
    }
}

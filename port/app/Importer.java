package dev.ctrnf.testapp;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** Game setup from a folder the user picks with the system's folder picker (Storage Access Framework).
 *
 *  The game runs from the app's own folder (Android/data/dev.ctrnf.testapp/files): the emulator reads the game by
 *  file path, which a picked folder does not give. So a picked folder is only read: inspected (eboot.bin,
 *  sce_sys/param.sfo, up to DEPTH levels below it, at most MAX_ENTRIES entries looked at), then, after the user agrees,
 *  copied into files/game-TITLE/. Nothing is ever written to, renamed in or deleted from the picked folder.
 *
 *  The copy can stop and go on: each file goes to NAME.part and is renamed when complete, files already there at
 *  their size are skipped, and .ctrnf-import (written last) records that the copy is complete. */
final class Importer {
    static final int DEPTH = 4, MAX_ENTRIES = 20000;

    /** One entry of a picked folder. */
    static final class Entry {
        final String id, name, mime;
        final long size;
        Entry(String id, String name, String mime, long size) { this.id = id; this.name = name; this.mime = mime; this.size = size; }
        boolean dir() { return Document.MIME_TYPE_DIR.equals(mime); }
    }

    /** A game folder found in a picked folder. */
    static final class Found {
        String id, path = "", title = "", version = "", name = "", problem;
        Entry eboot;
        long size;      // of a 1.21 game: all its files
        boolean joined; // the base game with its update's folder over it (GameLayers)
        @Override public String toString() { return (path.isEmpty() ? "." : path) + " " + title + " " + version; }
    }

    /** What a picked folder holds: game folders, and OCTR boot files if any. */
    static final class Inspection {
        final Uri tree;
        final List<Found> games = new ArrayList<>();
        /** OCTR's output: boot-linked.bin files (each with the manifest.json or boot.json beside it, or null), and
         *  import_names.txt and content.bin (beside a boot.json if there is one, else the first found). */
        final List<Entry[]> bootLinked = new ArrayList<>();
        Entry importNames, content;
        boolean namesBesideJson;
        int looked;
        boolean truncated;
        int packages;     // .pkg files seen: the app does not open them
        boolean noSystem; // an eboot.bin without its sce_sys: PKG Tool's Image0 picked without the Sc0 beside it
        Inspection(Uri tree) { this.tree = tree; }
    }

    static List<Entry> children(ContentResolver r, Uri tree, String parent) {
        List<Entry> out = new ArrayList<>();
        Uri u = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
        try (Cursor q = r.query(u, new String[] {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE}, null, null, null)) {
            if (q != null) while (q.moveToNext()) out.add(new Entry(q.getString(0), q.getString(1), q.getString(2), q.isNull(3) ? 0 : q.getLong(3)));
        }
        return out;
    }
    /** A picked folder as the code that looks through it needs it (the tests have one of their own). */
    interface Tree { List<Entry> in(String id); byte[] read(String id, int max) throws Exception; }
    static Tree tree(ContentResolver r, Uri tree) {
        return new Tree() {
            @Override public List<Entry> in(String id) { return children(r, tree, id); }
            @Override public byte[] read(String id, int max) throws Exception { return Importer.read(r, tree, id, max); }
        };
    }
    static Entry child(List<Entry> kids, String name, boolean dir) {
        for (Entry e : kids) if (e.name != null && e.name.equals(name) && e.dir() == dir) return e;
        return null;
    }

    /** Looks through the picked folder (and its subfolders, DEPTH levels) for game folders and boot files. Read only. */
    static Inspection inspect(Context c, Uri tree) {
        Inspection in = new Inspection(tree);
        look(tree(c.getContentResolver(), tree), in, DocumentsContract.getTreeDocumentId(tree));
        return in;
    }
    static void look(Tree t, Inspection in, String root) {
        walk(t, in, root, "", 0);
        GameLayers.join(t, in.games);
    }
    private static void walk(Tree t, Inspection in, String id, String path, int depth) {
        if (in.looked >= MAX_ENTRIES) { in.truncated = true; return; }
        List<Entry> kids = t.in(id);
        in.looked += kids.size();
        GameLayers.Dump d = GameLayers.dump(t, id, kids);
        if (d != null) { // a game folder: its own subfolders are the game's, not searched
            Found f = new Found();
            f.id = d.doc; f.path = path; f.eboot = d.eboot;
            if (d.sfo == null) f.problem = "sce_sys/param.sfo";
            else try {
                Map<String, Object> p = GameInfo.readSfo(t.read(d.sfo.id, 1 << 20));
                f.title = String.valueOf(p.getOrDefault("TITLE_ID", ""));
                f.version = String.valueOf(p.getOrDefault("APP_VER", ""));
                f.name = String.valueOf(p.getOrDefault("TITLE", ""));
            } catch (Exception e) { f.problem = "param.sfo: " + e.getMessage(); }
            in.games.add(f);
            return;
        }
        if (child(kids, "eboot.bin", false) != null) in.noSystem = true;
        for (Entry e : kids) if (!e.dir() && e.name != null && e.name.toLowerCase(java.util.Locale.ROOT).endsWith(".pkg")) ++in.packages;
        Entry bootJson = child(kids, "boot.json", false);
        for (Entry e : kids) {
            if (e.dir()) continue;
            if ("boot-linked.bin".equals(e.name)) in.bootLinked.add(new Entry[] {e, bootJson != null ? bootJson : child(kids, "manifest.json", false)});
            boolean better = bootJson != null && !in.namesBesideJson; // a prepared folder (tools/prepare) wins over loose files
            if ("import_names.txt".equals(e.name) && (in.importNames == null || better)) in.importNames = e;
            if ("content.bin".equals(e.name) && (in.content == null || better)) in.content = e;
        }
        if (bootJson != null && child(kids, "import_names.txt", false) != null) in.namesBesideJson = true;
        if (depth >= DEPTH) return;
        for (Entry e : kids) if (e.dir() && e.name != null && !e.name.startsWith(".")) walk(t, in, e.id, path.isEmpty() ? e.name : path + "/" + e.name, depth + 1);
    }

    static byte[] read(ContentResolver r, Uri tree, String id, int max) throws Exception {
        try (InputStream s = r.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, id))) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            for (int n; (n = s.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > max) throw new IllegalStateException(L.t("الملف كبير جدًا", "the file is too large")); }
            return o.toByteArray();
        }
    }

    // ---- copying a game ----

    /** One file to copy: its place below the game folder, its document and size. */
    static final class Item { final String rel, id; final long size; Item(String rel, String id, long size) { this.rel = rel; this.id = id; this.size = size; } }

    /** Every file of a game folder in the picked tree. */
    static List<Item> list(Context c, Uri tree, String gameId) {
        return new ArrayList<>(GameLayers.files(tree(c.getContentResolver(), tree), gameId).values());
    }
    static void list(Tree t, String id, String rel, List<Item> out, int depth) {
        if (depth > 16) throw new IllegalStateException(L.t("المجلدات متداخلة بعمق زائد", "the folders are nested too deep"));
        for (Entry e : t.in(id)) {
            String p = rel.isEmpty() ? e.name : rel + "/" + e.name;
            if (e.name == null || e.name.contains("..") || e.name.contains("/")) continue;
            if (e.dir()) list(t, e.id, p, out, depth + 1);
            else out.add(new Item(p, e.id, e.size));
        }
    }

    /** Progress of a copy, read by the launcher while it runs. */
    static final class Progress {
        volatile long done, total, files, filesTotal;
        volatile String file = "", error, result;
        volatile boolean finished;
        final AtomicBoolean cancel = new AtomicBoolean();
    }
    static volatile Progress running;

    /** Bytes still to copy into dest (files missing there or of another size). */
    static long remaining(List<Item> items, File dest) {
        long n = 0;
        for (Item i : items) { File f = new File(dest, i.rel); if (!(f.isFile() && f.length() == i.size)) n += i.size; }
        return n;
    }

    /** Copies the game folder into dest; resumes a stopped copy. Never writes to the source. */
    static void copy(Context c, Uri tree, Found game, File dest, Progress p) {
        ContentResolver r = c.getContentResolver();
        try {
            List<Item> items = list(c, tree, game.id);
            p.filesTotal = items.size();
            for (Item i : items) p.total += i.size;
            long need = remaining(items, dest);
            dest.mkdirs();
            if (dest.getUsableSpace() < need + (256L << 20))
                throw new IllegalStateException(L.t("المساحة غير كافية: يلزم ", "Not enough storage: needs ") + Saves.human(need + (256L << 20)) + L.t("، المتاح ", ", free ") + Saves.human(dest.getUsableSpace()));
            new File(dest, ".ctrnf-import").delete(); // incomplete until the end: GameLocator skips the folder meanwhile
            Files.write(new File(dest, ".ctrnf-importing").toPath(), new byte[0]);
            byte[] buf = new byte[1 << 20];
            for (Item i : items) {
                if (p.cancel.get()) { p.result = L.t("أُوقف النسخ. اضغط «متابعة» لإكماله لاحقًا.", "Copy stopped. Press Continue to finish it later."); return; }
                File out = new File(dest, i.rel);
                p.file = i.rel;
                if (!out.getCanonicalPath().startsWith(dest.getCanonicalPath() + File.separator)) throw new SecurityException("bad path " + i.rel);
                if (out.isFile() && out.length() == i.size) { p.done += i.size; ++p.files; continue; }
                out.getParentFile().mkdirs();
                File part = new File(out.getPath() + ".part");
                long before = p.done;
                try (InputStream s = r.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, i.id)); OutputStream o = new FileOutputStream(part)) {
                    for (int n; (n = s.read(buf)) > 0; ) {
                        o.write(buf, 0, n);
                        p.done += n;
                        if (p.cancel.get()) break;
                    }
                }
                if (p.cancel.get()) { part.delete(); p.done = before; continue; }
                if (part.length() != i.size) throw new IllegalStateException(i.rel + L.t(": الحجم لا يطابق المصدر", ": size does not match the source"));
                if (out.exists() && !out.delete()) throw new IllegalStateException(i.rel);
                if (!part.renameTo(out)) throw new IllegalStateException(i.rel);
                ++p.files;
            }
            if (p.cancel.get()) { p.result = L.t("أُوقف النسخ. اضغط «متابعة» لإكماله لاحقًا.", "Copy stopped. Press Continue to finish it later."); return; }
            new File(dest, ".ctrnf-importing").delete();
            Files.write(new File(dest, ".ctrnf-import").toPath(), ("{\"title\":\"" + game.title + "\",\"version\":\"" + game.version + "\",\"files\":" + items.size() + ",\"bytes\":" + p.total + "}\n").getBytes(StandardCharsets.UTF_8));
            p.result = L.t("نُسخت اللعبة: ", "Game copied: ") + items.size() + L.t(" ملف، ", " files, ") + Saves.human(p.total);
        } catch (Exception e) {
            p.error = e.getMessage() == null ? e.toString() : e.getMessage();
        } finally { p.finished = true; }
    }

    // ---- boot files ----

    /** Takes OCTR's boot files from the picked folder into files/boot-TITLE/ after checking them; returns what was done.
     *  With manifest.json (OCTR's boot cache folder), the executable it was made from must be the game's (ebootSha). */
    static String importBoot(Context c, Inspection in, String title, String ebootSha) throws Exception {
        if (in.bootLinked.isEmpty() || in.importNames == null || in.content == null) {
            List<String> miss = new ArrayList<>();
            if (in.bootLinked.isEmpty()) miss.add("boot-linked.bin");
            if (in.importNames == null) miss.add("import_names.txt");
            if (in.content == null) miss.add("content.bin");
            throw new IllegalStateException(L.t("لم يوجد في المجلد: ", "Not in the folder: ") + String.join(", ", miss));
        }
        ContentResolver r = c.getContentResolver();
        // the boot-linked.bin made from this executable; one with no record of its executable only if no other is there
        Entry linked = null, loose = null;
        String made = null;
        boolean otherSeen = false;
        for (Entry[] b : in.bootLinked) {
            String m = b[1] == null ? null : manifestEboot(new String(read(r, in.tree, b[1].id, 4 << 20), StandardCharsets.UTF_8));
            if (m == null) { if (loose == null) loose = b[0]; continue; }
            if (ebootSha.isEmpty() || m.equalsIgnoreCase(ebootSha)) { linked = b[0]; made = m; break; }
            otherSeen = true;
        }
        if (linked == null && otherSeen && loose == null)
            throw new IllegalStateException(L.t("ملفات الإقلاع في هذا المجلد صُنعت من ملف تشغيل آخر (نسخة أو منطقة أخرى)", "The boot files in this folder were made from another executable (another copy or region)"));
        if (linked == null) linked = loose;
        File dest = new File(c.getExternalFilesDir(null), "boot-" + title), tmp = new File(dest.getPath() + ".part");
        Saves.deleteTree(tmp);
        tmp.mkdirs();
        copyOne(r, in.tree, linked.id, new File(tmp, "boot-linked.bin"));
        copyOne(r, in.tree, in.importNames.id, new File(tmp, "import_names.txt"));
        copyOne(r, in.tree, in.content.id, new File(tmp, "content.bin"));
        String magic = magic(new File(tmp, "boot-linked.bin"));
        if (!magic.startsWith("BBPROBE")) { Saves.deleteTree(tmp); throw new IllegalStateException(L.t("boot-linked.bin ليس من مخرجات OCTR", "boot-linked.bin is not OCTR output") + " (" + magic + ")"); }
        String json = "{\"title\":\"" + title + "\"" + (made != null ? ",\"eboot_sha256\":\"" + made.toLowerCase() + "\",\"checked\":\"record beside boot-linked.bin\"" : ",\"checked\":\"none: no manifest.json or boot.json beside boot-linked.bin\"") + "}\n";
        Files.write(new File(tmp, "boot.json").toPath(), json.getBytes(StandardCharsets.UTF_8));
        GamePrep.replace(tmp, dest, new File(dest.getPath() + ".old-" + System.currentTimeMillis())); // the earlier files are kept, never deleted
        return made != null ? L.t("استُوردت ملفات الإقلاع وتحقق التطبيق أنها صُنعت من ملف تشغيل هذه اللعبة.", "Boot files imported, and checked as made from this game's executable.")
                            : L.t("استُوردت ملفات الإقلاع. لا يوجد manifest.json بجانبها، فلم يُتحقق من أنها لهذه النسخة.", "Boot files imported. There is no manifest.json beside them, so it is not checked that they are for this copy.");
    }
    /** The executable's SHA-256 in OCTR's manifest.json ("eboot.bin": "...") or a prepared boot.json ("eboot_sha256": "..."). */
    static String manifestEboot(String json) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"(?:eboot\\.bin|eboot_sha256)\"\\s*:\\s*\"([0-9a-fA-F]{64})\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }
    private static void copyOne(ContentResolver r, Uri tree, String id, File out) throws Exception {
        try (InputStream s = r.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, id)); OutputStream o = new FileOutputStream(out)) {
            byte[] b = new byte[1 << 20];
            for (int n; (n = s.read(b)) > 0; ) o.write(b, 0, n);
        }
    }
    static String magic(File f) {
        try (InputStream s = new java.io.FileInputStream(f)) {
            byte[] b = new byte[8];
            int n = s.read(b);
            return n == 8 ? new String(b, StandardCharsets.US_ASCII) : "";
        } catch (Exception e) { return ""; }
    }

    /** SHA-256 of a file (the executable, about 50 MB: about a second). */
    static String sha256(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        byte[] b = new byte[1 << 20];
        try (InputStream s = new java.io.FileInputStream(f)) { for (int n; (n = s.read(b)) > 0; ) d.update(b, 0, n); }
        StringBuilder x = new StringBuilder();
        for (byte v : d.digest()) x.append(String.format("%02x", v));
        return x.toString();
    }
}

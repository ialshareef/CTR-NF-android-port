package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicBoolean;

/** One edition's save as a backup folder the user keeps anywhere (Export Save), and the way back (Import / Restore Save).
 *  Plain Java over files and streams, so it is tested on a computer (tests/launcher/SaveBackupTest.java); SaveExport
 *  connects it to Android's folder picker (SAF).
 *
 *  A backup folder CTR-port-Save-Backup-YYYY-MM-DD (-2, -3, ... when the name is taken) holds, for ONE edition:
 *    save/                       the save itself: <progress>/savedata/1/<TITLE>/ (slots and their .sce_sys)
 *    automatic-backups/          the runtime's own copies: <progress>/savedata_backups/1/<TITLE>/
 *    manual-backups/<profile>/   the app's manual backups: save-backups/<profile>/<TITLE>/
 *    CTR-port-backup.txt         the manifest, written LAST: region, title, date, app version, and per file its
 *                                SHA-256, size and path. An export that stopped has no manifest and is never restored.
 *    SHA256SUMS.txt              the same hashes in sha256sum format, for a computer.
 *  Only save/ is restored, and only into the same edition's folder; the backups in the folder are kept as an archive
 *  and never replace the phone's backups.
 *
 *  Restore: every file is copied from the picked folder into a staging folder in the app's storage and checked
 *  against the manifest BEFORE anything is changed. Then a safety backup of the current save is made (as manual
 *  backups, so the Saves page lists them and can put them back), the new save is copied beside the old one, checked,
 *  and swapped in by renames; it is checked again in place, and on any failure the previous save goes back.
 *  A swap cut short (the phone turned off) is put right by recover(): when the app opens, before the game starts (or it
 *  would begin a new save where the old one is only set aside), and before the next save operation. */
final class SaveBackup {
    static final String MANIFEST = "CTR-port-backup.txt", SUMS = "SHA256SUMS.txt", HEADER = "CTR port save backup";
    static final int FORMAT = 1;
    static final String SAVE = "save", AUTO = "automatic-backups", MANUAL = "manual-backups";

    /** One export, backup or restore at a time, whoever starts it. */
    static final AtomicBoolean busy = new AtomicBoolean();
    /** Whoever calls it sets busy back to false. */
    static void begin() throws IOException {
        if (!busy.compareAndSet(false, true)) throw new IOException(L.t("عملية حفظ أخرى جارية", "Another save operation is running"));
    }

    static final class Item {
        final String path, sha; final long size;
        Item(String path, long size, String sha) { this.path = path; this.size = size; this.sha = sha; }
    }
    static final class Manifest {
        int format = FORMAT;
        String title = "", exported = "", appVersion = "";
        final List<Item> items = new ArrayList<>();
        String region() { return regionCode(title); }
        int saveFiles() { int n = 0; for (Item i : items) if (i.path.startsWith(SAVE + "/")) ++n; return n; }
    }
    /** What a picked folder turned out to be: the manifest (null if none could be read) and every problem found. */
    static final class Check {
        Manifest manifest;
        final List<String> problems = new ArrayList<>();
        boolean ok() { return manifest != null && problems.isEmpty(); }
    }

    static String regionCode(String title) { return GameInfo.USA.equals(title) ? "US" : GameInfo.EUROPE.equals(title) ? "EU" : "?"; }
    static String titleOf(String region) { return "US".equals(region) ? GameInfo.USA : "EU".equals(region) ? GameInfo.EUROPE : ""; }

    // ---- where things are ----

    /** Relative path in the backup -> folder on the phone, for one edition of one progress folder: profileRoot is the
     *  progress folder (the app's user folder, a mod's, or a test folder), manualDir its manual backups of this
     *  edition (Saves.manualDir: save-backups/<profile>/<title>). */
    static Map<String, File> sources(File profileRoot, File manualDir, String profileId, String title) {
        Map<String, File> s = new LinkedHashMap<>();
        s.put(SAVE, new File(profileRoot, "savedata/1/" + title));
        s.put(AUTO, new File(profileRoot, "savedata_backups/1/" + title));
        if (manualDir != null) s.put(MANUAL + "/" + profileId, manualDir);
        return s;
    }
    /** Every file to export, relative path -> file; links are skipped (only the app's own files). */
    static Map<String, File> files(Map<String, File> sources) {
        Map<String, File> out = new LinkedHashMap<>();
        for (Map.Entry<String, File> e : sources.entrySet()) walk(e.getValue(), e.getKey(), out);
        return out;
    }
    private static void walk(File f, String rel, Map<String, File> out) {
        if (Files.isSymbolicLink(f.toPath())) return;
        if (Files.isRegularFile(f.toPath(), LinkOption.NOFOLLOW_LINKS)) { out.put(rel, f); return; }
        File[] k = f.listFiles();
        if (k == null) return;
        Arrays.sort(k);
        for (File x : k) walk(x, rel + "/" + x.getName(), out);
    }

    static String folderName(Date d, Set<String> taken) {
        String base = "CTR-port-Save-Backup-" + new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(d), name = base;
        for (int n = 2; taken.contains(name); ++n) name = base + "-" + n;
        return name;
    }

    // ---- export ----

    /** Where an export writes: a new, empty backup folder. */
    interface Sink {
        OutputStream create(String rel) throws IOException;
        InputStream open(String rel) throws IOException;
    }
    interface Progress { void at(int done, int total, String name); }

    /** Copies one edition's files into the sink, hashing each as it is read, reading it back and hashing again;
     *  writes the manifest and SHA256SUMS.txt last. The originals are only read. */
    static Manifest export(Map<String, File> files, String title, String appVersion, Date when, Sink sink, Progress progress) throws Exception {
        if (!GameInfo.USA.equals(title) && !GameInfo.EUROPE.equals(title)) throw new IOException(L.t("نسخة غير معروفة: ", "Unknown edition: ") + title);
        boolean any = false;
        for (String rel : files.keySet()) if (rel.startsWith(SAVE + "/")) any = true;
        if (!any) throw new IOException(L.t("لا يوجد حفظ لهذه النسخة", "There is no save for this edition"));
        Manifest m = new Manifest();
        m.title = title;
        m.appVersion = appVersion == null ? "" : appVersion;
        m.exported = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(when);
        byte[] buf = new byte[1 << 16];
        int i = 0;
        for (Map.Entry<String, File> e : files.entrySet()) {
            if (progress != null) progress.at(i++, files.size(), e.getKey());
            MessageDigest in = MessageDigest.getInstance("SHA-256");
            long n = 0, expected = e.getValue().length();
            try (InputStream is = new FileInputStream(e.getValue()); OutputStream os = sink.create(e.getKey())) {
                for (int r; (r = is.read(buf)) > 0; ) { in.update(buf, 0, r); os.write(buf, 0, r); n += r; }
            }
            if (n != expected) throw new IOException(e.getKey() + L.t(": تغيّر حجمه أثناء القراءة", ": its size changed while it was read"));
            String sha = hex(in.digest());
            if (!sha.equals(hash(sink.open(e.getKey()), n))) throw new IOException(e.getKey() + L.t(": النسخة لا تطابق الأصل (SHA-256)", ": the copy does not match the original (SHA-256)"));
            m.items.add(new Item(e.getKey(), n, sha));
        }
        StringBuilder sums = new StringBuilder();
        for (Item it : m.items) sums.append(it.sha).append("  ").append(it.path).append('\n');
        try (OutputStream os = sink.create(SUMS)) { os.write(sums.toString().getBytes(StandardCharsets.UTF_8)); }
        try (OutputStream os = sink.create(MANIFEST)) { os.write(write(m).getBytes(StandardCharsets.UTF_8)); }
        if (progress != null) progress.at(files.size(), files.size(), MANIFEST);
        return m;
    }

    // ---- manifest ----

    static String write(Manifest m) {
        long bytes = 0;
        for (Item i : m.items) bytes += i.size;
        StringBuilder s = new StringBuilder(HEADER).append('\n')
            .append("format=").append(m.format).append('\n')
            .append("region=").append(m.region()).append('\n')
            .append("title=").append(m.title).append('\n')
            .append("exported=").append(m.exported).append('\n')
            .append("app_version=").append(m.appVersion).append('\n')
            .append("files=").append(m.items.size()).append('\n')
            .append("bytes=").append(bytes).append('\n')
            .append("# sha256 size path\n");
        for (Item i : m.items) s.append(i.sha).append(' ').append(i.size).append(' ').append(i.path).append('\n');
        return s.toString();
    }

    /** Reads a manifest; any line it does not understand, a count that does not add up or an unsafe path refuses it. */
    static Manifest parse(String text) throws IOException {
        String[] lines = text.split("\n", -1);
        if (lines.length == 0 || !lines[0].trim().equals(HEADER)) throw new IOException(L.t("ليس ملف نسخة CTR port", "Not a CTR port backup file"));
        Manifest m = new Manifest();
        String region = null;
        long files = -1, bytes = -1, sum = 0;
        Set<String> seen = new TreeSet<>();
        for (int k = 1; k < lines.length; ++k) {
            String l = lines[k];
            if (l.isEmpty() || l.startsWith("#")) continue;
            int eq = l.indexOf('=');
            if (eq > 0 && l.indexOf(' ') < 0 || (eq > 0 && l.indexOf(' ') > eq)) {
                String key = l.substring(0, eq), v = l.substring(eq + 1);
                try {
                    switch (key) {
                        case "format": m.format = Integer.parseInt(v); break;
                        case "region": region = v; break;
                        case "title": m.title = v; break;
                        case "exported": m.exported = v; break;
                        case "app_version": m.appVersion = v; break;
                        case "files": files = Long.parseLong(v); break;
                        case "bytes": bytes = Long.parseLong(v); break;
                        default: break; // a later version may add keys
                    }
                } catch (NumberFormatException e) { throw new IOException(L.t("قيمة غير صالحة: ", "Invalid value: ") + key); }
                continue;
            }
            String[] f = l.split(" ", 3);
            if (f.length != 3 || !f[0].matches("[0-9a-f]{64}")) throw new IOException(L.t("سطر غير صالح في الملف: ", "Invalid line in the file: ") + l);
            long size;
            try { size = Long.parseLong(f[1]); } catch (NumberFormatException e) { throw new IOException(L.t("حجم غير صالح: ", "Invalid size: ") + l); }
            if (size < 0 || !safe(f[2]) || !seen.add(f[2])) throw new IOException(L.t("مسار غير صالح أو مكرر: ", "Invalid or repeated path: ") + f[2]);
            m.items.add(new Item(f[2], size, f[0]));
            sum += size;
        }
        if (m.format != FORMAT) throw new IOException(L.t("صيغة نسخة غير مدعومة: ", "Unsupported backup format: ") + m.format);
        if (region == null || !region.equals(m.region()) || m.region().equals("?")) throw new IOException(L.t("منطقة النسخة غير صالحة", "The backup's region is not valid"));
        if (files != m.items.size() || bytes != sum) throw new IOException(L.t("الملف ناقص: عدد الملفات أو حجمها لا يطابق", "The file is incomplete: the number or size of files does not add up"));
        return m;
    }
    /** A relative path made of plain names: no absolute path, no "..", no empty part, no backslash. */
    static boolean safe(String p) {
        if (p.isEmpty() || p.startsWith("/") || p.contains("\\") || p.contains("\0")) return false;
        for (String part : p.split("/", -1)) if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        return true;
    }

    // ---- import: picked folder -> staging, checked ----

    /** A picked backup folder: every file in it (relative paths) and a way to read one. */
    interface Source {
        List<String> list() throws IOException;
        InputStream open(String rel) throws IOException;
    }

    /** Reads the picked folder into staging/ (emptied first) and checks it against the manifest and the edition the
     *  user chose. Changes nothing but staging. Only save/ is copied (it is what is restored); the rest is checked. */
    static Check stage(Source src, String wantTitle, File staging) {
        Check c = new Check();
        deleteTree(staging);
        try {
            List<String> all = src.list();
            if (!all.contains(MANIFEST)) {
                c.problems.add(all.contains(SUMS) || all.contains("SIZES.txt")
                    ? L.t("لا يوجد ملف CTR-port-backup.txt: هذه نسخة من إصدار أقدم أو تصدير لم يكتمل", "No CTR-port-backup.txt: this is an export from an older version, or one that did not finish")
                    : L.t("هذا المجلد ليس نسخة CTR port (لا يوجد CTR-port-backup.txt)", "This folder is not a CTR port backup (no CTR-port-backup.txt)"));
                return c;
            }
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (InputStream is = src.open(MANIFEST)) { byte[] buf = new byte[8192]; for (int r; (r = is.read(buf)) > 0 && b.size() < (8 << 20); ) b.write(buf, 0, r); }
            Manifest m = parse(b.toString("UTF-8"));
            c.manifest = m;
            if (!m.title.equals(wantTitle))
                c.problems.add(L.t("النسخة للنسخة ", "The backup is for the ") + GameInfo.regionArabic(m.title) + " (" + m.title + L.t(")، لا لـ ", "), not the ") + GameInfo.regionArabic(wantTitle) + " (" + wantTitle + ")");
            if (m.saveFiles() == 0) c.problems.add(L.t("النسخة لا تحتوي حفظًا (\u2066save/\u2069)", "The backup holds no save (save/)"));
            Set<String> listed = new TreeSet<>();
            for (Item i : m.items) listed.add(i.path);
            for (String f : all) if (f.startsWith(SAVE + "/") && !listed.contains(f)) c.problems.add(L.t("ملف غير مذكور في القائمة: ", "A file not in the manifest: ") + f);
            byte[] buf = new byte[1 << 16];
            for (Item i : m.items) {
                if (!all.contains(i.path)) { c.problems.add(L.t("ملف مفقود: ", "Missing file: ") + i.path); continue; }
                boolean save = i.path.startsWith(SAVE + "/");
                MessageDigest d = MessageDigest.getInstance("SHA-256");
                long n = 0;
                File out = save ? new File(staging, i.path.substring(SAVE.length() + 1)) : null;
                if (out != null && !out.getParentFile().isDirectory() && !out.getParentFile().mkdirs()) throw new IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + out.getParentFile());
                try (InputStream is = src.open(i.path); OutputStream os = out == null ? null : new FileOutputStream(out)) {
                    for (int r; (r = is.read(buf)) > 0; ) { d.update(buf, 0, r); if (os != null) os.write(buf, 0, r); n += r; }
                }
                if (n != i.size || !hex(d.digest()).equals(i.sha)) c.problems.add(L.t("ملف تالف (الحجم أو SHA-256 لا يطابق): ", "Damaged file (size or SHA-256 does not match): ") + i.path);
            }
        } catch (Exception e) {
            c.problems.add(e.getMessage() == null ? e.toString() : e.getMessage());
        }
        if (!c.ok()) deleteTree(staging);
        return c;
    }

    // ---- restore ----

    static final class Restored {
        final List<File> safety; final int files;
        Restored(List<File> safety, int files) { this.safety = safety; this.files = files; }
    }

    /** Puts staging/ (checked by stage()) in place of profileRoot/savedata/1/<title>. Before: a safety backup of every
     *  current slot into manualDir (save-backups/<profile>/<title>/<slot>-<time>/{data,meta}). On any failure the
     *  previous save is back in place when this throws. */
    static Restored restore(File profileRoot, File manualDir, String title, File staging, Manifest m, Date when) throws Exception {
        if (!m.title.equals(title)) throw new IOException(L.t("النسخة لنسخة أخرى", "The backup is for another edition"));
        File parent = new File(profileRoot, "savedata/1"), live = new File(parent, title);
        recover(parent, title);
        Map<String, Item> want = saveItems(m);
        String bad = verify(staging, want);
        if (bad != null) throw new IOException(L.t("التجهيز لا يطابق النسخة: ", "The staged copy does not match the backup: ") + bad);

        // 1. safety backup of what is there now, checked
        List<File> safety = new ArrayList<>();
        File[] slots = live.listFiles(f -> f.isDirectory() && !f.getName().endsWith(".sce_sys"));
        if (slots != null) {
            Arrays.sort(slots);
            for (File s : slots) safety.add(Saves.keep(manualDir, s.getName(), s, new File(live, s.getName() + ".sce_sys"), when));
        }
        // 2. the new save beside the old one, checked
        File fresh = new File(parent, title + ".restoring"), old = new File(parent, title + ".old");
        deleteTree(fresh);
        Saves.copyTree(staging, fresh);
        bad = verify(fresh, want);
        if (bad != null) { deleteTree(fresh); throw new IOException(L.t("النسخ إلى مكان الحفظ لم ينجح: ", "Copying next to the save failed: ") + bad); }
        // 3. swap by renames; 4. check in place; any failure puts the previous save back
        boolean had = swap(parent, title);
        bad = verify(live, want);
        if (bad != null) {
            File failed = new File(parent, title + ".failed");
            deleteTree(failed);
            live.renameTo(failed);
            if (had) old.renameTo(live);
            deleteTree(failed);
            throw new IOException(L.t("الحفظ المستعاد لا يطابق النسخة؛ أُعيد الحفظ السابق: ", "The restored save does not match the backup; the previous save is back: ") + bad);
        }
        deleteTree(old);
        deleteTree(staging);
        return new Restored(safety, want.size());
    }

    /** title.restoring, complete, becomes the edition's save; the present one goes to title.old, for the caller to delete. On a failure
     *  the present one is back and title.restoring is gone. Returns whether there was a save before. */
    static boolean swap(File parent, String title) throws IOException {
        File live = new File(parent, title), fresh = new File(parent, title + ".restoring"), old = new File(parent, title + ".old");
        boolean had = live.exists();
        if (had && !live.renameTo(old)) { deleteTree(fresh); throw new IOException(L.t("لا يمكن إزاحة الحفظ الحالي؛ لم يتغير شيء", "Cannot move the current save aside; nothing was changed")); }
        if (!fresh.renameTo(live)) {
            if (had) old.renameTo(live);
            deleteTree(fresh);
            throw new IOException(L.t("لا يمكن وضع النسخة؛ أُعيد الحفظ السابق", "Cannot put the backup in place; the previous save is back"));
        }
        return had;
    }

    /** recover() for every edition of a progress folder. Does nothing while a save operation runs: its folders are its own. Not
     *  while the game runs. */
    static void recoverAll(File profileRoot) {
        if (!busy.compareAndSet(false, true)) return;
        try {
            File parent = new File(profileRoot, "savedata/1");
            Set<String> titles = new TreeSet<>();
            File[] in = parent.listFiles(File::isDirectory);
            if (in != null) for (File f : in) titles.add(Saves.working(f.getName()) ? f.getName().substring(0, f.getName().lastIndexOf('.')) : f.getName());
            for (String t : titles) recover(parent, t);
        } finally { busy.set(false); }
    }
    /** After a swap cut short: the previous save comes back if the new one never reached its place (or an empty folder stands there);
     *  half-copied folders are removed. Never touches a complete save in place. What is removed here was first kept as a manual
     *  backup (restore, Saves.restore). */
    static void recover(File parent, String title) {
        File live = new File(parent, title), old = new File(parent, title + ".old"), failed = new File(parent, title + ".failed");
        back(live, old);
        File[] slots = live.listFiles((d, n) -> n.endsWith(".old") || n.endsWith(".restoring")); // versions up to 1.2.0 changed one slot at a time
        if (slots != null) for (File s : slots) {
            String n = s.getName();
            if (n.endsWith(".old")) back(new File(live, n.substring(0, n.length() - 4)), s);
            deleteTree(s);
        }
        if (live.exists()) { deleteTree(old); deleteTree(failed); }
        deleteTree(new File(parent, title + ".restoring"));
    }

    private static void back(File live, File old) {
        if (!old.isDirectory() || live.exists() && (Saves.size(live) > 0 || Saves.size(old) == 0)) return;
        deleteTree(live);
        old.renameTo(live);
    }

    private static Map<String, Item> saveItems(Manifest m) {
        Map<String, Item> out = new LinkedHashMap<>();
        for (Item i : m.items) if (i.path.startsWith(SAVE + "/")) out.put(i.path.substring(SAVE.length() + 1), i);
        return out;
    }
    /** null when dir holds exactly these files with these sizes and hashes, else the first difference. */
    static String verify(File dir, Map<String, Item> want) throws Exception {
        Map<String, File> got = new LinkedHashMap<>();
        walk(dir, "", got);
        Set<String> have = new TreeSet<>();
        for (String k : got.keySet()) have.add(k.substring(1));
        if (!have.equals(want.keySet())) {
            for (String k : want.keySet()) if (!have.contains(k)) return L.t("مفقود: ", "missing: ") + k;
            for (String k : have) if (!want.containsKey(k)) return L.t("زائد: ", "extra: ") + k;
        }
        for (Map.Entry<String, Item> e : want.entrySet()) {
            File f = new File(dir, e.getKey());
            if (f.length() != e.getValue().size || !hash(new FileInputStream(f), -1).equals(e.getValue().sha)) return L.t("لا يطابق: ", "differs: ") + e.getKey();
        }
        return null;
    }

    // ---- helpers ----
    static String hash(InputStream is, long expect) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        long n = 0;
        try (InputStream in = is) {
            if (in == null) throw new IOException(L.t("لا يمكن القراءة", "Cannot read"));
            byte[] buf = new byte[1 << 16];
            for (int r; (r = in.read(buf)) > 0; ) { d.update(buf, 0, r); n += r; }
        }
        if (expect >= 0 && n != expect) return "size " + n;
        return hex(d.digest());
    }
    static String hex(byte[] b) {
        StringBuilder s = new StringBuilder(b.length * 2);
        for (byte x : b) s.append(String.format(Locale.ROOT, "%02x", x));
        return s.toString();
    }
    static void deleteTree(File f) { Saves.deleteTree(f); }

    /** A Sink and a Source over a plain folder (tests, and the format's reference). */
    static Sink folderSink(File dir) {
        return new Sink() {
            public OutputStream create(String rel) throws IOException {
                File f = new File(dir, rel);
                if (f.exists()) throw new IOException(L.t("موجود مسبقًا: ", "Already exists: ") + rel);
                if (!f.getParentFile().isDirectory() && !f.getParentFile().mkdirs()) throw new IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + f.getParentFile());
                return new FileOutputStream(f);
            }
            public InputStream open(String rel) throws IOException { return new FileInputStream(new File(dir, rel)); }
        };
    }
    static Source folderSource(File dir) {
        return new Source() {
            public List<String> list() {
                Map<String, File> m = new LinkedHashMap<>();
                walk(dir, "", m);
                List<String> out = new ArrayList<>();
                for (String k : m.keySet()) out.add(k.substring(1));
                return out;
            }
            public InputStream open(String rel) throws IOException { return new FileInputStream(new File(dir, rel)); }
        };
    }
}

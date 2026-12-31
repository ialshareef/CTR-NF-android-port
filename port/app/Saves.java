package dev.ctrnf.testapp;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The game's saves, as OCTR's runtime keeps them in a progress folder (BB_PROGRESS_DIR, else the app's user folder):
 *    savedata/1/<TITLE_ID>/<slot>/            the save itself (CTR: savedata0/SYS-DATA.sav)
 *    savedata/1/<TITLE_ID>/<slot>.sce_sys/    its param.bin and icon
 *    savedata_backups/1/<TITLE_ID>/<slot>-<time>/{data,meta}   the runtime's own copy at each mount
 *  Every save sits under its edition's title id, so a European (CUSA14876) and a USA (CUSA13795) save never share a
 *  folder: this class only ever copies within one title. A manual backup goes to the external files folder
 *  (save-backups/<profile>/<TITLE_ID>/...); it has the runtime's layout. Its files keep the owner-only permissions of
 *  the private originals, so a computer cannot copy them in place: SaveExport is the way off the phone. */
final class Saves {
    /** A progress folder: the main one, a mod's own (saves/mods-...), or a test folder. */
    static final class Profile {
        final String id, label;
        final File root;
        Profile(String id, String label, File root) { this.id = id; this.label = label; this.root = root; }
    }
    static final class Slot {
        final String title, name;
        final File data, meta;
        Slot(String title, String name, File data, File meta) { this.title = title; this.name = name; this.data = data; this.meta = meta; }
        long size() { return Saves.size(data); }
        long time() { long t = 0; File[] f = data.listFiles(); if (f != null) for (File x : f) t = Math.max(t, x.lastModified()); return t; }
    }
    static final class Backup {
        final String title, slot, name, kind;
        final File dir;
        Backup(String title, String slot, String name, String kind, File dir) { this.title = title; this.slot = slot; this.name = name; this.kind = kind; this.dir = dir; }
    }

    /** The folders saves live in. A test start (Launcher's "progress" extra) shows only its own folder. */
    static List<Profile> profiles(Context c, String testDir) {
        List<Profile> out = new ArrayList<>();
        if (testDir != null) { out.add(new Profile("test", L.t("مجلد الاختبار", "Test folder"), new File(testDir))); return out; }
        out.add(new Profile("main", L.t("الحفظ الأساسي", "Main save"), new File(c.getFilesDir(), "user")));
        File[] mods = new File(c.getExternalFilesDir(null), "saves").listFiles(File::isDirectory);
        if (mods != null) { Arrays.sort(mods); for (File m : mods) out.add(new Profile(m.getName(), L.t("حفظ المود ", "Mod save ") + m.getName().replaceFirst("^mods-", ""), m)); }
        return out;
    }

    /** A folder a restore works with (SaveBackup.swap), never a save of its own. */
    static boolean working(String name) { return name.endsWith(".old") || name.endsWith(".restoring") || name.endsWith(".failed"); }
    static List<Slot> slots(Profile p) {
        List<Slot> out = new ArrayList<>();
        File[] titles = new File(p.root, "savedata/1").listFiles(f -> f.isDirectory() && !working(f.getName()));
        if (titles == null) return out;
        Arrays.sort(titles);
        for (File t : titles) {
            File[] slots = t.listFiles(f -> f.isDirectory() && !f.getName().endsWith(".sce_sys") && !working(f.getName()));
            if (slots == null) continue;
            Arrays.sort(slots);
            for (File s : slots) out.add(new Slot(t.getName(), s.getName(), s, new File(t, s.getName() + ".sce_sys")));
        }
        return out;
    }

    static File manualDir(Context c, Profile p, String title) {
        return new File(c.getExternalFilesDir(null), "save-backups/" + p.id + "/" + title);
    }

    /** The runtime's copies and the manual ones of one slot, newest first. */
    static List<Backup> backups(Context c, Profile p, Slot s) {
        List<Backup> out = new ArrayList<>();
        add(out, new File(p.root, "savedata_backups/1/" + s.title), s, L.t("تلقائية", "automatic"));
        add(out, manualDir(c, p, s.title), s, L.t("يدوية", "manual"));
        out.sort((a, b) -> b.name.substring(s.name.length()).compareTo(a.name.substring(s.name.length())));
        return out;
    }
    private static void add(List<Backup> out, File dir, Slot s, String kind) {
        File[] f = dir.listFiles(x -> x.isDirectory() && x.getName().startsWith(s.name + "-") && new File(x, "data").isDirectory());
        if (f != null) for (File x : f) out.add(new Backup(s.title, s.name, x.getName(), kind, x));
    }

    /** Copies the slot to the manual backup folder; returns it. */
    static File backup(Context c, Profile p, Slot s) throws IOException {
        SaveBackup.begin();
        try { return keep(manualDir(c, p, s.title), s.name, s.data, s.meta, new Date()); } finally { SaveBackup.busy.set(false); }
    }
    /** A manual backup in dir: copied under a name no list shows, compared with the save byte by byte, and only then given its
     *  own name (never one that is taken). So a backup in the list is always whole. */
    static File keep(File dir, String slot, File data, File meta, Date when) throws IOException {
        File part = new File(dir, ".partial-" + slot);
        deleteTree(part);
        boolean done = false;
        try {
            copyTree(data, new File(part, "data"));
            if (meta.isDirectory()) copyTree(meta, new File(part, "meta"));
            if (!same(data, new File(part, "data")) || meta.isDirectory() && !same(meta, new File(part, "meta")))
                throw new IOException(L.t("النسخة الاحتياطية الوقائية ناقصة: ", "The safety backup is incomplete: ") + slot);
            String name = slot + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(when);
            File to = new File(dir, name);
            for (int n = 2; to.exists(); ++n) to = new File(dir, name + "-" + n);
            if (!part.renameTo(to)) throw new IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + to);
            done = true;
            return to;
        } finally { if (!done) deleteTree(part); }
    }

    /** Puts a backup of the same title and slot back, after a manual backup of what is there now. Never while the game
     *  runs (it may be writing). */
    static File restore(Context c, Profile p, Slot s, Backup b) throws IOException {
        if (!b.title.equals(s.title) || !b.slot.equals(s.name)) throw new IOException(L.t("النسخة لحفظ آخر (", "The backup is for another save (") + b.title + "/" + b.slot + ")");
        if (Game.current != null && Game.current.running()) throw new IOException(L.t("أغلق اللعبة أولًا (الخروج من اللعبة)", "Close the game first (Exit Game)"));
        SaveBackup.begin();
        try { return restore(p.root, manualDir(c, p, s.title), s.title, s.name, b.dir, new Date()); } finally { SaveBackup.busy.set(false); }
    }
    /** The slot's data and meta change together: the edition's folder is made anew beside the present one, with the backup in it, compared,
     *  and swapped in whole. A failure leaves everything as it was; one that cannot be caught (the phone turns off) SaveBackup.recover
     *  puts right. */
    static File restore(File root, File manual, String title, String slot, File from, Date when) throws IOException {
        File data = new File(from, "data"), meta = new File(from, "meta");
        if (!data.isDirectory() || size(data) == 0) throw new IOException(L.t("النسخة فارغة", "The backup is empty"));
        File parent = new File(root, "savedata/1"), live = new File(parent, title), fresh = new File(parent, title + ".restoring");
        SaveBackup.recover(parent, title);
        File safety = keep(manual, slot, new File(live, slot), new File(live, slot + ".sce_sys"), when);
        try {
            copyTree(live, fresh);
            for (File[] x : new File[][] {{data, new File(fresh, slot)}, {meta, new File(fresh, slot + ".sce_sys")}}) {
                if (!x[0].isDirectory()) continue; // a backup without meta: the present one stays
                deleteTree(x[1]);
                copyTree(x[0], x[1]);
                if (!same(x[0], x[1])) throw new IOException(L.t("لا يمكن وضع النسخة مكان ", "Cannot put the backup in place of ") + slot);
            }
            SaveBackup.swap(parent, title);
        } catch (IOException e) { deleteTree(fresh); throw e; }
        deleteTree(new File(parent, title + ".old"));
        return safety;
    }

    // ---- files ----
    static long size(File f) {
        if (f.isFile()) return f.length();
        long n = 0;
        File[] k = f.listFiles();
        if (k != null) for (File x : k) n += size(x);
        return n;
    }
    static void copyTree(File from, File to) throws IOException {
        if (from.isDirectory()) {
            if (!to.isDirectory() && !to.mkdirs()) throw new IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + to);
            File[] k = from.listFiles();
            if (k != null) for (File x : k) copyTree(x, new File(to, x.getName()));
        } else try (InputStream in = new FileInputStream(from); FileOutputStream out = new FileOutputStream(to)) {
            byte[] b = new byte[1 << 16];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            out.getFD().sync(); // on the storage, before anything is renamed over it
        }
    }
    /** The same files with the same contents. */
    static boolean same(File a, File b) throws IOException {
        if (a.isDirectory() != b.isDirectory()) return false;
        if (!a.isDirectory()) return a.length() == b.length() && Arrays.equals(Files.readAllBytes(a.toPath()), Files.readAllBytes(b.toPath()));
        String[] x = a.list(), y = b.list();
        if (x == null || y == null || x.length != y.length) return false;
        for (String n : x) if (!same(new File(a, n), new File(b, n))) return false;
        return true;
    }
    static void deleteTree(File f) {
        File[] k = f.listFiles();
        if (k != null) for (File x : k) deleteTree(x);
        f.delete();
    }
    /** A backup's stamp ("20261225-173911", perhaps with more behind it) as a date and a time; anything else as it is. */
    static String when(String stamp) { return stamp.replaceFirst("^(\\d{4})(\\d\\d)(\\d\\d)-(\\d\\d)(\\d\\d)(\\d\\d)(?!\\d)", "$1-$2-$3 $4:$5:$6"); }
    static String human(long n) {
        return n >= 1 << 20 ? String.format(Locale.ROOT, "%.1f MB", n / 1048576.0) : n >= 1024 ? (n / 1024) + " KB" : n + " B";
    }
}

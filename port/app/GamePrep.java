package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;

/** "Prepare game files" in Game setup: the boot files (BootMaker), the resolution files and the Unlock Everything mod
 *  (GamePatches), made on the phone from the game in use.
 *
 *  The game is only read: the four files needed are copied to the app's cache and worked on there. Everything is made in
 *  a folder of its own (files/preparing) and moved into place when complete, so a stop half way changes nothing. What is
 *  already right is left alone; what is replaced is moved aside (boot-TITLE.old-TIME, files/replaced/), never deleted.
 *  No Android classes in the work itself: tests/launcher/GamePrepTest.java runs all of it. */
final class GamePrep {
    /** The game's files by path, read only; null for one that is not there. */
    interface Source { InputStream open(String path) throws IOException; }

    /** A reason to say to the player as it is (already in the interface's language). */
    static final class Refused extends IOException { Refused(String why) { super(why); } }

    /** What the app brings: the import names, this edition's mod file, and who makes the files (for boot.json). */
    static final class Parts { String names, unlock, madeBy; }

    /** For each part: "made" (new), "renewed" (replaced what was there), "kept" (already right), "same" (made again, identical), or for the optional ones "failed". */
    static final class Report { String boot = "", graphics = "", mod = "", problem = ""; }

    /** Free space asked for: two copies of the executable and two of the image it becomes. */
    static final long ROOM = 300L << 20;

    /** root: the app's external files folder. work: a scratch folder of our own, emptied first and last.
     *  again: make everything, also what is already right. */
    static Report run(Source game, Parts parts, File root, File work, boolean again) throws IOException {
        File staged = new File(root, "preparing");
        Saves.deleteTree(staged);
        Saves.deleteTree(work);
        try {
            if (!staged.mkdirs() || !work.mkdirs()) throw new IOException("mkdir");
            if (Math.min(root.getUsableSpace(), work.getUsableSpace()) < ROOM)
                throw new Refused(L.t("المساحة الحرة لا تكفي: يلزم نحو ", "Not enough free space: about ") + Saves.human(ROOM) + L.t(" مؤقتًا", " is needed for a moment"));
            return make(game, parts, root, staged, work, again);
        } catch (IOException e) { throw e; }
        catch (RuntimeException e) { throw new BootMaker.BadGame("damaged", String.valueOf(e)); } // an index or length out of a damaged file
        finally { Saves.deleteTree(staged); Saves.deleteTree(work); }
    }

    private static Report make(Source game, Parts parts, File root, File staged, File work, boolean again) throws IOException {
        File sfoFile = new File(work, "param.sfo"), eboot = new File(work, "eboot.bin");
        copy(game, "sce_sys/param.sfo", sfoFile);
        Map<String, Object> sfo = GameInfo.readSfo(Files.readAllBytes(sfoFile.toPath()));
        String title = String.valueOf(sfo.get("TITLE_ID")), version = String.valueOf(sfo.get("APP_VER")), sha = copy(game, "eboot.bin", eboot);
        String why = GameFolder.editionProblem(title, version, sha);
        if (why != null) throw new Refused(why);
        Report report = new Report();

        GameLocator.Result now = new GameLocator.Result();
        now.game = new GameLocator.Candidate(new File(GameInfo.FOLDER_APP0), "folder", title, version);
        GameLocator.boot(root, now, sha);
        boolean bootRight = now.bootState.equals("ok") || now.bootState.equals("unverified");
        if (again || !bootRight) {
            File[] modules = new File[BootMaker.MODULES.length];
            for (int i = 0; i < modules.length; ++i) copy(game, "sce_module/" + BootMaker.MODULES[i], modules[i] = new File(work, BootMaker.MODULES[i]));
            File had = new File(now.boot, "content.bin"), out = new File(staged, "boot-" + title);
            byte[] addons = bootRight && had.isFile() && had.length() < 65536 ? Files.readAllBytes(had.toPath()) : null;
            if (!out.mkdirs()) throw new IOException("mkdir");
            BootMaker.Result r = BootMaker.make(eboot, modules, sfo, parts.names, addons, new File(work, "image"), out);
            StringBuilder j = new StringBuilder("{\n \"title\": \"" + title + "\",\n \"version\": \"" + version + "\",\n \"eboot_sha256\": \"" + sha + "\",\n \"files\": {\n");
            int n = 0;
            for (Map.Entry<String, String> f : r.sha.entrySet()) {
                if (!sha(new File(out, f.getKey())).equals(f.getValue())) throw new IOException("read back: " + f.getKey());
                j.append("  \"").append(f.getKey()).append("\": \"").append(f.getValue()).append(++n < r.sha.size() ? "\",\n" : "\"\n");
            }
            Files.write(new File(out, "boot.json").toPath(), (j + " },\n \"made_by\": \"" + parts.madeBy + "\",\n \"dlc\": " + (new File(out, "content.bin").length() > 32) + "\n}\n").getBytes(StandardCharsets.UTF_8));
            boolean same = now.bootState.equals("ok");
            for (String f : GameLocator.BOOT_FILES) same = same && sha(new File(now.boot, f)).equals(r.sha.get(f));
            if (!same) { File dest = new File(root, "boot-" + title); replace(out, dest, new File(dest.getPath() + ".old-" + System.currentTimeMillis())); }
            report.boot = same ? "same" : "made";
        } else report.boot = "kept";

        // The optional ones: when a place in the code is not as expected, the game still runs, at 1080p and without the mod.
        BootMaker.Elf elf = new BootMaker.Elf("eboot.bin", BootMaker.map(eboot));
        try { report.graphics = optional(root, staged, Mods.graphicsFolder(title), "graphics.json", sha, again, d -> GamePatches.graphics(elf, title, sha, d)); }
        catch (IOException | RuntimeException e) { report.graphics = "failed"; report.problem = String.valueOf(e.getMessage()); }
        try { report.mod = optional(root, staged, Mods.modsFolder(title) + "/unlock-everything", "mod.json", sha, again, d -> GamePatches.unlock(elf, title, sha, parts.unlock, d)); }
        catch (IOException | RuntimeException e) { report.mod = "failed"; report.problem = String.valueOf(e.getMessage()); }
        return report;
    }

    private interface Maker { void into(File dir) throws IOException; }
    private static String optional(File root, File staged, String folder, String json, String sha, boolean again, Maker maker) throws IOException {
        File dest = new File(root, folder), made = new File(staged, folder);
        if (!again && right(dest, json, sha)) return "kept";
        maker.into(made);
        if (contents(made).equals(contents(dest))) return "same";
        boolean had = dest.exists();
        replace(made, dest, new File(root, "replaced/" + folder.replace('/', '-') + "-" + System.currentTimeMillis()));
        return had ? "renewed" : "made";
    }

    /** Whether a folder of resolution files, or the mod's, is there, whole and made from this executable. */
    static boolean right(File dir, String json, String sha) {
        try {
            if (!sha.equalsIgnoreCase(Importer.manifestEboot(new String(Files.readAllBytes(new File(dir, json).toPath()), StandardCharsets.UTF_8)))) return false;
            if (json.equals("mod.json")) Mods.readPatch(new File(dir, "patches.bin"));
            else for (String r : GamePatches.RENDER) Mods.readPatch(new File(dir, "render-" + r + ".bin"));
            return true;
        } catch (Exception e) { return false; }
    }
    private static Map<String, String> contents(File dir) throws IOException {
        Map<String, String> m = new TreeMap<>();
        File[] l = dir.listFiles();
        if (l != null) for (File f : l) m.put(f.getName(), f.isFile() ? sha(f) : "folder");
        return m;
    }

    /** Puts a finished folder in its place; what was there goes to aside. If the second move fails, the first is undone. */
    static void replace(File made, File dest, File aside) throws IOException {
        dest.getParentFile().mkdirs();
        boolean had = dest.exists();
        if (had) { aside.getParentFile().mkdirs(); if (!dest.renameTo(aside)) throw new IOException("rename " + dest.getName()); }
        if (!made.renameTo(dest)) { if (had) aside.renameTo(dest); throw new IOException("rename " + made.getName()); }
    }

    /** Copies one of the game's files and returns its SHA-256. */
    private static String copy(Source game, String path, File to) throws IOException {
        MessageDigest d = BootMaker.sha256();
        try (InputStream in = game.open(path)) {
            if (in == null) throw new Refused(L.t("ملف ناقص في مجلد اللعبة: ", "Missing from the game folder: ") + L.ltr(path));
            byte[] b = new byte[1 << 20];
            try (OutputStream out = new FileOutputStream(to)) { for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); d.update(b, 0, n); } }
        }
        return BootMaker.hex(d.digest());
    }
    private static String sha(File f) throws IOException {
        try { return Importer.sha256(f); } catch (IOException e) { throw e; } catch (Exception e) { throw new IOException(e); }
    }

    // ---- what the player reads ----

    static String message(Report r) {
        if (r.boot.equals("same") && r.graphics.equals("same") && r.mod.equals("same"))
            return L.t("صُنعت الملفات من جديد وجاءت مطابقة تمامًا لما لديك، فلم يتغير شيء.", "The files were made again and are identical to the ones you have, so nothing was changed.");
        String s = L.t("ملفات اللعبة جاهزة.", "The game files are ready.");
        if (r.graphics.equals("failed") || r.mod.equals("failed"))
            s += " " + L.t("تعذّر صنع ملفات الدقة أو مود «فتح كل شيء» لملف التشغيل هذا، فتعمل اللعبة بدقة 1080p.", "The resolution files or the Unlock Everything mod could not be made for this executable: the game runs at 1080p.") + " (" + L.ltr(r.problem) + ")";
        else if (r.mod.equals("made")) s += " " + L.t("مود «فتح كل شيء» أُضيف وهو متوقف حتى تشغّله من صفحة المودات.", "The Unlock Everything mod was added; it is off until you turn it on in Mods.");
        return s;
    }
    static String message(Throwable e) {
        if (!(e instanceof BootMaker.BadGame)) return e.getMessage() == null ? e.toString() : e.getMessage();
        String kind = ((BootMaker.BadGame) e).kind;
        return (kind.equals("old") ? L.t("ملف التشغيل من دون التحديث 1.21: ادمج التحديث في نسختك.", "The executable is without update 1.21: merge the update into your copy.")
              : kind.equals("unknown") ? L.t("ملف التشغيل ليس من إصدار 1.21 المعروف.", "The executable is not from the known version 1.21.")
              : L.t("ملفات اللعبة مشفّرة أو ناقصة أو تالفة.", "The game's files are encrypted, incomplete or damaged.")) + " (" + L.ltr(e.getMessage()) + ")";
    }

    // ---- on the phone ----

    /** The game in use as a source: the picked folder through its read grant, or a copy in the app's storage. */
    static Source source(android.content.Context c) {
        GameFolder.Reg r = GameFolder.get(c);
        if (r == null) {
            File dir = GameInfo.gameDir(c);
            return path -> { File f = new File(dir, path); return f.isFile() ? new java.io.FileInputStream(f) : null; };
        }
        return path -> {
            String doc;
            try { doc = GameFolder.find(c, r, path); } catch (IOException | RuntimeException e) { throw e; } catch (Exception e) { throw new IOException(e); }
            return doc == null ? null : c.getContentResolver().openInputStream(android.provider.DocumentsContract.buildDocumentUriUsingTree(r.tree, doc));
        };
    }
    /** Whether anything "Prepare game files" makes is missing for this game (its executable's fingerprint known or not). */
    static boolean needed(File root, String title, String sha, String bootState) {
        return bootState.equals("missing") || bootState.equals("other")
            || !sha.isEmpty() && !(right(new File(root, Mods.graphicsFolder(title)), "graphics.json", sha)
                                   && right(new File(root, Mods.modsFolder(title) + "/unlock-everything"), "mod.json", sha));
    }
    static Report run(android.content.Context c, String title, String madeBy, boolean again) throws IOException {
        Parts p = new Parts();
        p.names = asset(c, "boot/import-symbols.txt");
        p.unlock = GameFolder.known(title) ? asset(c, "boot/unlock-" + title + ".xml") : "";
        p.madeBy = madeBy;
        return run(source(c), p, Mods.root(c), new File(c.getCacheDir(), "prepare"), again);
    }
    private static String asset(android.content.Context c, String name) throws IOException {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        try (InputStream in = c.getAssets().open(name)) { byte[] b = new byte[65536]; for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
        return new String(o.toByteArray(), StandardCharsets.UTF_8);
    }
}

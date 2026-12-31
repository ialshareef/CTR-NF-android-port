package dev.ctrnf.testapp;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Date;

/** Manual backups and their restore on the Saves page (Saves.keep, Saves.restore), and every way a restore can be cut short by the
 *  phone turning off (SaveBackup.recoverAll). Synthetic saves in a temporary folder only. Run: tests/launcher/run.sh */
public class SavesTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final String US = GameInfo.USA, EU = GameInfo.EUROPE;
    static void put(File f, String s) throws Exception { f.getParentFile().mkdirs(); Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8)); }
    static String get(File f) { try { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); } catch (Exception e) { return "(none)"; } }

    static File tmp, root, parent, manual;
    static int n;
    /** A new progress folder with a save of each edition, two slots in the USA one. */
    static void fresh() throws Exception {
        root = new File(tmp, "p" + ++n); parent = new File(root, "savedata/1"); manual = new File(tmp, "m" + n);
        for (String t : new String[] {US, EU}) save(t, "savedata0", "now-" + t);
        save(US, "savedata1", "second");
    }
    static void save(String folder, String slot, String s) throws Exception {
        put(new File(parent, folder + "/" + slot + "/SYS-DATA.sav"), s);
        put(new File(parent, folder + "/" + slot + ".sce_sys/param.bin"), s + "-param");
    }
    static String data(String t, String slot) { return get(new File(parent, t + "/" + slot + "/SYS-DATA.sav")) + "," + get(new File(parent, t + "/" + slot + ".sce_sys/param.bin")); }
    static String now(String s) { return s + "," + s + "-param"; }
    /** Both editions as fresh() made them, and nothing else in the folder. */
    static boolean whole() {
        return data(US, "savedata0").equals(now("now-" + US)) && data(US, "savedata1").equals(now("second")) && data(EU, "savedata0").equals(now("now-" + EU)) && clean();
    }
    static boolean clean() { return parent.list().length == 2 && new File(parent, US).list().length == 4 && new File(parent, EU).list().length == 2; }
    static boolean move(File a, File b) { return a.renameTo(b); }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        tmp = Files.createTempDirectory("saves").toFile();
        try { run(); } finally { for (File f : new File[] {manual}) f.setWritable(true); Saves.deleteTree(tmp); }
        System.out.println("SavesTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
    static void run() throws Exception {
        Date d = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss").parse("2026-12-24 03:00:00");
        fresh();
        File live = new File(parent, US), slot = new File(live, "savedata0"), meta = new File(live, "savedata0.sce_sys");

        check(Saves.when("20261225-173911").equals("2026-12-25 17:39:11") && Saves.when("20261225-173911-2").equals("2026-12-25 17:39:11-2") && Saves.when("before").equals("before"), "a backup's date in words");
        check(L.name("Turnip المدمج").equals("\u2067Turnip المدمج\u2069") && L.name("Turnip 1").equals(L.ltr("Turnip 1")), "a name with Arabic in it reads from the right");

        // ---- a backup ----
        File a = Saves.keep(manual, "savedata0", slot, meta, d);
        check(a.getName().equals("savedata0-20261224-030000") && Saves.same(slot, new File(a, "data")) && Saves.same(meta, new File(a, "meta")), "a backup holds the slot and its .sce_sys");
        put(new File(slot, "SYS-DATA.sav"), "later");
        File b = Saves.keep(manual, "savedata0", slot, meta, d);
        check(b.getName().equals("savedata0-20261224-030000-2") && get(new File(a, "data/SYS-DATA.sav")).equals("now-" + US) && get(new File(b, "data/SYS-DATA.sav")).equals("later"), "a second one in the same second: beside the first, not mixed into it");
        put(new File(manual, ".partial-savedata0/data/LEFT.sav"), "from a backup cut short");
        File c = Saves.keep(manual, "savedata0", slot, meta, d);
        check(!new File(c, "data/LEFT.sav").exists() && manual.list().length == 3, "what a backup cut short left behind is not in the next one, and is not a backup itself");
        boolean refused = false;
        try { Saves.keep(manual, "savedata9", new File(live, "savedata9"), new File(live, "savedata9.sce_sys"), d); } catch (Exception e) { refused = true; }
        check(refused && manual.list().length == 3, "no backup of a slot that is not there, and nothing left of the try");

        // ---- a restore ----
        fresh();
        File old = new File(tmp, "backup");
        put(new File(old, "data/SYS-DATA.sav"), "old"); put(new File(old, "meta/param.bin"), "old-param");
        File safety = Saves.restore(root, manual, US, "savedata0", old, d);
        check(data(US, "savedata0").equals(now("old")) && data(US, "savedata1").equals(now("second")) && data(EU, "savedata0").equals(now("now-" + EU)) && clean(), "a restore changes its slot (data and meta) and nothing else");
        check(get(new File(safety, "data/SYS-DATA.sav")).equals("now-" + US) && get(new File(safety, "meta/param.bin")).equals("now-" + US + "-param"), "the save before it is a manual backup");
        put(new File(old, "data/MORE.sav"), "x");
        Saves.restore(root, manual, US, "savedata0", old, d); new File(old, "data/MORE.sav").delete(); Saves.restore(root, manual, US, "savedata0", old, d);
        check(new File(live = new File(parent, US), "savedata0").list().length == 1, "a file the backup does not have is not left in the slot");
        fresh(); Saves.deleteTree(new File(old, "meta"));
        Saves.restore(root, manual, US, "savedata0", old, d);
        check(data(US, "savedata0").equals("old,now-" + US + "-param"), "a backup without meta: the slot's own stays");

        // ---- a restore that fails changes nothing ----
        fresh();
        File empty = new File(tmp, "empty"); new File(empty, "data").mkdirs();
        for (File from : new File[] {empty, new File(tmp, "nothing")}) {
            refused = false;
            try { Saves.restore(root, manual, US, "savedata0", from, d); } catch (Exception e) { refused = true; }
            check(refused && whole(), "an empty backup is refused: " + from.getName());
        }
        put(new File(old, "meta"), "a file where a folder belongs is not taken for one");
        put(manual, "a file: no backup can be made here");
        refused = false;
        try { Saves.restore(root, manual, US, "savedata0", old, d); } catch (Exception e) { refused = true; }
        check(refused && whole(), "no safety backup possible (storage full): nothing is restored");

        // ---- cut short at each step (the phone turned off), then the app opened again ----
        fresh(); save(US + ".restoring", "savedata0", "half");
        SaveBackup.recoverAll(root);
        check(whole(), "while copying");
        fresh(); File us = new File(parent, US);
        save(US + ".restoring", "savedata0", "new"); move(us, new File(parent, US + ".old"));
        check(Saves.slots(new Saves.Profile("main", "", root)).size() == 1, "folders in work are not shown as saves");
        SaveBackup.recoverAll(root);
        check(whole(), "between the two renames: the save is back");
        fresh(); move(us = new File(parent, US), new File(parent, US + ".old")); us.mkdirs();
        SaveBackup.recoverAll(root);
        check(whole(), "the same, and an empty folder stands in its place");
        fresh(); save(US + ".old", "savedata0", "before");
        SaveBackup.recoverAll(root);
        check(whole(), "after both renames: the restored save stays");
        fresh(); move(new File(parent, US), new File(parent, US + ".old")); save(US + ".failed", "savedata0", "wrong");
        SaveBackup.recoverAll(root);
        check(whole(), "while a save that did not match was being taken back");
        fresh(); move(new File(parent, US + "/savedata0"), new File(parent, US + "/savedata0.old")); put(new File(parent, US + "/savedata0.restoring/SYS-DATA.sav"), "new");
        check(Saves.slots(new Saves.Profile("main", "", root)).size() == 2, "nor are the slots in work of versions up to 1.2.0");
        SaveBackup.recoverAll(root);
        check(whole(), "a slot of versions up to 1.2.0, between the renames");
        fresh(); move(new File(parent, US + "/savedata0.sce_sys"), new File(parent, US + "/savedata0.sce_sys.old"));
        SaveBackup.recoverAll(root);
        check(whole(), "the same with its .sce_sys");
        fresh(); put(new File(parent, US + "/savedata0.old/SYS-DATA.sav"), "before");
        SaveBackup.recoverAll(root);
        check(whole(), "a slot of versions up to 1.2.0, after them");
        fresh(); SaveBackup.recoverAll(root); check(whole(), "nothing to do: nothing changes");
        SaveBackup.recoverAll(new File(tmp, "nobody")); check(!new File(tmp, "nobody").exists(), "no save folder yet: none is made");

        // ---- one at a time ----
        fresh(); move(new File(parent, US), new File(parent, US + ".old"));
        SaveBackup.begin();
        SaveBackup.recoverAll(root);
        check(!new File(parent, US).exists(), "while a restore runs its folders are left alone");
        refused = false;
        try { SaveBackup.begin(); } catch (java.io.IOException e) { refused = true; }
        SaveBackup.busy.set(false);
        SaveBackup.recoverAll(root);
        check(refused && whole() && !SaveBackup.busy.get(), "one save operation at a time, and the lock is given back");
    }
}

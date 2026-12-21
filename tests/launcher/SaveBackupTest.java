package dev.ctrnf.testapp;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Export Save / Import / Restore Save of one edition (SaveBackup): the backup folder and its manifest, every reason a
 *  backup is refused, and a restore that keeps the previous save as a backup and puts it back on any failure.
 *  Synthetic saves in a temporary folder only: no game data, no real save. Run: tests/launcher/run.sh */
public class SaveBackupTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static final String US = GameInfo.USA, EU = GameInfo.EUROPE;

    static void put(File f, String s) throws Exception { f.getParentFile().mkdirs(); Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8)); }
    static String get(File f) throws Exception { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }

    /** A progress folder with a save of each edition, the runtime's backups, and a manual backup. */
    static void saves(File user, File manual, String tag) throws Exception {
        for (String t : new String[] {US, EU}) {
            put(new File(user, "savedata/1/" + t + "/savedata0/SYS-DATA.sav"), tag + "-" + t + "-data");
            put(new File(user, "savedata/1/" + t + "/savedata0.sce_sys/param.bin"), tag + "-" + t + "-param");
            put(new File(user, "savedata_backups/1/" + t + "/savedata0-20261221-010000/data/SYS-DATA.sav"), "auto-" + t);
            put(new File(manual, "main/" + t + "/savedata0-20261220-090000/data/SYS-DATA.sav"), "manual-" + t);
        }
    }
    static Map<String, File> filesOf(File user, File manual, String t) { return SaveBackup.files(SaveBackup.sources(user, new File(manual, "main/" + t), "main", t)); }

    public static void main(String[] args) throws Exception {
        File tmp = Files.createTempDirectory("savebackup").toFile();
        try { run(tmp); } finally { Saves.deleteTree(tmp); }
        System.out.println("SaveBackupTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static void run(File tmp) throws Exception {
        File user = new File(tmp, "user"), manual = new File(tmp, "save-backups");
        saves(user, manual, "old");
        String usData = get(new File(user, "savedata/1/" + US + "/savedata0/SYS-DATA.sav"));

        // ---- names ----
        Date d = new java.text.SimpleDateFormat("yyyy-MM-dd").parse("2026-12-21");
        check(SaveBackup.folderName(d, new HashSet<>()).equals("CTR-port-Save-Backup-2026-12-21"), "folder name: CTR-port-Save-Backup-YYYY-MM-DD");
        Set<String> taken = new HashSet<>(); taken.add("CTR-port-Save-Backup-2026-12-21"); taken.add("CTR-port-Save-Backup-2026-12-21-2");
        check(SaveBackup.folderName(d, taken).equals("CTR-port-Save-Backup-2026-12-21-3"), "folder name: never an existing folder");

        // ---- export: one edition only ----
        Map<String, File> usFiles = filesOf(user, manual, US);
        boolean onlyUs = true;
        for (File f : usFiles.values()) if (f.getPath().contains(EU)) onlyUs = false;
        check(onlyUs && usFiles.size() == 4, "export lists only the USA files (save, param, automatic, manual): " + usFiles.keySet());
        check(usFiles.containsKey("save/savedata0/SYS-DATA.sav") && usFiles.containsKey("save/savedata0.sce_sys/param.bin"), "export: save/ holds the slot and its .sce_sys");
        check(usFiles.containsKey("automatic-backups/savedata0-20261221-010000/data/SYS-DATA.sav") && usFiles.containsKey("manual-backups/main/savedata0-20261220-090000/data/SYS-DATA.sav"), "export: backups included");

        File usOut = new File(tmp, "out/CTR-port-Save-Backup-2026-12-21");
        SaveBackup.Manifest m = SaveBackup.export(usFiles, US, "0.9.1-test", new Date(), SaveBackup.folderSink(usOut), null);
        check(new File(usOut, SaveBackup.MANIFEST).isFile() && new File(usOut, SaveBackup.SUMS).isFile(), "export writes the manifest and SHA256SUMS.txt");
        String man = get(new File(usOut, SaveBackup.MANIFEST));
        check(man.contains("region=US") && man.contains("title=CUSA13795") && man.contains("app_version=0.9.1-test") && man.contains("exported=") && man.contains("files=4"), "manifest: region, title, version, date, count");
        check(man.contains(SaveBackup.hash(new java.io.FileInputStream(new File(user, "savedata/1/" + US + "/savedata0/SYS-DATA.sav")), -1) + " " + usData.length() + " save/savedata0/SYS-DATA.sav"), "manifest: SHA-256, size and path per file");
        check(get(new File(user, "savedata/1/" + US + "/savedata0/SYS-DATA.sav")).equals(usData), "export leaves the save unchanged");
        check(SaveBackup.parse(man).items.size() == 4, "manifest reads back");
        boolean refusedEmpty = false;
        try { SaveBackup.export(filesOf(new File(tmp, "nobody"), manual, US).entrySet().stream().filter(e -> !e.getKey().startsWith("save/")).collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)), US, "", new Date(), SaveBackup.folderSink(new File(tmp, "out/empty")), null); }
        catch (Exception e) { refusedEmpty = true; }
        check(refusedEmpty, "export refused without a save");
        boolean noOverwrite = false;
        try { SaveBackup.export(usFiles, US, "", new Date(), SaveBackup.folderSink(usOut), null); } catch (Exception e) { noOverwrite = true; }
        check(noOverwrite && get(new File(usOut, SaveBackup.MANIFEST)).equals(man), "export never writes over an existing backup");

        File euOut = new File(tmp, "out/eu");
        SaveBackup.export(filesOf(user, manual, EU), EU, "0.9.1-test", new Date(), SaveBackup.folderSink(euOut), null);
        check(get(new File(euOut, SaveBackup.MANIFEST)).contains("region=EU"), "European export says EU");

        // ---- check: valid, wrong edition, damaged, missing manifest, incomplete ----
        File staging = new File(tmp, "staging");
        SaveBackup.Check k = SaveBackup.stage(SaveBackup.folderSource(usOut), US, staging);
        check(k.ok() && new File(staging, "savedata0/SYS-DATA.sav").isFile(), "valid USA backup accepted and staged: " + k.problems);
        check(!new File(staging, "automatic-backups").exists(), "staging holds only the save (backups are not restored)");
        k = SaveBackup.stage(SaveBackup.folderSource(usOut), EU, staging);
        check(!k.ok() && !staging.exists(), "USA backup refused for the European edition, nothing staged");
        k = SaveBackup.stage(SaveBackup.folderSource(euOut), US, staging);
        check(!k.ok(), "European backup refused for the USA edition");

        File bad = new File(tmp, "bad"); Saves.copyTree(usOut, bad);
        put(new File(bad, "save/savedata0/SYS-DATA.sav"), "tampered");
        k = SaveBackup.stage(SaveBackup.folderSource(bad), US, staging);
        check(!k.ok() && String.join(" ", k.problems).contains("SYS-DATA.sav"), "damaged file refused (SHA-256)");
        Saves.deleteTree(bad); Saves.copyTree(usOut, bad);
        new File(bad, "manual-backups/main/savedata0-20261220-090000/data/SYS-DATA.sav").delete();
        check(!SaveBackup.stage(SaveBackup.folderSource(bad), US, staging).ok(), "missing file refused (incomplete backup)");
        Saves.deleteTree(bad); Saves.copyTree(usOut, bad);
        put(new File(bad, "save/extra.sav"), "x");
        check(!SaveBackup.stage(SaveBackup.folderSource(bad), US, staging).ok(), "a save file not in the manifest refused");
        Saves.deleteTree(bad); Saves.copyTree(usOut, bad);
        new File(bad, SaveBackup.MANIFEST).delete();
        k = SaveBackup.stage(SaveBackup.folderSource(bad), US, staging);
        check(!k.ok() && k.manifest == null, "no manifest (export cut short, or an older export): refused");
        check(!SaveBackup.stage(SaveBackup.folderSource(new File(tmp, "user")), US, staging).ok(), "an arbitrary folder is not a backup");
        // manifest edits
        String[] broken = {
            man.replace("format=1", "format=2"),
            man.replace("region=US", "region=EU"),
            man.replace("files=4", "files=5"),
            man.replace(" save/savedata0/SYS-DATA.sav", " ../savedata0/SYS-DATA.sav"),
            man.replace(" save/savedata0/SYS-DATA.sav", " /data/SYS-DATA.sav"),
            man.replace(SaveBackup.HEADER, "something else"),
        };
        String[] why = {"unsupported format", "region not matching the title", "count not adding up", "a path with ..", "an absolute path", "not a backup file"};
        for (int i = 0; i < broken.length; ++i) { boolean r = false; try { SaveBackup.parse(broken[i]); } catch (Exception e) { r = true; } check(r, "manifest refused: " + why[i]); }
        check(SaveBackup.safe("save/a/b.sav") && !SaveBackup.safe("save//b") && !SaveBackup.safe("save/./b") && !SaveBackup.safe("a\\b"), "path check");

        // ---- restore: the new save in place, the old one kept as a manual backup, the other edition untouched ----
        File user2 = new File(tmp, "user2"), manual2 = new File(tmp, "backups2");
        saves(user2, manual2, "current");
        String euBefore = get(new File(user2, "savedata/1/" + EU + "/savedata0/SYS-DATA.sav"));
        k = SaveBackup.stage(SaveBackup.folderSource(usOut), US, staging);
        File manualUs = new File(manual2, "main/" + US);
        SaveBackup.Restored r = SaveBackup.restore(user2, manualUs, US, staging, k.manifest, new Date());
        check(get(new File(user2, "savedata/1/" + US + "/savedata0/SYS-DATA.sav")).equals(usData), "restore puts the backup's save in place");
        check(get(new File(user2, "savedata/1/" + US + "/savedata0.sce_sys/param.bin")).equals("old-" + US + "-param"), "restore puts its .sce_sys in place");
        check(r.safety.size() == 1 && get(new File(r.safety.get(0), "data/SYS-DATA.sav")).equals("current-" + US + "-data") && get(new File(r.safety.get(0), "meta/param.bin")).equals("current-" + US + "-param"), "the previous save is kept as a manual backup (data and meta)");
        Saves.Profile p = new Saves.Profile("main", "main", user2);
        List<Saves.Slot> slots = Saves.slots(p);
        check(slots.size() == 2, "both editions still have their slot");
        check(get(new File(user2, "savedata/1/" + EU + "/savedata0/SYS-DATA.sav")).equals(euBefore), "the other edition's save is untouched");
        check(new File(manual2, "main/" + US + "/savedata0-20261220-090000/data/SYS-DATA.sav").isFile() && new File(user2, "savedata_backups/1/" + US + "/savedata0-20261221-010000").isDirectory(), "existing manual and automatic backups are kept");
        check(!new File(user2, "savedata/1/" + US + ".old").exists() && !new File(user2, "savedata/1/" + US + ".restoring").exists() && !staging.exists(), "no leftovers after a restore");

        // restore into an edition that has no save yet
        File user3 = new File(tmp, "user3");
        k = SaveBackup.stage(SaveBackup.folderSource(euOut), EU, staging);
        r = SaveBackup.restore(user3, new File(tmp, "b3/main/" + EU), EU, staging, k.manifest, new Date());
        check(r.safety.isEmpty() && new File(user3, "savedata/1/" + EU + "/savedata0/SYS-DATA.sav").isFile(), "restore with no previous save");

        // failure: the staged copy changed after the check -> refused, previous save unchanged
        k = SaveBackup.stage(SaveBackup.folderSource(usOut), US, staging);
        put(new File(user2, "savedata/1/" + US + "/savedata0/SYS-DATA.sav"), "current2");
        put(new File(staging, "savedata0/SYS-DATA.sav"), "changed after the check");
        boolean refused = false;
        try { SaveBackup.restore(user2, manualUs, US, staging, k.manifest, new Date()); } catch (Exception e) { refused = true; }
        check(refused && get(new File(user2, "savedata/1/" + US + "/savedata0/SYS-DATA.sav")).equals("current2"), "a staged copy that no longer matches is refused; the save is unchanged");
        check(!SaveBackup.restore(user2, manualUs, US, stageOk(usOut, staging), SaveBackup.parse(man), new Date()).safety.isEmpty(), "restore works again after a refused one");
        boolean wrong = false;
        try { SaveBackup.restore(user2, manualUs, EU, stageOk(usOut, staging), SaveBackup.parse(man), new Date()); } catch (Exception e) { wrong = true; }
        check(wrong, "restore refuses a manifest of the other edition");

        // interrupted swap: the save moved aside, the new one never placed -> recover() brings the previous back
        File parent = new File(user2, "savedata/1");
        new File(parent, US).renameTo(new File(parent, US + ".old"));
        put(new File(parent, US + ".restoring/savedata0/SYS-DATA.sav"), "half");
        SaveBackup.recover(parent, US);
        check(get(new File(parent, US + "/savedata0/SYS-DATA.sav")).equals(usData) && !new File(parent, US + ".old").exists() && !new File(parent, US + ".restoring").exists(), "a swap cut short: the previous save comes back");
        put(new File(parent, US + ".old/savedata0/SYS-DATA.sav"), "older");
        SaveBackup.recover(parent, US);
        check(get(new File(parent, US + "/savedata0/SYS-DATA.sav")).equals(usData), "recover never replaces a complete save in place");

        // one operation at a time
        check(SaveBackup.busy.compareAndSet(false, true) && !SaveBackup.busy.compareAndSet(false, true), "the lock lets only one export or restore run");
        SaveBackup.busy.set(false);
    }
    static File stageOk(File backup, File staging) throws Exception {
        SaveBackup.Check k = SaveBackup.stage(SaveBackup.folderSource(backup), SaveBackup.parse(get(new File(backup, SaveBackup.MANIFEST))).title, staging);
        if (!k.ok()) throw new Exception("stage failed: " + k.problems);
        return staging;
    }
}

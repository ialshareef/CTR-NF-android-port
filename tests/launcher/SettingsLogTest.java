package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;
import java.util.Properties;

/** The settings journal (SettingsLog): each changed key with its source. Temporary folders only. Run: tests/launcher/run.sh */
public class SettingsLogTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static String[] lines(File log) throws Exception { return log.isFile() ? Files.readString(log.toPath()).split("\n") : new String[0]; }

    public static void main(String[] args) throws Exception {
        File root = Files.createTempDirectory("settingslog").toFile(), dir = new File(root, "settings"), log = new File(root, SettingsLog.NAME);
        new File(dir, "controls").mkdirs();
        File app = new File(dir, "app.properties");
        Properties p = new Properties();
        p.setProperty("stats", "1");
        p.setProperty("game_folder", "/storage/emulated/0/Games/x");
        Mods.store(app, p);
        String[] l = lines(log);
        check(l.length == 2 && l[1].contains("app.properties stats: (none) -> 1 | by SettingsLogTest.main | no touch yet"), "a new key with its source: " + String.join(" / ", l));
        check(l[0].contains("game_folder: (none) -> (not shown)") && !String.join("", l).contains("/storage"), "folders stay out of the log");
        Mods.store(app, p);
        check(lines(log).length == 2, "nothing changed: nothing written");
        SettingsLog.touched("screen goodix_ts at 2060,380 in MainActivity");
        p.setProperty("stats", "0");
        Mods.store(app, p);
        l = lines(log);
        check(l.length == 3 && l[2].contains("stats: 1 -> 0 | by ") && l[2].contains("s before: screen goodix_ts at 2060,380"), "with the touch before it: " + l[l.length - 1]);
        SettingsLog.look(app);
        check(lines(log).length == 3, "looking at an unchanged file writes nothing");
        Files.writeString(app.toPath(), "stats=1\n");
        SettingsLog.look(app);
        SettingsLog.look(app);
        l = lines(log);
        check(l.length == 4 && l[3].contains("app.properties changed outside the app | file time "), "a change from outside, once: " + l[l.length - 1]);
        Files.writeString(app.toPath(), "stats=0\n");
        Properties q = Mods.load(app);
        q.setProperty("perf", "1");
        Mods.store(app, q);
        l = lines(log);
        check(l.length == 6 && l[4].contains("changed outside") && l[5].contains("perf: (none) -> 1"), "an outside change found while saving");
        check(Mods.load(app).getProperty("perf").equals("1") && Mods.load(app).size() == 2, "the setting itself is saved as before");
        Mods.store(new File(dir, "controls/active.properties"), q);
        check(lines(log).length == 8, "layouts too");
        File other = new File(root, "drivers"); other.mkdirs();
        Mods.store(new File(other, "driver.properties"), q);
        check(lines(log).length == 8, "files outside the settings folder are not settings");
        for (int i = 0; i < 900; ++i) { q.setProperty("perf", "" + i); Mods.store(app, q); }
        l = lines(log);
        check(log.length() <= SettingsLog.MAX && l[l.length - 1].contains("-> 899") && l[0].matches("\\d{4}-.*"), "the log stays small and keeps the newest: " + log.length());
        // Two readers of one file: each writes only what it changed itself.
        Files.writeString(app.toPath(), "stats=0\nperf=1\nold=x\n");
        Properties page = Mods.load(app), game = Mods.load(app);
        game.setProperty("stats", "1");
        Mods.store(app, game);
        page.setProperty("lang", "ar");
        page.remove("old");
        Mods.store(app, page);
        Properties now = Mods.load(app);
        check(now.getProperty("stats").equals("1") && now.getProperty("lang").equals("ar") && now.getProperty("perf").equals("1") && !now.containsKey("old"),
            "a page read before the change does not put the old indicator setting back: " + now);
        check(page.getProperty("stats").equals("1"), "and the page then knows the new one");
        page.setProperty("stats", "0");
        Mods.store(app, page);
        check(Mods.load(app).getProperty("stats").equals("0"), "its own change is written as before");
        Thread[] many = new Thread[8];
        for (int i = 0; i < many.length; ++i) {
            final String k = "k" + i;
            many[i] = new Thread(() -> { try { for (int n = 0; n < 50; ++n) { Properties x = Mods.load(app); x.setProperty(k, "" + n); Mods.store(app, x); } } catch (Exception e) { e.printStackTrace(); } });
        }
        for (Thread x : many) x.start();
        for (Thread x : many) x.join();
        int kept = 0;
        now = Mods.load(app);
        for (int i = 0; i < many.length; ++i) if ("49".equals(now.getProperty("k" + i))) ++kept;
        check(kept == many.length && now.getProperty("stats").equals("0"), "eight writers at once lose nothing: " + kept);
        Properties whole = Mods.load(app);
        app.delete();
        Mods.store(app, whole);
        check(Mods.load(app).equals(whole) && whole.size() >= 9, "a file that is gone is written whole");
        Properties fresh = new Properties();
        fresh.setProperty("lang", "en");
        Mods.store(app, fresh);
        check(Mods.load(app).size() == 1, "Restore Defaults still replaces the file");
        try (java.util.stream.Stream<java.nio.file.Path> s = Files.walk(root.toPath())) { s.sorted(java.util.Comparator.reverseOrder()).forEach(x -> x.toFile().delete()); }
        System.out.println("SettingsLogTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

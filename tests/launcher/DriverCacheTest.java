package dev.ctrnf.testapp;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;

/** Every GPU driver keeps its own shader cache (DriverCache.java): changing back finds the earlier one whole, also when a change was cut
 *  off at any step. Run: tests/launcher/run.sh */
public class DriverCacheTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final String US = "CUSA13795", EU = "CUSA14876";
    static File user;
    static void build(String t, String what) throws Exception { File f = ShaderCache.folder(user, t); f.mkdirs(); Files.write(new File(f, "profile.bin").toPath(), what.getBytes()); }
    static String live(String t) throws Exception { File f = new File(ShaderCache.folder(user, t), "profile.bin"); return f.isFile() ? new String(Files.readAllBytes(f.toPath())) : null; }

    public static void main(String[] args) throws Exception {
        user = Files.createTempDirectory("cache").toFile();
        try {
            build(US, "of bundled"); build(EU, "eu");
            check(!DriverCache.use(user, US, "bundled", "bundled") && live(US).equals("of bundled") && "bundled".equals(DriverCache.now(user, US)), "the first start changes nothing");
            check(DriverCache.use(user, US, "new-1", null) && live(US) == null, "a new driver begins with an empty cache");
            build(US, "of new-1");
            check(DriverCache.use(user, US, "bundled", null) && live(US).equals("of bundled"), "back: the earlier cache is whole");
            check(DriverCache.use(user, US, "new-1", null) && live(US).equals("of new-1"), "and the other one too");
            check(!DriverCache.use(user, US, "new-1", null), "the same driver again: nothing moves");
            check(live(EU).equals("eu") && DriverCache.now(user, EU) == null, "the other edition is not touched");
            check(DriverCache.use(user, EU, "new-1", "bundled") && live(EU) == null && DriverCache.use(user, EU, "bundled", null) && live(EU).equals("eu"), "a cache from an earlier version of the app belongs to the driver used then");
            check(DriverCache.use(user, EU, "system", null) && DriverCache.use(user, EU, "new-1", null) && DriverCache.use(user, EU, "bundled", null) && live(EU).equals("eu"), "through drivers that never built one");

            // cut off after each step of new-1 > bundled
            for (int step = 0; step < 4; ++step) {
                File home = new File(user, "driver-cache/" + US), now = new File(home, "now"), of1 = new File(home, "of-new-1"), of2 = new File(home, "of-bundled");
                DriverCache.use(user, US, "new-1", null);
                check(live(US).equals("of new-1") && of2.isDirectory(), "before step " + step);
                Files.write(now.toPath(), "new-1>bundled".getBytes());
                if (step > 0) check(ShaderCache.folder(user, US).renameTo(of1), "step 1");
                if (step > 1) check(of2.renameTo(ShaderCache.folder(user, US)), "step 2");
                DriverCache.use(user, US, step == 3 ? "new-1" : "bundled", null);
                check(live(US).equals(step == 3 ? "of new-1" : "of bundled"), "a change cut off after step " + step + " is finished: " + live(US));
                DriverCache.use(user, US, "new-1", null);
                check(live(US).equals("of new-1"), "nothing lost after step " + step);
            }
            DriverCache.use(user, US, "bundled", null);
            DriverCache.sweep(user, new HashSet<>(Arrays.asList("bundled", "system")));
            check(!new File(user, "driver-cache/" + US + "/of-new-1").exists() && live(US).equals("of bundled") && live(EU).equals("eu"), "the cache of a removed driver is deleted, the live ones stay");
            for (String[] bad : new String[][] {{"../x", "bundled"}, {US, "../../saves"}, {US, "a>b"}, {US, ""}}) try { DriverCache.use(user, bad[0], bad[1], null); check(false, "took " + bad[0] + " " + bad[1]); } catch (IOException e) { ++passed; }
        } finally { DriverCache.delete(user); }
        System.out.println("DriverCacheTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

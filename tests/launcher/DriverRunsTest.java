package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Comparing drivers (DriverRuns.java): only runs under the same conditions count, and nothing is concluded from too few or mixed
 *  ones. Also the probe program's handling of answers, crashes and hangs (GpuProbe.run) with small stand-in programs.
 *  Run: tests/launcher/run.sh */
public class DriverRunsTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static Properties run(String driver, double fps, double low, String... change) {
        Properties r = new Properties();
        String[] base = {"driver", driver, "edition", "CUSA13795", "resolution", "720", "limit", "30", "pacing", "1", "mods", "", "power_save", "0", "charging", "0", "seconds", "180", "start_c", "36.0",
            "fps", String.valueOf(fps), "low1", String.valueOf(low), "p99_ms", "40", "gpu_pct", "80", "max_c", "44", "lost", "0", "errors", "0"};
        for (int i = 0; i < base.length; i += 2) r.setProperty(base[i], base[i + 1]);
        for (int i = 0; i < change.length; i += 2) r.setProperty(change[i], change[i + 1]);
        return r;
    }
    static List<Properties> three(String d, double fps, double low, String... change) {
        List<Properties> l = new ArrayList<>();
        for (int i = 0; i < 3; ++i) l.add(run(d, fps + i * .1, low + i * .1, change));
        return l;
    }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        double[] f = DriverRuns.frames(new float[] {20, 20, 20, 40});
        check(Math.abs(f[0] - 40) < 1e-6 && Math.abs(f[1] - 25) < 1e-6 && f[4] == 40 && DriverRuns.frames(new float[0]) == null, "frame times to FPS and 1% low");

        check(DriverRuns.compare(three("bundled", 28, 20), new ArrayList<>()) == null, "no second driver: nothing to compare");
        String[][] other = {{"edition", "CUSA14876"}, {"resolution", "480"}, {"limit", "45"}, {"pacing", "0"}, {"mods", "x"}, {"power_save", "1"}, {"charging", "1"}, {"seconds", "60"}, {"start_c", "39.5"}, {"start_c", ""}};
        for (String[] o : other) check(DriverRuns.compare(three("bundled", 28, 20), three("b", 30, 25, o)) == null, "not comparable: " + o[0] + " " + o[1]);
        check(DriverRuns.compare(three("bundled", 28, 20), three("b", 30, 25, "start_c", "38.9")) != null, "a start within 3 degrees is alike");

        DriverRuns.Table t = DriverRuns.compare(three("bundled", 28, 20).subList(0, 1), three("b", 60, 55));
        check(t != null && !t.enough && t.result.contains("Not enough"), "one run of a driver: no judgement, however large the difference");
        t = DriverRuns.compare(three("bundled", 28, 20), three("b", 28.15, 20.1));
        check(t.enough && t.result.contains("No clear difference"), "overlapping runs: no difference");
        t = DriverRuns.compare(three("bundled", 28, 20), three("b", 29, 22));
        check(t.enough && t.result.endsWith("with: 2") && t.result.contains("in all of these races"), "apart in every run: said as measured: " + t.result);
        check(DriverRuns.compare(three("bundled", 29, 22), three("b", 28, 20)).result.endsWith("with: 1"), "and the other way round");
        check(DriverRuns.compare(three("bundled", 28, 22), three("b", 29, 20)).result.contains("disagree"), "average up, 1% low down: mixed");
        boolean power = false, fps = false;
        for (String[] r : t.rows) { power |= r[0].startsWith("Power") && r[1].equals("N/A"); fps |= r[0].equals("FPS") && r[1].equals("28.0–28.2") && r[2].equals("29.0–29.2"); }
        check(power && fps, "ranges, and N/A where nothing was measured");
        List<Properties> mixed = three("b", 29, 22);
        mixed.add(0, run("b", 10, 5, "resolution", "1080"));
        t = DriverRuns.compare(three("bundled", 28, 20), mixed);
        check(t.b.size() == 3 && t.enough, "a run under other conditions is left out, not mixed in");

        File perf = Files.createTempDirectory("perf").toFile(), bin = Files.createTempDirectory("probe").toFile();
        try {
            for (String d : new String[] {"20261201-100000-drivers", "20261202-100000-drivers", "20261203-100000-session"}) new File(perf, d).mkdir();
            Mods.store(new File(perf, "20261201-100000-drivers/" + DriverRuns.FILE), run("bundled", 28, 20));
            Mods.store(new File(perf, "20261202-100000-drivers/" + DriverRuns.FILE), run("b", 29, 22));
            List<Properties> all = DriverRuns.list(perf);
            check(all.size() == 2 && all.get(0).getProperty("driver").equals("b") && DriverRuns.of(all, "bundled").size() == 1 && DriverRuns.list(new File(perf, "none")).isEmpty(), "runs are found, the newest first; older sessions without the file are left out");

            // ---- the probe as a program of its own
            String[][] programs = {{"good", "echo probe=1; echo driver noise; echo device=Adreno '(TM)' 750; echo vendor=0x5143; echo api=1.3.0; echo missing=; echo ok=1"},
                {"crash", "echo probe=1; echo entry=HMI; kill -SEGV $$"}, {"hang", "echo probe=1; echo device=x; exec /bin/sleep 30"}, {"refuse", "echo probe=1; echo \"error=devices: 0\"; exit 1"}, {"named", "echo probe=1; echo \"device=$1 [$SECRET]\"; echo ok=1"}};
            GpuProbe.limitMs = 1500;
            for (String[] p : programs) { File x = new File(bin, p[0]); Files.write(x.toPath(), ("#!/bin/sh\n" + p[1] + "\n").getBytes()); x.setExecutable(true); }
            GpuProbe.Result r = GpuProbe.run(new File(bin, "good"), null, bin);
            check(r.ok() && r.problem() == null && r.gpu().adreno() == 750, "an answer");
            r = GpuProbe.run(new File(bin, "crash"), new File("x.so"), bin);
            check(r.ran && !r.ok() && r.problem().contains("crashed"), "a driver that crashes ends only the probe");
            long t0 = System.currentTimeMillis();
            r = GpuProbe.run(new File(bin, "hang"), new File("x.so"), bin);
            check(r.ran && !r.ok() && r.problem().contains("no answer") && System.currentTimeMillis() - t0 < 6000, "a driver that hangs is ended after the limit: " + r.problem());
            check(GpuProbe.run(new File(bin, "refuse"), new File("x.so"), bin).problem().contains("this phone's GPU"), "a driver that finds no GPU");
            check(GpuProbe.run(new File(bin, "named"), new File("/a b/x.so"), bin).get("device").equals("/a b/x.so []"), "the driver's path as it is, a clean environment");
            r = GpuProbe.run(new File(bin, "missing"), null, bin);
            check(!r.ran && r.problem() == null, "no probe program: nothing is said about the driver");
            check(bin.list().length == programs.length, "no files are left");
            Properties p = new Properties();
            GpuProbe.keep(p, "phone.", GpuProbe.run(new File(bin, "good"), null, bin));
            check(GpuProbe.kept(p, "phone.").ok() && GpuProbe.kept(p, "phone.").gpu().vendor == 0x5143 && !GpuProbe.kept(p, "bundled.").ran, "an answer is kept and read back");
        } finally { DriverCache.delete(perf); DriverCache.delete(bin); }
        System.out.println("DriverRunsTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

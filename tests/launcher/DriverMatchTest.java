package dev.ctrnf.testapp;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** GPU detection (the probe's answer: GpuProbe.java) and which driver fits which GPU (DriverMatch.java), with the lists the app
 *  carries (port/app/drivers). With DRIVER_PACKAGES=folder of tools/drivers/scan.py also: this reader finds in every real package what that
 *  tool wrote into the catalogue. Run: tests/launcher/run.sh */
public class DriverMatchTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    static DriverMatch.Gpu gpu(String name, int vendor) { DriverMatch.Gpu g = new DriverMatch.Gpu(); g.name = name; g.vendor = vendor; return g; }
    static DriverMatch.Facts facts(String mesa, int minApi, Integer... gpus) {
        DriverMatch.Facts f = new DriverMatch.Facts();
        f.kind = "turnip"; f.mesa = mesa; f.minApi = minApi; f.gpus.addAll(Arrays.asList(gpus));
        return f;
    }
    static Map<String, DriverMatch.Level> tested;
    static void level(DriverMatch.Gpu g, DriverMatch.Facts f, String key, int api, DriverMatch.Level want, String why) {
        DriverMatch.Verdict v = DriverMatch.judge(g, f, key, api, tested);
        check(v.level == want && v.why.contains(why) && !v.label().isEmpty(), g.name + " / " + key + (f == null ? "" : f.mesa + f.gpus) + ": " + v.level + ", " + v.why);
    }
    static GpuProbe.Result answer(String s) throws Exception { return GpuProbe.parse(new StringReader(s)); }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        File lists = new File(System.getProperty("ctrnf.app", "port/app"), "drivers");
        List<DriverMatch.Source> sources;
        Map<String, DriverMatch.Facts> catalog;
        try (FileInputStream a = new FileInputStream(new File(lists, "sources.txt")); FileInputStream b = new FileInputStream(new File(lists, "catalog.txt")); FileInputStream t = new FileInputStream(new File(lists, "tested.txt"))) {
            sources = DriverMatch.sources(a); catalog = DriverMatch.catalog(b); tested = DriverMatch.tested(t);
        }

        // ---- what the probe says
        String own = "probe=1\nentry=system\nsome line of the driver\ndevice=Adreno (TM) 750\nvendor=0x5143\nid=0x43051401\napi=1.3.284\nversion=512.819\nmissing=\ndriver=Qualcomm Technologies Inc. Adreno Vulkan Driver\ninfo=Build x\nok=1\n";
        GpuProbe.Result r = answer(own);
        DriverMatch.Gpu a750 = r.gpu();
        check(r.ok() && r.problem() == null && a750.adreno() == 750 && a750.qualcomm() && a750.vendor == 0x5143 && a750.id == 0x43051401L && a750.maker().equals("Qualcomm") && a750.api.equals("1.3.284"), "an Adreno 750 is known");
        DriverMatch.Gpu turnip = answer("probe=1\ndevice=Turnip Adreno (TM) 750\nvendor=0x5143\nid=0x43051401\napi=1.4.363\nok=1").gpu();
        check(turnip.adreno() == 750, "the same GPU through Turnip");
        DriverMatch.Gpu mali = answer("probe=1\ndevice=Mali-G715-Immortalis MC11\nvendor=0x13b5\nid=0xb8a20010\napi=1.3.247\nok=1").gpu();
        check(mali.adreno() == 0 && !mali.qualcomm() && mali.maker().equals("Arm") && mali.id == 0xb8a20010L, "a Mali is not an Adreno");
        check(gpu("Samsung Xclipse 940", 0x144d).maker().equals("Samsung") && gpu("PowerVR B-Series", 0x1010).maker().equals("Imagination") && gpu("x", 0x1234).maker().equals("0x1234"), "other makers");
        check(!answer("").ran && answer("").problem() == null, "a probe that did not run says nothing about the driver");
        check(answer("probe=1\nerror=devices: 0").problem().contains("this phone's GPU"), "a driver that finds no GPU");
        check(answer("probe=1\nerror=load: dlopen failed: library \"x.so\" not found").problem().contains("not found"), "a driver that cannot be opened");
        check(answer("probe=1\nentry=HMI\n").problem().contains("crashed"), "an answer that breaks off: a crash");
        check(answer("probe=1\napi=1.1.128\nmissing=\nok=1").problem().contains("1.1.128") && answer("probe=1\napi=1.4.0\nmissing=\nok=1").problem() == null, "Vulkan 1.3 is needed");
        check(answer("probe=1\napi=1.3.0\nmissing=VK_EXT_robustness2\nok=1").problem().contains("VK_EXT_robustness2"), "a missing feature is named");
        check(answer("probe=1\nok=1\nerror=x\ndevice=a\ndevice=b\n").get("device").equals("a") && !answer("probe=1\nerror=x\nok=1").ok(), "the first answer counts; an error wins");
        check(!GpuProbe.atLeast13("") && !GpuProbe.atLeast13("1") && !GpuProbe.atLeast13("1.2.9") && GpuProbe.atLeast13("2.0.0"), "version numbers");

        // ---- the lists in the app
        check(sources.size() >= 5 && catalog.size() >= 50, sources.size() + " sources, " + catalog.size() + " packages in the catalogue");
        for (DriverMatch.Facts f : catalog.values()) if (!f.kind.equals("turnip") || !f.gpus.contains(750) || !f.needs.isEmpty()) check(false, "an odd row in the catalogue: " + f.kind + f.gpus + f.needs);
        for (DriverMatch.Source s : sources) {
            check(!s.takes("Turnip-26.3.1-gcc-MAGISK-KSU.zip") && !s.takes("Qualcomm_840_adpkg.zip") && !s.takes("v886.6.zip") && !s.takes("vulkan.turnip.so"), s.id + " leaves out Magisk modules and Qualcomm packages");
        }
        for (DriverMatch.Source s : sources) if (s.id.equals("whitebelyash")) check(s.takes("stable-turnip-V2.zip"), "takes a Turnip package");
        // ---- the suggested downloads: each from a source of the list, read by the tool, and made for the GPUs it is suggested for
        List<DriverMatch.Pick> picks;
        try (FileInputStream a = new FileInputStream(new File(lists, "recommended.txt"))) { picks = DriverMatch.picks(a); }
        check(picks.size() >= 4, "suggested downloads");
        int last = 0;
        for (DriverMatch.Pick p : picks) {
            DriverSources.Offer o = DriverSources.of(p, sources);
            DriverMatch.Facts f = catalog.get(p.sha);
            check(o != null && o.source.takes(o.file) && o.url.equals("https://github.com/" + o.source.repo + "/releases/download/" + p.tag + "/" + p.file) && o.sha.equals(p.sha) && o.size == p.size && p.size > 1 << 20, p.file + " can be downloaded");
            check(f != null && f.kind.equals("turnip") && f.gpus.stream().anyMatch(g -> g >= p.from && g <= p.to), p.file + " knows GPUs from " + p.from + " to " + p.to);
            check(p.from > last, "ranges in order, none over another"); last = p.to;
        }
        check(DriverMatch.pick(picks, 750).file.contains("T30") && DriverMatch.pick(picks, 710).file.contains("T29") && DriverMatch.pick(picks, 711).file.contains("T30") && DriverMatch.pick(picks, 650).file.contains("T19") && DriverMatch.pick(picks, 639).file.contains("EOL"), "the row for a GPU");
        check(DriverMatch.pick(picks, 0) == null && DriverMatch.pick(picks, 540) == null && DriverMatch.pick(picks, 900) == null, "none for others");
        String row = "700\t710\ta\tv1\tx.zip\t" + "0".repeat(64) + "\t5\t2026-01-01";
        check(DriverMatch.picks(new ByteArrayInputStream(row.getBytes())).size() == 1 && DriverSources.of(DriverMatch.picks(new ByteArrayInputStream(row.getBytes())).get(0), sources) == null, "a source that is not in the list");
        for (String bad : new String[] {row.replace("710", "600"), row.replace("0000", "zz"), row.replace("x.zip", "../x.zip"), row.replace("v1", "v1?a")}) try { DriverMatch.picks(new ByteArrayInputStream(bad.getBytes())); check(false, "a bad row: " + bad); } catch (java.io.IOException e) { ++passed; }
        for (String bad : new String[] {"a\tb/c\td\t.*", "A B\ta/b\tc\t.*\tx", "a\thttps://x\tc\t.*\tx"}) try { DriverMatch.sources(new ByteArrayInputStream(bad.getBytes())); check(false, "a bad source row: " + bad); } catch (java.io.IOException e) { ++passed; }

        // ---- the verdict
        DriverMatch.Level rec = DriverMatch.Level.RECOMMENDED, com = DriverMatch.Level.COMPATIBLE, exp = DriverMatch.Level.EXPERIMENTAL, no = DriverMatch.Level.UNSUPPORTED;
        DriverMatch.Gpu a740 = gpu("Adreno (TM) 740", 0x5143), a825 = gpu("Adreno (TM) 825", 0x5143), none = new DriverMatch.Gpu();
        DriverMatch.Facts bundled = facts("26.3.2", 0, 740, 750, 830), newer = facts("27.0.0", 28, 740, 750, 825), devel = facts("27.0.0-devel", 28, 750, 825);
        level(a750, bundled, "bundled 26.3.2", 36, rec, "Tested in races");
        level(a750, null, "system", 36, no, "stopped");
        level(a750, newer, "", 36, com, "not tried"); // newer, and still not above the tested one
        level(a750, devel, "", 36, exp, "unfinished");
        level(a750, facts("", 0, 750), "", 36, exp, "Adreno 750");
        level(a750, null, "", 36, exp, "not examined");
        level(a750, facts("26.3.2", 0), "", 36, exp, "does not say");
        level(a750, facts("26.3.2", 0, 740), "", 36, no, "no Adreno 750");
        level(a750, facts("26.3.2", 37, 750), "", 36, no, "needs Android API 37");
        level(a740, bundled, "bundled 26.3.2", 36, com, "not tried"); // tested on another GPU only
        level(a740, null, "system", 36, exp, "not tried");
        level(a825, bundled, "bundled 26.3.2", 36, no, "no Adreno 825");
        level(a825, devel, "", 36, exp, "unfinished");
        level(mali, bundled, "bundled 26.3.2", 36, no, "Mali"); level(mali, newer, "", 36, no, "Adreno GPUs only"); level(mali, null, "", 36, no, "Adreno GPUs only");
        level(mali, null, "system", 36, exp, "own driver");
        level(none, newer, "", 36, exp, "could not be identified");
        DriverMatch.Facts q = new DriverMatch.Facts();
        q.kind = "qualcomm"; q.needs.add("notgsl.so");
        level(a750, q, "", 36, no, "another phone");
        DriverMatch.Facts needs = facts("26.3.2", 0, 750);
        needs.needs.add("vendor.x.so");
        level(a750, needs, "", 36, no, "another phone");
        tested.put("abc/750", no);
        level(a750, newer, "abc", 36, no, "stopped");
        DriverMatch.Pick t30 = DriverMatch.pick(picks, 750); // measured slower than the bundled one on this GPU, and only there
        level(a750, catalog.get(t30.sha), t30.sha, 36, DriverMatch.Level.SLOWER, "Slower than the bundled driver");
        check(DriverMatch.judge(a740, catalog.get(t30.sha), t30.sha, 36, tested).level.compareTo(DriverMatch.Level.SLOWER) < 0, "T30 is not called slower on another GPU");
        try { DriverMatch.tested(new ByteArrayInputStream("x\t750\tgood\ty".getBytes())); check(false, "a bad result"); } catch (java.io.IOException e) { ++passed; }
        for (DriverMatch.Facts f : catalog.values()) for (DriverMatch.Gpu g : new DriverMatch.Gpu[] {mali, gpu("Samsung Xclipse 940", 0x144d)}) if (DriverMatch.judge(g, f, "", 36, tested).level != no) check(false, "an Adreno driver offered to " + g.name);

        // ---- what to begin with
        List<DriverMatch.Verdict> others = new ArrayList<>();
        for (DriverMatch.Level l : new DriverMatch.Level[] {no, exp, com, com}) others.add(new DriverMatch.Verdict(l, ""));
        check(DriverMatch.recommend(new DriverMatch.Verdict(rec, ""), others) == DriverMatch.BUNDLED_FITS && DriverMatch.recommend(new DriverMatch.Verdict(com, ""), others) == DriverMatch.BUNDLED_FITS, "the bundled driver wherever it knows the GPU");
        check(DriverMatch.recommend(new DriverMatch.Verdict(no, ""), others) == 2, "else the best label, and the first of equals");
        check(DriverMatch.recommend(new DriverMatch.Verdict(no, ""), others.subList(0, 1)) == DriverMatch.OWN_DRIVER, "else the phone's own");
        check(DriverMatch.versionIn("Turnip_v25.3.0_R11.zip").equals("25.3.0") && DriverMatch.versionIn("turnip_mrpurple_T31v2").isEmpty() && DriverMatch.versionIn("1.25.3.0.1").isEmpty(), "a version in a name");

        // ---- the same facts as the tool found, in the real packages
        String real = System.getenv("DRIVER_PACKAGES");
        File[] zips = real == null ? null : new File(real).listFiles((d, n) -> n.matches("[0-9a-f]{64}\\.zip"));
        int same = 0;
        if (zips != null) for (File z : zips) {
            DriverMatch.Facts want = catalog.get(z.getName().substring(0, 64)), got;
            if (want == null) continue;
            try { got = DriverStore.open(z.getName(), Files.readAllBytes(z.toPath())).facts; } catch (Exception e) { check(false, z.getName() + ": " + e.getMessage()); continue; }
            boolean ok = got.gpus.equals(want.gpus) && got.mesa.equals(want.mesa) && got.kind.equals(want.kind) && got.minApi == want.minApi && got.needs.equals(want.needs);
            check(ok, z.getName() + ": " + got.gpus + got.mesa + got.minApi + " / " + want.gpus + want.mesa + want.minApi);
            if (ok) ++same;
        }
        System.out.println("DriverMatchTest: " + passed + " passed, " + failed + " failed" + (zips == null ? " (real packages not given)" : ", " + same + " real packages read alike"));
        if (failed > 0) System.exit(1);
    }
}

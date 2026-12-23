package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The measurement panel's lines, text size and place (PanelLayout) at font scales 1.0 and 1.3, in every interface
 *  language, compact and detailed, in the three text sizes, on several screens. The letters are measured here as the phone's
 *  own fixed-width font does (0.6 of the size wide, 1.0 for Chinese, Japanese and Korean; 1.17 high; a line with
 *  Arabic 1.75 high). Run: tests/launcher/run.sh */
public class PanelLayoutTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static String bare(String s) { return s.replaceAll("[\u2066-\u2069]", ""); }
    static final PanelLayout.Font FONT = new PanelLayout.Font() {
        @Override public float width(String s, float px) { float w = 0; for (char c : bare(s).toCharArray()) w += c >= 0x2E80 ? 1 : .6f; return w * px; }
        @Override public int height(String text, float px, int width) {
            float h = 0;
            for (String l : text.split("\n")) {
                boolean arabic = l.codePoints().anyMatch(c -> c >= 0x600 && c < 0x700);
                h += Math.max(1, Math.ceil(width(l, px) / width)) * (arabic ? 1.75f : 1.17f) * px;
            }
            return Math.round(h);
        }
    };
    static final Map<String, String> NOW = new HashMap<>();
    static List<PanelLayout.Row> rows(boolean detail, String state) {
        float[] frames = new float[240];
        java.util.Arrays.fill(frames, 33.3f);
        frames[100] = 1339;
        return PanelLayout.rows(detail, NOW::get, "29.9", "20261222-154214-session", PanelLayout.caption(new FrameGraph(frames, 33.3f), 33.3f, state));
    }
    /** A screen with the indicators' row as wide as the app draws it (335 dp at 1.0, growing with the letters). */
    static PanelLayout.Screen screen(int w, int h, float density, float scale, boolean indicators) {
        float[] sizes = new float[3];
        for (int i = 0; i < 3; ++i) sizes[i] = PanelLayout.SIZES[i] * scale * density;
        int row = Math.round((60 + 215 * scale) * density);
        return new PanelLayout.Screen(w, h, density, sizes, indicators ? (w - row) / 2 : 0, indicators ? Math.round((22 + 50 * scale) * density) : 0);
    }

    /** An interface language with its column of the app's table. */
    static void use(String lang) throws Exception {
        try (java.io.InputStream in = new java.io.FileInputStream(new java.io.File(System.getProperty("ctrnf.app", "port/app"), "i18n/strings.txt"))) {
            L.useForTest(lang, lang.equals("en") || lang.equals("ar") ? null : L.column(in, lang));
        }
    }

    public static void main(String[] args) throws Exception {
        // the Play page's values: a long word gets smaller letters so that it is not cut, a word that never fits keeps its size
        check(Launcher.Words.fit(50, 400, 436) == 50, "a word that fits keeps its size");
        float small = Launcher.Words.fit(50, 488, 436);
        check(small < 50 && 488 * small / 50 <= 436, "a slightly wide word is made to fit: " + small);
        check(Launcher.Words.fit(50, 900, 436) == 50, "a word far too wide wraps at full size");
        check(Launcher.Words.fit(50, 0, 436) == 50, "no word, no change");
        for (String k : new String[] {"frame_ms=33.4", "render_setting=720p", "cpu_zones=61.2", "gpuss_zones=55.0", "skin=41.3", "battery_c=36.0", "gpu_busy=100.0",
            "pacing=median 33.33 ms, stddev 10.88 ms, p99 136.83 ms, 100 frames over 1.5x median", "cpu_mhz=1017 1017 2745 2745 2745 2745 2745 3302", "cpu_use=100.0", "cpu_governor=walt", "game_cpu=406.5",
            "threads=igCommandStream:91% FMOD mixer thre:22% shadPS4:GpuComm:16% BinkAsy0:16% BinkAsy1:16%", "gpu_mhz=310", "draws_frame=1468", "thermal_status=0", "headroom=0.7",
            "hottest=70.2 C (cpu-1-2-1)", "kgsl_temp=56.7", "pss_mb=1648", "vulkan_mb=1465", "frame_ms_max=1339.0", "rss_mb=2890", "ram=10412/15300 MB", "render_measured=1280x720"})
            NOW.put(k.split("=")[0], k.split("=")[1]);
        int[][] screens = {{2480, 1116, 300}, {2400, 1080, 263}, {1920, 1080, 263}, {1280, 720, 200}, {2560, 1600, 200}};
        for (int[] d : screens) for (float scale : new float[] {1, 1.3f}) for (String lang : new String[] {"en", "ar", "zh-Hans", "zh-Hant", "fr", "de", "it", "ja", "ko", "pl", "pt", "ru", "es"}) for (boolean detail : new boolean[] {false, true}) {
            use(lang);
            PanelLayout.Screen s = screen(d[0], d[1], d[2] / 100f, scale, true);
            List<PanelLayout.Row> rows = rows(detail, null), paused = rows(detail, L.t("إيقاف مؤقت", "Paused")), stalled = rows(detail, L.t("لا تصل إطارات جديدة", "No new frames"));
            PanelLayout.Fit f = PanelLayout.fit(s, rows, FONT);
            String where = d[0] + "x" + d[1] + " " + lang + (detail ? " detailed" : " compact") + " at " + scale;
            float before = 0;
            for (int step = 0; step < 3; ++step) {
                float px = f.size(s, step);
                String w = where + " size " + step + " (" + px / s.density + " dp)";
                for (List<PanelLayout.Row> r : java.util.Arrays.asList(rows, paused, stalled)) {
                    String text = PanelLayout.flow(r, FONT, px, f.textWidth(s));
                    int high = s.dp(PanelLayout.TOP) + FONT.height(text, px, f.textWidth(s)) + s.dp(f.graph);
                    check(f.top + high <= s.height - s.dp(PanelLayout.MARGIN), w + ": the last line is on the screen: " + (f.top + high));
                    int widest = 0;
                    for (String l : text.split("\n")) widest = Math.max(widest, (int) Math.ceil(FONT.width(l, px)));
                    check(widest <= f.textWidth(s), w + ": no line is wider than the panel");
                    for (PanelLayout.Row row : r) for (String i : row.items) check(bare(text).contains(bare(i)), w + ": shows " + bare(i));
                }
                check(px >= PanelLayout.READABLE * s.density - .01f, w + ": readable");
                check(px > before || px <= PanelLayout.READABLE * s.density + .01f, w + ": larger than the step before");
                check(px <= s.sizes[step], w + ": not more than was asked for");
                before = px;
            }
            boolean beside = s.dp(PanelLayout.MARGIN) + f.maxWidth < s.freeLeft, under = f.top > s.freeBottom;
            // a very low screen (360 dp) has no other room for all the detailed lines; every other one keeps them free
            check(beside || under || d[1] == 720 && detail && scale > 1 && lang.equals("ar") && f.graph == PanelLayout.LOW_GRAPH, where + ": the indicators stay free");
            if (!detail && d[0] == 2480) check(f.largest == s.sizes[2], where + ": the compact view has the full size asked for");
        }
        // the one-line view: one line of the full size on every screen, no graph
        for (int[] d : screens) for (float scale : new float[] {1, 1.3f}) for (boolean indicators : new boolean[] {true, false}) {
            PanelLayout.Screen s = screen(d[0], d[1], d[2] / 100f, scale, indicators);
            for (List<PanelLayout.Row> r : java.util.Arrays.asList(PanelLayout.line(NOW::get, "120.0"), PanelLayout.line(k -> null, "N/A"))) {
                PanelLayout.Fit f = PanelLayout.fit(s, r, FONT, PanelLayout.TOP);
                String t = PanelLayout.flow(r, FONT, f.size(s, 2), f.textWidth(s));
                check(!t.contains("\n") && f.size(s, 2) == s.sizes[2] && f.graph == PanelLayout.TOP, d[0] + "x" + d[1] + " at " + scale + ": one line: " + bare(t));
                check(!indicators || s.dp(PanelLayout.MARGIN) + f.maxWidth < s.freeLeft || f.top > s.freeBottom, "one line leaves the indicators free: beside them, or under them on a small screen");
            }
        }
        check(bare(PanelLayout.flow(PanelLayout.line(NOW::get, "29.9"), FONT, 10, 9999)).equals("FPS 29.9 | 41.3 °C"), "the one line's readings");
        check(PanelLayout.view(null).equals("short") && PanelLayout.view("x").equals("short") && PanelLayout.view("line").equals("line") && PanelLayout.view("detail").equals("detail"), "stored views; compact at first");
        check(PanelLayout.next("line").equals("short") && PanelLayout.next("short").equals("detail") && PanelLayout.next("detail").equals("line"), "a tap goes round the three views");
        // corners: nearest to where the panel was let go; what is stored may be anything
        check(PanelLayout.corner(100, 100, 2480, 1116) == 0 && PanelLayout.corner(2000, 100, 2480, 1116) == 1 && PanelLayout.corner(100, 900, 2480, 1116) == 2 && PanelLayout.corner(2000, 900, 2480, 1116) == 3
              && PanelLayout.corner(-50, 1300, 2480, 1116) == 2, "the nearest corner");
        for (String bad : new String[] {null, "", "4", "-1", "12", "x"}) check(PanelLayout.corner(bad) == 0, "stored corner " + bad + ": top left");
        int at = 0, seen = 0;
        for (int i = 0; i < 4; ++i) { seen |= 1 << at; check(PanelLayout.corner("" + at) == at, "corner " + at + " as stored"); at = PanelLayout.nextCorner(at); }
        check(seen == 15 && at == 0, "the button visits all four corners");
        // the order in Arabic lines and the unit of each name with its reading
        L.useForTest("ar", null);
        PanelLayout.Screen s = screen(2480, 1116, 3, 1.3f, true);
        PanelLayout.Fit f = PanelLayout.fit(s, rows(true, null), FONT);
        String text = PanelLayout.flow(rows(true, null), FONT, f.largest, f.textWidth(s));
        check(text.contains("\u2067السطح \u206641.3 °C\u2069\u2069"), "Arabic: name and reading are one right-to-left unit");
        for (String l : text.split("\n")) if (bare(l).startsWith("CPU\u00a0MHz") || bare(l).startsWith("p99")) check(l.startsWith("\u2066") && l.endsWith("\u2069"), "Arabic: a Latin line stays left to right: " + l);
        L.useForTest("en", null);
        String wide = PanelLayout.flow(rows(false, null), FONT, 10, 100000);
        check(wide.split("\n").length == 7 && bare(wide).startsWith("FPS 29.9 | 33.4 ms | GPU load 100.0%\nCPU 61.2 °C | GPU 55.0 °C\n"), "with room the compact view keeps its lines: " + bare(wide));
        check(bare(PanelLayout.flow(PanelLayout.rows(false, k -> null, "N/A", "x", new ArrayList<>()), FONT, 10, 100000)).startsWith("FPS N/A | N/A | GPU load N/A\nCPU N/A"), "N/A stands without a unit");
        // no indicators: the usual width; while playing the size does not jump about
        PanelLayout.Screen none = screen(2480, 1116, 3, 1, false);
        check(PanelLayout.fit(none, rows(false, null), FONT).maxWidth == 960, "without indicators: up to 320 dp");
        f = PanelLayout.fit(s, rows(true, null), FONT);
        float was = f.largest;
        PanelLayout.keep(f, s, rows(false, null), FONT);
        check(f.largest == was, "fewer lines: the size stays");
        List<PanelLayout.Row> more = rows(true, null);
        for (int i = 0; i < 6; ++i) more.addAll(rows(false, null).subList(1, 3));
        PanelLayout.keep(f, s, more, FONT);
        check(f.largest < was && PanelLayout.fits(f, s, more, FONT, f.largest), "more lines: smaller, and all shown");
        check(PanelLayout.steady(700, 690, 72, true) == 690 && PanelLayout.steady(700, 730, 72, true) == 700 && PanelLayout.steady(700, 800, 72, true) == 800, "the indicators' edge: room lost at once, a small gain ignored");
        check(PanelLayout.steady(250, 260, 72, false) == 260 && PanelLayout.steady(250, 240, 72, false) == 250, "and their lower edge");
        System.out.println("PanelLayoutTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

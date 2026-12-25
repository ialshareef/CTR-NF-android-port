package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The measurement panel's lines, text size and place (PanelLayout) at font scales 1.0 and 1.3, in every interface
 *  language and view, in the three text sizes, on several screens, wide and upright, with the built-in touch layouts and with
 *  made-up ones: whatever is shown lies on the screen, shows every line and covers no control, no indicator and nothing of the race display. The letters are measured here as the phone's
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
    /** What lies on a screen of w x h: the shown controls as circles, and as rectangles the race display and the indicators' row as wide as the
     *  app draws it (361 dp at 1.0 on the usual phone, growing with the letters). */
    static final class Scene {
        final int w, h; final float density; final List<float[]> on = new ArrayList<>(); float[] middle; final PanelLayout.Ground ground;
        Scene(int w, int h, float density, float scale, Controls.Layout l, boolean indicators, String mode) {
            this.w = w; this.h = h; this.density = density;
            if (l != null) for (int i = 0; i < Controls.CONTROLS.length; ++i)
                if (!l.hidden[i]) on.add(new float[] {l.x[i] < 0 ? w + l.x[i] * h : l.x[i] * h, (1 - l.y[i]) * h, Controls.CONTROLS[i].r * l.size[i] * h});
            float pw = mode.equals("stretch") ? w : Math.min(w, h * 16 / 9f), ph = mode.equals("stretch") ? h : pw * 9 / 16;
            float[] src = {0, 0, 1280, 720}, dst = {(w - pw) / 2, (h - ph) / 2, (w + pw) / 2, (h + ph) / 2};
            for (float[] a : Hud.AREAS) on.add(Hud.onScreen(a, 1280, 720, src, dst));
            middle = Hud.onScreen(Hud.MIDDLE, 1280, 720, src, dst);
            float row = Math.min(w, (80 + 281 * scale) * density);
            if (indicators) on.add(new float[] {(w - row) / 2, 0, (w + row) / 2, (22 + 50 * scale) * density});
            ground = new PanelLayout.Ground(w, h, density);
            for (float[] o : on) if (o.length == 3) ground.circle(o[0], o[1], o[2]); else ground.rect(o[0], o[1], o[2], o[3]);
        }
        /** Measured anew, not by the squares that chose the place. */
        boolean covered(PanelLayout.Fit f) {
            for (float[] o : on) {
                if (o.length == 4) { if (f.left < o[2] && f.left + f.width > o[0] && f.top < o[3] && f.top + f.height > o[1]) return true; continue; }
                float dx = Math.max(0, Math.max(f.left - o[0], o[0] - f.left - f.width)), dy = Math.max(0, Math.max(f.top - o[1], o[1] - f.top - f.height));
                if (dx * dx + dy * dy < o[2] * o[2]) return true;
            }
            return false;
        }
    }
    static PanelLayout.Fit place(Scene s, String view, int step, float scale, float[] wish) {
        return PanelLayout.fit(s.ground, s.middle, view, v -> few(v) ? PanelLayout.line(NOW::get, "29.9") : of(v, null), FONT, PanelLayout.SIZES[step] * scale * s.density, wish);
    }
    static List<PanelLayout.Row> of(String view, String state) {
        if (!view.equals(PanelLayout.TIMINGS)) return rows(view.equals("detail"), state);
        float[] frames = new float[240];
        java.util.Arrays.fill(frames, 33.3f);
        return PanelLayout.timings(NOW::get, "29.9", PanelLayout.caption(new FrameGraph(frames, 33.3f), 33.3f, state));
    }
    static boolean few(String view) { return view.equals("line") || view.equals(PanelLayout.GRAPHS); }
    static void sound(Scene s, PanelLayout.Fit f, String w) {
        check(f.left >= 0 && f.top >= 0 && f.left + f.width <= s.w && f.top + f.height <= s.h, w + ": on the screen");
        check(!s.covered(f), w + ": covers nothing");
        if (s.middle != null && !f.view.equals("line")) check(f.left >= s.middle[2] || f.left + f.width <= s.middle[0] || f.top >= s.middle[3] || f.top + f.height <= s.middle[1], w + ": leaves the kart free");
        for (String state : few(f.view) ? new String[] {null} : new String[] {null, L.t("إيقاف مؤقت", "Paused"), L.t("لا تصل إطارات جديدة", "No new frames")}) {
            List<PanelLayout.Row> r = few(f.view) ? PanelLayout.line(NOW::get, "29.9") : of(f.view, state);
            String text = PanelLayout.flow(r, FONT, f.px, f.textWidth(s.density));
            check(FONT.height(text, f.px, f.textWidth(s.density)) <= f.textHeight(s.density), w + ": the last line is in the panel, the graph under it");
            for (String l : text.split("\n")) check(FONT.width(l, f.px) <= f.textWidth(s.density), w + ": no line is wider than the panel: " + bare(l));
            if (!few(f.view)) for (PanelLayout.Row row : r) if (!row.latin) for (String i : row.items) check(!bare(i).matches("(?s)([×0-9]|N/A).*"), w + ": a reading that can start a line says what it is: " + bare(i));
            for (PanelLayout.Row row : r) for (String i : row.items) check(bare(text).contains(bare(i)), w + ": shows " + bare(i));
        }
    }
    static final Map<String, Integer> SHOWN = new java.util.TreeMap<>();

    /** An interface language with its column of the app's table. */
    static void use(String lang) throws Exception {
        try (java.io.InputStream in = new java.io.FileInputStream(new java.io.File(System.getProperty("ctrnf.app", "port/app"), "i18n/strings.txt"))) {
            L.useForTest(lang, lang.equals("en") || lang.equals("ar") ? null : L.column(in, lang));
        }
    }

    /** "k/n": only every n-th case from the k-th on, so that run.sh can share the cases among processes; without it, all of them. */
    static int part = 0, parts = 1, cases = 0;
    static boolean mine() { return cases++ % parts == part; }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) { part = Integer.parseInt(args[0].split("/")[0]); parts = Integer.parseInt(args[0].split("/")[1]); }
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
        for (String k : new String[] {"gpu_ms=14.2", "gpu_wait_ms=3.1", "cpu_ms=12.8", "record_threads=1", "compile_ms=0.0", "compiles=0", "shown_ms=33.3", "delay_ms=48.1"}) NOW.put(k.split("=")[0], k.split("=")[1]);
        String[] all = {"en", "ar", "zh-Hans", "zh-Hant", "fr", "de", "it", "ja", "ko", "pl", "pt", "ru", "es"}, some = {"en", "ar"};
        int[][] screens = {{2480, 1116, 300}, {2400, 1080, 263}, {1920, 1080, 263}, {1280, 720, 200}, {2560, 1600, 200}, {1116, 2480, 300}, {1080, 1920, 263}, {1600, 2560, 200}};
        float[][] wishes = {{0, 0}, {1, 0}, {0, 1}, {1, 1}, {.4f, .6f}};
        for (int[] d : screens) for (float scale : new float[] {1, 1.3f}) for (String lang : d[0] == 2480 || d[0] == 1116 ? all : some) for (boolean flash : new boolean[] {false, true}) {
            use(lang);
            if (flash) { NOW.put("flashes", "2"); NOW.put("suspects", "1"); NOW.put("hud", "100"); } else { NOW.remove("flashes"); NOW.remove("suspects"); NOW.remove("hud"); }
            for (String touch : new String[] {"default", "compact", "hidden"}) for (boolean bar : new boolean[] {true, false}) for (String mode : new String[] {"stretch", "fit"}) {
                if (!mine()) continue;
                Controls.Layout l = Controls.builtin(touch);
                if (touch.equals("hidden")) for (int i = 0; i < l.hidden.length; ++i) l.hidden[i] = i != Controls.MENU;
                Scene s = new Scene(d[0], d[1], d[2] / 100f, scale, l, bar, mode);
                for (String view : new String[] {"line", "short", "detail"}) for (int step = 0; step < 3; ++step) {
                    float[] wish = wishes[(step + view.length() + (bar ? 1 : 0)) % wishes.length];
                    PanelLayout.Fit f = place(s, view, step, scale, wish);
                    String w = d[0] + "x" + d[1] + " " + lang + " " + view + " size " + step + " at " + scale + ", controls " + touch + (bar ? ", indicators" : "") + ", " + mode + (flash ? ", flashes" : "");
                    check(f != null, w + ": a place is found");
                    SHOWN.merge((d[0] > d[1] ? "wide " : "upright ") + d[1] * 100 / d[2] + "dp " + touch + " " + view + " as " + (f == null ? "nothing" : f.view), 1, Integer::sum);
                    if (f == null) continue;
                    sound(s, f, w);
                    check(f.px <= PanelLayout.SIZES[step] * scale * s.density + .01f && f.px >= PanelLayout.READABLE * s.density - .01f, w + ": readable, and not more than asked for: " + f.px / s.density);
                    if (!view.equals("line") && d[0] == 2480) check(!f.view.equals("line") && f.graph > PanelLayout.TOP, w + ": the graphs have a place beside the controls of the usual phone");
                    if (view.equals("detail") && d[0] == 2480 && lang.equals("en")) check(f.view.equals("detail") || f.view.equals(PanelLayout.TIMINGS), w + ": at least the times of the detailed view have a place");
                }
            }
        }
        NOW.remove("flashes");
        // made-up layouts: every control anywhere, of any size, some hidden
        L.useForTest("en", null);
        java.util.Random random = new java.util.Random(7);
        int without = 0;
        for (int n = 0; n < 1500; ++n) {
            int[] d = screens[n % screens.length];
            Controls.Layout l = new Controls.Layout();
            for (int i = 0; i < l.x.length; ++i) {
                l.x[i] = (random.nextBoolean() ? 1 : -1) * random.nextFloat() * d[0] / d[1] / 2; l.y[i] = random.nextFloat(); l.size[i] = .5f + 1.5f * random.nextFloat();
                l.hidden[i] = i != Controls.MENU && i != Controls.SWITCH && random.nextInt(4) == 0;
            }
            boolean bar = random.nextInt(4) > 0;
            String mode = random.nextBoolean() ? "fit" : "stretch";
            float[] wish = {random.nextFloat(), random.nextFloat()}; // drawn for every layout, so that each part sees the same ones
            if (!mine()) continue;
            Scene s = new Scene(d[0], d[1], d[2] / 100f, 1, l, bar, mode);
            PanelLayout.Fit f = place(s, new String[] {"line", "short", "detail"}[n % 3], 1, 1, wish);
            if (f == null) ++without; else sound(s, f, "made-up layout " + n + " on " + d[0] + "x" + d[1]);
        }
        check(without < 150 / parts, "made-up layouts without any free place: " + without);
        if (System.getProperty("shown") != null) SHOWN.forEach((k, v) -> System.out.println("  " + k + ": " + v)); // which view was shown where
        System.out.println("  made-up layouts with no free place (nothing is shown): " + without + " of " + 1500 / parts);

        // the player's own place: kept where it is free, else the nearest free one; what is stored may be anything
        Scene s = new Scene(2480, 1116, 3, 1, new Controls.Layout(), true, "stretch");
        s.middle = null; // as PerfOverlay does for a place of the player's own
        float[] there = PanelLayout.wish("0.300,0.450", 0);
        PanelLayout.Fit f = place(s, "line", 0, 1, there);
        check(Math.abs(f.left - (24 + .3f * (2480 - 48 - f.width))) < 2 && Math.abs(f.top - (24 + .45f * (1116 - 48 - f.height))) < 2, "a free place is taken as it was chosen: " + f.left + "," + f.top);
        String kept0 = PanelLayout.dropped(f.left, f.top, f.width, f.height, s.ground);
        PanelLayout.Fit again = place(s, "line", 0, 1, PanelLayout.wish(kept0, 0));
        check(Math.abs(again.left - f.left) <= 1 && Math.abs(again.top - f.top) <= 1, "stored and read again it does not wander: " + kept0 + " gives " + again.left + "," + again.top);
        f = place(s, "line", 0, 1, PanelLayout.wish("1,1", 0)); // on ✕ and the boost meter
        check(!s.covered(f) && f.left > 1116, "let go on a button: moved to a free place on that side: " + f.left + "," + f.top);
        check(PanelLayout.dropped(-500, 5000, 300, 200, s.ground).equals("0.0000,1.0000"), "let go beyond the edge");
        for (String bad : new String[] {null, "", "x,y", "2,0", "0.5", "-1,0", "NaN,0", "1,2,3"}) check(java.util.Arrays.equals(PanelLayout.wish(bad, 2), new float[] {0, 1}), "stored place " + bad + ": the corner");
        // a second full of shader compiles: the count stays beside its time and the panel where it is
        f = place(s, "detail", 0, 1.3f, new float[] {0, 0});
        NOW.put("compile_ms", "812.3"); NOW.put("compiles", "37");
        check(PanelLayout.keep(f, 3, of(f.view, null), FONT), "a busy second does not move the panel");
        check(java.util.Arrays.stream(PanelLayout.flow(of(f.view, null), FONT, f.px, f.textWidth(3)).split("\n")).anyMatch(x -> bare(x).equals("Shader compile 812.3 ms ×37")), "the compile time and its count on one line");
        NOW.put("compile_ms", "0.0"); NOW.put("compiles", "0");
        // the readings grow: the place stays, the text only gets smaller, and too small asks for a new place
        f = place(s, "detail", 2, 1, new float[] {0, 0});
        float was = f.px;
        check(PanelLayout.keep(f, 3, of(f.view, null), FONT) && f.px == was, "the same lines: nothing moves");
        List<PanelLayout.Row> more = of(f.view, null);
        more.addAll(rows(false, null).subList(0, 2));
        boolean kept = PanelLayout.keep(f, 3, more, FONT);
        check(f.px < was && (!kept || PanelLayout.fits(f, 3, more, FONT, f.px)), "more lines: smaller, and all shown");
        for (int i = 0; i < 20; ++i) more.addAll(rows(false, null));
        check(!PanelLayout.keep(f, 3, more, FONT), "far more: a new place is asked for");
        // nothing but buttons: nothing is shown
        PanelLayout.Ground full = new PanelLayout.Ground(2480, 1116, 3);
        full.rect(0, 0, 2480, 1116);
        check(PanelLayout.fit(full, null, "detail", v -> PanelLayout.line(NOW::get, "1"), FONT, 24, new float[] {0, 0}) == null, "no free place at all");
        check(bare(PanelLayout.flow(PanelLayout.line(NOW::get, "29.9"), FONT, 10, 9999)).equals("FPS 29.9 | 41.3 °C"), "the one line's readings");
        check(PanelLayout.view(null).equals("short") && PanelLayout.view("x").equals("short") && PanelLayout.view("line").equals("line") && PanelLayout.view("detail").equals("detail"), "stored views; compact at first");
        check(PanelLayout.next("line").equals("short") && PanelLayout.next("short").equals("detail") && PanelLayout.next("detail").equals("line"), "a tap goes round the three views");
        for (String bad : new String[] {null, "", "4", "-1", "12", "x"}) check(PanelLayout.corner(bad) == 0, "stored corner " + bad + ": top left");
        int at = 0, seen = 0;
        for (int i = 0; i < 4; ++i) { seen |= 1 << at; check(PanelLayout.corner("" + at) == at, "corner " + at + " as stored"); at = PanelLayout.nextCorner(at); }
        check(seen == 15 && at == 0, "the button visits all four corners");
        // the order in Arabic lines and the unit of each name with its reading
        L.useForTest("ar", null);
        String text = PanelLayout.flow(rows(true, null), FONT, 24, 900);
        check(text.contains("\u2067السطح \u206641.3 °C\u2069\u2069"), "Arabic: name and reading are one right-to-left unit");
        for (String l : text.split("\n")) if (bare(l).startsWith("CPU\u00a0MHz") || bare(l).startsWith("p99")) check(l.startsWith("\u2066") && l.endsWith("\u2069"), "Arabic: a Latin line stays left to right: " + l);
        L.useForTest("en", null);
        String wide = PanelLayout.flow(rows(false, null), FONT, 10, 100000);
        check(wide.split("\n").length == 7 && bare(wide).startsWith("FPS 29.9 | 33.4 ms | GPU load 100.0%\nCPU 61.2 °C | GPU 55.0 °C\n"), "with room the compact view keeps its lines: " + bare(wide));
        check(bare(PanelLayout.flow(PanelLayout.rows(false, k -> null, "N/A", "x", new ArrayList<>()), FONT, 10, 100000)).startsWith("FPS N/A | N/A | GPU load N/A\nCPU N/A"), "N/A stands without a unit");
        check(PanelLayout.steady(700, 690, 72, true) == 690 && PanelLayout.steady(700, 730, 72, true) == 700 && PanelLayout.steady(700, 800, 72, true) == 800, "the indicators' edge: room lost at once, a small gain ignored");
        check(PanelLayout.steady(250, 260, 72, false) == 260 && PanelLayout.steady(250, 240, 72, false) == 250, "and their lower edge");
        System.out.println("PanelLayoutTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

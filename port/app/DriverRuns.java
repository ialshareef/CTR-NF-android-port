package dev.ctrnf.testapp;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/** Comparing two drivers from measured races. Every measurement session (Monitor.java) leaves driver_run.properties beside its other
 *  files; this reads them and puts the runs of two drivers side by side. Plain Java (tests/launcher/DriverRunsTest.java).
 *
 *  Only runs under the same conditions count: edition, resolution, frame limit, frame pacing, mods, battery saver, not charging, a start
 *  temperature within 3 degrees, and at least two minutes of one level. What the app cannot see (the track, the way of driving, the phone's own performance
 *  mode) the player must keep the same; the page says so. No driver is called better: a difference is named only when each driver
 *  has three such runs and all of one lie beyond all of the other's, and then as what was measured, not as a promise. */
final class DriverRuns {
    private DriverRuns() { }
    static final String FILE = "driver_run.properties";
    static final double START_C = 3;
    static final int MIN_S = 120, MIN_RUNS = 3;

    /** {frames per second, 1% low, median ms, 99% ms, worst ms} of frame times; null without frames. */
    static double[] frames(float[] ms) {
        if (ms.length == 0) return null;
        float[] s = ms.clone();
        Arrays.sort(s);
        double sum = 0;
        for (float f : s) sum += f;
        double p99 = s[Math.min(s.length - 1, (int) (s.length * .99))];
        return new double[] {1000.0 * s.length / sum, 1000 / p99, s[s.length / 2], p99, s[s.length - 1]};
    }

    static final String[] SAME = {"edition", "resolution", "limit", "pacing", "mods", "power_save"};
    static double number(Properties p, String k) { try { return Double.parseDouble(p.getProperty(k, "")); } catch (NumberFormatException e) { return Double.NaN; } }

    /** Why a run cannot be used at all, or null. */
    static String unusable(Properties r) {
        if (!(number(r, "seconds") >= MIN_S)) return L.t("أقصر من دقيقتين", "Shorter than two minutes");
        if ("1".equals(r.getProperty("charging"))) return L.t("كان الهاتف يُشحن", "The phone was charging");
        return Double.isNaN(number(r, "start_c")) ? L.t("لا قراءة للحرارة", "No temperature reading") : null;
    }
    /** Whether two runs were made under the same conditions, as far as the app can see. */
    static boolean alike(Properties a, Properties b) {
        for (String k : SAME) if (!a.getProperty(k, "").equals(b.getProperty(k, ""))) return false;
        return Math.abs(number(a, "start_c") - number(b, "start_c")) <= START_C;
    }

    /** All runs kept on the phone, newest first. */
    static List<Properties> list(File perf) {
        List<Properties> out = new ArrayList<>();
        File[] ds = perf.listFiles();
        if (ds == null) return out;
        Arrays.sort(ds, (x, y) -> y.getName().compareTo(x.getName()));
        for (File d : ds) if (new File(d, FILE).isFile()) out.add(Mods.load(new File(d, FILE)));
        return out;
    }
    static List<Properties> of(List<Properties> all, String driver) {
        List<Properties> out = new ArrayList<>();
        for (Properties r : all) if (driver.equals(r.getProperty("driver"))) out.add(r);
        return out;
    }

    static final class Table {
        final List<Properties> a = new ArrayList<>(), b = new ArrayList<>(); // the runs that count
        final List<String[]> rows = new ArrayList<>(); // name, a, b
        String result;
        boolean enough;
    }
    /** The newest usable run of the second driver sets the conditions; runs of both that are like it count. null: nothing to compare. */
    static Table compare(List<Properties> first, List<Properties> second) {
        Table best = null;
        for (Properties like : second) {
            if (unusable(like) != null) continue;
            Table t = new Table();
            for (Properties r : first) if (unusable(r) == null && alike(r, like)) t.a.add(r);
            for (Properties r : second) if (unusable(r) == null && alike(r, like)) t.b.add(r);
            if (!t.a.isEmpty() && (best == null || Math.min(t.a.size(), t.b.size()) > Math.min(best.a.size(), best.b.size()))) best = t;
        }
        if (best == null) return null;
        Table t = best;
        String[][] what = {{"fps", L.t("إطار/ث", "FPS")}, {"low1", L.t("أدنى 1%", "1% low")}, {"p99_ms", L.t("زمن الإطار 99%", "Frame time 99%") + " (ms)"},
            {"gpu_pct", L.t("انشغال معالج الرسوم", "GPU busy") + " (%)"}, {"max_c", L.t("أعلى حرارة", "Highest temperature") + " (°C)"}, {"watts", L.t("الطاقة", "Power") + " (W)"},
            {"lost", L.t("توقف معالج الرسوم", "GPU stops")}, {"errors", L.t("أخطاء Vulkan", "Vulkan errors")}};
        for (String[] w : what) t.rows.add(new String[] {w[1], range(t.a, w[0]), range(t.b, w[0])});
        t.enough = t.a.size() >= MIN_RUNS && t.b.size() >= MIN_RUNS;
        int fps = apart(t.a, t.b, "fps"), low = apart(t.a, t.b, "low1");
        t.result = !t.enough ? L.t("لا يكفي للحكم: يلزم 3 سباقات متشابهة لكل تعريف", "Not enough to judge: 3 similar races are needed for each driver")
            : fps == 0 && low == 0 ? L.t("لا فرق واضح في السلاسة", "No clear difference in smoothness")
            : fps * low < 0 ? L.t("النتيجة متضاربة بين المتوسط وأدنى 1%", "Mixed: the average and the 1% low disagree")
            : L.t("كانت الإطارات أعلى في كل هذه السباقات مع: ", "Frame rates were higher in all of these races with: ") + (fps + low > 0 ? "2" : "1");
        return t;
    }
    /** 1: every value of b is above every value of a; -1: below; 0: they overlap, or one is missing. */
    static int apart(List<Properties> a, List<Properties> b, String k) {
        double[] x = ends(a, k), y = ends(b, k);
        return x == null || y == null ? 0 : y[0] > x[1] ? 1 : y[1] < x[0] ? -1 : 0;
    }
    private static double[] ends(List<Properties> l, String k) {
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (Properties r : l) { double v = number(r, k); if (Double.isNaN(v)) return null; lo = Math.min(lo, v); hi = Math.max(hi, v); }
        return l.isEmpty() ? null : new double[] {lo, hi};
    }
    private static String range(List<Properties> l, String k) {
        double[] e = ends(l, k);
        if (e == null) return "N/A";
        String f = k.equals("lost") || k.equals("errors") ? "%.0f" : "%.1f", lo = String.format(Locale.ROOT, f, e[0]), hi = String.format(Locale.ROOT, f, e[1]);
        return lo.equals(hi) ? lo : lo + "–" + hi;
    }
}

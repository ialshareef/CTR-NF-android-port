package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** What the measurement panel (PerfOverlay) writes, and how it is made to fit: the lines as separate readings, which
 *  move to a next line whole when the width is short, the text size that shows every line, and a place that leaves
 *  the indicators at the top of the screen free. No Android classes, so that it is tested on a computer. */
final class PanelLayout {
    static final String NA = "N/A", BAR = " | ";
    /** The three text sizes in sp, and their least distance when the largest does not fit. */
    static final float[] SIZES = {6.5f, 8, 10}, STEPS = {.8f, .9f, 1};
    /** The smallest text in dp that the panel gives up other things for (the smallest size at the usual font scale). */
    static final float READABLE = 6.5f;
    /** Room for the graph under the text, in dp: the usual one, and one for low screens. */
    static final int GRAPH = 76, LOW_GRAPH = 48;
    static final int MARGIN = 8, GAP = 6, SIDE = 8, TOP = 4;

    /** Real measurements of the text, at a size in pixels. */
    interface Font { float width(String s, float px); int height(String text, float px, int width); }

    // ---------------------------------------------------------------- the lines
    /** One line: readings that stay whole. latin: the line reads left to right in Arabic too. */
    static final class Row {
        final String between; final boolean latin; final List<String> items;
        Row(String between, boolean latin, List<String> items) { this.between = between; this.latin = latin; this.items = items; }
    }
    private static Row row(String... items) { return new Row(BAR, false, java.util.Arrays.asList(items)); }
    private static Row latin(String between, String... items) { return new Row(between, true, java.util.Arrays.asList(items)); }
    /** A name and its reading as one closed unit, so that in an Arabic line no reading can end up beside another's
     *  name. The reading itself is kept left to right. */
    static String item(String name, String value) {
        boolean arabic = name.codePoints().anyMatch(c -> Character.getDirectionality(c) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC);
        return (arabic ? "\u2067" : "\u2066") + name + " " + ltr(value) + "\u2069";
    }
    static String ltr(String s) { return "\u2066" + s + "\u2069"; }
    private static String cut(String s, int most) { return s.length() <= most ? s : s.substring(0, most - 1) + "…"; }

    /** The three views, as they are stored and as adb names them. */
    static final String LINE = "line", SHORT = "short", DETAIL = "detail";
    static String view(String stored) { return LINE.equals(stored) || DETAIL.equals(stored) ? stored : SHORT; }
    /** A tap: one line, compact, detailed, and round again. */
    static String next(String view) { return view.equals(LINE) ? SHORT : view.equals(SHORT) ? DETAIL : LINE; }
    /** The one-line view: frames per second and the surface's temperature. */
    static List<Row> line(Function<String, String> now, String fps) {
        String skin = now.apply("skin");
        List<Row> r = new ArrayList<>();
        r.add(row(item("FPS", fps), ltr(skin == null || skin.equals(NA) ? NA : skin + " °C")));
        return r;
    }

    /** The corners, 0 to 3: top left, top right, bottom left, bottom right (1: right, 2: bottom). */
    static final int RIGHT = 1, BOTTOM = 2;
    static int corner(String stored) { return stored != null && stored.matches("[0-3]") ? stored.charAt(0) - '0' : 0; }
    /** The corner nearest to the middle of a panel that was let go at x, y. */
    static int corner(float x, float y, int width, int height) { return (x > width / 2f ? RIGHT : 0) + (y > height / 2f ? BOTTOM : 0); }
    /** Clockwise from the top left. */
    static int nextCorner(int corner) { return new int[] {1, 3, 0, 2}[corner]; }

    /** The panel's lines. now: a reading by its name (null: none); fps as shown; caption: the graph's lines. */
    static List<Row> rows(boolean detail, Function<String, String> now, String fps, String session, List<Row> caption) {
        Function<String, String> g = k -> { String v = now.apply(k); return v == null ? NA : v; };
        java.util.function.BinaryOperator<String> u = (k, unit) -> { String v = g.apply(k); return NA.equals(v) ? v : v + unit; };
        List<Row> r = new ArrayList<>();
        Row resolution = row(item(L.t("الدقة المختارة", "Resolution"), g.apply("render_setting")), item(L.t("المقاسة", "Measured"), g.apply("render_measured")));
        Row chips = row(item("CPU", u.apply("cpu_zones", " °C")), item("GPU", u.apply("gpuss_zones", " °C")));
        Row body = row(item(L.t("السطح", "Surface"), u.apply("skin", " °C")), item(L.t("البطارية", "Battery"), u.apply("battery_c", " °C")));
        if (!detail) {
            r.add(row(item("FPS", fps), ltr(u.apply("frame_ms", " ms")), item(L.t("حمل GPU", "GPU load"), u.apply("gpu_busy", "%"))));
            r.add(chips);
            r.add(body);
            r.add(row(item("RAM", g.apply("ram")), item(L.t("اللعبة", "Game"), u.apply("rss_mb", " MB"))));
            r.add(resolution);
            r.addAll(caption);
            return r;
        }
        r.add(resolution);
        r.add(row(item("FPS", fps), item(L.t("متوسط", "avg"), u.apply("frame_ms", " ms")), item(L.t("أقصى", "max"), u.apply("frame_ms_max", " ms"))));
        for (String l : g.apply("pacing").split("(?<=ms), (?=p99)")) r.add(latin(", ", l.split(", ")));
        r.add(latin(" ", ("CPU\u00a0MHz " + g.apply("cpu_mhz")).split(" ")));
        r.add(row(item(L.t("استخدام CPU", "CPU use"), u.apply("cpu_use", "%")), ltr(g.apply("cpu_governor")), item(L.t("اللعبة", "Game"), u.apply("game_cpu", "%"))));
        List<String> threads = new ArrayList<>();
        for (String t : g.apply("threads").split("(?<=%) ")) threads.add(ltr(cut(t, 21)));
        r.add(new Row("  ", false, threads));
        r.add(row(item("GPU", u.apply("gpu_mhz", " MHz")), ltr(u.apply("gpu_busy", "%")), item(L.t("رسم/إطار", "draws/frame"), g.apply("draws_frame"))));
        r.add(chips);
        r.add(body);
        r.add(row(item(L.t("حالة الحرارة", "Thermal status"), g.apply("thermal_status")), item(L.t("الهامش", "headroom"), g.apply("headroom"))));
        r.add(row(item(L.t("الأسخن", "Hottest"), cut(g.apply("hottest"), 34))));
        r.add(row(ltr("kgsl " + u.apply("kgsl_temp", " °C")), item("Vulkan", u.apply("vulkan_mb", " MB"))));
        r.add(row(ltr("RSS " + u.apply("rss_mb", " MB")), ltr("PSS " + u.apply("pss_mb", " MB"))));
        r.add(row(item("RAM", g.apply("ram"))));
        r.add(latin("-", cut(session, 44).split("-")));
        r.addAll(caption);
        return r;
    }
    /** The lines above the graph: what it counts, or why it stands still (state; null: it moves). */
    static List<Row> caption(FrameGraph f, float target, String state) {
        List<Row> r = new ArrayList<>();
        if (f.frames == 0) { r.add(row(L.t("زمن الإطار: لا توجد قراءات بعد", "Frame time: no readings yet"))); return r; }
        r.add(row(item(L.t("آخر", "Last"), "" + f.frames), item(L.t("الهدف", "Target"), Math.round(target) + " ms"), item(L.t("الأسوأ", "Worst"), Math.round(f.worst) + " ms")));
        r.add(row(item(L.t("بطيئة", "Slow"), "" + f.slow), item(L.t("هبوط شديد", "Severe drops"), "" + f.drops)));
        if (state != null) r.add(row(state));
        return r;
    }

    /** The text at this size: a reading that has no room left on its line starts the next one. */
    static String flow(List<Row> rows, Font font, float px, int width) {
        StringBuilder s = new StringBuilder();
        for (Row r : rows) {
            String line = null;
            for (String i : r.items) {
                String more = line == null ? i : line + r.between + i;
                if (line != null && font.width(more, px) > width) { end(s, r, line); more = i; }
                line = more;
            }
            end(s, r, line == null ? "" : line);
        }
        return s.toString();
    }
    private static void end(StringBuilder s, Row r, String line) { s.append(s.length() == 0 ? "" : "\n").append(r.latin ? ltr(line) : line); }

    // ---------------------------------------------------------------- size and place
    /** The screen in pixels, its density, the three text sizes in pixels (font scale included) and the part at the
     *  top that is to stay free (its left edge and bottom; 0, 0: none). */
    static final class Screen {
        final int width, height, freeLeft, freeBottom; final float density; final float[] sizes;
        Screen(int width, int height, float density, float[] sizes, int freeLeft, int freeBottom) {
            this.width = width; this.height = height; this.density = density; this.sizes = sizes; this.freeLeft = freeLeft; this.freeBottom = freeBottom;
        }
        int dp(float n) { return Math.round(n * density); }
        @Override public boolean equals(Object o) {
            if (!(o instanceof Screen)) return false;
            Screen s = (Screen) o;
            return width == s.width && height == s.height && freeLeft == s.freeLeft && freeBottom == s.freeBottom && density == s.density && java.util.Arrays.equals(sizes, s.sizes);
        }
        @Override public int hashCode() { return width * 31 + height; }
    }
    /** Where the panel goes: its top, the most it may take, the graph's room, and the largest text that shows every line. */
    static final class Fit {
        final int top, maxWidth, maxHeight, graph; float largest;
        Fit(int top, int maxWidth, int maxHeight, int graph) { this.top = top; this.maxWidth = maxWidth; this.maxHeight = maxHeight; this.graph = graph; }
        int textWidth(Screen s) { return maxWidth - 2 * s.dp(SIDE); }
        int textHeight(Screen s) { return maxHeight - s.dp(TOP) - s.dp(graph); }
        /** The size of a step: what was asked for if it fits; else the three stay apart, none under READABLE without need. */
        float size(Screen s, int step) { return Math.min(s.sizes[step], Math.max(largest * STEPS[step], Math.min(largest, READABLE * s.density))); }
    }

    /** One line more than now is kept free, for "Paused" or "No new frames". */
    static boolean fits(Fit f, Screen s, List<Row> rows, Font font, float px) {
        if (f.textWidth(s) <= 0 || f.textHeight(s) <= 0) return false;
        List<Row> all = new ArrayList<>(rows);
        all.add(row(L.t("لا تصل إطارات جديدة", "No new frames")));
        String text = flow(all, font, px, f.textWidth(s));
        for (String l : text.split("\n")) if (font.width(l, px) > f.textWidth(s)) return false; // one reading is wider than the panel
        return font.height(text, px, f.textWidth(s)) <= f.textHeight(s);
    }
    private static final float LEAST = 4; // pixels: the search ends here
    private static void grow(Fit f, Screen s, List<Row> rows, Font font, float from) {
        float px = from;
        while (px > LEAST && !fits(f, s, rows, font, px)) px -= Math.max(.5f, px * .02f);
        f.largest = px;
    }
    /** Beside the free part if the text is readable there, else under it; then with a lower graph; and over it only
     *  when nothing else shows every line at a readable size. */
    static Fit fit(Screen s, List<Row> rows, Font font) { return fit(s, rows, font, GRAPH, LOW_GRAPH); }
    /** With the graph's possible heights, the usual one first (TOP alone: no graph). The same for every corner: at the
     *  right the screen is given mirrored, and at the bottom the panel ends where this place ends. */
    static Fit fit(Screen s, List<Row> rows, Font font, int... graphs) {
        int m = s.dp(MARGIN), wide = Math.min(Math.min(s.dp(320), s.width * 2 / 5), s.width - 2 * m), high = s.height - 2 * m;
        float asked = s.sizes[2], enough = Math.min(asked, READABLE * s.density);
        boolean free = s.freeBottom > 0;
        Fit best = null;
        for (int graph : graphs) {
            Fit beside = new Fit(m, free ? Math.min(wide, s.freeLeft - s.dp(GAP) - m) : wide, high, graph);
            grow(beside, s, rows, font, asked);
            Fit f = beside;
            if (free && beside.largest < asked) {
                int top = s.freeBottom + s.dp(GAP);
                Fit under = new Fit(top, wide, s.height - top - m, graph);
                grow(under, s, rows, font, asked);
                if (under.largest > beside.largest * 1.1f) f = under;
            }
            if (f.largest >= enough) return f;
            if (best == null || f.largest > best.largest) best = f;
        }
        if (free) {
            Fit over = new Fit(m, wide, high, graphs[graphs.length - 1]);
            grow(over, s, rows, font, asked);
            if (over.largest > best.largest) best = over;
        }
        return best;
    }
    /** The readings change four times a second: the place and the size stay while the lines fit, and only get smaller,
     *  so that the panel does not jump about. A new screen, language or view starts afresh. */
    static void keep(Fit f, Screen s, List<Row> rows, Font font) { if (!fits(f, s, rows, font, f.largest)) grow(f, s, rows, font, f.largest); }

    /** An edge that moves a little with its numbers: follows at once when room is lost, else only for a clear gain. */
    static int steady(int kept, int now, int slack, boolean lessIsTighter) {
        boolean tighter = lessIsTighter ? now < kept : now > kept;
        return kept == 0 || tighter || Math.abs(now - kept) > slack ? now : kept;
    }
}

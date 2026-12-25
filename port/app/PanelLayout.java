package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** What the measurement panel (PerfOverlay) writes, and how it is made to fit: the lines as separate readings, which
 *  move to a next line whole when the width is short, the text size that shows every line, and a place that covers
 *  no touch control, no indicator and nothing of the race display (Hud). No Android classes, so that it is tested on a computer. */
final class PanelLayout {
    static final String NA = "N/A", BAR = " | ";
    /** The three text sizes in sp. */
    static final float[] SIZES = {6.5f, 8, 10};
    /** The smallest text in dp that the panel gives up other things for (the smallest size at the usual font scale). */
    static final float READABLE = 6.5f;
    /** Room for the graph under the text, in dp: the usual one, and one for low screens. */
    static final int GRAPH = 76, LOW_GRAPH = 48;
    static final int MARGIN = 8, SIDE = 8, TOP = 4;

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
    /** A reading that has no name of its own stays beside the one it belongs to: alone on a line nobody could tell what it is. */
    private static String with(String item, String between, String value) { return item + between + ltr(value); }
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
        flashes(r, now);
        return r;
    }

    /** With the flash detector on (FlashDetector): the flashes seen in the pictures, those only suspected, and how much of the race display is there. */
    private static void flashes(List<Row> r, Function<String, String> now) {
        String n = now.apply("flashes");
        if (n == null) return;
        String maybe = now.apply("suspects"), hud = now.apply("hud");
        r.add(row(item(L.t("ومضات", "Flashes"), n), item(L.t("مشتبه بها", "Suspected"), maybe == null ? NA : maybe), item("HUD", hud == null || hud.equals(NA) ? NA : hud + "%")));
    }

    /** The corners, 0 to 3: top left, top right, bottom left, bottom right (1: right, 2: bottom). */
    static final int RIGHT = 1, BOTTOM = 2;
    static int corner(String stored) { return stored != null && stored.matches("[0-3]") ? stored.charAt(0) - '0' : 0; }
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
            r.add(row(with(item("FPS", fps), BAR, u.apply("frame_ms", " ms")), item(L.t("حمل GPU", "GPU load"), u.apply("gpu_busy", "%"))));
            r.add(chips);
            r.add(body);
            r.add(row(item("RAM", g.apply("ram")), item(L.t("اللعبة", "Game"), u.apply("rss_mb", " MB"))));
            r.add(resolution);
            flashes(r, now);
            r.addAll(caption);
            return r;
        }
        r.add(resolution);
        r.add(row(item("FPS", fps), item(L.t("متوسط", "avg"), u.apply("frame_ms", " ms")), item(L.t("أقصى", "max"), u.apply("frame_ms_max", " ms"))));
        for (String l : g.apply("pacing").split("(?<=ms), (?=p99)")) r.add(latin(", ", l.split(", ")));
        r.add(latin(" ", ("CPU\u00a0MHz " + g.apply("cpu_mhz")).split(" ")));
        r.add(row(with(item(L.t("استخدام CPU", "CPU use"), u.apply("cpu_use", "%")), BAR, g.apply("cpu_governor")), item(L.t("اللعبة", "Game"), u.apply("game_cpu", "%"))));
        List<String> threads = new ArrayList<>();
        for (String t : g.apply("threads").split("(?<=%) ")) threads.add(ltr(cut(t, 21)));
        r.add(new Row("  ", false, threads));
        r.add(row(with(item("GPU", u.apply("gpu_mhz", " MHz")), BAR, u.apply("gpu_busy", "%")), item(L.t("رسم/إطار", "draws/frame"), g.apply("draws_frame"))));
        times(r, now);
        flashes(r, now);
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
    /** What each frame costs: the GPU, the CPU, compiling, the screen. */
    private static void times(List<Row> r, Function<String, String> now) {
        Function<String, String> g = k -> { String v = now.apply(k); return v == null ? NA : v; };
        java.util.function.BinaryOperator<String> u = (k, unit) -> { String v = g.apply(k); return NA.equals(v) ? v : v + unit; };
        r.add(row(item(L.t("زمن GPU", "GPU time"), u.apply("gpu_ms", " ms")), item(L.t("انتظار GPU", "GPU wait"), u.apply("gpu_wait_ms", " ms"))));
        r.add(row(item(L.t("زمن CPU", "CPU time"), u.apply("cpu_ms", " ms")), item(L.t("خيوط التسجيل", "Record threads"), g.apply("record_threads"))));
        r.add(row(with(item(L.t("ترجمة المظللات", "Shader compile"), u.apply("compile_ms", " ms")), " ", "×" + g.apply("compiles"))));
        r.add(row(item(L.t("العرض كل", "Shown every"), u.apply("shown_ms", " ms")), item(L.t("تأخير العرض", "Display delay"), u.apply("delay_ms", " ms"))));
    }
    /** The detailed view's part about time alone, shown where the whole of it has no place. */
    static List<Row> timings(Function<String, String> now, String fps, List<Row> caption) {
        Function<String, String> g = k -> { String v = now.apply(k); return v == null ? NA : v; };
        java.util.function.BinaryOperator<String> u = (k, unit) -> { String v = g.apply(k); return NA.equals(v) ? v : v + unit; };
        List<Row> r = new ArrayList<>();
        r.add(row(with(item("FPS", fps), BAR, u.apply("frame_ms", " ms")), item(L.t("السطح", "Surface"), u.apply("skin", " °C"))));
        times(r, now);
        flashes(r, now);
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
    /** What lies on the screen, in squares of 4 dp: the panel may only go where every square is free. */
    static final class Ground {
        final int width, height, margin; final float density, cell;
        private final int cols, rows; private final boolean[] taken; private int[] sum;
        Ground(int width, int height, float density) {
            this.width = width; this.height = height; this.density = density;
            margin = Math.round(MARGIN * density); cell = 4 * density;
            cols = (int) Math.ceil(width / cell); rows = (int) Math.ceil(height / cell); taken = new boolean[cols * rows];
        }
        Ground copy() { Ground g = new Ground(width, height, density); System.arraycopy(taken, 0, g.taken, 0, taken.length); return g; }
        void rect(float l, float t, float r, float b) {
            for (int y = row(t); y <= row(b) && y < rows; ++y) for (int x = col(l); x <= col(r) && x < cols; ++x) if (x * cell < r && y * cell < b) taken[y * cols + x] = true;
            sum = null;
        }
        void circle(float cx, float cy, float r) {
            for (int y = row(cy - r); y <= row(cy + r) && y < rows; ++y) for (int x = col(cx - r); x <= col(cx + r) && x < cols; ++x) {
                float dx = Math.max(0, Math.max(x * cell - cx, cx - (x + 1) * cell)), dy = Math.max(0, Math.max(y * cell - cy, cy - (y + 1) * cell));
                if (dx * dx + dy * dy < r * r) taken[y * cols + x] = true;
            }
            sum = null;
        }
        private int col(float x) { return Math.max(0, (int) Math.floor(x / cell)); }
        private int row(float y) { return Math.max(0, (int) Math.floor(y / cell)); }
        boolean free(float l, float t, float w, float h) {
            if (l < 0 || t < 0 || l + w > width || t + h > height) return false;
            if (sum == null) {
                sum = new int[(cols + 1) * (rows + 1)];
                for (int y = 0; y < rows; ++y) for (int x = 0; x < cols; ++x)
                    sum[(y + 1) * (cols + 1) + x + 1] = (taken[y * cols + x] ? 1 : 0) + sum[y * (cols + 1) + x + 1] + sum[(y + 1) * (cols + 1) + x] - sum[y * (cols + 1) + x];
            }
            int x0 = col(l), y0 = row(t), x1 = Math.min(cols, (int) Math.ceil((l + w) / cell)), y1 = Math.min(rows, (int) Math.ceil((t + h) / cell)), c = cols + 1;
            return sum[y1 * c + x1] - sum[y0 * c + x1] - sum[y1 * c + x0] + sum[y0 * c + x0] == 0;
        }
        /** The free place for a panel of w x h nearest to where it is wanted (wish: parts of the way from the left and the top), or null. */
        int[] near(int w, int h, float[] wish) {
            float wantX = margin + wish[0] * (width - 2 * margin - w), wantY = margin + wish[1] * (height - 2 * margin - h);
            if (free(wantX, wantY, w, h)) return new int[] {(int) wantX, (int) wantY};
            int[] best = null;
            double least = Double.MAX_VALUE;
            for (float y = margin; y + h <= height - margin; y += cell) for (float x = margin; x + w <= width - margin; x += cell) {
                double d = Math.hypot(x - wantX, y - wantY);
                if (d < least && free(x, y, w, h)) { least = d; best = new int[] {(int) x, (int) y}; }
            }
            return best;
        }
    }

    /** Where the player wants the panel: "0.25,0.5" as it was dragged there, else one of the corners. */
    static float[] wish(String stored, int corner) {
        try {
            String[] p = stored.split(",");
            float x = Float.parseFloat(p[0]), y = Float.parseFloat(p[1]);
            if (p.length == 2 && x >= 0 && x <= 1 && y >= 0 && y <= 1) return new float[] {x, y};
        } catch (RuntimeException ignored) { }
        return new float[] {(corner & RIGHT) != 0 ? 1 : 0, (corner & BOTTOM) != 0 ? 1 : 0};
    }
    /** The wish that a panel let go with its corner at x, y stands for. */
    static String dropped(float x, float y, int w, int h, Ground g) {
        return String.format(java.util.Locale.US, "%.4f,%.4f", part(x - g.margin, g.width - 2 * g.margin - w), part(y - g.margin, g.height - 2 * g.margin - h));
    }
    private static float part(float v, float of) { return of <= 0 ? 0 : Math.max(0, Math.min(1, v / of)); }

    /** The panel's place and size, its text size, the graph's room (dp) and the view that fits there. */
    static final class Fit {
        final int left, top, width, height, graph; final String view; float px;
        Fit(int left, int top, int width, int height, int graph, String view, float px) { this.left = left; this.top = top; this.width = width; this.height = height; this.graph = graph; this.view = view; this.px = px; }
        int textWidth(float density) { return width - 2 * Math.round(SIDE * density); }
        int textHeight(float density) { return height - Math.round(TOP * density) - Math.round(graph * density); }
    }

    /** The one line's readings with the graphs under them: only where the compact view has no place. */
    static final String GRAPHS = "graphs", TIMINGS = "timings";
    /** The views to try, the wanted one first: one that has no free place gives way to a smaller one. */
    static String[] views(String wanted) { return wanted.equals(DETAIL) ? new String[] {DETAIL, TIMINGS, SHORT, GRAPHS, LINE} : wanted.equals(SHORT) ? new String[] {SHORT, GRAPHS, LINE} : new String[] {wanted}; }
    private static final int[] WIDTHS = {320, 270, 230, 190, 160, 130, 100};

    /** The best free place for the wanted view, else for a smaller one; null: not even one line has a free place, and then
     *  nothing is shown. Larger text, the usual graph and a place near the wish count for more. open: what may never be covered;
     *  the middle of the picture, where the kart is (middle; null: none), is left free by the larger views always, and by one
     *  line while there is another place. */
    static Fit fit(Ground open, float[] middle, String wanted, Function<String, List<Row>> rows, Font font, float asked, float[] wish) {
        Ground clear = open;
        if (middle != null) { clear = open.copy(); clear.rect(middle[0], middle[1], middle[2], middle[3]); }
        float d = open.density, least = Math.min(asked, READABLE * d);
        for (String view : views(wanted)) {
            List<Row> all = new ArrayList<>(rows.apply(view));
            boolean graph = !view.equals(LINE) && all.size() > 0 && views(wanted).length > 1;
            if (graph && !view.equals(GRAPHS)) all.add(row(L.t("لا تصل إطارات جديدة", "No new frames"))); // a line kept free for it or for "Paused"
            Fit best = null;
            double cost = Double.MAX_VALUE;
            for (float px = asked; ; px = Math.max(least, px * .92f)) {
                int before = -1;
                for (int w : WIDTHS) {
                    int inner = Math.min(Math.round(w * d), open.width - 2 * open.margin) - 2 * Math.round(SIDE * d);
                    if (inner <= 0) continue;
                    String text = flow(all, font, px, inner);
                    int widest = 0;
                    for (String l : text.split("\n")) widest = Math.max(widest, (int) Math.ceil(font.width(l, px)));
                    if (widest > inner) break; // one reading alone is wider: so it is in every narrower panel
                    if (widest == before) continue;
                    before = widest;
                    int wide = widest + 2 * Math.round(SIDE * d) + Math.round((graph ? 6 : 2) * d), high = font.height(text, px, wide - 2 * Math.round(SIDE * d));
                    for (int room : graph ? new int[] {GRAPH, LOW_GRAPH} : new int[] {TOP}) for (int k = 0; k < (middle == null || graph ? 1 : 2); ++k) {
                        int h = high + Math.round(TOP * d) + Math.round(room * d);
                        double c = 3 * (1 - px / asked) + (room == LOW_GRAPH ? .2 : 0) + k * .8;
                        if (c >= cost) continue;
                        int[] at = (k == 0 ? clear : open).near(wide, h, wish);
                        if (at == null) continue;
                        c += Math.hypot(at[0] - open.margin - wish[0] * (open.width - 2 * open.margin - wide), at[1] - open.margin - wish[1] * (open.height - 2 * open.margin - h)) / (250 * d);
                        if (c < cost) { cost = c; best = new Fit(at[0], at[1], wide, h, room, view, px); }
                    }
                }
                if (px <= least) break;
            }
            if (best != null) return best;
        }
        return null;
    }
    /** Whether the lines, and one more, still fit where the panel is. */
    static boolean fits(Fit f, float density, List<Row> rows, Font font, float px) {
        List<Row> all = new ArrayList<>(rows);
        if (f.graph != TOP) all.add(row(L.t("لا تصل إطارات جديدة", "No new frames")));
        String text = flow(all, font, px, f.textWidth(density));
        for (String l : text.split("\n")) if (font.width(l, px) > f.textWidth(density)) return false;
        return font.height(text, px, f.textWidth(density)) <= f.textHeight(density);
    }
    /** The readings change four times a second: the place and the size stay while the lines fit, and the text only gets smaller,
     *  so that the panel does not jump about. False: it would be too small to read, and a new place is needed. */
    static boolean keep(Fit f, float density, List<Row> rows, Font font) {
        while (!fits(f, density, rows, font, f.px)) { if (f.px < READABLE * density * .9f) return false; f.px *= .97f; }
        return true;
    }

    /** An edge that moves a little with its numbers: follows at once when room is lost, else only for a clear gain. */
    static int steady(int kept, int now, int slack, boolean lessIsTighter) {
        boolean tighter = lessIsTighter ? now < kept : now > kept;
        return kept == 0 || tighter || Math.abs(now - kept) > slack ? now : kept;
    }
}

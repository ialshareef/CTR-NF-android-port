package dev.ctrnf.testapp;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.PowerManager;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The device indicators over the game: FPS, device (skin) temperature, battery, CPU, GPU, RAM and the game's own
 *  memory, each a separate chip whose number is coloured by state:
 *  green = below the target, comfortable; white = normal; orange = nearing a limit; red = at or past a limit.
 *  - Only real readings: thermal zones of the kernel (/sys/class/thermal, under their own names), the battery's
 *    sensor (ACTION_BATTERY_CHANGED), Android's thermal status, ActivityManager.MemoryInfo, /proc/PID/status, the
 *    game's own "Frame stats" line. A sensor that cannot be read shows N/A, never a guess.
 *  - Limits come from the device where it has them: the trip points of the same thermal zones (where the kernel
 *    starts to slow the chip, and its severe point). Without trip points the number is shown white (no limit known).
 *  - Hysteresis: a colour goes up at once, and comes down only when the value is clearly below that limit
 *    (temperatures 1 °C, RAM 2 points, FPS 1.5), so small jitter does not make it flicker.
 *  - In an internet room the ping stands beside the FPS with signal bars, and under the row the connection: jitter, loss,
 *    direct or relay, and what is wrong with it, if anything (Quality.java).
 *  - The player chooses each reading (Readings.java).
 *  - One background thread reads every 2 s (a handful of small files); the views change only when the text or the
 *    colour does. Nothing here touches the game's threads or its Vulkan work. */
final class Indicators {
    static final int GREEN = 0xff5fe36d, WHITE = 0xffffffff, ORANGE = 0xffffa733, RED = 0xffff4f4f, NA_COLOR = 0xffb4bcc8;
    private static final int[] COLORS = {GREEN, WHITE, ORANGE, RED};

    /** A reading with its limits (values at which it turns white, orange, red) and the colour it shows now. */
    static final class Gauge {
        final String key;
        double[] up; // null: no known limits
        double hyst;
        int level = -1;
        String value = "N/A";
        boolean known;
        String limits = ""; // for the legend
        Gauge(String key) { this.key = key; }
        int update(double v) {
            known = true;
            if (up == null) return level = 1;
            int raw = 0;
            for (int i = 0; i < up.length; ++i) if (v >= up[i]) raw = i + 1;
            if (level < 0 || raw >= level) return level = raw;
            int l = level;
            while (l > raw && v < up[l - 1] - hyst) --l;
            return level = l;
        }
        int color() { return !known ? NA_COLOR : level < 0 ? WHITE : COLORS[level]; }
    }

    final Gauge fps = new Gauge("fps"), skin = new Gauge("skin"), battery = new Gauge("battery"), cpu = new Gauge("cpu"),
        gpu = new Gauge("gpu"), ram = new Gauge("ram"), game = new Gauge("game"), ping = new Gauge("ping");
    final Gauge jitter = new Gauge("jitter"), loss = new Gauge("loss");
    /** The connection of an internet room; null: not in one. */
    volatile Quality.Health health;
    final Quality.Trouble trouble = new Quality.Trouble();
    private final Quality.Came came = new Quality.Came();
    volatile boolean crowd;
    /** The readings the player wants (Readings.java). */
    volatile java.util.Set<String> chosen;
    volatile int thermalStatus = -1;
    private final Context context;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler sampler;
    private Runnable changed;
    private volatile boolean stopped;
    private final List<String> cpuZones = new ArrayList<>(), gpuZones = new ArrayList<>();
    private String skinZone;

    Indicators(Context c, java.util.Set<String> chosen) {
        this.chosen = chosen;
        context = c.getApplicationContext();
        fps.hyst = 1.5;
        ping.up = new double[] {150, 250, 400}; // our own steps: the way over the relay alone takes about 100 to 250
        ping.hyst = 15;
        ping.limits = "150 / 250 / 400 ms";
        jitter.up = new double[] {15, 30, 60};
        jitter.hyst = 3;
        jitter.limits = "15 / 30 / 60 ms";
        loss.up = new double[] {2, 6, 12};
        loss.hyst = 1;
        loss.limits = "2 / 6 / 12 %";
        battery.up = new double[] {35, 40, 45}; // no trip points for the battery: the usual charging limits of Li-ion cells (45 °C stops charging)
        battery.hyst = 1;
        battery.limits = "35 / 40 / 45 °C";
        ram.up = new double[] {60, 75, 85};
        ram.hyst = 2;
        ram.limits = "60 / 75 / 85 %";
        cpu.hyst = gpu.hyst = skin.hyst = 1;
    }

    private static String read(String p) {
        try { return new String(Files.readAllBytes(new File(p).toPath()), StandardCharsets.US_ASCII).trim(); } catch (Exception e) { return null; }
    }
    private static double celsius(String s) {
        double v = Double.parseDouble(s.trim());
        return Math.abs(v) > 1000 ? v / 1000 : v;
    }

    /** Finds the zones once (by the kernel's own names) and their trip points. */
    private void probe() {
        double cpuFirst = Double.NaN, gpuFirst = Double.NaN, skinFirst = Double.NaN, skinLast = Double.NaN;
        String skinFallback = null;
        for (int i = 0; i < 300; ++i) {
            String base = "/sys/class/thermal/thermal_zone" + i, type = read(base + "/type");
            if (type == null) { if (!new File(base).exists()) break; continue; }
            boolean isCpu = type.startsWith("cpu-") || type.startsWith("cpuss-"), isGpu = type.startsWith("gpuss-") || type.startsWith("gpu-");
            boolean isSkin = type.equals("skin-msm-therm") || (skinZone == null && skinFallback == null && type.contains("skin"));
            if (!isCpu && !isGpu && !isSkin) continue; // only these are read: some other zones are slow ADC sensors
            if (read(base + "/temp") == null) continue;
            List<Double> trips = new ArrayList<>();
            for (int k = 0; k < 16; ++k) {
                String t = read(base + "/trip_point_" + k + "_temp"), kind = read(base + "/trip_point_" + k + "_type");
                if (t == null) break;
                try { double c = celsius(t); if (c > 20 && c < 150 && (kind == null || !kind.equals("critical"))) trips.add(c); } catch (Exception ignored) { }
            }
            double first = Double.NaN, last = Double.NaN;
            for (double t : trips) { if (Double.isNaN(first) || t < first) first = t; if (Double.isNaN(last) || t > last) last = t; }
            if (isCpu) { cpuZones.add(base + "/temp"); if (!Double.isNaN(first) && (Double.isNaN(cpuFirst) || first < cpuFirst)) cpuFirst = first; }
            else if (isGpu) { gpuZones.add(base + "/temp"); if (!Double.isNaN(first) && (Double.isNaN(gpuFirst) || first < gpuFirst)) gpuFirst = first; }
            else if (type.equals("skin-msm-therm")) { skinZone = base + "/temp"; skinFirst = first; skinLast = last; }
            else { skinFallback = base + "/temp"; skinFirst = first; skinLast = last; }
        }
        if (skinZone == null) skinZone = skinFallback;
        // CPU and GPU: the first trip point is where the kernel starts cutting the clock.
        if (!Double.isNaN(cpuFirst)) { cpu.up = new double[] {cpuFirst - 40, cpuFirst - 20, cpuFirst - 8}; cpu.limits = limits(cpu.up) + L.t(" (أول حد للنظام ", " (system's first limit ") + fmt(cpuFirst) + ")"; }
        if (!Double.isNaN(gpuFirst)) { gpu.up = new double[] {gpuFirst - 40, gpuFirst - 20, gpuFirst - 8}; gpu.limits = limits(gpu.up) + L.t(" (أول حد للنظام ", " (system's first limit ") + fmt(gpuFirst) + ")"; }
        // The device's surface: its first trip point (light slowing) and its last (severe).
        if (!Double.isNaN(skinFirst) && !Double.isNaN(skinLast) && skinLast > skinFirst + 4) {
            skin.up = new double[] {skinFirst - 3, (skinFirst + skinLast) / 2, skinLast - 1.5};
            skin.limits = limits(skin.up) + L.t(" (حدود النظام ", " (system limits ") + fmt(skinFirst) + " / " + fmt(skinLast) + ")";
        } else if (!Double.isNaN(skinFirst)) {
            skin.up = new double[] {skinFirst - 3, skinFirst + 4, skinFirst + 12};
            skin.limits = limits(skin.up) + L.t(" (حد النظام ", " (system limit ") + fmt(skinFirst) + ")";
        }
    }
    private static String fmt(double v) { return String.format(Locale.US, "%.1f", v); }
    private static String limits(double[] u) { return fmt(u[0]) + " / " + fmt(u[1]) + " / " + fmt(u[2]) + " °C"; }

    void start(Runnable onChange) {
        changed = onChange;
        thread = new HandlerThread("indicators", android.os.Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();
        sampler = new Handler(thread.getLooper());
        sampler.post(() -> { probe(); sample(); });
    }
    void stop() {
        stopped = true;
        if (thread != null) thread.quitSafely();
    }

    private double maxOf(List<String> zones) {
        double m = Double.NaN;
        for (String z : zones) {
            String s = read(z);
            if (s == null) continue;
            try { double c = celsius(s); if (c > -40 && c < 150 && (Double.isNaN(m) || c > m)) m = c; } catch (Exception ignored) { }
        }
        return m;
    }
    private void temp(Gauge g, double c) {
        if (Double.isNaN(c)) { g.known = false; g.value = "N/A"; return; }
        g.update(c);
        g.value = String.format(Locale.US, "%.0f°", c);
    }

    /** The FPS chip: N/A while the app holds the game still, "…" until the game has reported its speed. */
    static void speed(Gauge g, float f, boolean paused) { speed(g, f, paused, 30); }
    static void speed(Gauge g, float f, boolean paused, int limit) {
        if (paused || !(f >= 0)) { g.known = false; g.value = paused ? "N/A" : "…"; return; }
        double target = limit == 45 ? 45 : f > 40 ? 60 : 30; // the game's own cap: 30, or 60 with the 60 FPS mod
        g.up = new double[] {-(target - 0.5), -(target * 0.9), -(target * 0.67)};
        g.limits = L.t("الهدف ", "target ") + (int) target;
        g.update(-f);
        g.value = String.format(Locale.US, "%.0f", f);
    }
    /** The way to the other players and back (WifiSession.ping). */
    static void ping(Gauge g, int ms) {
        if (ms < 0) { g.known = false; g.level = -1; g.value = "…"; return; }
        g.update(ms);
        g.value = ms + "ms";
    }
    private static void number(Gauge g, int v, String unit) {
        if (v < 0) { g.known = false; g.level = -1; g.value = "…"; return; }
        g.update(v);
        g.value = v + unit;
    }
    /** Read more often than the rest: a connection changes quickly. */
    private void connection() {
        Game gm = Game.current;
        Quality.Health h = gm != null && gm.wifi ? WifiSession.health() : null;
        if (h != null) {
            ping(ping, h.lost() ? -1 : h.ping);
            number(jitter, h.jitter, "ms");
            number(loss, h.loss, "%");
        }
        trouble.look(h, System.nanoTime());
        crowd = came.look(h, System.nanoTime());
        health = h;
    }
    private void again() {
        if (stopped || health == null) return;
        try { connection(); } catch (Exception ignored) { }
        if (changed != null) ui.post(changed);
    }
    /** The game's own line where there is one; until then (just continued) the frames counted here. */
    private void speed(Game gm) {
        float f = gm == null ? -1 : gm.fps;
        boolean held = gm != null && gm.paused();
        if (f < 0 && !held && gm != null && gm == counted) f = rate.fps(System.nanoTime());
        speed(fps, f, held, gm == null ? 30 : gm.fpsLimit);
    }
    /** The game was just stopped, continued or started: the FPS chip follows at once, not at the next reading. */
    void paused() {
        if (sampler == null || stopped) return;
        sampler.post(() -> { rate.reset(); counted = null; speed(Game.current); if (changed != null) ui.post(changed); count(); });
    }

    // Counting frames (this thread only), and only while the game has no speed of its own to show: some seconds.
    private final FrameRate rate = new FrameRate();
    private Game counted;
    private long shownNs;
    private final Runnable counting = this::count;
    /** Whether the frames that reach the app are the game's, and running: not the black ones before its first picture. */
    static boolean countable(boolean running, boolean paused, boolean drawing) { return running && !paused && drawing; }
    private void count() {
        sampler.removeCallbacks(counting);
        Game gm = Game.current;
        if (stopped || gm == null || !countable(gm.running(), gm.paused(), gm.drawing)) { rate.reset(); counted = null; return; }
        if (gm.fps >= 0) { // its own line is there: shown now, and nothing more to count
            boolean was = counted != null;
            rate.reset();
            counted = null;
            if (was) { speed(gm); if (changed != null) ui.post(changed); }
            return;
        }
        if (gm != counted) { rate.reset(); counted = gm; shownNs = 0; }
        long now = System.nanoTime();
        rate.at(ro.cobrabm.fexdroid.BbPresent.framesIfLoaded(), now);
        if (rate.fps(now) >= 0 && (shownNs == 0 || now - shownNs >= 500000000L)) {
            shownNs = now;
            speed(gm);
            if (changed != null) ui.post(changed);
        }
        sampler.postDelayed(counting, rate.moving() ? 8 : 50);
    }

    private void sample() {
        if (stopped) return;
        try {
            Game gm = Game.current;
            speed(gm);
            connection();
            if (gm != null && gm != counted && gm.fps < 0) count();
            temp(skin, skinZone == null ? Double.NaN : maxOf(java.util.Collections.singletonList(skinZone)));
            if (chosen.contains("cpu")) temp(cpu, maxOf(cpuZones));
            if (chosen.contains("gpu")) temp(gpu, maxOf(gpuZones));
            Intent b = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            int bt = b == null ? Integer.MIN_VALUE : b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
            temp(battery, bt == Integer.MIN_VALUE ? Double.NaN : bt / 10.0);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            context.getSystemService(ActivityManager.class).getMemoryInfo(mi);
            if (mi.totalMem > 0) {
                double used = (mi.totalMem - mi.availMem) * 100.0 / mi.totalMem;
                ram.update(mi.lowMemory ? 100 : used);
                ram.value = String.format(Locale.US, "%.1f/%.0fG", (mi.totalMem - mi.availMem) / 1073741824.0, mi.totalMem / 1073741824.0);
            } else { ram.known = false; ram.value = "N/A"; }
            int pid = gm == null ? 0 : gm.pid();
            String status = pid > 0 ? read("/proc/" + pid + "/status") : null;
            game.known = false; game.value = "N/A";
            if (status != null) for (String line : status.split("\n")) if (line.startsWith("VmRSS:")) {
                double gb = Long.parseLong(line.replaceAll("[^0-9]", "")) / 1048576.0;
                game.update(0);
                game.value = String.format(Locale.US, "%.1fG", gb);
            }
            thermalStatus = context.getSystemService(PowerManager.class).getCurrentThermalStatus();
        } catch (Exception ignored) { }
        if (changed != null) ui.post(changed);
        if (!stopped) sampler.postDelayed(this::sample, 2000);
        if (!stopped && health != null) sampler.postDelayed(this::again, 1000);
    }

    // ---------------------------------------------------------------- the bar over the game
    /** Four bars of rising height, as many of them lit as the connection is good. */
    private static final class Bars extends android.graphics.drawable.Drawable {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int lit, color;
        Bars(int lit, int color, int size) { this.lit = lit; this.color = color; setBounds(0, 0, Math.round(size * 1.25f), size); }
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds();
            float step = b.width() / 4f, w = step * .68f;
            for (int i = 0; i < 4; ++i) {
                float h = b.height() * (.34f + .22f * i), x = b.left + i * step;
                paint.setColor(i < lit ? color : 0x66ffffff);
                c.drawRoundRect(x, b.bottom - h, x + w, b.bottom, w / 4, w / 4, paint);
            }
            if (lit > 0) return; // no connection: a red line through the empty bars
            paint.setColor(RED);
            paint.setStrokeWidth(Math.max(2, b.height() / 7f));
            c.drawLine(b.left, b.bottom, b.right, b.top, paint);
        }
        @Override public int getIntrinsicWidth() { return getBounds().width(); }
        @Override public int getIntrinsicHeight() { return getBounds().height(); }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(android.graphics.ColorFilter f) { }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
    private static boolean relayed(Quality.Health h, Quality.Way w) { return !h.wifi && !w.near; }
    /** One player's signal bars and ping, in the colour of the bars. */
    static CharSequence way(Quality.Health h, Quality.Way w, int size) {
        int bars = w.bars(), color = bars < 0 ? WHITE : barColor(bars);
        android.text.SpannableString s = new android.text.SpannableString((bars < 0 ? "" : "# ") + w.text() + (relayed(h, w) ? " · " + L.t("عبر الخدمة", "Relay") : ""));
        if (bars >= 0) s.setSpan(new android.text.style.ImageSpan(new Bars(bars, color, size), android.text.style.ImageSpan.ALIGN_BASELINE), 0, 1, 0);
        s.setSpan(new android.text.style.ForegroundColorSpan(color), 0, s.length(), 0);
        return s;
    }
    static int barColor(int bars) { return bars >= 3 ? GREEN : bars == 2 ? ORANGE : RED; }

    /** The chips in one row, under it in a room the connection, and for some seconds, when one
     *  has joined, each other player's own (always in the quick panel); tap for what the colours mean. */
    static final class Bar extends LinearLayout {
        private final Indicators in;
        private final String[] keys = {"fps", "skin", "battery", "cpu", "gpu", "ram", "game", "thermal"};
        private final TextView[] values = new TextView[8];
        private final LinearLayout[] chips = new LinearLayout[8];
        private final Gauge[] gauges;
        private final LinearLayout row, net;
        private final LinearLayout[] crowd = new LinearLayout[2]; // four players in a line
        private final TextView[] people = new TextView[LanRoom.MAX - 1];
        private final String[] said = new String[LanRoom.MAX - 1];
        private final TextView jitter, loss, route, trouble;
        private TextView first; // the name over the FPS
        private String both = "";

        Bar(Context c, Indicators in) {
            super(c);
            this.in = in;
            gauges = new Gauge[] {in.fps, in.skin, in.battery, in.cpu, in.gpu, in.ram, in.game};
            String[] names = {"FPS", L.t("الجهاز", "Device"), L.t("البطارية", "Battery"), "CPU", "GPU", "RAM", L.t("اللعبة", "Game")};
            setOrientation(VERTICAL);
            setLayoutDirection(LAYOUT_DIRECTION_LTR); // numbers keep one order in both languages
            setGravity(Gravity.CENTER_HORIZONTAL);
            row = line(c, 0);
            net = line(c, 3);
            for (int i = 0; i <= gauges.length; ++i) {
                LinearLayout chip = new LinearLayout(c);
                chip.setOrientation(VERTICAL);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(5), dp(1), dp(5), dp(2));
                chip.setBackground(back(0x8c000000));
                TextView name = new TextView(c);
                name.setText(i < gauges.length ? names[i] : L.t("حراري", "Thermal"));
                name.setTextSize(8.5f);
                name.setTextColor(0xffdfe5ee);
                name.setTypeface(Typeface.DEFAULT_BOLD);
                TextView value = new TextView(c);
                value.setTextSize(13.5f);
                value.setTypeface(Typeface.DEFAULT_BOLD);
                value.setShadowLayer(3, 0, 1, 0xff000000);
                if (i == 0) first = name;
                chip.addView(name);
                chip.addView(value);
                add(row, chip);
                chips[i] = chip;
                values[i] = value;
            }
            jitter = small(c, net); loss = small(c, net); route = small(c, net); trouble = small(c, net);
            for (int i = 0; i < crowd.length; ++i) crowd[i] = line(c, 3);
            for (int i = 0; i < people.length; ++i) people[i] = small(c, crowd[i / 4]);
            setOnClickListener(v -> legend());
            refresh();
        }
        private LinearLayout line(Context c, float top) {
            LinearLayout l = new LinearLayout(c);
            l.setGravity(Gravity.CENTER);
            LayoutParams lp = new LayoutParams(-2, -2);
            lp.topMargin = dp(top);
            addView(l, lp);
            return l;
        }
        private void add(LinearLayout l, android.view.View v) {
            LayoutParams lp = new LayoutParams(-2, -2);
            lp.setMargins(dp(1.5f), 0, dp(1.5f), 0);
            l.addView(v, lp);
        }
        private GradientDrawable back(int color) {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(color);
            bg.setCornerRadius(dp(9));
            return bg;
        }
        private TextView small(Context c, LinearLayout in) {
            TextView t = new TextView(c);
            t.setTextSize(10.5f);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(dp(6), dp(1), dp(6), dp(2));
            t.setBackground(back(0x8c000000));
            add(in, t);
            return t;
        }
        private int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }
        private static void seen(android.view.View v, boolean on) { int to = on ? VISIBLE : GONE; if (v.getVisibility() != to) v.setVisibility(to); }
        private static void put(TextView t, String s, int color) {
            if (!s.contentEquals(t.getText())) t.setText(s);
            if (t.getCurrentTextColor() != color) t.setTextColor(color);
        }

        void refresh() {
            java.util.Set<String> on = in.chosen;
            Quality.Health h = in.health;
            boolean ping = h != null && on.contains("ping"), any = false;
            int ts = in.thermalStatus;
            for (int i = 0; i < keys.length; ++i) {
                boolean show = i == 0 ? on.contains("fps") || ping : on.contains(keys[i]) && (i < gauges.length || ts >= 1); // the last only when Android reports throttling
                seen(chips[i], show);
                any |= show;
                if (show && i > 0 && i < gauges.length) put(values[i], gauges[i].value, gauges[i].color());
            }
            if (on.contains("fps") || ping) together(on.contains("fps"), ping ? h : null);
            if (ts >= 1) {
                String[] word = {"", L.t("خفيف", "light"), L.t("متوسط", "moderate"), L.t("شديد", "severe"), L.t("حرج", "critical"), L.t("طارئ", "emergency"), L.t("إيقاف", "shutdown")};
                put(values[gauges.length], word[Math.min(ts, 6)], ts == 1 ? WHITE : ts == 2 ? ORANGE : RED);
            }
            seen(row, any);
            connection(on, h);
            people(in.crowd && on.contains("people") ? h : null);
        }

        /** FPS and ping in one chip, each in its own colour, the signal bars between them. */
        private void together(boolean fps, Quality.Health h) {
            Gauge f = in.fps, p = in.ping;
            int bars = h == null ? -1 : h.bars();
            String now = (fps ? f.value : "") + (h == null ? "" : (fps ? "  " : "") + (bars < 0 ? "" : "# ") + p.value), key = now + f.color() + p.color() + bars + fps;
            if (key.equals(both)) return;
            both = key;
            String name = h == null ? "FPS" : fps ? "FPS · PING" : "PING";
            if (!name.contentEquals(first.getText())) first.setText(name);
            android.text.SpannableString s = new android.text.SpannableString(now);
            if (fps) s.setSpan(new android.text.style.ForegroundColorSpan(f.color()), 0, f.value.length(), 0);
            if (h != null) {
                int at = now.length() - p.value.length();
                s.setSpan(new android.text.style.ForegroundColorSpan(p.color()), at, now.length(), 0);
                if (bars >= 0) s.setSpan(new android.text.style.ImageSpan(new Bars(bars, barColor(bars), dp(11)), android.text.style.ImageSpan.ALIGN_BASELINE), at - 2, at - 1, 0);
            }
            values[0].setText(s);
        }

        /** Name, signal bars and ping of each other player, in the colour of its bars. */
        private void people(Quality.Health h) {
            int n = h == null || h.lost() ? 0 : Math.min(people.length, h.ways.size());
            for (int i = 0; i < people.length; ++i) {
                seen(people[i], i < n);
                if (i >= n) continue;
                Quality.Way w = h.ways.get(i);
                int bars = w.bars();
                String key = w.name + w.text() + bars + relayed(h, w);
                if (key.equals(said[i])) continue;
                said[i] = key;
                people[i].setTextColor(WHITE);
                people[i].setText(android.text.TextUtils.concat(w.name + " ", way(h, w, dp(9))));
            }
            for (int i = 0; i < crowd.length; ++i) seen(crowd[i], n > i * 4);
        }

        private void connection(java.util.Set<String> on, Quality.Health h) {
            boolean others = h != null && h.players > 0;
            Quality.Trouble t = in.trouble;
            seen(jitter, others && on.contains("jitter"));
            seen(loss, others && !h.wifi && on.contains("loss"));
            seen(route, others && !h.wifi && on.contains("route"));
            seen(trouble, h != null && t.kind != Quality.Trouble.NONE && on.contains("trouble"));
            seen(net, jitter.getVisibility() == VISIBLE || loss.getVisibility() == VISIBLE || route.getVisibility() == VISIBLE || trouble.getVisibility() == VISIBLE);
            if (h == null) return;
            put(jitter, "JITTER " + in.jitter.value, in.jitter.color());
            put(loss, "LOSS " + in.loss.value, in.loss.color());
            put(route, h.near == 0 ? L.t("عبر الخدمة", "Relay") : h.near == h.players ? L.t("مباشر", "Direct") : L.t("مباشر", "Direct") + " " + h.near + "/" + h.players, h.near == h.players ? GREEN : WHITE);
            if (t.kind == Quality.Trouble.NONE) return;
            String what = t.kind == Quality.Trouble.GONE ? L.t("لا يوجد اتصال", "No connection") : t.kind == Quality.Trouble.LOSS ? L.t("بيانات مفقودة", "Data is getting lost")
                : t.kind == Quality.Trouble.JITTER ? L.t("اتصال غير مستقر", "Unstable connection") : L.t("بنق مرتفع", "High ping");
            put(trouble, "⚠ " + what + (t.who.isEmpty() ? "" : ": " + t.who), t.bad ? RED : ORANGE);
        }

        private void legend() {
            StringBuilder s = new StringBuilder();
            s.append(L.t("● أخضر: أقل من المستهدف، مريح\n● أبيض: طبيعي ومستقر\n● برتقالي: يقترب من الحد\n● أحمر: عند الحد أو تجاوزه\n● رمادي N/A: الحساس غير متاح على هذا الجهاز\n\n",
                "● Green: below the target, comfortable\n● White: normal and steady\n● Orange: nearing a limit\n● Red: at or past a limit\n● Grey N/A: this device has no readable sensor\n\n"));
            s.append(L.t("الحدود على هذا الجهاز (أبيض / برتقالي / أحمر):\n", "Limits on this device (white / orange / red):\n"));
            line(s, "FPS", in.fps.limits.isEmpty() ? "…" : in.fps.limits);
            if (in.health != null) {
                line(s, "PING", in.ping.limits);
                line(s, "JITTER", in.jitter.limits);
                line(s, "LOSS", in.loss.limits);
                s.append(L.t("البنق: زمن الوصول إلى أبعد لاعب والعودة. التذبذب: كم يتغير هذا الزمن. الفقد: نسبة ما لم يصل في آخر 20 ثانية.", "Ping: the time to the farthest player and back. Jitter: how much that time changes. Loss: the share that did not arrive in the last 20 seconds.")).append('\n');
            }
            line(s, L.t("الجهاز (حساس السطح)", "Device (surface sensor)"), in.skin.limits);
            line(s, L.t("البطارية", "Battery"), in.battery.limits);
            line(s, "CPU", in.cpu.limits);
            line(s, L.t("GPU (الرسوميات)", "GPU (graphics)"), in.gpu.limits);
            line(s, L.t("RAM (المستعمل من ذاكرة الجهاز)", "RAM (used of the device's memory)"), in.ram.limits);
            s.append(L.t("\nاللعبة: ذاكرة عملية اللعبة نفسها (RSS).\nالحرارة من حساسات النظام بأسمائها، والحدود من نقاط التقييد الحراري للجهاز نفسه (إلا البطارية: حدود الشحن المعتادة). يتغير اللون صعودًا فورًا، ونزولًا بعد هبوط واضح فقط.\nلإيقاف المؤشرات: صفحة «الرسوم والأداء».",
                "\nGame: the game process's own memory (RSS).\nTemperatures come from the system's sensors under their own names, and limits from this device's thermal trip points (except the battery: the usual charging limits). A colour rises at once and falls only after a clear drop.\nTo turn the indicators off: Graphics & Performance."));
            new Popup(getContext()).setTitle(L.t("معنى الألوان", "What the colours mean")).setMessage(s).setPositiveButton(L.t("حسنًا", "OK"), null).show();
        }
        private static void line(StringBuilder s, String name, String limits) {
            s.append("• ").append(name).append(": ").append(limits.isEmpty() ? L.t("لا حدود معروفة (يظهر أبيض)", "no known limits (shown white)") : limits).append('\n');
        }
    }
}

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
 *  memory, each a line of one card (Card) whose number is coloured by state:
 *  green = below the target, comfortable; white = normal; orange = nearing a limit; red = at or past a limit.
 *  - Only real readings: thermal zones of the kernel (/sys/class/thermal, under their own names), the battery's
 *    sensor (ACTION_BATTERY_CHANGED), Android's thermal status, ActivityManager.MemoryInfo, /proc/PID/status, the
 *    game's own "Frame stats" line. A sensor that cannot be read shows N/A, never a guess.
 *  - Limits come from the device where it has them: the trip points of the same thermal zones (where the kernel
 *    starts to slow the chip, and its severe point). Without trip points the number is shown white (no limit known).
 *  - Hysteresis: a colour goes up at once, and comes down only when the value is clearly below that limit
 *    (temperatures 1 °C, RAM 2 points, FPS 1.5), so small jitter does not make it flicker.
 *  - In a room the card also has the ping with signal bars and, if chosen, jitter, loss, direct or relay; what is wrong with the
 *    connection, if anything, stands by itself in the middle of the top (Quality.java).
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
        float part = -1; // how much of the line's bar is filled, 0 to 1 at the red limit; -1: no bar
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
    static float part(double v, double full) { return full > 0 && v > 0 ? (float) Math.min(1, v / full) : 0; }
    private void temp(Gauge g, double c) {
        if (Double.isNaN(c)) { g.known = false; g.value = "N/A"; g.part = 0; return; }
        g.update(c);
        g.part = part(c, g.up == null ? 100 : g.up[2]);
        g.value = String.format(Locale.US, "%.0f°C", c);
    }

    // ---- how busy the two chips are, and their clocks ----
    /** The game's share of all cores together, the GPU's busy time, 0 to 100; -1: cannot be read here. Clocks in MHz: the fastest core's now, the GPU's; 0: cannot be read. */
    volatile int cpuUse = -1, gpuUse = -1, cpuClock, gpuClock;
    private long ticksWas = -1, ticksAt;
    private int ticksOf;
    private static final String GPU = "/sys/class/kgsl/kgsl-3d0/", CPU = "/sys/devices/system/cpu/cpu";

    /** User and system time of a process in 1/100 s, from its /proc/PID/stat (its name may hold spaces and brackets); -1: not readable. */
    static long ticks(String stat) {
        try {
            String[] f = stat.substring(stat.lastIndexOf(')') + 2).split(" ");
            return Long.parseLong(f[11]) + Long.parseLong(f[12]);
        } catch (RuntimeException e) { return -1; }
    }
    /** KGSL's "busy total" of its last window; both are 0 while the GPU sleeps. */
    static int busy(String s) {
        try {
            String[] f = s.trim().split("\\s+");
            long b = Long.parseLong(f[0]), all = Long.parseLong(f[1]);
            return all <= 0 ? 0 : (int) Math.max(0, Math.min(100, Math.round(100.0 * b / all)));
        } catch (RuntimeException e) { return -1; }
    }
    private static long number(String path) {
        String s = read(path);
        try { return s == null ? 0 : Long.parseLong(s.split("\\s+")[0]); } catch (RuntimeException e) { return 0; }
    }
    private void load(int pid) {
        java.util.Set<String> on = chosen;
        if (on.contains("cpu") && on.contains("use")) {
            long now = System.nanoTime(), t = pid > 0 ? ticks(read("/proc/" + pid + "/stat")) : -1;
            if (t < 0 || pid != ticksOf || ticksWas < 0) cpuUse = -1;
            else if (now - ticksAt > 500000000L) cpuUse = (int) Math.max(0, Math.min(100, Math.round((t - ticksWas) * 1e9 / (now - ticksAt) / Runtime.getRuntime().availableProcessors())));
            ticksOf = pid; ticksWas = t; ticksAt = now;
        } else ticksWas = -1;
        if (on.contains("gpu") && on.contains("use")) {
            int b = busy(read(GPU + "gpubusy"));
            String s = b < 0 ? read(GPU + "gpu_busy_percentage") : null;
            gpuUse = s == null ? b : busy(s.replace("%", "").trim() + " 100");
        }
        if (on.contains("cpu") && on.contains("clock")) {
            long most = 0;
            for (int i = 0; i < Runtime.getRuntime().availableProcessors(); ++i) most = Math.max(most, number(CPU + i + "/cpufreq/scaling_cur_freq"));
            cpuClock = (int) (most / 1000);
        }
        if (on.contains("gpu") && on.contains("clock")) {
            long hz = number(GPU + "gpuclk");
            if (hz == 0) hz = number(GPU + "devfreq/cur_freq");
            gpuClock = (int) (hz > 0 ? hz / 1000000 : number(GPU + "clock_mhz"));
        }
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
                ram.part = part(used, 100);
                ram.value = String.format(Locale.US, "%.1f/%.0fG", (mi.totalMem - mi.availMem) / 1073741824.0, mi.totalMem / 1073741824.0);
            } else { ram.known = false; ram.value = "N/A"; }
            int pid = gm == null ? 0 : gm.pid();
            load(pid);
            String status = pid > 0 ? read("/proc/" + pid + "/status") : null;
            game.known = false; game.value = "N/A"; game.part = 0;
            if (status != null) for (String line : status.split("\n")) if (line.startsWith("VmRSS:")) {
                double gb = Long.parseLong(line.replaceAll("[^0-9]", "")) / 1048576.0;
                game.update(0);
                game.part = part(gb * 1073741824.0, mi.totalMem);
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

    /** Under the touch button: what is wrong with a room's connection and, for some seconds when one has joined, each
     *  other player's ping (always in the quick panel). */
    static final class Bar extends LinearLayout {
        private final Indicators in;
        private final LinearLayout net;
        private final LinearLayout[] crowd = new LinearLayout[2]; // four players in a line
        private final TextView[] people = new TextView[LanRoom.MAX - 1];
        private final String[] said = new String[LanRoom.MAX - 1];
        private final TextView trouble;

        Bar(Context c, Indicators in) {
            super(c);
            this.in = in;
            setOrientation(VERTICAL);
            setLayoutDirection(LAYOUT_DIRECTION_LTR); // numbers keep one order in both languages
            setGravity(Gravity.CENTER_HORIZONTAL);
            net = line(c, 0);
            trouble = small(c, net);
            for (int i = 0; i < crowd.length; ++i) crowd[i] = line(c, 3);
            for (int i = 0; i < people.length; ++i) people[i] = small(c, crowd[i / 4]);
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
            t.setBackground(back(0xd00b1a40));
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
            connection(on, h);
            people(in.crowd && on.contains("people") ? h : null);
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
            Quality.Trouble t = in.trouble;
            seen(trouble, h != null && t.kind != Quality.Trouble.NONE && on.contains("trouble"));
            seen(net, trouble.getVisibility() == VISIBLE);
            if (h == null) return;
            if (t.kind == Quality.Trouble.NONE) return;
            String what = t.kind == Quality.Trouble.GONE ? L.t("لا يوجد اتصال", "No connection") : t.kind == Quality.Trouble.LOSS ? L.t("بيانات مفقودة", "Data is getting lost")
                : t.kind == Quality.Trouble.JITTER ? L.t("اتصال غير مستقر", "Unstable connection") : L.t("بنق مرتفع", "High ping");
            put(trouble, "⚠ " + what + (t.who.isEmpty() ? "" : ": " + t.who), t.bad ? RED : ORANGE);
        }
    }

    /** The card of readings, as on a race game's screen: the frames per second large and golden, under them a line for each other reading
     *  with a bar that is full at its red limit; CPU and GPU have their use (the bar shows it), clock and temperature in columns. A tap says what the colours mean; a finger that moves takes it to another place. */
    static final class Card extends android.view.View {
        private static final class Row { String label, value, use, clock; int hue, color, bars; float part; } // use and clock: the two chips only, null: not chosen
        private static final String[] LINES = {"cpu", "gpu", "battery", "skin", "thermal", "ram", "game"};
        private static final int[] HUES = {0xff4db4ff, 0xffffb81f, 0xff7be36d, 0xffff8f5a, 0xffff8f5a, 0xffb79bff, 0xffff8fc7};
        private static final int ROOM = 0xff7fd6ff;
        private final Indicators in;
        private final java.util.function.Consumer<String> store;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.drawable.Drawable back;
        private final float dp;
        private List<Row> rows = new ArrayList<>();
        private boolean fps;
        private String shown = "";
        private float[] at; // its left top corner, in parts of the screen
        private final OnLayoutChangeListener again = (v, l, t, r, b, ol, ot, or, ob) -> place();

        Card(Context c, Indicators in, String at, java.util.function.Consumer<String> store) {
            super(c);
            this.in = in;
            this.store = store;
            this.at = at(at);
            dp = getResources().getDisplayMetrics().density * 1.12f;
            back = Look.glass(0xd01a3672, 0xd0091636, 12 * dp, Math.max(1, Math.round(1.6f * dp)), Look.EDGE);
            setLayoutDirection(LAYOUT_DIRECTION_LTR); // numbers keep one order in both languages
            refresh();
        }

        /** Where it was left; the first place is between the race's clock and the middle, where the game and the touch buttons have nothing. */
        static float[] at(String s) {
            try {
                String[] p = s.split(",");
                float x = Float.parseFloat(p[0]), y = Float.parseFloat(p[1]);
                if (p.length == 2 && x >= 0 && x <= 1 && y >= 0 && y <= 1) return new float[] {x, y};
            } catch (RuntimeException ignored) { }
            return new float[] {.205f, .015f};
        }

        private boolean off;
        /** Out of sight while the game is ended or being ended. */
        void off(boolean to) { off = to; shown = "?"; refresh(); }

        void refresh() {
            java.util.Set<String> on = in.chosen;
            Quality.Health h = in.health;
            List<Row> now = new ArrayList<>();
            fps = on.contains("fps");
            if (h != null && on.contains("ping")) row(now, "PING", in.ping, ROOM).bars = h.bars();
            if (h != null && h.players > 0) {
                if (on.contains("jitter")) row(now, "JITTER", in.jitter, ROOM);
                if (!h.wifi && on.contains("loss")) row(now, "LOSS", in.loss, ROOM);
                if (!h.wifi && on.contains("route")) {
                    Row r = row(now, "NET", in.ping, ROOM);
                    r.value = h.near == 0 ? L.t("عبر الخدمة", "Relay") : L.t("مباشر", "Direct") + (h.near == h.players ? "" : " " + h.near + "/" + h.players);
                    r.color = h.near == h.players ? GREEN : WHITE;
                }
            }
            Gauge[] gauges = {in.cpu, in.gpu, in.battery, in.skin, null, in.ram, in.game};
            for (int i = 0; i < LINES.length; ++i) if (on.contains(LINES[i])) {
                if (gauges[i] != null) { 
                    Row r = row(now, Readings.label(LINES[i]), gauges[i], HUES[i]);
                    r.part = gauges[i].part;
                    if (i > 1) continue;
                    int use = i == 0 ? in.cpuUse : in.gpuUse, clock = i == 0 ? in.cpuClock : in.gpuClock;
                    if (on.contains("use")) { r.use = use < 0 ? "N/A" : use + "%"; r.part = Math.max(0, use) / 100f; }
                    if (on.contains("clock")) r.clock = clock <= 0 ? "N/A" : clock + "MHz";
                    continue;
                }
                int t = in.thermalStatus;
                if (t < 0) continue;
                String[] word = {L.t("طبيعي", "normal"), L.t("خفيف", "light"), L.t("متوسط", "moderate"), L.t("شديد", "severe"), L.t("حرج", "critical"), L.t("طارئ", "emergency"), L.t("إيقاف", "shutdown")};
                Row r = row(now, Readings.label("thermal"), in.skin, HUES[i]);
                r.value = word[Math.min(t, 6)];
                r.color = t == 0 ? GREEN : t == 1 ? WHITE : t == 2 ? ORANGE : RED;
            }
            StringBuilder key = new StringBuilder(fps ? "FPS " + in.fps.value + in.fps.color() : "");
            StringBuilder say = new StringBuilder(fps ? "FPS " + in.fps.value : "");
            for (Row r : now) {
                key.append('|').append(r.label).append(r.use).append(r.clock).append(r.value).append(r.color).append(r.bars).append(Math.round(r.part * 100));
                say.append(", ").append(r.label).append(' ').append(r.use == null ? "" : r.use + " ").append(r.clock == null ? "" : r.clock + " ").append(r.value);
            }
            if (key.toString().equals(shown)) return;
            shown = key.toString();
            boolean grown = now.size() != rows.size();
            rows = now;
            setContentDescription(say);
            int to = !off && (fps || !rows.isEmpty()) ? VISIBLE : GONE;
            if (getVisibility() != to) setVisibility(to);
            if (grown || width() != getWidth() || height() != getHeight()) requestLayout();
            invalidate();
        }
        private static Row row(List<Row> to, String label, Gauge g, int hue) {
            Row r = new Row();
            r.label = label; r.value = g.value; r.hue = hue; r.color = g.color(); r.bars = -2; r.part = -1;
            to.add(r);
            return r;
        }

        private float text(String s, float size) {
            Typeface own = Look.letters(getContext(), s);
            paint.setTypeface(own == null ? Typeface.DEFAULT_BOLD : own);
            paint.setTextSize(size * dp);
            paint.setTextSkewX(Look.LATIN.equals(Look.font(s)) ? -.08f : 0);
            paint.setLetterSpacing(Look.LATIN.equals(Look.font(s)) ? .05f : 0);
            return paint.measureText(s);
        }
        private static final float PAD = 8, TOP = 33, LINE = 19.5f, SMALL = 13.5f, LARGE = 32, GAP = 5;
        private static final String USE = "100%", CLOCK = "4444MHz", HEAT = "100°C";
        private int width() {
            float w = 98 * dp;
            float columns = 0; // as wide as their longest numbers, so that they stand in line and the card keeps its size
            for (Row r : rows) if (r.use != null || r.clock != null)
                columns = Math.max(columns, text("GPU", SMALL) + 5 * dp + (r.use == null ? 0 : text(USE, SMALL) + GAP * dp) + (r.clock == null ? 0 : text(CLOCK, SMALL) + GAP * dp) + text(HEAT, SMALL) + 2 * PAD * dp);
            w = Math.max(w, columns);
            for (Row r : rows) if (r.use == null && r.clock == null) w = Math.max(w, text(r.label, SMALL) + text(r.value, SMALL) + (r.bars >= 0 ? 18 * dp : 0) + (2 * PAD + 10) * dp);
            return (int) Math.ceil(w / (6 * dp)) * Math.round(6 * dp); // in steps, so that it does not tremble with each number
        }
        private int height() { return Math.round(((fps ? TOP : 5) + rows.size() * LINE + 6) * dp); }
        @Override protected void onMeasure(int w, int h) { setMeasuredDimension(width(), height()); }

        @Override protected void onDraw(android.graphics.Canvas c) {
            int w = getWidth();
            back.setBounds(0, 0, w, getHeight());
            back.draw(c);
            float l = PAD * dp, r = w - PAD * dp, y = 5 * dp;
            if (fps) {
                Gauge g = in.fps;
                float wide = text(g.value, LARGE);
                paint.setShadowLayer(2 * dp, 0, 1.5f * dp, 0xcc000820);
                paint.setColor(!g.known ? NA_COLOR : g.level >= 2 ? g.color() : 0xffffd23d);
                c.drawText(g.value, l, 30.5f * dp, paint);
                text("FPS", 14);
                paint.setColor(WHITE);
                c.drawText("FPS", l + wide + 5 * dp, 30.5f * dp, paint);
                paint.clearShadowLayer();
                y = TOP * dp;
            }
            for (Row row : rows) {
                float base = y + 13 * dp;
                text(row.label, SMALL);
                paint.setColor(row.hue);
                c.drawText(row.label, l, base, paint);
                float wide = text(row.value, SMALL);
                paint.setColor(row.color);
                c.drawText(row.value, r - wide, base, paint);
                float end = r - text(HEAT, SMALL) - GAP * dp;
                paint.setColor(WHITE);
                if (row.clock != null) { c.drawText(row.clock, end - text(row.clock, SMALL), base, paint); end -= text(CLOCK, SMALL) + GAP * dp; }
                if (row.use != null) c.drawText(row.use, end - text(row.use, SMALL), base, paint);
                if (row.bars >= 0) {
                    Bars b = new Bars(row.bars, barColor(row.bars), Math.round(10 * dp));
                    c.save();
                    c.translate(r - wide - 17 * dp, base - 10 * dp);
                    b.draw(c);
                    c.restore();
                }
                if (row.part >= 0) {
                    float top = base + 3.6f * dp, thick = 2.4f * dp;
                    paint.setColor(0x40ffffff);
                    c.drawRoundRect(l, top, r, top + thick, thick, thick, paint);
                    paint.setColor(row.use == null && (row.color == ORANGE || row.color == RED) ? row.color : row.hue); // of the use, or of the heat
                    if (row.part > 0) c.drawRoundRect(l, top, l + Math.max(thick, (r - l) * row.part), top + thick, thick, thick, paint);
                }
                y += LINE * dp;
            }
        }

        // ---- its place ----
        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); ((android.view.View) getParent()).addOnLayoutChangeListener(again); addOnLayoutChangeListener(again); }
        @Override protected void onDetachedFromWindow() { ((android.view.View) getParent()).removeOnLayoutChangeListener(again); removeOnLayoutChangeListener(again); super.onDetachedFromWindow(); }
        private void place() {
            if (moving || !(getParent() instanceof android.view.View)) return;
            android.view.View p = (android.view.View) getParent();
            put(at[0] * p.getWidth(), at[1] * p.getHeight());
        }
        private void put(float x, float y) {
            android.view.View p = (android.view.View) getParent();
            setX(Math.max(0, Math.min(p.getWidth() - getWidth(), x)));
            setY(Math.max(0, Math.min(p.getHeight() - getHeight(), y)));
        }
        /** left, top, right, bottom on the screen. */
        float[] area() { return new float[] {getX(), getY(), getX() + getWidth(), getY() + getHeight()}; }

        private float fromX, fromY, startX, startY;
        private boolean moving;
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    fromX = e.getRawX(); fromY = e.getRawY(); startX = getX(); startY = getY();
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    float dx = e.getRawX() - fromX, dy = e.getRawY() - fromY;
                    if (!moving && Math.hypot(dx, dy) < 12 * dp) return true;
                    moving = true;
                    put(startX + dx, startY + dy);
                    return true;
                case android.view.MotionEvent.ACTION_UP: case android.view.MotionEvent.ACTION_CANCEL:
                    if (!moving) { if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) performClick(); return true; }
                    moving = false;
                    android.view.View p = (android.view.View) getParent();
                    at = new float[] {getX() / p.getWidth(), getY() / p.getHeight()};
                    store.accept(String.format(Locale.US, "%.4f,%.4f", at[0], at[1]));
                    return true;
            }
            return true;
        }
        @Override public boolean performClick() { super.performClick(); legend(); return true; }

        private void legend() {
            StringBuilder s = new StringBuilder();
            s.append(L.t("● أخضر: أقل من المستهدف، مريح\n● أبيض: طبيعي ومستقر\n● برتقالي: يقترب من الحد\n● أحمر: عند الحد أو تجاوزه\n● رمادي N/A: الحساس غير متاح على هذا الجهاز\n\n",
                "● Green: below the target, comfortable\n● White: normal and steady\n● Orange: nearing a limit\n● Red: at or past a limit\n● Grey N/A: this device has no readable sensor\n\n"));
            s.append(L.t("الحدود على هذا الجهاز (أبيض / برتقالي / أحمر):\n", "Limits on this device (white / orange / red):\n"));
            line(s, "FPS", in.fps.limits.isEmpty() ? "…" : in.fps.limits);
            s.append(L.t("عدد الإطارات الكبير ذهبي ما دامت السرعة جيدة.\n", "The large number of frames is golden while the speed is good.\n"));
            s.append(L.t("استهلاك CPU هو ما تستعمله اللعبة من كل الأنوية معًا، وتردده تردد أسرع نواة الآن.\n", "CPU usage is what the game uses of all cores together; its clock is the fastest core's now.\n"));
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

package dev.ctrnf.testapp;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Debug;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.view.PixelCopy;
import android.view.SurfaceView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Performance monitor (BB_PERF=1 in the game's mode words; off otherwise, and then nothing here runs).
 *  Every value comes from a real source, named in session_info.json ("sources"); a value whose source is not
 *  readable without root is written as N/A, never estimated.
 *  - Sampler thread, every BB_PERF_INTERVAL_MS (default 1000): CPU frequencies and governor (cpufreq sysfs),
 *    per-core use (/proc/stat, if readable), the game process and its threads (/proc/PID/stat, task/TID/stat),
 *    memory (/proc/PID/status, smaps_rollup, ActivityManager), thermal (PowerManager status and headroom,
 *    battery temperature, readable thermal zones under their raw names), GPU (readable KGSL files), and
 *    the frame times the game writes to frame_times.csv (BB_FRAME_LOG, one line per flip).
 *  - Game output lines ("Perf| " Vulkan counters from BB_PERF, "Frame stats", "Memory:", errors, device lost)
 *    are parsed on the output thread (string checks only) and written by the writer thread.
 *  - All files are written by one writer thread; nothing is written on the game's threads or the UI thread.
 *  Files: <external files>/perf/<date>-<name>/{performance,thermal,gpu_events,frame_times}.csv,
 *  vulkan_errors.log, session_info.json, summary.md, screenshots/. */
final class Monitor {
    private static final String NA = "N/A";
    final File dir, shots;
    final String name;
    private final Context context;
    private final long intervalMs, startMs = System.currentTimeMillis(), startNs = System.nanoTime();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(r -> new Thread(r, "perf-writer"));
    private final HandlerThread samplerThread = new HandlerThread("perf-sampler");
    private Handler sampler;
    private final Map<String, String> sources = new LinkedHashMap<>();
    private final Map<String, String> info = new LinkedHashMap<>();
    private PrintWriter perf, thermal, events, errors;
    private int pid;
    private volatile boolean ended;
    private volatile SurfaceView surface;

    // Latest values, read by the overlay (UI thread) and the summary: written by the sampler or the output thread.
    final Map<String, String> now = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile Map<String, String> lastPerfLine = new LinkedHashMap<>();

    // Session statistics.
    private final List<Float> frameMs = new ArrayList<>(); // every flip's frame time (sampler thread)
    private volatile float[] recentFrames = new float[0]; // the last FrameGraph.FRAMES of them, for the panel's graph
    private volatile long lastFramesNs;
    volatile int fpsLimit = 30;
    private final FrameGraph.Pauses pauses = new FrameGraph.Pauses();
    private volatile boolean paused;
    private long pausedNs;
    boolean paused() { return paused; }
    /** The app stops or continues the game (main thread). */
    void pause(boolean on, String why) {
        if (on) pausedNs = System.nanoTime(); else if (paused) pauses.add((System.nanoTime() - pausedNs) / 1e6f, System.nanoTime() / 1000000L);
        paused = on;
        event(on ? "paused" : "continued", why);
    }
    float[] recentFrames() { return recentFrames; }
    /** No new frame in the log for a while (loading, paused, stalled). The log comes in batches of about a second. */
    boolean stalled() { return paused || System.nanoTime() - lastFramesNs > (2500 + intervalMs) * 1000000L; }
    private long frameLogOffset;
    private String frameLogTail = "";
    private int cores;
    private final TreeMap<String, float[]> ranges = new TreeMap<>(); // name -> {min, max}
    private int deviceLost, scenes, errorLines, timeouts;
    private String scene = "start", firstLost = null;
    /** For comparing drivers (DriverRuns): Game puts the conditions in before start(); the numbers follow at the end. Those of the frames are of the
     *  longest scene only: loading and menus are not driving. */
    final Properties run = new Properties();
    private int sceneFrom, bestFrom, bestTo; // indexes into frameMs
    private double busySum, wattSum; private int busyCount, wattCount;
    private boolean charged;
    /** A new scene: the frames so far belong to the earlier one (synchronized on frameMs). */
    private void closeScene() {
        if (frameMs.size() - sceneFrom > bestTo - bestFrom) { bestFrom = sceneFrom; bestTo = frameMs.size(); }
        sceneFrom = frameMs.size();
    }
    private void writeRun(int code) {
        float[] f;
        synchronized (frameMs) {
            closeScene();
            f = new float[bestTo - bestFrom];
            for (int i = 0; i < f.length; ++i) f[i] = frameMs.get(bestFrom + i);
        }
        double[] n = DriverRuns.frames(f);
        double ms = 0;
        for (float x : f) ms += x;
        run.setProperty("started", info.getOrDefault("started", ""));
        run.setProperty("gpu", now.getOrDefault("gpu_line", ""));
        run.setProperty("seconds", fmt(ms / 1000));
        run.setProperty("code", String.valueOf(code));
        if (n != null) { run.setProperty("fps", fmt(n[0])); run.setProperty("low1", fmt(n[1])); run.setProperty("median_ms", fmt(n[2])); run.setProperty("p99_ms", fmt(n[3])); run.setProperty("worst_ms", fmt(n[4])); }
        if (busyCount > 0) run.setProperty("gpu_pct", fmt(busySum / busyCount));
        if (wattCount > 0) run.setProperty("watts", fmt(wattSum / wattCount));
        float[] skin = ranges.get("zone skin-msm-therm c"), battery = ranges.get("battery_c"), hot = skin != null ? skin : battery;
        if (hot != null) run.setProperty("max_c", fmt(hot[1]));
        run.setProperty("charging", charged ? "1" : "0");
        run.setProperty("lost", String.valueOf(Math.max(code == 23 ? 1 : 0, deviceLost > 0 ? 1 : 0)));
        run.setProperty("errors", String.valueOf(errorLines));
        final Properties copy = new Properties();
        copy.putAll(run);
        writer.execute(() -> { try { Mods.store(new File(dir, DriverRuns.FILE), copy); } catch (Exception ignored) { } });
    }
    private double fpsSum; private int fpsCount;
    private long lastShotMs;

    Monitor(Context c, String name, long intervalMs) throws Exception {
        context = c.getApplicationContext();
        this.name = name.replaceAll("[^A-Za-z0-9_.-]", "_");
        this.intervalMs = Math.max(200, intervalMs);
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date(startMs));
        dir = new File(new File(c.getExternalFilesDir(null), "perf"), stamp + "-" + this.name);
        shots = new File(dir, "screenshots");
        shots.mkdirs();
        perf = open("performance.csv");
        thermal = open("thermal.csv");
        events = open("gpu_events.csv");
        errors = open("vulkan_errors.log");
        events.println("t_s,frame,scene,kind,detail");
    }
    File frameLog() { return new File(dir, "frame_times.csv"); }
    private PrintWriter open(String file) throws Exception {
        return new PrintWriter(new java.io.BufferedWriter(new java.io.OutputStreamWriter(new FileOutputStream(new File(dir, file)), StandardCharsets.UTF_8)));
    }
    private double t() { return (System.nanoTime() - startNs) / 1e9; }

    // ---------------------------------------------------------------- start / end
    void start(int pid, String[] words) {
        this.pid = pid;
        info.put("name", name);
        info.put("started", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(new Date(startMs)));
        info.put("mode_words", String.join(" ", words));
        info.put("interval_ms", String.valueOf(intervalMs));
        info.put("device", Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")");
        info.put("android", Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")");
        if (Build.VERSION.SDK_INT >= 31) info.put("soc", Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL);
        cores = Runtime.getRuntime().availableProcessors();
        info.put("cpu_cores", String.valueOf(cores));
        StringBuilder max = new StringBuilder();
        for (int i = 0; i < cores; ++i) max.append(i == 0 ? "" : " ").append(read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq"));
        info.put("cpu_max_khz", max.toString());
        info.put("game_pid", String.valueOf(pid));
        info.put("render_setting", now.getOrDefault("render_setting", NA));
        probe();
        perf.println(header());
        thermal.println("t_s,thermal_status,headroom_10s," + String.join(",", thermalNames()) + ",battery_c");
        samplerThread.start();
        sampler = new Handler(samplerThread.getLooper());
        sampler.postDelayed(this::sample, intervalMs);
        writeInfo();
    }

    void finish(int code) {
        if (ended) return;
        ended = true;
        event("end", "exit code " + code);
        sampler.post(() -> {
            readFrames();
            writeSummary(code);
            synchronized (ranges) { writeRun(code); }
            writer.execute(() -> { perf.close(); thermal.close(); events.close(); errors.close(); });
            writer.shutdown();
            samplerThread.quitSafely();
        });
    }

    // ---------------------------------------------------------------- sources
    private static String read(String path) {
        try { return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.US_ASCII).trim(); }
        catch (Exception e) { return null; }
    }
    private final List<String> zoneNames = new ArrayList<>(), zonePaths = new ArrayList<>();
    private final String[] gpuFiles = {"gpubusy", "gpu_busy_percentage", "gpuclk", "devfreq/cur_freq", "clock_mhz", "max_gpuclk", "min_clock_mhz", "temp"};
    private final Map<String, String> gpuReadable = new LinkedHashMap<>();
    private boolean procStat;

    private void probe() {
        sources.put("cpu_freq", read("/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq") != null
            ? "direct: /sys/devices/system/cpu/cpuN/cpufreq/scaling_cur_freq (kHz, kernel's last set frequency)" : NA + ": cpufreq not readable");
        sources.put("cpu_governor", read("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor") != null ? "direct: scaling_governor" : NA);
        procStat = read("/proc/stat") != null;
        sources.put("cpu_core_use", procStat ? "direct: /proc/stat" : NA + ": /proc/stat not readable by apps (Android 8+)");
        sources.put("game_cpu", "direct: /proc/" + pid + "/stat and task/*/stat utime+stime (clock ticks, 100 Hz); % of one core");
        for (int i = 0; i < 200; ++i) {
            String base = "/sys/class/thermal/thermal_zone" + i;
            String type = read(base + "/type");
            if (type == null) { if (!new File(base).exists()) break; continue; }
            if (read(base + "/temp") == null) continue;
            zoneNames.add(type);
            zonePaths.add(base + "/temp");
        }
        sources.put("thermal_zones", zoneNames.isEmpty() ? NA + ": no readable /sys/class/thermal zone"
            : "direct: " + zoneNames.size() + " readable /sys/class/thermal zones, raw sensor names kept (identity not assumed)");
        sources.put("thermal_status", "direct: PowerManager.getCurrentThermalStatus() (0 none .. 6 shutdown)");
        sources.put("thermal_headroom", "direct: PowerManager.getThermalHeadroom(10 s forecast; 1.0 = throttling point; NaN if unsupported)");
        sources.put("battery_temp", "direct: ACTION_BATTERY_CHANGED EXTRA_TEMPERATURE (0.1 C)");
        for (String f : gpuFiles) if (read("/sys/class/kgsl/kgsl-3d0/" + f) != null) gpuReadable.put(f, "/sys/class/kgsl/kgsl-3d0/" + f);
        sources.put("temperature_groups", "direct: maxima over readable zones whose raw names start with cpu- / gpuss- and the zone skin-msm-therm (Qualcomm zone names; grouped by name only); kgsl_temp_c from /sys/class/kgsl/kgsl-3d0/temp (the GPU driver's own sensor file)");
        sources.put("gpu_kgsl", gpuReadable.isEmpty() ? NA + ": no readable /sys/class/kgsl/kgsl-3d0 file" : "direct: " + gpuReadable.keySet());
        sources.put("frame_times", "direct: game BB_FRAME_LOG, one line per flip (CPU-side flip-to-flip time; not GPU execution time)");
        sources.put("vulkan_counters", "direct: game BB_PERF dispatcher wrappers (calls recorded per second)");
        sources.put("gpu_time", NA + ": no GPU timestamp queries in this build (GPU execution time not measured)");
        sources.put("gpu_reset", NA + ": KGSL reset counts need kernel logs (no logcat/dmesg without root); device lost is counted from Vulkan results");
        sources.put("memory", "direct: /proc/" + pid + "/status VmRSS, smaps_rollup Pss, ActivityManager.MemoryInfo, game 'Memory:' line (VMA)");
    }
    private List<String> thermalNames() {
        List<String> out = new ArrayList<>();
        for (String n : zoneNames) out.add("tz_" + n.replaceAll("[^A-Za-z0-9_.-]", "_"));
        return out;
    }

    private String header() {
        StringBuilder h = new StringBuilder("t_s,frame,scene,fps,frame_ms_avg,frame_ms_max,frames,over_16ms,over_33ms,over_50ms,over_100ms");
        for (int i = 0; i < cores; ++i) h.append(",cpu").append(i).append("_mhz");
        h.append(",cpu_use_pct,game_cpu_pct,top_threads,gpu_mhz,gpu_busy_pct,rss_mb,pss_mb,sys_avail_mb,app_java_mb,app_native_mb,vulkan_mb");
        h.append(",draws,dispatches,render_passes,pipeline_binds,image_copies,blits,buffer_copies,buffer_image_copies,barriers,layout_transitions,submits,waits,wait_ms,timeouts_total,device_lost_total,thermal_status,battery_c,kgsl_temp_c,zones_cpu_max_c,zones_gpuss_max_c,zone_skin_c");
        return h.toString();
    }

    // ---------------------------------------------------------------- sampling (sampler thread)
    private long lastProcTicks = -1, lastSampleNs, lastBusy = -1, lastTotal = -1;
    private long[] lastStatIdle, lastStatAll;
    private final Map<Integer, Long> lastThreadTicks = new java.util.HashMap<>();
    private int sampleCount;

    private void sample() {
        if (ended) return;
        long nowNs = System.nanoTime();
        double dt = lastSampleNs == 0 ? intervalMs / 1000.0 : (nowNs - lastSampleNs) / 1e9;
        lastSampleNs = nowNs;
        ++sampleCount;
        StringBuilder row = new StringBuilder();
        String frame = now.getOrDefault("frame", NA);
        // Frames written since the last sample.
        List<Float> fresh = readFrames();
        int n = fresh.size(), o16 = 0, o33 = 0, o50 = 0, o100 = 0;
        double sum = 0, mx = 0;
        for (float f : fresh) { sum += f; mx = Math.max(mx, f); if (f > 16.67) ++o16; if (f > 33.34) ++o33; if (f > 50) ++o50; if (f > 100) ++o100; }
        // FPS over the frames written since the last sample: frames / their summed frame times. Not frames / wall
        // time: the frame log is written in batches (once a second), so a sample can see 0 or 2 seconds of frames.
        double rate = n > 0 && sum > 0 ? 1000.0 * n / sum : 0;
        String fps = n > 0 ? fmt(rate) : NA;
        if (n > 0) { fpsSum += rate; ++fpsCount; range("fps", (float) rate); }
        row.append(fmt(t())).append(',').append(frame).append(',').append(scene).append(',').append(fps).append(',')
           .append(n > 0 ? fmt(sum / n) : NA).append(',').append(n > 0 ? fmt(mx) : NA).append(',').append(n)
           .append(',').append(o16).append(',').append(o33).append(',').append(o50).append(',').append(o100);
        if (n > 0 || stalled()) { // a sample between two batches keeps the last reading on the panel
            now.put("fps", fps);
            now.put("frame_ms", n > 0 ? fmt(sum / n) : NA);
            now.put("frame_ms_max", n > 0 ? fmt(mx) : NA);
        }
        // CPU frequencies.
        StringBuilder freqs = new StringBuilder();
        for (int i = 0; i < cores; ++i) {
            String f = read("/sys/devices/system/cpu/cpu" + i + "/cpufreq/scaling_cur_freq");
            String mhz = f == null ? NA : String.valueOf(Long.parseLong(f) / 1000);
            row.append(',').append(mhz);
            if (f != null) range("cpu" + i + "_mhz", Long.parseLong(f) / 1000f);
            freqs.append(i == 0 ? "" : " ").append(mhz);
        }
        now.put("cpu_mhz", freqs.toString());
        if (sampleCount == 1) now.put("cpu_governor", String.valueOf(read("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor")));
        // Whole-CPU use from /proc/stat when readable.
        String cpuUse = NA;
        if (procStat) cpuUse = coreUse();
        row.append(',').append(cpuUse);
        now.put("cpu_use", cpuUse);
        // Game process and its busiest threads.
        String gameCpu = NA, top = NA;
        String st = read("/proc/" + pid + "/stat");
        if (st != null) {
            long ticks = ticks(st);
            if (lastProcTicks >= 0) { gameCpu = fmt((ticks - lastProcTicks) / (dt * 100.0) * 100.0); range("game_cpu_pct", (float) ((ticks - lastProcTicks) / dt)); }
            lastProcTicks = ticks;
            top = topThreads(dt);
        }
        row.append(',').append(gameCpu).append(',').append(top.replace(',', ';'));
        now.put("game_cpu", gameCpu);
        now.put("threads", top);
        // GPU.
        String gpuMhz = NA, busy = NA;
        if (gpuReadable.containsKey("gpuclk")) { String v = read(gpuReadable.get("gpuclk")); if (v != null) gpuMhz = String.valueOf(Long.parseLong(v.split("\\s+")[0]) / 1000000); }
        else if (gpuReadable.containsKey("devfreq/cur_freq")) { String v = read(gpuReadable.get("devfreq/cur_freq")); if (v != null) gpuMhz = String.valueOf(Long.parseLong(v.split("\\s+")[0]) / 1000000); }
        else if (gpuReadable.containsKey("clock_mhz")) gpuMhz = read(gpuReadable.get("clock_mhz"));
        if (gpuReadable.containsKey("gpubusy")) {
            String v = read(gpuReadable.get("gpubusy"));
            if (v != null) {
                String[] p = v.trim().split("\\s+");
                long b = Long.parseLong(p[0]), tot = Long.parseLong(p[1]);
                // gpubusy holds the busy and total counts of KGSL's last sampling window, not cumulative counts.
                if (tot > 0) busy = fmt(100.0 * b / tot);
            }
        } else if (gpuReadable.containsKey("gpu_busy_percentage")) busy = read(gpuReadable.get("gpu_busy_percentage")).replace("%", "").trim();
        if (!NA.equals(gpuMhz)) try { range("gpu_mhz", Float.parseFloat(gpuMhz)); } catch (Exception ignored) { }
        row.append(',').append(gpuMhz).append(',').append(busy);
        now.put("gpu_mhz", gpuMhz);
        now.put("gpu_busy", busy);
        if (!NA.equals(busy) && !paused) try { busySum += Double.parseDouble(busy); ++busyCount; } catch (NumberFormatException ignored) { }
        // Memory.
        String rss = NA, pss = NA;
        String status = read("/proc/" + pid + "/status");
        if (status != null) for (String l : status.split("\n")) if (l.startsWith("VmRSS:")) rss = String.valueOf(Long.parseLong(l.replaceAll("[^0-9]", "")) / 1024);
        if (sampleCount % 5 == 1) {
            String roll = read("/proc/" + pid + "/smaps_rollup");
            if (roll != null) for (String l : roll.split("\n")) if (l.startsWith("Pss:")) pss = String.valueOf(Long.parseLong(l.replaceAll("[^0-9]", "")) / 1024);
            if (!NA.equals(pss)) now.put("pss_mb", pss);
        } else pss = now.getOrDefault("pss_mb", NA);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        context.getSystemService(ActivityManager.class).getMemoryInfo(mi);
        Runtime rt = Runtime.getRuntime();
        long javaMb = (rt.totalMemory() - rt.freeMemory()) >> 20, nativeMb = Debug.getNativeHeapAllocatedSize() >> 20;
        if (!NA.equals(rss)) range("rss_mb", Float.parseFloat(rss));
        row.append(',').append(rss).append(',').append(pss).append(',').append(mi.availMem >> 20).append(',').append(javaMb).append(',').append(nativeMb)
           .append(',').append(now.getOrDefault("vulkan_mb", NA));
        now.put("rss_mb", rss);
        now.put("ram", (mi.totalMem - mi.availMem >> 20) + "/" + (mi.totalMem >> 20) + " MB");
        info.put("ram_total_mb", String.valueOf(mi.totalMem >> 20));
        // Vulkan counters of the last second (game's Perf| line).
        Map<String, String> p = lastPerfLine;
        for (String k : new String[] {"draws", "dispatches", "render_passes", "pipeline_binds", "image_copies", "blits", "buffer_copies", "buffer_image_copies", "barriers", "layout_transitions", "submits", "waits"})
            row.append(',').append(p.getOrDefault(k, NA));
        row.append(',').append(p.containsKey("wait_ns") ? fmt(Long.parseLong(p.get("wait_ns")) / 1e6) : NA);
        row.append(',').append(p.getOrDefault("timeouts_total", NA)).append(',').append(p.getOrDefault("device_lost_total", NA));
        // Thermal.
        PowerManager pm = context.getSystemService(PowerManager.class);
        int ts = pm.getCurrentThermalStatus();
        float head = pm.getThermalHeadroom(10);
        Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        String bat = battery == null ? NA : fmt(battery.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0);
        if (!NA.equals(bat)) range("battery_c", Float.parseFloat(bat));
        if (battery != null) { // the power leaves the battery only while nothing charges it
            boolean plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            charged |= plugged;
            long current = Math.abs((long) context.getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)), mv = battery.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
            if (current > 0 && current < 20000) current *= 1000; // some phones give mA where Android asks for uA
            if (!plugged && !paused && current > 0 && current < 20_000_000 && mv > 2500 && mv < 20000) { wattSum += current / 1e6 * mv / 1000; ++wattCount; }
        }
        StringBuilder tr = new StringBuilder(fmt(t())).append(',').append(ts).append(',').append(Float.isNaN(head) ? NA : fmt(head));
        float hottest = Float.NaN; String hottestName = NA;
        float cpuZones = Float.NaN, gpussZones = Float.NaN, skin = Float.NaN; // grouped by the raw zone names only
        for (int i = 0; i < zonePaths.size(); ++i) {
            String v = read(zonePaths.get(i));
            String c = NA;
            if (v != null) try {
                float milli = Float.parseFloat(v);
                float deg = Math.abs(milli) > 1000 ? milli / 1000f : milli; // most zones report millidegrees
                if (deg <= -273) throw new NumberFormatException("absolute zero: the zone reports no valid value");
                c = fmt(deg);
                range("tz_" + zoneNames.get(i), deg);
                if (deg < 150 && !FrameGraph.noTemperature(zoneNames.get(i)) && (Float.isNaN(hottest) || deg > hottest)) { hottest = deg; hottestName = zoneNames.get(i); }
                String zn = zoneNames.get(i);
                if (deg < 150 && zn.startsWith("cpu-") && (Float.isNaN(cpuZones) || deg > cpuZones)) cpuZones = deg;
                if (deg < 150 && zn.startsWith("gpuss-") && (Float.isNaN(gpussZones) || deg > gpussZones)) gpussZones = deg;
                if (zn.equals("skin-msm-therm")) skin = deg;
            } catch (NumberFormatException ignored) { }
            tr.append(',').append(c);
        }
        tr.append(',').append(bat);
        String kgslTemp = NA;
        if (gpuReadable.containsKey("temp")) {
            String v = read(gpuReadable.get("temp"));
            if (v != null) try { float k = Float.parseFloat(v.trim()); kgslTemp = fmt(Math.abs(k) > 1000 ? k / 1000f : k); range("kgsl_temp_c", Float.parseFloat(kgslTemp)); } catch (NumberFormatException ignored) { }
        }
        if (!Float.isNaN(cpuZones)) range("zones cpu-* max c", cpuZones);
        if (!Float.isNaN(gpussZones)) range("zones gpuss-* max c", gpussZones);
        if (!Float.isNaN(skin)) range("zone skin-msm-therm c", skin);
        row.append(',').append(ts).append(',').append(bat).append(',').append(kgslTemp).append(',').append(Float.isNaN(cpuZones) ? NA : fmt(cpuZones))
           .append(',').append(Float.isNaN(gpussZones) ? NA : fmt(gpussZones)).append(',').append(Float.isNaN(skin) ? NA : fmt(skin));
        now.put("kgsl_temp", kgslTemp);
        if (!run.containsKey("start_c") && (!Float.isNaN(skin) || !NA.equals(bat))) run.setProperty("start_c", Float.isNaN(skin) ? bat : fmt(skin));
        now.put("cpu_zones", Float.isNaN(cpuZones) ? NA : fmt(cpuZones));
        now.put("gpuss_zones", Float.isNaN(gpussZones) ? NA : fmt(gpussZones));
        now.put("skin", Float.isNaN(skin) ? NA : fmt(skin));
        now.put("thermal_status", String.valueOf(ts));
        now.put("headroom", Float.isNaN(head) ? NA : fmt(head));
        now.put("battery_c", bat);
        now.put("hottest", Float.isNaN(hottest) ? NA : fmt(hottest) + " C (" + hottestName + ")");
        range("thermal_status", ts);
        final String perfRow = row.toString(), thermalRow = tr.toString();
        writer.execute(() -> { perf.println(perfRow); thermal.println(thermalRow); if (sampleCount % 5 == 0) { perf.flush(); thermal.flush(); events.flush(); errors.flush(); } });
        // Screenshots: every 20 s, and on a sharp frame-rate drop (under half the session average, at most every 5 s).
        long wall = System.currentTimeMillis();
        boolean drop = n > 0 && fpsCount > 5 && rate < 0.5 * (fpsSum / fpsCount);
        if (wall - lastShotMs >= 20000 || (drop && wall - lastShotMs >= 5000)) shot(drop ? "fps-drop" : "interval");
        if (drop) event("fps_drop", fmt(rate) + " fps vs session average " + fmt(fpsSum / fpsCount));
        if (sampleCount % 30 == 0) writeSummary(-1);
        sampler.postDelayed(this::sample, intervalMs);
    }

    private String coreUse() {
        String s = read("/proc/stat");
        if (s == null) return NA;
        String[] lines = s.split("\n");
        long[] idle = new long[cores + 1], all = new long[cores + 1];
        int k = 0;
        for (String l : lines) {
            if (!l.startsWith("cpu") || k > cores) continue;
            String[] f = l.trim().split("\\s+");
            long a = 0;
            for (int i = 1; i < f.length; ++i) a += Long.parseLong(f[i]);
            idle[k] = Long.parseLong(f[4]) + (f.length > 5 ? Long.parseLong(f[5]) : 0);
            all[k] = a;
            ++k;
        }
        String out = NA;
        if (lastStatAll != null && all[0] > lastStatAll[0]) out = fmt(100.0 * (1 - (double) (idle[0] - lastStatIdle[0]) / (all[0] - lastStatAll[0])));
        lastStatIdle = idle; lastStatAll = all;
        return out;
    }
    private static long ticks(String stat) {
        String[] f = stat.substring(stat.lastIndexOf(')') + 2).split(" ");
        return Long.parseLong(f[11]) + Long.parseLong(f[12]); // utime, stime (fields 14, 15)
    }
    private String topThreads(double dt) {
        File[] tasks = new File("/proc/" + pid + "/task").listFiles();
        if (tasks == null) return NA;
        List<double[]> load = new ArrayList<>();
        Map<Integer, String> names = new java.util.HashMap<>();
        for (File task : tasks) {
            try {
                int tid = Integer.parseInt(task.getName());
                String st = read(task.getPath() + "/stat");
                if (st == null) continue;
                long tk = ticks(st);
                Long before = lastThreadTicks.put(tid, tk);
                if (before == null) continue;
                names.put(tid, st.substring(st.indexOf('(') + 1, st.lastIndexOf(')')));
                load.add(new double[] {tid, (tk - before) / dt});
            } catch (Exception ignored) { }
        }
        load.sort((a, b) -> Double.compare(b[1], a[1]));
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < Math.min(5, load.size()); ++i) {
            if (load.get(i)[1] < 1) break;
            String nm = names.get((int) load.get(i)[0]);
            s.append(i == 0 ? "" : " ").append(nm).append(':').append(Math.round(load.get(i)[1])).append('%');
            range("thread " + nm + " pct", (float) load.get(i)[1]);
        }
        return s.length() == 0 ? "-" : s.toString();
    }

    /** New lines of frame_times.csv since the last call: frame_ms is the second column. */
    private List<Float> readFrames() {
        List<Float> out = new ArrayList<>();
        File f = frameLog();
        if (!f.exists()) return out;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            long len = r.length();
            if (len <= frameLogOffset) return out;
            byte[] b = new byte[(int) Math.min(len - frameLogOffset, 4 << 20)];
            r.seek(frameLogOffset);
            r.readFully(b);
            frameLogOffset += b.length;
            String text = frameLogTail + new String(b, StandardCharsets.US_ASCII);
            int end = text.lastIndexOf('\n');
            frameLogTail = end < 0 ? text : text.substring(end + 1);
            if (end < 0) return out;
            for (String l : text.substring(0, end).split("\n")) {
                if (l.isEmpty() || l.startsWith("t_s")) continue;
                int a = l.indexOf(','), z = l.indexOf(',', a + 1);
                if (a < 0 || z < 0) continue;
                try { float ms = Float.parseFloat(l.substring(a + 1, z)); if (!pauses.covers(ms, System.nanoTime() / 1000000L)) out.add(ms); } catch (NumberFormatException ignored) { }
            }
        } catch (Exception ignored) { }
        synchronized (frameMs) {
            frameMs.addAll(out);
            if (!out.isEmpty()) {
                int count = Math.min(FrameGraph.FRAMES, frameMs.size());
                float[] snapshot = new float[count];
                for (int i = 0; i < count; ++i) snapshot[i] = frameMs.get(frameMs.size() - count + i);
                recentFrames = snapshot;
                lastFramesNs = System.nanoTime();
            }
        }
        return out;
    }

    private void range(String key, float v) {
        synchronized (ranges) {
            float[] r = ranges.get(key);
            if (r == null) ranges.put(key, new float[] {v, v});
            else { r[0] = Math.min(r[0], v); r[1] = Math.max(r[1], v); }
        }
    }
    private static String fmt(double v) { return String.format(Locale.US, "%.1f", v); }

    // ---------------------------------------------------------------- game output (output thread: cheap checks only)
    void feed(String s) {
        if (ended) return;
        if (s.startsWith("Perf| t=")) {
            Map<String, String> m = new LinkedHashMap<>();
            for (String kv : s.substring(6).split(" ")) { int e = kv.indexOf('='); if (e > 0) m.put(kv.substring(0, e), kv.substring(e + 1)); }
            String lost = m.get("device_lost_total"), old = lastPerfLine.get("device_lost_total");
            if (lost != null && old != null && !lost.equals(old)) event("device_lost", "Vulkan returned VK_ERROR_DEVICE_LOST (total " + lost + ")");
            String to = m.get("timeouts_total"), oldTo = lastPerfLine.get("timeouts_total");
            if (to != null && oldTo != null && !to.equals(oldTo)) event("wait_timeout", "fence/semaphore wait timed out (total " + to + ")");
            if (m.containsKey("frame")) now.put("frame", m.get("frame")); // game frames shown (BbStats::frame_number)
            lastPerfLine = m;
            final String line = s.substring(6);
            writer.execute(() -> events.println(fmt(t()) + "," + now.getOrDefault("frame", NA) + "," + scene + ",perf," + line));
        } else if (s.startsWith("Frame stats: ")) {
            now.put("frame_stats", s.substring(13));
            int d = s.indexOf(" draws/frame");
            if (d > 0) now.put("draws_frame", s.substring(s.lastIndexOf(' ', d - 1) + 1, d));
        } else if (s.startsWith("Memory: ")) {
            int v = s.indexOf("Vulkan memory ");
            if (v > 0) { String mb = s.substring(v + 14, s.indexOf(" MiB", v)); now.put("vulkan_mb", mb); try { range("vulkan_mb", Float.parseFloat(mb)); } catch (Exception ignored) { } }
        } else if (FrameGraph.renderSize(s) != null) {
            if (s.startsWith("FSR") || !now.containsKey("render_measured")) now.put("render_measured", FrameGraph.renderSize(s));
            event("render_size", s);
        } else if (s.startsWith("Frame pacing: ")) {
            now.put("pacing", s.substring(14));
        } else if (s.contains("level finished loading") || s.contains("Loading level") || s.startsWith("Scene: ")) {
            ++scenes;
            synchronized (frameMs) { closeScene(); }
            scene = "scene" + scenes;
            event("scene", s.length() > 160 ? s.substring(0, 160) : s);
            shot("scene");
        } else if (s.contains("DEVICE_LOST") || s.contains("Device lost") || s.contains("ErrorDeviceLost")) {
            ++deviceLost;
            if (firstLost == null) firstLost = fmt(t()) + " s, " + scene;
            event("device_lost_line", s.replace(',', ';'));
            error(s);
            shot("device-lost");
        } else if (s.contains("<Error>") || s.contains("<Critical>") || s.contains("VK_ERROR") || s.startsWith("Vulkan: ")) {
            error(s);
        } else if (s.startsWith("GPU: ") && s.contains("driver")) {
            now.put("gpu_line", s.substring(5)); // info is the sampler thread's; it copies this
        }
    }
    private void error(String s) {
        ++errorLines;
        writer.execute(() -> errors.println(fmt(t()) + " " + s));
    }
    void event(String kind, String detail) {
        writer.execute(() -> { events.println(fmt(t()) + "," + now.getOrDefault("frame", NA) + "," + scene + "," + kind + "," + detail.replace(',', ';')); events.flush(); });
    }

    // ---------------------------------------------------------------- screenshots (PixelCopy of the game's SurfaceView)
    void attach(SurfaceView view) { surface = view; }
    // The game's frames reach the screen on a child SurfaceControl layer (bbpresent: ASurfaceTransaction_setBuffer),
    // not through the SurfaceView's own buffer queue, so PixelCopy of the SurfaceView can have no data. Then the
    // screenshot is asked for in screenshots/requests.txt (t_s,reason), and tests/perf/adb-monitor.sh takes it with
    // adb screencap (an app cannot capture the screen without MediaProjection, which needs the user's consent).
    private volatile String copyFailure;
    private void request(String why, String failure) {
        if (copyFailure == null) { copyFailure = failure; event("screenshot_unavailable", failure + ": in-app capture off, requests go to screenshots/requests.txt for adb screencap"); }
        final String line = fmt(t()) + "," + why + "\n";
        writer.execute(() -> {
            try (FileOutputStream out = new FileOutputStream(new File(shots, "requests.txt"), true)) { out.write(line.getBytes()); }
            catch (Exception ignored) { }
        });
        event("screenshot_request", why);
    }
    void shot(String why) {
        SurfaceView v = surface;
        if (ended || sampler == null) return;
        lastShotMs = System.currentTimeMillis();
        if (copyFailure != null) { request(why, copyFailure); return; }
        if (v == null || v.getWidth() == 0) { request(why, "no SurfaceView attached"); return; }
        final String file = String.format(Locale.US, "%07.1f-%s.jpg", t(), why);
        try {
            Bitmap b = Bitmap.createBitmap(v.getWidth() / 2, v.getHeight() / 2, Bitmap.Config.ARGB_8888);
            PixelCopy.request(v, b, result -> {
                if (result != PixelCopy.SUCCESS) { b.recycle(); request(why, "PixelCopy result " + result); return; }
                writer.execute(() -> {
                    try (FileOutputStream out = new FileOutputStream(new File(shots, file))) { b.compress(Bitmap.CompressFormat.JPEG, 80, out); }
                    catch (Exception ignored) { }
                    b.recycle();
                });
                event("screenshot", "screenshots/" + file + " (" + why + ")");
            }, sampler);
        } catch (Exception e) { event("screenshot_failed", String.valueOf(e)); }
    }

    // ---------------------------------------------------------------- summary and info (sampler thread)
    private void writeInfo() {
        if (now.containsKey("gpu_line")) info.put("gpu", now.get("gpu_line"));
        StringBuilder j = new StringBuilder("{\n");
        for (Map.Entry<String, String> e : info.entrySet()) j.append("  \"").append(e.getKey()).append("\": \"").append(json(e.getValue())).append("\",\n");
        j.append("  \"sources\": {\n");
        int i = 0;
        for (Map.Entry<String, String> e : sources.entrySet()) j.append("    \"").append(e.getKey()).append("\": \"").append(json(e.getValue())).append(++i < sources.size() ? "\",\n" : "\"\n");
        j.append("  },\n  \"thermal_zone_names\": \"").append(json(String.join(" ", zoneNames))).append("\"\n}\n");
        final String text = j.toString();
        writer.execute(() -> write("session_info.json", text));
    }
    private static String json(String s) { return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " "); }
    private void write(String file, String text) {
        try { Files.write(new File(dir, file).toPath(), text.getBytes(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
    }

    private void writeSummary(int code) { synchronized (ranges) { writeSummaryLocked(code); } }
    private void writeSummaryLocked(int code) {
        float[] all;
        synchronized (frameMs) { all = new float[frameMs.size()]; for (int i = 0; i < all.length; ++i) all[i] = frameMs.get(i); }
        double seconds = t();
        StringBuilder s = new StringBuilder("# Performance session " + name + "\n\n");
        s.append("- Started: ").append(info.get("started")).append(", length ").append(fmt(seconds)).append(" s");
        s.append(code >= 0 ? ", ended with code " + code : " (still running when written)").append("\n");
        s.append("- Device: ").append(info.get("device")).append(", Android ").append(info.get("android")).append("\n");
        s.append("- GPU/driver (game log): ").append(now.getOrDefault("gpu_line", NA)).append("\n");
        s.append("- Mode words: `").append(info.get("mode_words")).append("`\n\n## Frames (frame_times.csv, flip to flip, CPU side)\n");
        if (all.length > 0) {
            double sum = 0; for (float f : all) sum += f;
            float[] sorted = all.clone(); Arrays.sort(sorted);
            int[] over = new int[4]; float[] lim = {16.67f, 33.34f, 50f, 100f};
            for (float f : all) for (int k = 0; k < 4; ++k) if (f > lim[k]) ++over[k];
            s.append("- Frames: ").append(all.length).append(", average ").append(fmt(1000.0 * all.length / sum)).append(" FPS, average frame time ").append(fmt(sum / all.length)).append(" ms\n");
            s.append("- 1% low: ").append(fmt(1000.0 / pct(sorted, 0.99))).append(" FPS (99th percentile frame time ").append(fmt(pct(sorted, 0.99))).append(" ms); 0.1% low: ")
             .append(fmt(1000.0 / pct(sorted, 0.999))).append(" FPS (").append(fmt(pct(sorted, 0.999))).append(" ms)\n");
            s.append("- Median frame ").append(fmt(pct(sorted, 0.5))).append(" ms, worst ").append(fmt(sorted[sorted.length - 1])).append(" ms\n");
            s.append("- Frames over 16.67 / 33.3 / 50 / 100 ms: ").append(over[0]).append(" / ").append(over[1]).append(" / ").append(over[2]).append(" / ").append(over[3]).append("\n");
        } else s.append("- No frame times (frame_times.csv empty or missing).\n");
        s.append("\n## Ranges over the session (min .. max)\n");
        for (Map.Entry<String, float[]> e : ranges.entrySet()) s.append("- ").append(e.getKey()).append(": ").append(fmt(e.getValue()[0])).append(" .. ").append(fmt(e.getValue()[1])).append("\n");
        Map<String, String> p = lastPerfLine;
        s.append("\n## GPU errors\n- Device lost (Vulkan results): ").append(p.getOrDefault("device_lost_total", NA))
         .append("; device-lost lines in the game log: ").append(deviceLost).append(firstLost != null ? " (first at " + firstLost + ")" : "").append("\n");
        s.append("- Fence/semaphore wait timeouts: ").append(p.getOrDefault("timeouts_total", NA)).append("; Vulkan error results: ").append(p.getOrDefault("vk_errors_total", NA))
         .append("; allocation failures: ").append(p.getOrDefault("alloc_failures_total", NA)).append("\n");
        s.append("- GPU resets: N/A (KGSL reset counts are not readable without root)\n- Error lines in vulkan_errors.log: ").append(errorLines).append("\n");
        s.append("- Images created with 4M pixels or more: ").append(p.getOrDefault("big_images_total", NA)).append(", largest ").append(p.getOrDefault("largest_image", NA)).append("\n");
        s.append("\n## Observations (rules over the measured data, not conclusions)\n");
        float[] ts = ranges.get("thermal_status");
        if (ts != null && ts[1] >= 2) s.append("- Thermal status reached ").append((int) ts[1]).append(" (2 = moderate, 3 = severe): throttling possible.\n");
        else if (ts != null) s.append("- Thermal status stayed at ").append((int) ts[1]).append(" or below (no throttling reported by the system).\n");
        float[] fr = ranges.get("fps");
        if (fr != null && fr[1] > 0 && fr[0] < 0.6 * fr[1]) s.append("- Per-second FPS ranged ").append(fmt(fr[0])).append(" .. ").append(fmt(fr[1])).append(": see fps_drop events in gpu_events.csv.\n");
        for (Map.Entry<String, float[]> e : ranges.entrySet())
            if (e.getKey().startsWith("thread ") && e.getValue()[1] >= 90) s.append("- Thread `").append(e.getKey().substring(7, e.getKey().length() - 4)).append("` reached ").append(fmt(e.getValue()[1])).append("% of a core: a possible CPU bottleneck.\n");
        s.append("\nFiles: performance.csv, thermal.csv, frame_times.csv, gpu_events.csv, vulkan_errors.log, session_info.json, screenshots/\n");
        final String text = s.toString();
        writer.execute(() -> write("summary.md", text));
        writeInfo();
    }
    private static float pct(float[] sorted, double q) { return sorted[Math.min(sorted.length - 1, (int) Math.floor(q * sorted.length))]; }
}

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
 *  - The presenter (PresentProbe): when each frame reached the app and when it was on the screen; and, only with
 *    BB_FLASH=1 and only during a race, small copies of the pictures for the flash detector (FlashDetector).
 *  - With BB_GPU_TIME=1 the renderer's own GPU timestamps ("GPU time| " lines); without them the GPU's time is N/A.
 *  - All files are written by one writer thread; nothing is written on the game's threads or the UI thread.
 *  Files: <external files>/perf/<date>-<name>/{performance,thermal,gpu_events,frame_times,presentation}.csv, gpu_time.csv, flashes.csv and flashes/ (if on),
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
    private PrintWriter perf, thermal, events, errors, shown, gpuTimes, flashFile;
    private int pid;
    private volatile boolean ended;
    private volatile SurfaceView surface;

    // Latest values, read by the overlay (UI thread) and the summary: written by the sampler or the output thread.
    final Map<String, String> now = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile Map<String, String> lastPerfLine = new LinkedHashMap<>();

    // Session statistics.
    private final List<Float> frameMs = new ArrayList<>(); // every flip's frame time (sampler thread)
    private final List<Float> recent = new ArrayList<>(); // the newest of them, with a mark for each pause (sampler thread)
    private volatile float[] recentFrames = new float[0]; // those of the last FrameGraph.WINDOW_MS, for the panel's graph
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
    /** For the graph: how long the game (not the app) has let nobody see a new frame; 0 while frames come or the app holds the game. */
    float waitMs() { return paused || !stalled() ? 0 : (System.nanoTime() - lastFramesNs) / 1e6f; }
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
        shown = open("presentation.csv");
        shown.println("frame,arrived_s,taken_s,on_screen_s,since_last_ms,delay_ms");
    }
    File frameLog() { return new File(dir, "frame_times.csv"); }
    private PrintWriter open(String file) throws Exception {
        return new PrintWriter(new java.io.BufferedWriter(new java.io.OutputStreamWriter(new FileOutputStream(new File(dir, file)), StandardCharsets.UTF_8)));
    }
    private double t() { return (System.nanoTime() - startNs) / 1e9; }

    // ---------------------------------------------------------------- start / end
    void start(int pid, String[] words) {
        this.pid = pid;
        List<String> asked = Arrays.asList(words);
        flash = asked.contains("BB_FLASH=1");
        gpuTime = asked.contains("BB_GPU_TIME=1");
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
        try {
            if (gpuTime) { gpuTimes = open("gpu_time.csv"); gpuTimes.println("frame,gpu_ms"); }
            if (flash) {
                flashFile = open("flashes.csv");
                flashFile.println("t_s,clock,picture,kind,confirmed,pictures_long,lasted_ms,parts,hud_pct,came_after_ms,frame_ms,gpu_wait_ms,tick_wait_ms,record_threads,pictures");
            }
        } catch (Exception e) { flash = gpuTime = false; }
        try { PresentProbe.on(PresentProbe.TIMES); probed = true; } catch (LinkageError e) { flash = false; }
        if (flash) { now.put("flashes", "0"); now.put("suspects", "0"); new Thread(this::watchPictures, "flash-detector").start(); }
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
            readShown();
            writeFlashes(true);
            if (probed) PresentProbe.on(0);
            writeSummary(code);
            synchronized (ranges) { writeRun(code); }
            writer.execute(() -> { for (PrintWriter w : new PrintWriter[] {perf, thermal, events, errors, shown, gpuTimes, flashFile}) if (w != null) w.close(); });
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
        sources.put("gpu_time", gpuTime ? "direct: the renderer's GPU timestamps before and after each submission (BB_GPU_TIME; work of two submissions at once counted once; a frame with an untimed submission is left out)"
            : NA + ": GPU timestamps are off (Settings: GPU time; BB_GPU_TIME=1); never estimated");
        sources.put("gpu_wait", "direct: frame log present_wait_ms (the presenter waits until the GPU has finished the frame) and tick_wait_ms (other waits for the GPU)");
        sources.put("cpu_time", "direct: frame log stage_a_cpu_ms, CPU time of the thread that turns the game's commands into Vulkan; not the game's own threads");
        sources.put("shader_compile", "direct: time inside vkCreateGraphicsPipelines and vkCreateComputePipelines, all threads (game BB_PERF); not the translation before it");
        sources.put("presentation", "direct: arrival at the app, SurfaceFlinger's latch time and the present fence's signal time of each frame (clock: seconds since this session's start)");
        sources.put("flashes", flash ? "direct: copies of 96x54 of the pictures the game showed, in races only (FlashDetector); frame times and waits never make an event" : NA + ": the detector is off (Settings: flash detection; BB_FLASH=1)");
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
        h.append(",gpu_ms_avg,gpu_ms_max,gpu_wait_ms_avg,gpu_wait_ms_max,cpu_ms_avg,cpu_ms_max,compiles,compile_ms,on_screen_every_ms,on_screen_max_ms,display_delay_ms,flashes,suspected");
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
        List<float[]> fresh2 = freshRows;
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
        // Reading it holds the lock on the game's memory map for 50 to 150 ms, and the game stands still for as long: with one every five
        // samples the recorder itself made a long frame every 5 seconds. Once in two minutes is enough for the memory's course.
        if (sampleCount % 120 == 1) {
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
        // The frame's costs: GPU timestamps, waits for the GPU, the command thread's CPU time, compiling, and what the screen showed.
        double[] gpu = takeGpu(), wait = new double[2], cpu = new double[2];
        for (float[] f : fresh2) { wait[0] += f[1] / fresh2.size(); wait[1] = Math.max(wait[1], f[1]); cpu[0] += f[3] / fresh2.size(); cpu[1] = Math.max(cpu[1], f[3]); }
        boolean some = !fresh2.isEmpty();
        String[] shownNow = readShown();
        String compiles = p.getOrDefault("pipelines", NA), compileMs = p.containsKey("pipeline_ns") ? fmt(Long.parseLong(p.get("pipeline_ns")) / 1e6) : NA;
        String[] cells = {gpu == null ? NA : fmt(gpu[0]), gpu == null ? NA : fmt(gpu[1]), some ? fmt(wait[0]) : NA, some ? fmt(wait[1]) : NA, some ? fmt(cpu[0]) : NA, some ? fmt(cpu[1]) : NA,
            compiles, compileMs, shownNow[0], shownNow[1], shownNow[2], now.getOrDefault("flashes", NA), now.getOrDefault("suspects", NA)};
        for (String c : cells) row.append(',').append(c);
        if (some || stalled()) { now.put("gpu_wait_ms", cells[2]); now.put("cpu_ms", cells[4]); now.put("gpu_ms", cells[0]); now.put("shown_ms", cells[8]); now.put("delay_ms", cells[10]); }
        now.put("compiles", compiles);
        now.put("compile_ms", compileMs);
        if (gpu != null) { range("gpu_ms per frame", (float) gpu[0]); range("gpu_ms per frame", (float) gpu[1]); }
        writeFlashes(false);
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
        writer.execute(() -> { perf.println(perfRow); thermal.println(thermalRow); if (sampleCount % 5 == 0) { perf.flush(); thermal.flush(); events.flush(); errors.flush(); shown.flush(); if (gpuTimes != null) gpuTimes.flush(); } });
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

    /** Of each new frame: frame_ms, present_wait_ms, tick_wait_ms, stage_a_cpu_ms (columns 2 to 5 of frame_times.csv). */
    private List<float[]> freshRows = new ArrayList<>();
    private final List<float[]> lastRows = new ArrayList<>(); // the newest, pauses too, for FrameMatch
    private int spikes;
    /** New lines of frame_times.csv since the last call: the frame times, without those that only held a pause of the app. */
    private List<Float> readFrames() {
        List<Float> out = new ArrayList<>();
        freshRows = new ArrayList<>();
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
                String[] c = l.split(",", 7);
                if (c.length < 6) continue;
                try {
                    float[] v = {Float.parseFloat(c[1]), Float.parseFloat(c[2]), Float.parseFloat(c[3]), Float.parseFloat(c[4])};
                    lastRows.add(v);
                    if (pauses.covers(v[0], System.nanoTime() / 1000000L)) { recent.add(FrameGraph.PAUSE); continue; }
                    out.add(v[0]);
                    recent.add(v[0]);
                    freshRows.add(v);
                    if (FrameGraph.level(v[0], FrameGraph.target(fpsLimit)) == FrameGraph.DROP) {
                        ++spikes;
                        event("frame_spike", fmt(v[0]) + " ms; waited for the GPU " + fmt(v[1]) + " ms; CPU " + fmt(v[3]) + " ms (a time, not a seen flash)");
                    }
                } catch (NumberFormatException ignored) { }
            }
            if (lastRows.size() > 900) lastRows.subList(0, lastRows.size() - 600).clear();
        } catch (Exception ignored) { }
        synchronized (frameMs) {
            frameMs.addAll(out);
            if (!out.isEmpty()) {
                float[] snapshot = FrameGraph.window(recent);
                if (recent.size() > 2 * snapshot.length + 100) recent.subList(0, recent.size() - snapshot.length).clear();
                recentFrames = snapshot;
                lastFramesNs = System.nanoTime();
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- the GPU's own time (output thread, read by the sampler)
    private volatile boolean flash, gpuTime;
    private boolean probed;
    private double gpuSum, gpuMax; private int gpuCount;
    private double gpuAll; private long gpuAllCount;
    /** {frame, ms} of each frame in a "GPU time| 812:12.31 813:12.40" line; what is not such a pair is left out. */
    static List<double[]> gpuTimes(String s) {
        List<double[]> out = new ArrayList<>();
        for (String w : s.substring(s.indexOf('|') + 1).trim().split("\\s+")) {
            int c = w.indexOf(':');
            try { if (c > 0) out.add(new double[] {Long.parseLong(w.substring(0, c)), Double.parseDouble(w.substring(c + 1))}); } catch (NumberFormatException ignored) { }
        }
        return out;
    }
    private void gpuLine(String s) { // "GPU time| FRAME:MS FRAME:MS ..."
        StringBuilder rows = new StringBuilder();
        synchronized (this) {
            for (double[] f : gpuTimes(s)) {
                gpuSum += f[1]; gpuMax = Math.max(gpuMax, f[1]); ++gpuCount; gpuAll += f[1]; ++gpuAllCount;
                rows.append(rows.length() == 0 ? "" : "\n").append((long) f[0]).append(',').append(fmt(f[1]));
            }
        }
        if (rows.length() > 0 && gpuTimes != null) writer.execute(() -> gpuTimes.println(rows));
    }
    /** The average and the longest since the last call, or null. */
    private synchronized double[] takeGpu() {
        double[] r = gpuCount == 0 ? null : new double[] {gpuSum / gpuCount, gpuMax};
        gpuSum = gpuMax = 0; gpuCount = 0;
        return r;
    }

    // ---------------------------------------------------------------- what the screen showed (sampler thread)
    private final long[] shownBuffer = new long[4 * 128];
    private long lastShownNs;
    private final List<long[]> arrivals = new ArrayList<>(); // {frame, arrived}, the newest
    private double delaySum, everyWorst; private long delayCount;
    /** New frames of the presenter: {time from one to the next on the screen, the longest, delay from arrival to the screen}, N/A if none. */
    private String[] readShown() {
        String[] none = {NA, NA, NA};
        if (!probed) return none;
        double every = 0, most = 0, delay = 0;
        int n = 0, d = 0, got;
        StringBuilder rows = new StringBuilder();
        while ((got = PresentProbe.times(shownBuffer)) > 0) for (int i = 0; i < got; ++i) {
            long frame = shownBuffer[4 * i], came = shownBuffer[4 * i + 1], taken = shownBuffer[4 * i + 2], on = shownBuffer[4 * i + 3];
            arrivals.add(new long[] {frame, came});
            String since = NA, late = NA;
            if (on > 0) {
                if (on > came) { delay += (on - came) / 1e6; ++d; late = fmt((on - came) / 1e6); }
                if (lastShownNs > 0 && on > lastShownNs) { double ms = (on - lastShownNs) / 1e6; every += ms; most = Math.max(most, ms); ++n; since = fmt(ms); }
                lastShownNs = Math.max(lastShownNs, on);
            }
            rows.append(rows.length() == 0 ? "" : "\n").append(frame).append(',').append(sec(came)).append(',').append(taken > 0 ? sec(taken) : NA).append(',').append(on > 0 ? sec(on) : NA).append(',').append(since).append(',').append(late);
        }
        if (arrivals.size() > 900) arrivals.subList(0, arrivals.size() - 600).clear();
        if (rows.length() > 0) writer.execute(() -> shown.println(rows));
        if (!paused) everyWorst = Math.max(everyWorst, most);
        delaySum += delay; delayCount += d;
        return new String[] {n > 0 ? fmt(every / n) : NA, n > 0 ? fmt(most) : NA, d > 0 ? fmt(delay / d) : NA};
    }
    private String sec(long ns) { return String.format(Locale.US, "%.4f", (ns - startNs) / 1e9); }

    // ---------------------------------------------------------------- flashes in the pictures (a thread of its own, only if asked for)
    private volatile boolean racing;
    void racing(boolean on) { racing = on; }
    private final List<FlashDetector.Event> flashesWaiting = new ArrayList<>(); // until the frame log has their frames
    private int flashNumber;
    private volatile long copied, missed;
    private double copyMs, lookMs; private long looked;
    private void watchPictures() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        FlashDetector eye = new FlashDetector(PresentProbe.W, PresentProbe.H, false);
        long[] meta = new long[5];
        long before = 0, beforeMissed = 0;
        boolean on = false;
        while (!ended) {
            boolean want = racing && !paused; // menus of the app, loading and the menus of the game are not looked at
            if (want != on) {
                PresentProbe.on(want ? PresentProbe.TIMES | PresentProbe.PICTURES : PresentProbe.TIMES);
                on = want;
                eye.reset();
                before = copied; beforeMissed = missed;
                if (!on) now.put("hud", NA);
                event("flash_detector", on ? "looking" : "resting");
            }
            if (!on) { android.os.SystemClock.sleep(200); continue; }
            byte[] px = new byte[PresentProbe.W * PresentProbe.H * 4];
            int got = PresentProbe.picture(px, meta, 300);
            if (got < 0 && ended) return;
            if (got < 0) { event("flash_detector", "no pictures from the presenter: off"); now.remove("flashes"); now.remove("hud"); flash = false; return; }
            if (got == 0) continue;
            long t0 = System.nanoTime();
            FlashDetector.Event e = eye.add(new FlashDetector.Picture(meta[1], meta[0], px));
            copied = before + meta[3]; missed = beforeMissed + meta[4];
            synchronized (flashesWaiting) { copyMs += meta[2] / 1e6; lookMs += (System.nanoTime() - t0) / 1e6; ++looked; }
            now.put("hud", eye.hudScore() < 0 ? NA : "" + eye.hudScore());
            if (e == null) continue;
            now.put("flashes", "" + eye.confirmed);
            now.put("suspects", "" + eye.suspected);
            event(e.confirmed ? "flash_confirmed" : "flash_suspected", e.kind + "; picture " + e.frame + "; " + e.frames + " pictures; " + fmt(e.lastedNs / 1e6) + " ms");
            synchronized (flashesWaiting) { flashesWaiting.add(e); }
        }
    }
    /** Writes the events whose frames the frame log has by now (its lines come up to two seconds late), with those frames' times. */
    private void writeFlashes(boolean all) {
        if (flashFile == null) return;
        List<FlashDetector.Event> due = new ArrayList<>();
        synchronized (flashesWaiting) {
            for (java.util.Iterator<FlashDetector.Event> i = flashesWaiting.iterator(); i.hasNext(); ) { FlashDetector.Event e = i.next(); if (all || System.nanoTime() - e.ns > 3500000000L) { due.add(e); i.remove(); } }
        }
        for (FlashDetector.Event e : due) {
            float[] log = logOf(e.frame);
            final int number = ++flashNumber;
            final String png = String.format(Locale.US, "flashes/%03d-%s-%s.png", number, e.confirmed ? "confirmed" : "suspected", e.kind);
            final String line = sec(e.ns) + "," + new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date(startMs + (e.ns - startNs) / 1000000)) + "," + e.frame + "," + e.kind + "," + (e.confirmed ? "yes" : "no")
                + "," + e.frames + "," + fmt(e.lastedNs / 1e6) + "," + e.parts + "," + e.hud + "," + (e.frame - e.before.frame == 1 ? fmt((e.ns - e.before.ns) / 1e6) : NA)
                + "," + (log == null ? NA + "," + NA + "," + NA : fmt(log[0]) + "," + fmt(log[1]) + "," + fmt(log[2])) + "," + now.getOrDefault("record_threads", NA) + "," + png;
            writer.execute(() -> { flashFile.println(line); flashFile.flush(); picture(png, e); });
        }
    }
    /** The frame log's line of a picture, or null when it cannot be told for sure. */
    private float[] logOf(long frame) {
        int at = -1;
        for (int i = 0; i < arrivals.size(); ++i) if (arrivals.get(i)[0] == frame) at = i;
        int from = Math.max(1, at - 100), to = Math.min(arrivals.size(), at + 60);
        if (at < 1 || to - from < 20) return null;
        float[] gaps = new float[to - from], log = new float[lastRows.size()];
        for (int i = from; i < to; ++i) {
            if (arrivals.get(i)[0] != arrivals.get(i - 1)[0] + 1) return null;
            gaps[i - from] = (arrivals.get(i)[1] - arrivals.get(i - 1)[1]) / 1e6f;
        }
        for (int i = 0; i < log.length; ++i) log[i] = lastRows.get(i)[0];
        int k = FrameMatch.find(gaps, log);
        return k < 0 ? null : lastRows.get(k + at - from);
    }
    /** The picture before, the worst during, and the one after, side by side. They stay on the phone. */
    private void picture(String file, FlashDetector.Event e) {
        int w = PresentProbe.W, h = PresentProbe.H;
        int[] c = new int[(3 * w + 4) * h];
        int k = 0;
        for (FlashDetector.Picture p : new FlashDetector.Picture[] {e.before, e.during, e.after}) {
            for (int i = 0; i < w * h; ++i) c[i / w * (3 * w + 4) + k + i % w] = 0xff000000 | (p.v[4 * i] & 255) << 16 | (p.v[4 * i + 1] & 255) << 8 | p.v[4 * i + 2] & 255;
            k += w + 2;
        }
        File f = new File(dir, file);
        f.getParentFile().mkdirs();
        Bitmap b = Bitmap.createBitmap(c, 3 * w + 4, h, Bitmap.Config.ARGB_8888), big = Bitmap.createScaledBitmap(b, 3 * (3 * w + 4), 3 * h, false);
        try (FileOutputStream out = new FileOutputStream(f)) { big.compress(Bitmap.CompressFormat.PNG, 100, out); } catch (Exception ignored) { }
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
        } else if (s.startsWith("GPU time|")) {
            gpuLine(s);
        } else if (s.startsWith("GPU: ") && s.contains(" Vulkan recording thread")) {
            now.put("record_threads", s.substring(5, s.indexOf(' ', 5)));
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
        if (!writer.isShutdown()) writer.execute(() -> { events.println(fmt(t()) + "," + now.getOrDefault("frame", NA) + "," + scene + "," + kind + "," + detail.replace(',', ';')); events.flush(); });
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
            s.append("- Frame time spikes (3 times the target or more): ").append(spikes).append("\n");
        } else s.append("- No frame times (frame_times.csv empty or missing).\n");
        synchronized (this) { s.append("- GPU execution time per frame (timestamps): ").append(gpuAllCount == 0 ? NA : fmt(gpuAll / gpuAllCount) + " ms over " + gpuAllCount + " frames").append("\n"); }
        s.append("- On the screen: ").append(delayCount == 0 ? NA : fmt(delaySum / delayCount) + " ms after arriving from the game; longest time from one frame to the next " + fmt(everyWorst) + " ms").append("\n");
        if (flashFile != null) synchronized (flashesWaiting) {
            s.append("- Visual flashes (races only): ").append(now.getOrDefault("flashes", NA)).append(" seen in the pictures, ").append(now.getOrDefault("suspects", NA)).append(" only suspected; pictures looked at: ")
             .append(copied).append(" of ").append(copied + missed).append(looked == 0 ? "" : "; per picture " + fmt(copyMs / looked) + " ms for the copy (GPU, low priority) and " + String.format(Locale.US, "%.2f", lookMs / looked) + " ms to look at it").append("\n");
        }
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
        s.append("\nFiles: performance.csv, presentation.csv, thermal.csv, frame_times.csv, gpu_events.csv, vulkan_errors.log, session_info.json, screenshots/\n");
        final String text = s.toString();
        writer.execute(() -> write("summary.md", text));
        writeInfo();
    }
    private static float pct(float[] sorted, double q) { return sorted[Math.min(sorted.length - 1, (int) Math.floor(q * sorted.length))]; }
}

package dev.ctrnf.testapp;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The loader as a child process: started, stopped while the app is away, and its output kept in game.log. One per
 *  app process; the activity may come and go. */
final class Game {
    private static final int SIGKILL = 9, SIGCONT = 18, SIGSTOP = 19, SHOWN = 400;
    private static final long LOG_LIMIT = 8 << 20;
    static Game current;

    final File pad, socket;
    private final ArrayDeque<String> tail = new ArrayDeque<>();
    private final PrintWriter log;
    private final Process process;
    private final int pid;
    private final Sound sound;
    private final Handler main = new Handler(Looper.getMainLooper());
    private long logged;
    private volatile boolean ended;
    private volatile boolean stopped;
    /** The app holds the game still (a menu, another app in front). */
    boolean paused() { return stopped; }
    private Runnable onEnd;
    private volatile String lastPad = "";
    /** The game's frame rate from its own "Frame stats" line (-1 before the first one): the indicators show it. */
    volatile float fps = -1;
    /** The frame limit this start runs with. */
    volatile int fpsLimit = 30;
    private volatile boolean spansPause;
    /** The game has drawn frames of its own (its first "Frame stats" line). Before that the picture is kept alive with
     *  black frames, 60 a second, which are no speed of the game's. */
    volatile boolean drawing;
    int pid() { return pid; }
    /** The performance monitor, only with BB_PERF=1 in the mode words (Monitor.java). */
    Monitor monitor;
    int code = -1;
    /** An added GPU driver in use (Drivers.java; null: the bundled one), and what became of it. */
    private Drivers.Driver driver;
    private final Context context;
    /** Serves the game folder's files when the game is read where the player keeps it (GameFolder). */
    private Broker broker;
    private long framesAtStart, runningMs;
    private boolean driverChecked;
    private volatile String gpuLine, vulkanLine;
    String driverNote;
    /** Where the game writes its saves (BB_PROGRESS_DIR, else the user folder): Exit Game waits until it is quiet. */
    File saves;

    /** How the folder was listed before this start (Launcher sets them; -1: not measured). */
    static volatile long folderIndexMs = -1, folderIndexEntries;
    /** "USA 01.21 → Europe 01.21" when the folder's files changed edition since it was added (Launcher), else null. */
    static volatile String folderIdentityChange;

    static File pad(Context c) { return new File(c.getFilesDir(), "pad"); }
    static File socket(Context c) { return new File(c.getFilesDir(), "p.sock"); } // short: sockaddr_un holds 108 bytes
    static File logFile(Context c) { return new File(c.getExternalFilesDir(null), "game.log"); }

    Game(Context c, String mode) throws Exception {
        context = c.getApplicationContext();
        File files = c.getFilesDir(), app0 = new File(files, "app0"), user = new File(files, "user"), home = new File(files, "home");
        app0.mkdirs(); user.mkdirs(); home.mkdirs();
        new File(home, ".local/share").mkdirs(); // the GPU library's default data folder (BB_DUMP_SHADERS creates its folder under it)
        pad = pad(c);
        socket = socket(c);
        Files.write(new File(app0, "mode.txt").toPath(), mode.getBytes("UTF-8"));
        File old = new File(logFile(c).getPath() + ".old"), file = logFile(c);
        if (file.exists()) file.renameTo(old);
        log = new PrintWriter(file, "UTF-8");
        File fifo = new File(files, "sound");
        sound = new Sound(fifo, this::line);
        String library = c.getApplicationInfo().nativeLibraryDir;
        // "game": the user's own copy in the app's external files folder (never in the APK): the game folder with the
        // 1.21 update merged (files/game/ or the one GameLocator found or the user chose), and the boot folder with what
        // OCTR's boot cache made of that executable (boot-TITLE/ or boot/).
        GameLocator.Result where = GameInfo.locate(c);
        File own = c.getExternalFilesDir(null);
        File boot = where.boot != null ? where.boot : new File(own, "boot"), gameDir = where.game != null ? where.game.dir : new File(own, "game");
        // For tests by adb: "game BB_NAME=value ..." adds those to the environment.
        final String[] words = mode.trim().split("\\s+");
        final boolean game = words[0].equals("game");
        ProcessBuilder b = game
            ? new ProcessBuilder(library + "/liboctr.so", new File(boot, "boot-linked.bin").getPath(),
                "--import-names", new File(boot, "import_names.txt").getPath(), "--content-profile", new File(boot, "content.bin").getPath(),
                "--app0", gameDir.getPath(), "--user", user.getPath(), "--timeout", "0")
            : new ProcessBuilder(library + "/liboctr.so", asset(c, files, "gfx.bin"), "--app0", app0.getPath(), "--user", user.getPath(),
                "--import-names", asset(c, files, "gfx-names.txt"), "--timeout", "0"); // no watchdog: a pause may be long
        Map<String, String> env = b.directory(files).redirectErrorStream(true).environment();
        env.clear();
        GameFolder.Reg folder = game ? GameFolder.get(c) : null;
        if (folder != null) { // the index was written just before (Launcher: GameFolder.index on a thread)
            if (!GameFolder.indexFor(c, folder)) { // a start that did not go through PLAY (adb), or an index of another folder
                long t0 = android.os.SystemClock.elapsedRealtime();
                folderIndexEntries = GameFolder.index(c, folder).size();
                folderIndexMs = android.os.SystemClock.elapsedRealtime() - t0;
            }
            broker = new Broker(c, folder.tree, GameFolder.docs(GameFolder.docsFile(c)), this);
            env.put("BB_APP0_BROKER", broker.name);
            env.put("BB_APP0_INDEX", GameFolder.indexFile(c).getPath());
        }
        env.put("PATH", "/system/bin");
        env.put("HOME", home.getPath());
        env.put("TMPDIR", c.getCacheDir().getPath());
        env.put("LD_LIBRARY_PATH", library);
        env.put("BB_GPU_USER_DIR", user.getPath());
        env.put("BB_PRESENT_SOCKET", socket.getPath());
        env.put("BB_AUDIO_FIFO", fifo.getPath());
        env.put("BB_PAD_FILE", pad.getPath());
        env.put("BB_PAD_QUIET", "1");
        env.put("BB_FRAME_STATS", "1");
        // Mesa Turnip, when the APK carries it (build.sh): the stock Adreno 750 driver loses the device in CTR
        // (analysis/TURNIP_DRIVER_TEST.md). "game BB_VULKAN_DRIVER=" (empty) goes back to the stock driver.
        File turnip = new File(library, "libvulkan_freedreno.so");
        if (turnip.exists()) env.put("BB_VULKAN_DRIVER", turnip.getPath());
        // An added driver chosen on the start screen (Drivers.java); mode words BB_VULKAN_DRIVER=... still win.
        String chosen = Drivers.active(c);
        if (!chosen.equals(Drivers.BUNDLED) && (driver = Drivers.get(c, chosen)) != null) env.put("BB_VULKAN_DRIVER", driver.lib.getPath());
        if (game) { // as run.py offline: base PS4, 60 Hz
            env.put("BB_GAME_PROFILE", "ctr"); env.put("BB_USER_NAME", "Player"); env.put("BB_LANGUAGE", "1");
            env.put("BB_NEO", "0"); env.put("BB_VBLANK_HZ", "60");
            String perfName = null; long perfMs = 1000;
            for (String w : words) {
                if (w.startsWith("BB_PERF=") && !w.equals("BB_PERF=0") && !w.equals("BB_PERF=")) perfName = perfName == null ? "session" : perfName;
                if (w.startsWith("BB_PERF_NAME=")) perfName = w.substring(13);
                if (w.startsWith("BB_PERF_INTERVAL_MS=")) perfMs = Long.parseLong(w.substring(20));
            }
            boolean perfOn = false;
            for (String w : words) perfOn |= w.startsWith("BB_PERF=") && !w.equals("BB_PERF=0") && !w.equals("BB_PERF=");
            if (perfOn) { // the frame log goes to the session folder unless the words name another file
                monitor = new Monitor(c, perfName, perfMs);
                env.put("BB_FRAME_LOG", monitor.frameLog().getPath());
            }
            // The user's mods and graphics settings (Mods.java; nothing with the defaults). "MODS=0" leaves them out.
            if (!java.util.Arrays.asList(words).contains("MODS=0")) {
                Mods.Plan plan = Mods.plan(c, this::line);
                env.putAll(plan.env);
                fpsLimit = plan.fpsLimit;
                if (monitor != null) { monitor.now.put("render_setting", plan.renderResolution + "p"); monitor.fpsLimit = plan.fpsLimit; }
                if (plan.patches != null) { b.command().add("--patches"); b.command().add(plan.patches.getPath()); }
            }
            for (int i = 1; i < words.length; ++i) {
                final int eq = words[i].indexOf('=');
                if (words[i].startsWith("BB_") && eq > 0) env.put(words[i].substring(0, eq), words[i].substring(eq + 1));
                // Tests by adb only: "BB_ENV_NAME=value" also sets NAME (the CPU emulator's FEX_* or the driver's TU_DEBUG).
                if (words[i].startsWith("BB_ENV_") && eq > 7) env.put(words[i].substring(7, eq), words[i].substring(eq + 1));
            }
            // Optional game patches (off unless asked): "PATCHES=name" passes boot/patches-name.bin, compiled on the PC by
            // OCTR's scripts/patches.py from the user's own executable (analysis/CTR_GAME_PATCHES_TEST.md).
            for (int i = 1; i < words.length; ++i) {
                if (!words[i].startsWith("PATCHES=")) continue;
                String name = words[i].substring(8);
                File blob = new File(boot, "patches-" + name + ".bin");
                if (!name.matches("[a-z0-9_-]+") || !blob.isFile()) throw new java.io.IOException("no patch file " + blob);
                b.command().add("--patches"); b.command().add(blob.getPath());
            }
        }
        if (driver != null && !driver.lib.getPath().equals(env.get("BB_VULKAN_DRIVER"))) driver = null; // the words chose another
        saves = env.containsKey("BB_PROGRESS_DIR") ? new File(env.get("BB_PROGRESS_DIR")) : user;
        for (String kind : new String[] {"CONFIG", "DATA", "CACHE"}) env.put("FEX_APP_" + kind + "_LOCATION", home.getPath() + "/");
        try {
            process = b.start();
        } catch (java.io.IOException e) {
            if (broker != null) broker.close();
            sound.stop();
            log.close();
            throw e;
        }
        Matcher m = Pattern.compile("pid=(\\d+)").matcher(process.toString()); // Process.pid() is newer than Android 11
        pid = m.find() ? Integer.parseInt(m.group(1)) : 0;
        if (monitor != null) { monitor.start(pid, words); line("A| performance monitor: " + monitor.dir.getPath()); }
        line("A| started, process " + pid + ", mode " + mode);
        if (folder != null && folderIdentityChange != null) { line("A| game folder now holds " + folderIdentityChange + " (read from its param.sfo)"); folderIdentityChange = null; }
        if (folder != null) line("A| game read in place from " + folder.where + " (" + (folderIndexMs >= 0 ? folderIndexEntries + " entries listed in " + folderIndexMs + " ms" : "listed") + ")");
        else line("A| game read from " + gameDir.getPath());
        line("A| GPU driver: " + (driver != null ? "added \"" + driver.name + "\" " + driver.version + " (" + driver.status + ")"
            : "bundled Turnip " + Drivers.bundledVersion(c)) + ", " + env.get("BB_VULKAN_DRIVER"));
        framesAtStart = ro.cobrabm.fexdroid.BbPresent.framesIfLoaded();
        if (driver != null) main.postDelayed(this::watchDriver, 5000);
        new Thread(this::read, "game-output").start();
    }

    private static String asset(Context c, File directory, String name) throws Exception {
        File to = new File(directory, name);
        try (InputStream in = c.getAssets().open(name)) { Files.copy(in, to.toPath(), StandardCopyOption.REPLACE_EXISTING); }
        return to.getPath();
    }

    /** A line for the log, from the loader or from the app itself ("A| ", "S| "). */
    void line(String s) {
        if (s.startsWith("P| ")) lastPad = s;
        if (s.startsWith("Frame stats: ")) { // "Frame stats: 30.0 FPS, ..."
            int e = s.indexOf(" FPS");
            drawing = true;
            if (spansPause) { spansPause = false; fps = -1; } // its few seconds hold the pause: not the game's speed
            else if (e > 13) try { fps = Float.parseFloat(s.substring(13, e)); } catch (NumberFormatException ignored) { }
        }
        if (s.startsWith("GPU: ") && s.contains("Vulkan 1.") && gpuLine == null) gpuLine = s.substring(5); // the device line
        if (s.startsWith("STOP: ") || s.startsWith("Vulkan: ") && (s.contains("cannot") || s.contains("rejected") || s.contains("exports none") || s.contains("no ")))
            vulkanLine = s;
        if (monitor != null) monitor.feed(s);
        synchronized (tail) {
            tail.add(s);
            if (tail.size() > SHOWN) tail.remove();
            if ((logged += s.length() + 1) > LOG_LIMIT) return;
            log.println(s);
            log.flush();
        }
    }

    private void read() {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            for (String s; (s = r.readLine()) != null; ) line(s);
        } catch (java.io.IOException e) { line("A| output: " + e); }
        int result = -1;
        try { result = process.waitFor(); } catch (InterruptedException ignored) { }
        sound.stop();
        if (broker != null) { line("A| game folder: " + broker.summary()); broker.close(); }
        line("A| ended with code " + result);
        if (monitor != null) monitor.finish(result);
        synchronized (tail) { log.close(); logged = LOG_LIMIT; }
        final int c = result;
        main.post(() -> {
            code = c; ended = true;
            if (driver != null && !driverChecked) driverFailed(vulkanLine != null ? vulkanLine : Drivers.ENDED + c);
            if (onEnd != null) onEnd.run();
        });
    }

    /** Every 5 s while an added driver is unproven: a picture means it works; 60 s of running without one (time
     *  stopped in the background not counted) means it does not, and the game is stopped. */
    private void watchDriver() {
        if (ended || driverChecked) return;
        if (ro.cobrabm.fexdroid.BbPresent.framesIfLoaded() > framesAtStart) {
            driverChecked = true;
            Drivers.mark(context, driver.id, "ok", null, gpuLine);
            line("A| GPU driver \"" + driver.name + "\" works: " + (gpuLine != null ? gpuLine : "frames arrive"));
            return;
        }
        if (!stopped) runningMs += 5000;
        if (runningMs >= 60000) {
            driverFailed(vulkanLine != null ? vulkanLine : Drivers.NO_PICTURE);
            kill();
            return;
        }
        main.postDelayed(this::watchDriver, 5000);
    }
    private void driverFailed(String why) {
        driverChecked = true;
        Drivers.mark(context, driver.id, "failed", why, gpuLine);
        try { Drivers.setActive(context, Drivers.BUNDLED); } catch (Exception ignored) { }
        driverNote = L.t("التعريف \"", "Driver \"") + driver.name + L.t("\" لم يعمل (", "\" did not work (") + Drivers.reason(why) + L.t("). عاد التطبيق إلى التعريف المدمج للتشغيل التالي.", "). The app went back to the bundled driver for the next start.");
        line("A| GPU driver \"" + driver.name + "\" failed: " + why + "; the next start uses the bundled driver");
    }

    /** The newest change in the save folder, in ms since 1970 (0: nothing there). */
    long lastSaveWrite() { return newest(saves, 0); }
    private static long newest(File f, int depth) {
        long t = f.lastModified();
        File[] in = depth < 6 ? f.listFiles() : null;
        if (in != null) for (File x : in) t = Math.max(t, newest(x, depth + 1));
        return t;
    }

    // ---- the activity, on the main thread ----
    void volume(float v) { sound.volume(v); }
    float volume() { return sound.volume(); }

    void whenEnded(Runnable r) { onEnd = r; if (ended && r != null) r.run(); }
    boolean running() { return !ended; }

    /** Stops or continues the whole program, sound first: what is still in the pipe is not played into the silence. */
    /** why: for the monitor's events and the game's log. */
    void pause(boolean on, String why) {
        if (ended || on == stopped) return;
        stopped = on;
        spansPause = true;
        fps = -1; // the speed before the pause is not the speed now
        if (monitor != null) monitor.pause(on, why);
        sound.pause(on);
        if (pid > 0) android.os.Process.sendSignal(pid, on ? SIGSTOP : SIGCONT);
        line((on ? "A| paused: " : "A| continued: ") + why);
    }
    void kill() {
        if (ended) return;
        line("A| killed by the app");
        if (pid > 0) android.os.Process.sendSignal(pid, SIGKILL); else process.destroyForcibly();
    }

    String meaning() {
        switch (code) {
            case 7: return L.t("انتهى البرنامج بشكل طبيعي", "The program ended normally");
            case 137: return L.t("أُنهيت العملية من الخارج", "The process was ended from outside");
            case 139: return L.t("توقف البرنامج بسبب خطأ ذاكرة", "The program stopped on a memory error");
            case 134: return L.t("أوقف البرنامج نفسه بسبب خطأ", "The program stopped itself on an error");
            default: return L.t("توقف البرنامج", "The program stopped");
        }
    }
    String shownLog() { synchronized (tail) { return String.join("\n", tail); } }

    /** How long a button takes from the app to the program and back as a line of output, 200 times (worker thread). */
    void measure(Controls controls) {
        long[] took = new long[200];
        int lost = 0;
        for (int i = 0; i < took.length; ++i) {
            String want = i % 2 == 0 ? "P| 16384 " : "P| 0 ";
            long from = SystemClock.elapsedRealtimeNanos();
            controls.put(i % 2 == 0 ? "cross\n" : "\n");
            while (!lastPad.startsWith(want) && SystemClock.elapsedRealtimeNanos() - from < 500_000_000L) java.util.concurrent.locks.LockSupport.parkNanos(200_000);
            if (!lastPad.startsWith(want)) ++lost;
            took[i] = SystemClock.elapsedRealtimeNanos() - from;
            android.os.SystemClock.sleep(20 + i * 7 % 17); // not in step with the frames
        }
        java.util.Arrays.sort(took);
        line("A| button to program and back: median " + took[100] / 100_000 / 10.0 + " ms, longest " + took[199] / 100_000 / 10.0 + " ms, lost " + lost + " of 200");
    }
}

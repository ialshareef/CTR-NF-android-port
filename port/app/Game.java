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
    private boolean stopped, ended;
    private Runnable onEnd;
    private volatile String lastPad = "";
    /** The performance monitor, only with BB_PERF=1 in the mode words (Monitor.java). */
    Monitor monitor;
    int code = -1;

    static File pad(Context c) { return new File(c.getFilesDir(), "pad"); }
    static File socket(Context c) { return new File(c.getFilesDir(), "p.sock"); } // short: sockaddr_un holds 108 bytes
    static File logFile(Context c) { return new File(c.getExternalFilesDir(null), "game.log"); }

    Game(Context c, String mode) throws Exception {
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
        // "game": the user's own copy, pushed to the app's external files folder (never in the APK): game/ is the game
        // folder with the 1.21 update merged, boot/ what OCTR's boot cache made of it on the PC.
        File own = c.getExternalFilesDir(null), boot = new File(own, "boot");
        // For tests by adb: "game BB_NAME=value ..." adds those to the environment.
        final String[] words = mode.trim().split("\\s+");
        final boolean game = words[0].equals("game");
        ProcessBuilder b = game
            ? new ProcessBuilder(library + "/liboctr.so", new File(boot, "boot-linked.bin").getPath(),
                "--import-names", new File(boot, "import_names.txt").getPath(), "--content-profile", new File(boot, "content.bin").getPath(),
                "--app0", new File(own, "game").getPath(), "--user", user.getPath(), "--timeout", "0")
            : new ProcessBuilder(library + "/liboctr.so", asset(c, files, "gfx.bin"), "--app0", app0.getPath(), "--user", user.getPath(),
                "--import-names", asset(c, files, "gfx-names.txt"), "--timeout", "0"); // no watchdog: a pause may be long
        Map<String, String> env = b.directory(files).redirectErrorStream(true).environment();
        env.clear();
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
            for (int i = 1; i < words.length; ++i) {
                final int eq = words[i].indexOf('=');
                if (words[i].startsWith("BB_") && eq > 0) env.put(words[i].substring(0, eq), words[i].substring(eq + 1));
            }
        }
        for (String kind : new String[] {"CONFIG", "DATA", "CACHE"}) env.put("FEX_APP_" + kind + "_LOCATION", home.getPath() + "/");
        try {
            process = b.start();
        } catch (java.io.IOException e) {
            sound.stop();
            log.close();
            throw e;
        }
        Matcher m = Pattern.compile("pid=(\\d+)").matcher(process.toString()); // Process.pid() is newer than Android 11
        pid = m.find() ? Integer.parseInt(m.group(1)) : 0;
        if (monitor != null) { monitor.start(pid, words); line("A| performance monitor: " + monitor.dir.getPath()); }
        line("A| started, process " + pid + ", mode " + mode);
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
        line("A| ended with code " + result);
        if (monitor != null) monitor.finish(result);
        synchronized (tail) { log.close(); logged = LOG_LIMIT; }
        final int c = result;
        main.post(() -> { code = c; ended = true; if (onEnd != null) onEnd.run(); });
    }

    // ---- the activity, on the main thread ----
    void whenEnded(Runnable r) { onEnd = r; if (ended && r != null) r.run(); }
    boolean running() { return !ended; }

    /** Stops or continues the whole program, sound first: what is still in the pipe is not played into the silence. */
    void pause(boolean on) {
        if (ended || on == stopped) return;
        stopped = on;
        sound.pause(on);
        if (pid > 0) android.os.Process.sendSignal(pid, on ? SIGSTOP : SIGCONT);
        line(on ? "A| paused" : "A| continued");
    }
    void kill() {
        if (ended) return;
        line("A| killed by the app");
        if (pid > 0) android.os.Process.sendSignal(pid, SIGKILL); else process.destroyForcibly();
    }

    String meaning() {
        switch (code) {
            case 7: return "انتهى البرنامج بشكل طبيعي";
            case 137: return "أُنهيت العملية من الخارج";
            case 139: return "توقف البرنامج بسبب خطأ ذاكرة";
            case 134: return "أوقف البرنامج نفسه بسبب خطأ";
            default: return "توقف البرنامج";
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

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
import java.util.Properties;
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
    /** Whether the player is racing, by the loader's word (runtime_race_state.c), told on the main thread at every change
     *  and once at the beginning. A loader that does not know never says it. */
    private volatile boolean racing;
    private volatile java.util.function.Consumer<Boolean> onRace;
    void whenRacing(java.util.function.Consumer<Boolean> r) { onRace = r; if (r != null) r.accept(racing && !ended); }
    private void race(boolean now) {
        racing = now;
        if (monitor != null) monitor.racing(now);
        main.post(() -> { if (onRace != null) onRace.accept(now && !ended); }); // each change, in its order: also a short pause must be heard
    }
    /** What is on the game's screen (Controls.PLAY, IN_MENU, SCENE, LOADING), by the loader's word too, told in the same way. It starts with loading;
     *  the loader takes that back ("play") for a program that it cannot look into. */
    private volatile int screen = Controls.LOADING;
    private volatile java.util.function.IntConsumer onScreen;
    void whenScreen(java.util.function.IntConsumer r) { onScreen = r; if (r != null) r.accept(ended ? Controls.PLAY : screen); }
    private void screen(String name) {
        int now = name.equals("menu") ? Controls.IN_MENU : name.equals("scene") ? Controls.SCENE : name.equals("loading") ? Controls.LOADING : Controls.PLAY;
        screen = now;
        main.post(() -> { if (onScreen != null) onScreen.accept(ended ? Controls.PLAY : now); });
    }
    /** The performance monitor, only with BB_PERF=1 in the mode words (Monitor.java). */
    Monitor monitor;
    int code = -1;
    /** The GPU driver of this start (Drivers.java; null: the words of a test chose another), and what became of it. */
    private String driver;
    private final Context context;
    /** Serves the game folder's files when the game is read where the player keeps it (GameFolder). */
    private Broker broker;
    private long framesAtStart, runningMs;
    private boolean driverChecked, driverLeft;
    private static final int GPU_LOST = 23; // the loader's code when Vulkan says the device is lost
    private volatile String gpuLine, vulkanLine;
    String driverNote;
    private java.util.List<String> modsApplied = new java.util.ArrayList<>();
    private final String mode;
    /** Where the game writes its saves (BB_PROGRESS_DIR, else the user folder): Exit Game waits until it is quiet. */
    File saves;

    /** How the folder was listed before this start (Launcher sets them; -1: not measured). */
    static volatile long folderIndexMs = -1, folderIndexEntries;
    /** "USA 01.21 → Europe 01.21" when the folder's files changed edition since it was added (Launcher), else null. */
    static volatile String folderIdentityChange;

    static File pad(Context c) { return new File(c.getFilesDir(), "pad"); }
    static File socket(Context c) { return new File(c.getFilesDir(), "p.sock"); } // short: sockaddr_un holds 108 bytes
    static File logFile(Context c) { return new File(c.getExternalFilesDir(null), "game.log"); }

    /** The friends and the room of an online start (null: another start). */
    Friends friends;

    /** Started for a Wi-Fi room (WifiSession): it is never stopped by the app, only silenced. */
    final boolean wifi;

    Game(Context c, String mode) throws Exception {
        wifi = WifiSession.plain(mode);
        WifiSession session = WifiSession.current;
        if (wifi && session == null) throw new java.io.IOException(L.t("انتهت الغرفة.", "The room is over."));
        Map<String, String> room = wifi ? session.env() : null;
        if (SaveBackup.busy.get()) throw new java.io.IOException(L.t("عملية حفظ أخرى جارية", "Another save operation is running"));
        context = c.getApplicationContext();
        this.mode = mode;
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
            broker = new Broker(c, folder.tree, GameFolder.docs(GameFolder.docsFile(c)), this::line);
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
        // The GPU driver: Mesa's Turnip from the APK, the phone's own (an empty name), or an added one, as chosen in the driver manager
        // (Drivers.java). The stock Adreno 750 driver loses the device in CTR (analysis/TURNIP_DRIVER_TEST.md). Mode words
        // BB_VULKAN_DRIVER=... still win: "game BB_VULKAN_DRIVER=" (empty) is the phone's own.
        DriverChoice drivers = Drivers.choice(c);
        String driverPath = "";
        for (String w : words) if (game && w.startsWith("BB_VULKAN_DRIVER=")) driverPath = null;
        if (driverPath != null) {
            driver = drivers.next(Drivers.bundledFits(c));
            if (drivers.fall != null) driverNote = Drivers.fallen(c, drivers.fall);
            if (driver.equals(Drivers.BUNDLED)) driverPath = Drivers.bundled(c).isFile() ? Drivers.bundled(c).getPath() : "";
            else if (!driver.equals(Drivers.SYSTEM)) driverPath = Drivers.get(c, driver).lib.getPath();
            env.put("BB_VULKAN_DRIVER", driverPath);
        }
        if (game) { // as run.py offline: base PS4, 60 Hz
            env.put("BB_GAME_PROFILE", "ctr"); env.put("BB_USER_NAME", PlayerName.of(Mods.load(Launcher.appState(c))));
            GameLanguage.Choice speaks = GameLanguage.get(Mods.load(Launcher.appState(c)), where.game == null ? "" : where.game.title);
            env.put("BB_LANGUAGE", String.valueOf(speaks.system));
            line("A| game language: " + speaks.code + " (" + speaks.system + ")");
            env.put("BB_NEO", "0"); env.put("BB_VBLANK_HZ", "60");
            // One Vulkan recording thread. With the renderer's own choice (2 on this phone) the HUD and the particles were
            // gone or scrambled for one picture now and then; with one, not once in 25 minutes (analysis/VISUAL_FLASH_STUDY.md).
            env.put("BB_VK_RECORD_THREADS", "1");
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
            // Tests by adb only: "ONLINEFILES=1" starts with the files that every online player has (OnlineStart made them just before):
            // no mods and the game's own 30 pictures a second, as in a room.
            OnlineStart.Made online = OnlineStart.asked(mode) ? OnlineStart.take() : null;
            if (OnlineStart.asked(mode) && (online == null || wifi)) throw new java.io.IOException("the online files are not ready");
            if (online != null) for (String l : online.log) line(l);
            Mods.Plan asked = new Mods.Plan();
            // The user's mods and graphics settings (Mods.java; nothing with the defaults). "MODS=0" leaves them out.
            if (!java.util.Arrays.asList(words).contains("MODS=0")) {
                Mods.room = wifi || online != null;
                Mods.Plan plan = asked = Mods.plan(c, this::line);
                env.putAll(plan.env);
                fpsLimit = plan.fpsLimit;
                modsApplied = plan.applied;
                loading.brought.putAll(plan.brought);
                if (monitor != null) { monitor.now.put("render_setting", plan.renderResolution + "p"); monitor.fpsLimit = plan.fpsLimit; }
                File patches = wifi ? session.patches(plan.patches) : plan.patches;
                if (online != null) {
                    File both = new File(c.getCacheDir(), "online-patches.bin");
                    Mods.joinCode(plan.patches, online.files.code, both);
                    patches = both;
                    env.putAll(online.server);
                    env.putAll(online.files.env);
                }
                if (patches != null) { b.command().add("--patches"); b.command().add(patches.getPath()); }
            }
            else if (online != null) throw new java.io.IOException("online files need the graphics settings");
            for (int i = 1; i < words.length; ++i) {
                final int eq = words[i].indexOf('=');
                if (words[i].startsWith("BB_") && eq > 0) env.put(words[i].substring(0, eq), words[i].substring(eq + 1));
                // Tests by adb only: "BB_ENV_NAME=value" also sets NAME (the CPU emulator's FEX_* or the driver's TU_DEBUG).
                if (words[i].startsWith("BB_ENV_") && eq > 7) env.put(words[i].substring(7, eq), words[i].substring(eq + 1));
            }
            // Tests by adb only: "LAYER=1" starts OCTR's own online layer beside the game (port/patches/0023). Never in a room, and with
            // no server but one on this phone itself (RyuNet.allowed): what is not allowed stops the start here.
            if (java.util.Arrays.asList(words).contains("LAYER=1")) {
                String server = env.get("BB_ONLINE_SERVER");
                if (wifi || env.containsKey("BB_ONLINE_LAYER") || server != null && !RyuNet.allowed(server)) throw new java.io.IOException("the online layer is not open yet");
                boolean changed = false; // a test's own patches are not looked at
                for (String w : words) changed |= w.startsWith("PATCHES=") || w.startsWith("BB_ARCHIVE_PATCHES=") || w.startsWith("BB_MOD_FILE_MAP=") || w.startsWith("BB_CONFIG=");
                changed |= online != null && !OnlineContent.CLEAN.equals(online.files.env.get("BB_ONLINE_CONTENT")); // what the scripts said of their files
                env.put("BB_ONLINE_CONTENT", changed ? OnlineContent.MODIFIED : Mods.content(c, asked, this::line));
                env.put("BB_ONLINE_LAYER", asset(c, files, "online_layer.so"));
                if (online != null && env.containsKey("BB_ONLINE_KEYHASH")) { // signed in: the friends in the quick panel
                    friends = new Friends(new File(files, "friends"));
                    friends.clear();
                    env.put("BB_ONLINE_PANEL", friends.dir.getPath());
                    Properties chosen = Mods.load(Launcher.appState(c));
                    env.put("BB_PANEL_HIDDEN", chosen.getProperty(QuickPanel.HIDDEN, "0"));
                    env.put("BB_PANEL_CLOSED", chosen.getProperty(QuickPanel.CLOSED, "0"));
                }
                if (!env.containsKey("BB_MEMORY_EXTRA_MB")) env.put("BB_MEMORY_EXTRA_MB", "0"); // the PC's 3200 MB more: not tried on a phone
            } else env.remove("BB_ONLINE_LAYER");
            if (online != null && env.containsKey("BB_ONLINE_SERVER") && !RyuNet.allowed(env.get("BB_ONLINE_SERVER"))) throw new java.io.IOException("no server is open yet");
            if (wifi) env.putAll(room); // last: nothing leads out of the room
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
        if (game && driver != null && where.game != null) try { // each driver has a shader cache of its own: the library clears one that is not its own
            String was = DriverCache.now(user, where.game.title);
            if (DriverCache.use(user, where.game.title, driver, drivers.status(driver).equals("ok") ? driver : Drivers.BUNDLED)) // (no note yet: the cache of an earlier version of the app)
                line("A| shader cache: " + was + " set aside, " + driver + " in place");
        } catch (java.io.IOException e) { line("A| shader cache: " + e); }
        saves = env.containsKey("BB_PROGRESS_DIR") ? new File(env.get("BB_PROGRESS_DIR")) : user;
        for (String kind : new String[] {"CONFIG", "DATA", "CACHE"}) env.put("FEX_APP_" + kind + "_LOCATION", home.getPath() + "/");
        SaveBackup.recoverAll(saves); // a restore cut short: else the game would begin a new save
        if (driver != null) drivers.trying(driver);
        try {
            process = b.start();
        } catch (java.io.IOException e) {
            if (driver != null) drivers.ended(false); // the game's process could not be made: that says nothing about the driver
            if (broker != null) broker.close();
            sound.stop();
            log.close();
            throw e;
        }
        Matcher m = Pattern.compile("pid=(\\d+)").matcher(process.toString()); // Process.pid() is newer than Android 11
        pid = m.find() ? Integer.parseInt(m.group(1)) : 0;
        if (monitor != null) { runInfo(c, where, env); monitor.start(pid, words); line("A| performance monitor: " + monitor.dir.getPath()); }
        line("A| started, process " + pid + ", mode " + mode);
        if (folder != null && folderIdentityChange != null) { line("A| game folder now holds " + folderIdentityChange + " (read from its param.sfo)"); folderIdentityChange = null; }
        if (folder != null) line("A| game read in place from the chosen folder (" + (folderIndexMs >= 0 ? folderIndexEntries + " entries listed in " + folderIndexMs + " ms" : "listed") + ")");
        else line("A| game read from " + gameDir.getPath());
        if (drivers.fall != null) line("A| GPU driver \"" + drivers.fall.from + "\" failed: " + drivers.fall.why);
        line("A| GPU driver: " + (driver != null ? Drivers.plain(c, driver) : "chosen by the words of this start") + ", " + env.get("BB_VULKAN_DRIVER"));
        framesAtStart = ro.cobrabm.fexdroid.BbPresent.framesIfLoaded();
        main.postDelayed(this::watchLoading, 10_000);
        if (driver != null) main.postDelayed(this::watchDriver, 5000);
        new Thread(this::read, "game-output").start();
    }

    /** The conditions of this start, for comparing drivers (DriverRuns). */
    private void runInfo(Context c, GameLocator.Result where, Map<String, String> env) {
        Properties r = monitor.run;
        String id = driver != null ? driver : "words";
        r.setProperty("driver", id);
        r.setProperty("driver_name", driver != null ? Drivers.plain(c, driver) : String.valueOf(env.get("BB_VULKAN_DRIVER")));
        r.setProperty("edition", where.game == null ? "" : where.game.title);
        r.setProperty("resolution", monitor.now.getOrDefault("render_setting", ""));
        r.setProperty("limit", String.valueOf(fpsLimit));
        r.setProperty("pacing", mode.contains("BB_PRESENT_PACING=0") ? "0" : "1");
        r.setProperty("mods", String.join(" ", modsApplied));
        r.setProperty("power_save", c.getSystemService(android.os.PowerManager.class).isPowerSaveMode() ? "1" : "0");
    }

    private static String asset(Context c, File directory, String name) throws Exception {
        File to = new File(directory, name);
        try (InputStream in = c.getAssets().open(name)) { Files.copy(in, to.toPath(), StandardCopyOption.REPLACE_EXISTING); }
        return to.getPath();
    }

    /** What the game says of the levels it loads: a load that cannot end is told to the player (whenStuck). */
    private final LoadWatch loading = new LoadWatch();
    private java.util.function.Consumer<LoadWatch.Failure> onStuck;
    void whenStuck(java.util.function.Consumer<LoadWatch.Failure> r) { onStuck = r; }
    private void stuck(LoadWatch.Failure f) {
        if (f == null) return;
        line("A| loading " + f.level + " cannot finish: part '" + f.chunk + "' failed" + (f.file.isEmpty() ? "" : ", it needs " + f.file) + (f.mod.isEmpty() ? "" : " (mod " + f.mod + ")"));
        main.post(() -> { if (!ended && onStuck != null) onStuck.accept(f); });
    }
    private void watchLoading() {
        if (ended) return;
        stuck(loading.due(SystemClock.elapsedRealtime()));
        String note = loading.note(SystemClock.elapsedRealtime());
        if (note != null) line("A| " + note);
        main.postDelayed(this::watchLoading, 10_000);
    }

    private static final String RACE = "Race state: ", SCREEN = "Screen: ";
    /** A line for the log, from the loader or from the app itself ("A| ", "S| "). */
    void line(String s) {
        if (s.startsWith("P| ")) lastPad = s;
        if (s.startsWith(RACE)) race(s.equals(RACE + "racing"));
        if (s.startsWith(SCREEN)) screen(s.substring(SCREEN.length()));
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
        stuck(loading.line(s, SystemClock.elapsedRealtime()));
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
            if (onRace != null) onRace.accept(false);
            if (driver != null && !driverLeft) {
                if (!driverChecked && ro.cobrabm.fexdroid.BbPresent.framesIfLoaded() > framesAtStart) driverWorks();
                if (!driverChecked) driverFailed(vulkanLine != null ? vulkanLine : Drivers.ENDED + c);
                else if (c == GPU_LOST) driverFell(Drivers.choice(context).lost(driver, Drivers.bundledFits(context)));
                else Drivers.choice(context).ended(true);
            }
            if (onEnd != null) onEnd.run();
        });
    }

    /** Every 5 s until the first picture: a picture means the driver works; 60 s of running without one (time stopped in the
     *  background not counted) means that an added driver, or the phone's own, does not, and the game is stopped. The
     *  bundled driver is not stopped: it is the one that is known to work, and a start may be slow. */
    private void watchDriver() {
        if (ended || driverChecked || driverLeft) return;
        if (ro.cobrabm.fexdroid.BbPresent.framesIfLoaded() > framesAtStart) { driverWorks(); return; }
        if (!stopped) runningMs += 5000;
        if (runningMs >= 60000 && !driver.equals(Drivers.BUNDLED)) {
            driverFailed(vulkanLine != null ? vulkanLine : Drivers.NO_PICTURE);
            kill();
            return;
        }
        main.postDelayed(this::watchDriver, 5000);
    }
    private void driverWorks() {
        driverChecked = true;
        Drivers.choice(context).worked(driver, gpuLine);
        line("A| GPU driver \"" + driver + "\" works: " + (gpuLine != null ? gpuLine : "frames arrive"));
    }
    private void driverFailed(String why) {
        driverLeft = true;
        driverFell(Drivers.choice(context).failed(driver, why, gpuLine, Drivers.bundledFits(context)));
    }
    private void driverFell(DriverChoice.Fall f) {
        if (f == null) return;
        driverNote = Drivers.fallen(context, f);
        line("A| GPU driver \"" + f.from + "\" failed: " + f.why + (f.to == null ? "" : "; the next start uses \"" + f.to + "\""));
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
    private float loud = 1;
    private boolean hushed;
    void volume(float v) { loud = v; sound.volume(hushed ? 0 : v); }
    float volume() { return loud; }
    /** Silent, with the chosen volume kept. */
    void hush(boolean on) { hushed = on; sound.volume(on ? 0 : loud); }

    void whenEnded(Runnable r) { onEnd = r; if (ended && r != null) r.run(); }
    boolean running() { return !ended; }

    /** Stops or continues the whole program, sound first: what is still in the pipe is not played into the silence. */
    /** why: for the monitor's events and the game's log. */
    void pause(boolean on, String why) {
        if (ended || on == stopped || wifi) return; // the others in the room go on
        stopped = on;
        spansPause = true;
        fps = -1; // the speed before the pause is not the speed now
        if (monitor != null) monitor.pause(on, why);
        loading.paused(on, SystemClock.elapsedRealtime());
        sound.pause(on);
        if (pid > 0) android.os.Process.sendSignal(pid, on ? SIGSTOP : SIGCONT);
        line((on ? "A| paused: " : "A| continued: ") + why);
    }
    void kill() {
        if (ended) return;
        if (driver != null && !driverLeft) { // the player left: that says nothing against the driver
            driverLeft = true;
            Drivers.choice(context).ended(driverChecked);
        }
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

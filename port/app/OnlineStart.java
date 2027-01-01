package dev.ctrnf.testapp;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.system.Os;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;

/** Makes the files of an online start on the phone (OnlinePrep) before the game starts with them: a small Python in the APK
 *  runs OCTR's own scripts. Only test builds have these parts (build.sh, ONLINE_PARTS), and only the words of a test by adb
 *  ask for it ("game ONLINEFILES=1 ..."). That uses no network; only the player's own choice to turn online play on
 *  (WifiActivity) fetches the few files that the app does not bring (OnlineParts). */
final class OnlineStart {
    private OnlineStart() { }
    private static final String WORD = "ONLINEFILES=1", START = "libpystart.so", PART = "libpy_";
    private static final int LONGEST = 900; // seconds; the first time takes about two minutes

    private static final String ON = "ryunet";
    private static final long ROOM = 700L << 20; // the files made are about 400 MB

    /** Whether this build can make online files at all. */
    static boolean here(Context c) { return new File(c.getApplicationInfo().nativeLibraryDir, START).isFile(); }
    /** The second edition (build.sh, EDITION=online): an app of its own with this and without our own rooms. */
    static boolean edition(Context c) { return c.getPackageName().equals("dev.ctrnf.online"); }
    /** The first edition's package, with our own rooms. */
    static final String FIRST = "dev.ctrnf.testapp";
    /** The name of the page for playing with others: the two apps lie side by side on a phone, so it says which one this is. */
    static String pageName(Context c) { return edition(c) ? "RyuNET Online" : L.t("اللعب الجماعي", "Multiplayer"); }
    /** The player turned it on, having read what it is. */
    static boolean on(Context c) { return Mods.load(Launcher.appState(c)).getProperty(ON, "0").equals("1"); }
    static OnlineParts parts(Context c) throws IOException {
        try (InputStream in = c.getAssets().open("online/fetch.txt")) { return new OnlineParts(Arrays.asList(new String(DriverStore.read(in, 1 << 16), StandardCharsets.UTF_8).split("\n"))); }
    }
    static File fetched(Context c) { return new File(home(c), "parts"); }
    private static File home(Context c) { return new File(c.getFilesDir(), "online"); }
    /** Whether there is something of it on this phone. */
    static boolean kept(Context c) { return home(c).exists(); }
    static void turnOn(Context c) throws Exception { set(c, "1"); }
    /** Deletes only what this class made and fetched, in the app's own storage. */
    static void turnOff(Context c) throws Exception { set(c, "0"); Saves.deleteTree(home(c)); }
    private static void set(Context c, String to) throws Exception {
        java.util.Properties p = Mods.load(Launcher.appState(c));
        p.setProperty(ON, to);
        Mods.store(Launcher.appState(c), p);
    }

    static boolean asked(String mode) { return mode != null && Arrays.asList(mode.trim().split("\\s+")).contains(WORD); }

    /** What make() made and what it said, for the one start that follows. */
    static final class Made {
        OnlinePrep.Result files;
        /** What the server gave for this start (RyuNet.prepare), and where the game reads the names' addresses. Empty without one. */
        final Map<String, String> server = new LinkedHashMap<>();
        final List<String> log = new ArrayList<>();
    }
    private static Made made;
    static synchronized Made take() { Made m = made; made = null; return m; }
    static synchronized boolean ready() { return made != null; }
    private static synchronized void ready(Made m) { made = m; }

    /** The server of this start: none, but a test's on this phone itself ("RYUNET=8080": a computer's stand-in through adb reverse,
     *  tests/ryunet/stand_in.py). When RyuNET's owner has opened theirs for this app, RyuNet.SERVER is asked here. */
    private static RyuNet server(Context c, String mode) throws IOException {
        for (String w : mode.trim().split("\\s+")) {
            if (!w.startsWith("RYUNET=")) continue;
            if (!w.matches("RYUNET=\\d{2,5}")) throw new IOException("RYUNET= takes a port on this phone");
            String id = android.provider.Settings.Secure.getString(c.getContentResolver(), android.provider.Settings.Secure.ANDROID_ID);
            return new RyuNet("127.0.0.1", Integer.parseInt(w.substring(7)), new File(c.getNoBackupFilesDir(), "ryunet"), RyuNet.machine(id));
        }
        return null;
    }

    /** Not on the UI thread. MODE: the words of the start. PROGRESS: 0 to 100. */
    static void make(Context c, String mode, IntConsumer progress, AtomicBoolean cancel, List<String> said) throws Exception {
        java.util.function.Consumer<String> log = l -> { synchronized (said) { said.add(l); } };
        long began = android.os.SystemClock.elapsedRealtime();
        String library = c.getApplicationInfo().nativeLibraryDir;
        if (!here(c)) throw new IOException("this build has no parts for online files");
        GameLocator.Result where = GameInfo.locate(c);
        if (where.game == null || !GameFolder.known(where.game.title)) throw new IOException("no known game");
        String title = where.game.title;
        File home = home(c), app = new File(home, "app");
        unpack(c, library, app);
        OnlineParts parts = parts(c);
        if (!on(c) || !parts.missing(fetched(c)).isEmpty()) throw new IOException("online play is not set up on this phone");
        parts.copy(fetched(c), new File(app, "octr"));
        if (!new File(home, title + "/result.json").isFile() && home.getUsableSpace() < ROOM)
            throw new IOException(L.t("المساحة الحرة لا تكفي: يلزم نحو ", "Not enough free space: about ") + Saves.human(ROOM) + L.t(" مؤقتًا", " is needed for a moment"));
        Map<String, String> env = new LinkedHashMap<>();
        String name = PlayerName.of(Mods.load(Launcher.appState(c)));
        env.put("BB_ONLINE", "1"); env.put("BB_ONLINE_NAME", name); env.put("BB_USER_NAME", name);
        env.put("BB_LANGUAGE", String.valueOf(GameLanguage.get(Mods.load(Launcher.appState(c)), title).system));
        Made m = new Made();
        Map<String, Object> items = new LinkedHashMap<>();
        RyuNet net = server(c, mode);
        if (net != null) { // before the files: the season and the item rules that the server gives are in them
            if (!RyuNet.nameOk(name)) throw new IOException(L.t("الأونلاين يحتاج اسم لاعب خاصًا بك: من 3 إلى 16 حرفًا إنجليزيًا أو رقمًا أو - أو _", "Online play needs a player name of your own: 3 to 16 English letters, digits, - or _"));
            List<String> notes = new ArrayList<>();
            m.server.putAll(net.prepare(name, OnlineContent.MODIFIED, notes)); // Game says what the files are
            for (String n : notes) log.accept("A| online: " + (n.startsWith("renamed ") ? "the server has another name for this player" : n.replace(name, "the name")));
            env.putAll(RyuNet.forScripts(m.server));
            items = net.items;
            File data = new File(home, "net");
            if (!data.isDirectory() && !data.mkdirs()) throw new IOException("no folder for the server's names");
            Files.write(new File(data, "host_overrides.json").toPath(), net.overrides().getBytes(StandardCharsets.UTF_8));
            m.server.put("BB_DATA_DIR", data.getPath());
            log.accept("A| online: the server answered; " + m.server.size() + " values");
        }
        Map<String, String> own = new LinkedHashMap<>(); // of the Python process, and nothing else of the app's
        own.put("PYTHONHOME", app.getPath()); own.put("LD_LIBRARY_PATH", library); own.put("PATH", "/system/bin");
        own.put("HOME", c.getCacheDir().getPath()); own.put("TMPDIR", c.getCacheDir().getPath());
        List<String> python = Arrays.asList(library + "/" + START, "-B", "-s", "-X", "utf8");
        OnlinePrep.Place place = new OnlinePrep.Place(new File(app, "prepare_online.py"), new File(app, "octr"), new File(home, title), title);
        Broker broker = null;
        ParcelFileDescriptor eboot = null;
        try {
            GameFolder.Reg folder = GameFolder.get(c);
            if (folder != null) {
                List<GameFolder.Item> all = GameFolder.index(c, folder);
                Map<String, String> docs = GameFolder.docs(GameFolder.docsFile(c));
                broker = new Broker(c, folder.tree, docs, log);
                place.app0 = new LinkedHashMap<>();
                place.app0.put("index", GameFolder.indexFile(c).getPath()); place.app0.put("broker", broker.name);
                place.game = new File(GameInfo.FOLDER_APP0);
                String doc = docs.get("eboot.bin");
                if (doc == null) throw new IOException("the game folder has no eboot.bin");
                for (GameFolder.Item i : all) if (i.rel.equals("eboot.bin")) place.stamp = i.size + " " + i.mtime;
                Uri u = DocumentsContract.buildDocumentUriUsingTree(folder.tree, doc);
                eboot = c.getContentResolver().openFileDescriptor(u, "r");
            } else {
                place.game = where.game.dir;
                File f = new File(where.game.dir, "eboot.bin");
                place.stamp = f.length() + " " + f.lastModified();
                eboot = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            }
            if (eboot == null) throw new IOException("eboot.bin could not be opened");
            try (FileInputStream in = new FileInputStream(eboot.getFileDescriptor())) {
                place.eboot = in.getChannel();
                m.files = OnlinePrep.run(python, own, place, env, items, LONGEST, log, progress, cancel);
            }
            if (broker != null) log.accept("A| online files: game folder: " + broker.summary());
        } finally {
            if (eboot != null) eboot.close();
            if (broker != null) broker.close();
        }
        log.accept("A| online files: ready in " + (android.os.SystemClock.elapsedRealtime() - began) / 100 / 10.0 + " s");
        synchronized (said) { m.log.addAll(said); }
        ready(m);
    }

    /** Python's own library and OCTR's scripts out of the APK, once for each installed version of the app; and the names by
     *  which Python looks for its extensions: Android installs only files called lib*.so, so these are links to them. */
    private static void unpack(Context c, String library, File app) throws Exception {
        File mark = new File(app, "of");
        String of = library + " " + c.getPackageManager().getPackageInfo(c.getPackageName(), 0).lastUpdateTime;
        if (mark.isFile() && of.equals(new String(Files.readAllBytes(mark.toPath()), StandardCharsets.UTF_8))) return;
        Saves.deleteTree(app);
        File dynamic = new File(app, "lib/python3.14/lib-dynload");
        if (!dynamic.mkdirs()) throw new IOException("no folder for the online parts");
        String[] parts = new File(library).list();
        for (String n : parts == null ? new String[0] : parts)
            if (n.startsWith(PART)) Os.symlink(library + "/" + n, new File(dynamic, n.substring(PART.length())).getPath());
        try (InputStream in = c.getAssets().open("online/python314.zip")) { Files.copy(in, new File(app, "lib/python314.zip").toPath()); }
        String root = app.getCanonicalPath() + "/";
        try (java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(c.getAssets().open("online/scripts.zip"))) {
            for (java.util.zip.ZipEntry e; (e = z.getNextEntry()) != null; ) {
                File to = new File(app, e.getName());
                if (!to.getCanonicalPath().startsWith(root)) throw new IOException("bad name in the online parts");
                if (e.isDirectory()) continue;
                to.getParentFile().mkdirs();
                Files.copy(z, to.toPath());
            }
        }
        Files.write(mark.toPath(), of.getBytes(StandardCharsets.UTF_8));
    }
}

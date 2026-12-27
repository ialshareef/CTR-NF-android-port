package dev.ctrnf.testapp;

import android.content.Context;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** This phone's place in a Wi-Fi room, as its host or as a guest: it lives as long as the room, whatever screen is open.
 *
 *  An online game must not be stopped (SIGSTOP) as the app stops an offline one: the others would wait for it and the
 *  connection would be lost. So while the game screen is away the game runs on unseen, silent and with nothing pressed, and
 *  after AWAY_MS it is ended as "Exit Game" ends it: when its save folder has been quiet. Its saves are in a folder of
 *  their own (saves()), never the player's. */
final class WifiSession {
    static final String BUILD = "wifi-1"; // both sides must speak the same
    static final long AWAY_MS = 3 * 60_000, LOST_MS = LanRoom.GONE_MS;
    static volatile WifiSession current;

    /** The Wi-Fi (or this phone's own hotspot): its address, and the network to reach others through; null network for a hotspot. */
    static final class Place { InetAddress address; int prefix; Network network; boolean mobileFirst; }

    final Context app; final Place place; final String edition, name;
    final LanRoom room; final LanServer server; final WifiClient client; // room and server: the host's; client: a guest's
    /** Why the room is over ("" while it is not): closed, gone, lost, moved, error. */
    volatile String over = "";
    /** Since when the host (or, for the host, the Wi-Fi) is out of reach; 0: it is not. uptime ms. */
    volatile long lostSince;
    /** Why the app ended the game by itself ("away"), for the game's end screen. */
    volatile String ended = "";
    private volatile String shown = "{}";
    private volatile boolean stopped;
    private volatile long launched = -60_000; // when the game was last asked for
    private boolean away, hushed;
    private long awaySince;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<Runnable> watchers = new ArrayList<>();
    private PowerManager.WakeLock awake;
    private WifiManager.WifiLock wifi;

    private WifiSession(Context c, Place p, String edition, String name, LanRoom room, LanServer server, WifiClient client) {
        app = c.getApplicationContext(); place = p; this.edition = edition; this.name = name; this.room = room; this.server = server; this.client = client;
    }
    boolean host() { return server != null; }
    String json() { return host() ? room.json() : shown; }

    // ---- open and join (not on the UI thread) ----
    static String playerName(Context c) { return LanRoom.gameName(PlayerName.of(Mods.load(Launcher.appState(c)))); }

    static synchronized WifiSession open(Context c) throws Exception {
        leave();
        Place p = place(c);
        if (p == null) throw new IOException(L.t("لا توجد شبكة واي فاي. اتصل بشبكة، أو شغّل نقطة اتصال الهاتف.", "No Wi-Fi. Connect to a network, or turn on this phone's hotspot."));
        String title = GameInfo.read(c).title;
        LanRoom r = new LanRoom(playerName(c), title, BUILD, SystemClock::elapsedRealtime);
        java.security.KeyPair k = LanWire.newKey(); // for this room only, never stored
        LanServer s;
        try { s = new LanServer(r, p.address, p.prefix, 8080, LanServer.LOBBY, k, WifiSession::log); }
        catch (java.net.BindException e) { s = new LanServer(r, p.address, p.prefix, 0, LanServer.LOBBY, k, WifiSession::log); } // 8080 is another app's
        return new WifiSession(c, p, title, r.host().name, r, s, null).begin();
    }
    static synchronized WifiSession join(Context c, WifiClient.Link l) throws Exception {
        leave();
        Place p = place(c);
        if (p == null) throw new IOException(L.t("لا توجد شبكة واي فاي. اتصل بالشبكة نفسها التي عليها المضيف.", "No Wi-Fi. Connect to the same network as the host."));
        String title = GameInfo.read(c).title;
        WifiClient w = WifiClient.join(l, () -> p.network != null ? p.network.getSocketFactory().createSocket() : new Socket(), playerName(c), title, BUILD);
        WifiSession s = new WifiSession(c, p, title, w.name, null, null, w);
        s.shown = w.room;
        return s.begin();
    }
    private WifiSession begin() {
        current = this;
        if (host()) room.whenChanged(this::tell);
        Thread t = new Thread(this::watch, "wifi-room");
        t.setDaemon(true);
        t.start();
        return this;
    }
    /** The last room's end: its game too. Any thread; a guest says goodbye if the host can be reached. */
    static void leave() {
        WifiSession s = current;
        if (s == null) return;
        current = null;
        s.stopped = true;
        s.quit("the room was left");
        if (s.server != null) s.server.close();
        else if (s.over.isEmpty()) new Thread(() -> { try { s.client.leave(); } catch (Exception ignored) { } }, "wifi-bye").start();
        s.locks(false);
        s.tell();
    }

    private static final java.util.ArrayDeque<String> LINES = new java.util.ArrayDeque<>();
    /** For the player's "copy the log": what happened, without codes, keys or addresses. */
    static void log(String s) {
        synchronized (LINES) { LINES.add(java.time.LocalTime.now().withNano(0) + " " + s); if (LINES.size() > 300) LINES.remove(); }
        Game g = Game.current;
        if (g != null && g.wifi && g.running()) g.line("A| wifi room: " + s);
    }
    static String lines() { synchronized (LINES) { return String.join("\n", LINES); } }

    void watch(Runnable r) { watchers.add(r); }
    void unwatch(Runnable r) { watchers.remove(r); }
    private void tell() { ui.post(() -> { for (Runnable r : new ArrayList<>(watchers)) r.run(); }); }

    // ---- the network ----
    /** The Wi-Fi this phone is on, else its own hotspot; only a private IPv4 address. */
    static Place place(Context c) {
        ConnectivityManager m = c.getSystemService(ConnectivityManager.class);
        for (Network n : m.getAllNetworks()) {
            NetworkCapabilities k = m.getNetworkCapabilities(n);
            LinkProperties l = m.getLinkProperties(n);
            if (k == null || l == null || k.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                || !k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !k.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) continue;
            for (LinkAddress a : l.getLinkAddresses()) if (LanServer.allowed(a.getAddress())) {
                Place p = new Place();
                p.address = a.getAddress(); p.prefix = a.getPrefixLength(); p.network = n;
                p.mobileFirst = !n.equals(m.getActiveNetwork()); // the game's own connections would go out over mobile data
                return p;
            }
        }
        try {
            for (NetworkInterface i : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!i.isUp() || !i.getName().matches("(ap|wlan|swlan|softap|wifi)[a-z_]*[0-9]*")) continue;
                for (InterfaceAddress a : i.getInterfaceAddresses()) if (LanServer.allowed(a.getAddress())) {
                    Place p = new Place();
                    p.address = a.getAddress(); p.prefix = a.getNetworkPrefixLength();
                    return p;
                }
            }
        } catch (IOException ignored) { }
        return null;
    }
    private boolean here() {
        try { return NetworkInterface.getByInetAddress(place.address) != null; } catch (IOException e) { return false; }
    }

    /** Every two seconds: is the host, or the Wi-Fi, still there; who is in the room; is the game to be ended. */
    private void watch() {
        while (!stopped) {
            boolean game = playing();
            if (over.isEmpty()) look(game);
            ui.post(this::tend); // also after the room's end, while the game is still open
            SystemClock.sleep(2000);
        }
    }
    private void look(boolean game) {
        String why = "";
        boolean reached = true;
        if (host()) {
            room.sweep();
            room.playing(room.host(), game);
            reached = here();
            Place now = reached ? null : place(app);
            if (now != null && !now.address.equals(place.address)) why = "moved"; // the code and every guest have the old address
        } else try { shown = client.state(game); }
        catch (WifiClient.No e) { why = e.why.isEmpty() || e.why.equals("code") ? "error" : e.why; }
        catch (IOException e) { reached = false; }
        if (stopped) return;
        long at = SystemClock.elapsedRealtime();
        if (reached != (lostSince == 0)) { lostSince = reached ? 0 : at; log(reached ? "reached again" : host() ? "the Wi-Fi is gone" : "the host does not answer"); tell(); }
        if (lostSince != 0 && at - lostSince > LOST_MS) why = "lost";
        if (!why.isEmpty()) {
            log("the room is over: " + why);
            over = why;
            if (server != null) server.close();
        }
        tell();
    }

    // ---- the game ----
    static boolean playing() { Game g = Game.current; return g != null && g.wifi && g.running(); }
    /** The game is on its way to its start screen, or runs. */
    boolean busy() { return playing() || SystemClock.elapsedRealtime() - launched < 15_000; }
    /** For Mods.plan: no mods and 30 pictures a second in a room, so that all play the same game. */
    static boolean plain(String mode) { return mode != null && (" " + mode + " ").contains(" WIFI=1 "); }

    /** The Wi-Fi games' own saves: never the player's. */
    static File saves(Context c) { return new File(c.getFilesDir(), "wifi-saves"); }
    private static File files(Context c) { return new File(c.getFilesDir(), "wifi"); }
    static File patch(Context c) { return new File(files(c), "patches.bin"); }

    /** Everything the game needs for this room; not on the UI thread. An exception's text is for the player. */
    void prepare() throws Exception {
        launched = SystemClock.elapsedRealtime();
        ended = "";
        try {
            GameInfo g = GameInfo.read(app);
            if (g.inPlace()) { // as PLAY does it (Launcher.prepareFolder)
                GameFolder.forget();
                GameFolder.Reg r = GameFolder.get(app);
                String why = r == null ? L.t("لم تُضَف لعبة", "No game added") : GameFolder.problem(app, r);
                if (!why.isEmpty()) throw new IOException(why);
                GameFolder.refreshIdentity(app, r);
                GameFolder.sha(app, r);
                g = GameInfo.read(app);
                if (g.ready()) GameFolder.index(app, r);
            }
            if (!g.ready()) throw new IOException(g.problem);
            if (!g.title.equals(edition)) throw new IOException(L.t("تغيّرت نسخة اللعبة منذ فتح الغرفة.", "The game's edition changed since the room was opened."));
            File dir = files(app), copy = new File(app.getCacheDir(), "wifi-eboot.bin");
            dir.mkdirs(); saves(app).mkdirs();
            try {
                try (InputStream in = GamePrep.source(app).open("eboot.bin")) { Files.copy(in, copy.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
                Files.write(patch(app).toPath(), WifiPatch.make(new BootMaker.Elf("eboot.bin", BootMaker.map(copy)), g.title, host() ? server.modulus() : client.modulus));
            } finally { copy.delete(); }
            Files.write(new File(dir, "host_overrides.json").toPath(), WifiNames.table(server(), port()).getBytes(StandardCharsets.UTF_8));
            launched = SystemClock.elapsedRealtime();
        } catch (Exception e) { notLaunched(); throw e; }
    }
    private String server() { return (host() ? place.address : client.link.host).getHostAddress(); }
    private int port() { return host() ? server.httpPort : client.link.port; }

    /** The environment of the game's process. Not in the mode words: those are written to the log. */
    Map<String, String> env() throws IOException {
        if (stopped || !over.isEmpty()) throw new IOException(L.t("انتهت الغرفة.", "The room is over."));
        Map<String, String> e = new LinkedHashMap<>();
        List<String> others = new ArrayList<>();
        for (Object x : MiniJson.array(MiniJson.object(MiniJson.parse(json())).get("players"))) { String n = MiniJson.text(MiniJson.object(x), "name"); if (!n.equals(name)) others.add(n); }
        e.put("BB_ONLINE", "1");
        e.put("BB_ONLINE_SERVER", server());
        e.put("BB_ONLINE_HTTP_PORT", String.valueOf(port()));
        e.put("BB_ONLINE_NAME", name);
        e.put("BB_USER_NAME", name);
        e.put("BB_ONLINE_KEYHASH", host() ? room.host().key : client.key);
        e.put("BB_ONLINE_FRIENDS", String.join(",", others));
        e.put("BB_ONLINE_RELAYS", "0");
        e.put("BB_ONLINE_EOS", "0");
        e.put("BB_NET_TRACE", "1");
        e.put("BB_DATA_DIR", files(app).getPath());
        e.put("BB_PROGRESS_DIR", saves(app).getPath());
        return e;
    }
    /** The one patch file of this start: the room's, with those of the graphics settings if there are any. */
    File patches(File graphics) throws IOException {
        if (graphics == null) return patch(app);
        File both = new File(files(app), "both.bin");
        Files.write(both.toPath(), WifiPatch.merge(Files.readAllBytes(graphics.toPath()), Files.readAllBytes(patch(app).toPath())));
        return both;
    }
    void notLaunched() { launched = -60_000; tell(); }

    // ---- while it runs (UI thread) ----
    /** The game screen is in front, or not. The game goes on either way. */
    void away(boolean now) {
        if (now == away) return;
        away = now;
        awaySince = SystemClock.elapsedRealtime();
        ro.cobrabm.fexdroid.BbPresent.setHold(now);
        log(now ? "the game screen is away: the game goes on, silent" : "the game screen is back");
        tend();
    }
    private void tend() {
        Game g = Game.current;
        if (!playing()) { if (!stopped) locks(false); hushed = false; return; }
        locks(true);
        int call = app.getSystemService(AudioManager.class).getMode();
        boolean quiet = away || call == AudioManager.MODE_IN_CALL || call == AudioManager.MODE_IN_COMMUNICATION || call == AudioManager.MODE_RINGTONE;
        if (quiet != hushed) g.hush(hushed = quiet);
        if (away && ended.isEmpty() && SystemClock.elapsedRealtime() - awaySince > AWAY_MS) { ended = "away"; quit("away for " + AWAY_MS / 60_000 + " minutes"); }
    }
    /** Ends a Wi-Fi game as "Exit Game" does: once its save folder has had no change for 3 s, at most 20 s from now. */
    private void quit(String why) {
        final Game g = Game.current;
        if (g == null || !g.wifi || !g.running()) return;
        g.line("A| wifi room: ending the game: " + why);
        final long from = SystemClock.elapsedRealtime();
        new Thread(() -> {
            while (g.running()) {
                long waited = SystemClock.elapsedRealtime() - from;
                if (System.currentTimeMillis() - g.lastSaveWrite() >= 3000 && waited >= 1000 || waited >= 20_000) { ui.post(g::kill); return; }
                SystemClock.sleep(250);
            }
        }, "wifi-quit").start();
    }
    /** While the game runs: the processor and the Wi-Fi stay awake behind a dark screen. Let go by themselves if forgotten. */
    private synchronized void locks(boolean on) {
        if (on) {
            if (awake == null) { awake = app.getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ctrnf:wifi-room"); awake.setReferenceCounted(false); }
            awake.acquire(30_000); // renewed every two seconds
            if (wifi == null) { wifi = app.getSystemService(WifiManager.class).createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "ctrnf:wifi-room"); wifi.setReferenceCounted(false); }
            if (!wifi.isHeld()) wifi.acquire();
        } else {
            if (awake != null && awake.isHeld()) awake.release();
            if (wifi != null && wifi.isHeld()) wifi.release();
        }
    }

    // ---- words for the player ----
    static String why(String w) {
        switch (w) {
            case "expired": return L.t("انتهت صلاحية الرمز. اطلب من المضيف رمزًا جديدًا.", "The code has run out. Ask the host for a new one.");
            case "code": return L.t("الرمز غير صحيح أو قديم. امسح الرمز الظاهر الآن عند المضيف.", "Wrong or old code. Scan the one the host shows now.");
            case "edition": return L.t("نسخة لعبتك غير نسخة المضيف. يجب أن تكون النسختان من المنطقة نفسها.", "Your game is another edition than the host's. Both must be of the same region.");
            case "version": return L.t("إصدار التطبيق مختلف عند المضيف. ثبّتا الإصدار نفسه.", "The host has another version of the app. Install the same one.");
            case "full": return L.t("الغرفة ممتلئة (8 لاعبين).", "The room is full (8 players).");
            case "started": return L.t("بدأ السباق. انتظر حتى يعود المضيف إلى الغرفة.", "The race has begun. Wait until the host is back in the room.");
            case "closed": return L.t("أغلق المضيف الغرفة.", "The host closed the room.");
            case "gone": return L.t("لم تعد في الغرفة. امسح الرمز مرة أخرى.", "You are no longer in the room. Scan the code again.");
            case "lost": return L.t("انقطع الاتصال أكثر من دقيقتين.", "The connection was lost for more than two minutes.");
            case "moved": return L.t("تغيّرت شبكة الواي فاي. افتح غرفة جديدة.", "The Wi-Fi has changed. Open a new room.");
            default: return L.t("رد غير متوقع من المضيف.", "An unexpected answer from the host.");
        }
    }
    /** What the game screen says over the game; null: nothing. */
    String banner() {
        if (!over.isEmpty()) return why(over) + " " + L.t("يمكنك الخروج من اللعبة.", "You can leave the game.");
        if (lostSince == 0) return null;
        return host() ? L.t("انقطع الواي فاي. ننتظر عودته…", "Wi-Fi lost. Waiting for it to come back…") : L.t("المضيف لا يستجيب. ننتظر عودته…", "The host does not answer. Waiting…");
    }
}

package dev.ctrnf.testapp;
import android.os.SystemClock;
import java.net.InetAddress;
import java.util.function.BooleanSupplier;
/** WifiSession with a clock of its own: the game screen left and seen again, a call, the Wi-Fi or the host lost and back. SessionTest ADDRESS */
public final class SessionTest {
    private static int passed, failed;
    private static void check(String what, boolean ok) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    /** Within `ms` of the session's time (and 20 real seconds). */
    private static boolean soon(long ms, BooleanSupplier b) throws Exception {
        long end = SystemClock.now.get() + ms, real = System.currentTimeMillis() + 20_000;
        while (!b.getAsBoolean()) { if (SystemClock.now.get() > end || System.currentTimeMillis() > real) return b.getAsBoolean(); Thread.sleep(1); }
        return true;
    }
    private static void pass(long ms) throws Exception { long end = SystemClock.now.get() + ms, real = System.currentTimeMillis() + 20_000; while (SystemClock.now.get() < end && System.currentTimeMillis() < real) Thread.sleep(1); }
    private static Game game(long saved) { Game g = new Game(); g.saved = saved; Game.current = g; return g; }

    public static void main(String[] a) throws Exception {
        InetAddress ip = InetAddress.getByName(a[0]);
        android.content.Context.dir = new java.io.File(a[1]);
        android.content.Context c = new android.content.Context();
        android.net.ConnectivityManager.address = null;
        String why = "";
        try { WifiSession.open(c); } catch (java.io.IOException e) { why = e.getMessage(); }
        check("no Wi-Fi: said so, no room", why.contains("Wi-Fi") && WifiSession.current == null);

        // ---- the host ----
        android.net.ConnectivityManager.address = ip;
        WifiSession h = WifiSession.open(c);
        WifiClient.Link l = new WifiClient.Link(ip, h.server.httpPort, h.room.codeKey(), WifiClient.print(h.server.modulus()));
        WifiClient w = WifiClient.join(l, java.net.Socket::new, "Guest", GameInfo.USA, WifiSession.BUILD);
        java.util.Map<String, String> e = h.env();
        check("the host's game: " + e.get("BB_ONLINE_FRIENDS"), e.get("BB_ONLINE_FRIENDS").equals("Guest") && e.get("BB_ONLINE_SERVER").equals(ip.getHostAddress()) && e.get("BB_ONLINE_KEYHASH").equals(h.room.host().key));
        check("saves of its own", e.get("BB_PROGRESS_DIR").endsWith("wifi-saves"));
        check("never relays or an outside service", e.get("BB_ONLINE_RELAYS").equals("0") && e.get("BB_ONLINE_EOS").equals("0"));
        Game g = game(0);
        check("playing is told to the room, locks are held", soon(6000, () -> h.room.host().playing && android.os.PowerManager.held && android.net.wifi.WifiManager.held));
        h.away(true);
        check("away: silent, no pictures, still running", g.quiet && ro.cobrabm.fexdroid.BbPresent.hold && g.on);
        pass(120_000);
        h.away(false);
        check("back after two minutes: the game never stopped, sound again", g.on && !g.quiet && !ro.cobrabm.fexdroid.BbPresent.hold);
        pass(120_000);
        check("the time away does not add up", g.on);
        android.media.AudioManager.mode = 1;
        check("the phone rings: silent, goes on", soon(6000, () -> g.quiet) && g.on);
        android.media.AudioManager.mode = 0;
        check("after it: sound", soon(6000, () -> !g.quiet));
        g.saved = System.currentTimeMillis() + 2000; // it writes a save as the time runs out
        long until = g.saved + 3000;
        h.away(true);
        long from = SystemClock.now.get();
        check("away for three minutes: the end begins", soon(4_000_000, () -> h.ended.equals("away")));
        SystemClock.real = true;
        check("ended", soon(60_000, () -> !g.on));
        SystemClock.real = false;
        check("not before three minutes", SystemClock.now.get() - from >= WifiSession.AWAY_MS && h.ended.equals("away"));
        check("and only when the save was written and quiet for 3 s", Game.killedAt >= until - 50);
        check("the room is still open, the locks are let go", h.over.isEmpty() && soon(6000, () -> !android.os.PowerManager.held && !android.net.wifi.WifiManager.held));
        h.away(false);
        WifiClient w2 = WifiClient.join(new WifiClient.Link(ip, h.server.httpPort, LanWire.unhex(h.room.newCode()), l.print), java.net.Socket::new, "Guest", GameInfo.USA, WifiSession.BUILD); // the first said nothing for minutes
        check("a guest can come back", w2.state(false).contains("Guest"));
        WifiSession.leave();
        String gone = "";
        try { w2.state(false); } catch (WifiClient.No n) { gone = n.why; } catch (java.io.IOException n) { gone = "away"; }
        check("the host left: the room is gone for the guest (" + gone + ")", gone.equals("away") || gone.equals("closed"));
        check("and the host has none", WifiSession.current == null);
        why = "";
        try { h.env(); } catch (java.io.IOException x) { why = x.getMessage(); }
        check("no game can start for a room that is over", !why.isEmpty());

        // ---- the host's Wi-Fi changes ----
        WifiSession m = WifiSession.open(c);
        java.lang.reflect.Field f = WifiSession.Place.class.getDeclaredField("address");
        f.set(m.place, InetAddress.getByName("192.168.77.7")); // as if this address were no longer this phone's
        check("another network: the room is over", soon(10_000, () -> m.over.equals("moved")));
        android.net.ConnectivityManager.address = null;
        WifiSession.leave();
        android.net.ConnectivityManager.address = ip;
        WifiSession n = WifiSession.open(c);
        android.net.ConnectivityManager.address = null;
        f.set(n.place, InetAddress.getByName("192.168.77.7"));
        check("no Wi-Fi at all: waits", soon(6000, () -> n.lostSince != 0) && n.over.isEmpty() && n.banner() != null);
        f.set(n.place, ip);
        check("it is back: the room goes on", soon(6000, () -> n.lostSince == 0) && n.over.isEmpty() && n.banner() == null);
        f.set(n.place, InetAddress.getByName("192.168.77.7"));
        check("gone for two minutes: over", soon(200_000, () -> n.over.equals("lost")));
        WifiSession.leave();

        // ---- a guest ----
        android.net.ConnectivityManager.address = ip;
        Game.current = null;
        LanRoom room = new LanRoom("Host_1", GameInfo.USA, WifiSession.BUILD, SystemClock::elapsedRealtime);
        java.security.KeyPair k = LanWire.newKey();
        LanServer s = new LanServer(room, ip, 20, 0, LanServer.LOBBY, k, x -> { });
        int port = s.httpPort;
        WifiSession u = WifiSession.join(c, new WifiClient.Link(ip, port, room.codeKey(), WifiClient.print(s.modulus())));
        check("the guest is in: " + u.name, room.get(u.name) != null && !u.host() && u.env().get("BB_ONLINE_KEYHASH").equals(room.get(u.name).key));
        Game q = game(0);
        check("the host sees the guest playing", soon(8000, () -> room.get(u.name).playing));
        q.on = false;
        check("and back in the room", soon(8000, () -> !room.get(u.name).playing));
        pass(300_000);
        check("five minutes in the room: still in", room.get(u.name) != null && u.over.isEmpty());
        room.leave(u.name);
        check("put out: said so", soon(8000, () -> u.over.equals("gone")));
        WifiSession v = WifiSession.join(c, new WifiClient.Link(ip, port, room.codeKey(), WifiClient.print(s.modulus())));
        Game z = game(0);
        s.close();
        check("the host is gone: waits, the game goes on", soon(8000, () -> v.lostSince != 0 || !v.over.isEmpty()) && z.on && v.banner() != null);
        check("two minutes later: over, the game still open for the player to leave", soon(200_000, () -> !v.over.isEmpty()) && z.on);
        v.away(true);
        check("left alone after that: ended too", soon(4_000_000, () -> !z.on));
        WifiSession.leave();
        check("nothing secret in the log for the player", !WifiSession.lines().contains(ip.getHostAddress()) && !WifiSession.lines().matches("(?s).*[0-9a-f]{16}.*"));
        System.out.println("SessionTest: " + passed + " passed, " + failed + " failed");
        System.exit(failed > 0 ? 1 : 0);
    }
}

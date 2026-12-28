package dev.ctrnf.testapp;
import java.net.*; import java.nio.file.*;
/** RoomGuest RELAY_URL SCREENSHOT.png|public FOLDER SECONDS : a computer's way into an internet room, for a game started beside it with the server
 *  127.77.0.1 and BB_ONLINE_PORT of the printed place. Reads the code from a picture of the host's screen and never prints it; the host's key goes
 *  to FOLDER/key.pem. Ends after SECONDS or when FOLDER/ctl appears.
 *  A small window over the game shows the connection (PingWindow), with the players' names when -Dname and -Dkey (the PC version's
 *  ryunet_online.key) are given. */
public final class RoomGuest {
    static void say(String x) { System.out.println(java.time.LocalTime.now().withNano(0) + " " + x); }
    static WifiClient.Link seen(String picture) throws Exception {
        java.awt.image.BufferedImage b = javax.imageio.ImageIO.read(new java.io.File(picture));
        int w = b.getWidth(), h = b.getHeight(); byte[] g = new byte[w * h];
        for (int y = 0; y < h; ++y) for (int x = 0; x < w; ++x) { int p = b.getRGB(x, y); g[y * w + x] = (byte) (((p >> 16 & 255) * 3 + (p >> 8 & 255) * 6 + (p & 255)) / 10); }
        byte[] t = Qr.find(g, w, h, w); return t == null ? null : WifiClient.Link.of(new String(t));
    }
    /** The public server: the room a phone would be sent to. */
    static WifiClient.Link open(String relay, String edition) throws Exception {
        java.util.List<PublicRooms.Room> all = PublicRooms.fitting(PublicRooms.fetch(new URI(relay)), edition, "net-1");
        for (PublicRooms.Room x : all) say("public room: " + x.players);
        return all.isEmpty() ? null : WifiClient.Link.of(all.get(0).code);
    }
    public static void main(String[] a) throws Exception {
        WifiClient.Link l = a[1].equals("public") ? open(a[0], a.length > 4 ? "CUSA14876" : "CUSA13795") : seen(a[1]);
        if (l == null || l.secret == null) { say(a[1].equals("public") ? "nobody is on the public server" : "no internet room's code in the picture"); System.exit(1); }
        RelayLink r = new RelayLink(new URI(l.service == null ? a[0] : "wss://" + l.service), l.secret, false, new int[] {l.port, LanServer.LOBBY}, RoomGuest::say);
        Path d = Paths.get(a[2]);
        PcWays[] w3 = {null}; PingWindow.show(() -> w3[0] == null ? r.health() : r.health().named(w3[0].ways));
        if (!Files.exists(d.resolve("key.pem"))) { // kept: back in the same room, also after its race has begun
        WifiClient c = WifiClient.join(l, Socket::new, "key_check", a.length > 4 ? "CUSA14876" : "CUSA13795", "net-1"); c.leave(); // only for the host's key
        java.security.PublicKey k = java.security.KeyFactory.getInstance("RSA").generatePublic(new java.security.spec.RSAPublicKeySpec(new java.math.BigInteger(1, c.modulus), java.math.BigInteger.valueOf(65537)));
        Files.write(d.resolve("key.pem"), ("-----BEGIN PUBLIC KEY-----\n" + java.util.Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(k.getEncoded()) + "\n-----END PUBLIC KEY-----\n").getBytes());
        }
        say("place " + r.me + ", port " + RelayLink.gamePort(r.me));
        if (System.getProperty("key") != null) w3[0] = new PcWays("127.77.0.1", l.port, System.getProperty("name"), PcWays.hash(new String(Files.readAllBytes(Paths.get(System.getProperty("key")))).trim().toLowerCase(), "127.77.0.1"));
        long end = System.currentTimeMillis() + 1000L * Integer.parseInt(a[3]), m = 0;
        while (System.currentTimeMillis() < end && !r.over() && !Files.exists(d.resolve("ctl"))) {
            Thread.sleep(10_000); long n = r.messagesOut;
            say("relay " + r.ping + " ms, players " + r.trip() + " ms, " + (n - m) / 10 + " messages/s, " + r.bytesOut / 1024 + " KB out, " + r.bytesIn / 1024 + " KB in, " + r.dropped + " left out"); m = n;
        }
        r.close(); say("closed"); System.exit(0);
    }
}

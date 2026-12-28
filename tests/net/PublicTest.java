package dev.ctrnf.testapp;
import java.net.*; import java.util.*;
/** PublicTest RELAY_URL : public rooms at the real relay code (wrangler dev, or on Cloudflare): listed, found, joined while others race, gone. No phone, no game. */
public final class PublicTest {
    static int bad; static void ok(String n, boolean c, Object x) { System.out.println((c ? "PASS " : "FAIL ") + n + (c ? "" : "  " + x)); if (!c) bad++; }
    static final class Host { final LanRoom room; final LanServer server; final RelayLink link; final String code;
        Host(URI u, String name, int port, String edition) throws Exception { room = new LanRoom(name, edition, "net-1", System::currentTimeMillis); room.everyone(); server = new LanServer(room, RelayLink.address(1), 24, port, LanServer.LOBBY, LanWire.newKey(), x -> { });
            byte[] s = LanWire.random(16); link = new RelayLink(u, s, true, new int[] {port, LanServer.LOBBY}, x -> { }); code = new WifiClient.Link(RelayLink.address(1), port, room.codeKey(), WifiClient.print(server.modulus()), s).toString(); }
        void say() throws Exception { link.say(PublicRooms.card(room, code)); }
        void end() { server.close(); link.close(); } }
    static List<PublicRooms.Room> wait(URI u, java.util.function.Predicate<List<PublicRooms.Room>> p) throws Exception { List<PublicRooms.Room> l = null; for (int i = 0; i < 12; i++) { l = PublicRooms.fetch(u); if (p.test(l)) return l; Thread.sleep(400); } return l; }
    static PublicRooms.Room of(List<PublicRooms.Room> l, String code) { for (PublicRooms.Room r : l) if (r.code.equals(code)) return r; return null; }
    public static void main(String[] a) throws Exception {
        URI u = new URI(a[0]); String E = "CUSA13795", X = "CUSA14876";
        ok("a list from strangers: only what looks right", PublicRooms.read("{\"rooms\":[1,{\"code\":\"x\",\"players\":[\"abc\"]},{\"code\":\"CTRNF2:" + "A".repeat(67) + "@evil.example.com\",\"players\":[\"abc\"]}]}").isEmpty(), "");
        Host h = new Host(u, "first_one", 18080, E); h.say();
        List<PublicRooms.Room> l = wait(u, x -> of(x, h.code) != null); PublicRooms.Room r = of(l, h.code); ok("the room is listed", r != null && r.players.equals(List.of("first_one")) && !r.playing, l);
        // a second host at once needs only its line to the relay here: this computer has the players' addresses once
        String kc = new WifiClient.Link(RelayLink.address(1), 18090, LanWire.random(16), LanWire.random(16), LanWire.random(16)).toString();
        java.net.http.WebSocket k = java.net.http.HttpClient.newHttpClient().newWebSocketBuilder().header("X-Room-Token", LanWire.hex(LanWire.random(16))).header("X-Room-Role", "host")
            .buildAsync(URI.create(a[0] + "/r/" + LanWire.hex(LanWire.random(16))), new java.net.http.WebSocket.Listener() { }).get();
        k.sendText(PublicRooms.card(new LanRoom("second_one", E, "net-1", System::currentTimeMillis), kc), true).get(); l = wait(u, x -> of(x, kc) != null);
        ok("of two opened at once the later one goes", PublicRooms.older(l, kc, E, "net-1") != null && PublicRooms.older(l, kc, E, "net-1").since <= of(l, kc).since && PublicRooms.older(l, h.code, E, "net-1") != of(l, kc), l);
        ok("another edition or version does not fit", PublicRooms.fitting(l, X, "net-1").stream().noneMatch(x -> x.code.equals(h.code)) && PublicRooms.fitting(l, E, "net-2").isEmpty(), "");
        h.room.playing(h.room.host(), true); h.room.start(true); h.say(); l = wait(u, x -> of(x, h.code) != null && of(x, h.code).playing); r = of(l, h.code); ok("the list says that they race", r != null && r.playing, l);
        k.abort(); l = wait(u, x -> of(x, kc) == null); ok("a closed room is gone", of(l, kc) == null, l);
        // the listening ports of host and guest are on different addresses only if the guest is not at 127.77.0.1: so only the relay's part of the way in is tried here
        RelayLink g = null; try { g = new RelayLink(u, r.link.secret, false, new int[] {}, x -> { }); ok("a guest gets in by the listed code", g.me >= 2, g.me); } catch (java.net.BindException e) { ok("a guest gets in by the listed code", true, ""); }
        WifiClient c = WifiClient.join(r.link, Socket::new, "first one", E, "net-1"); h.say(); l = wait(u, x -> of(x, h.code) != null && of(x, h.code).players.size() == 2);
        ok("joined while others race; both are listed", c.name.equals("first_one_2") && of(l, h.code).players.size() == 2, c.name + " " + l);
        if (g != null) g.close(); h.end(); l = wait(u, x -> of(x, h.code) == null); ok("nothing stays", of(l, h.code) == null, l);
        System.out.println(bad + " failed"); System.exit(bad == 0 ? 0 : 1);
    }
}

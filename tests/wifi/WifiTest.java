package dev.ctrnf.testapp;
import java.io.File;
import java.net.*;
import java.nio.file.Files;
import java.util.*;
/** Joining a room: the app's client against the app's server on this computer, and the game patch. WifiTest ADDRESS PREFIX [EBOOT TITLE]... */
public final class WifiTest {
    private static int passed, failed;
    private static void check(String what, boolean ok) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    private interface Try { Object run() throws Exception; }
    private static String no(Try t) { try { t.run(); return "it worked"; } catch (WifiClient.No e) { return e.why; } catch (LanRoom.Refused e) { return e.getMessage(); } catch (Exception e) { return e.getClass().getSimpleName(); } }
    /** Opens a signature with the public key and counts its salt. */
    static int salt(java.security.KeyPair k) throws Exception {
        java.math.BigInteger n = new java.math.BigInteger(1, LanWire.modulus(k));
        byte[] raw = new java.math.BigInteger(1, LanWire.sign(k, "abc".getBytes())).modPow(LanWire.exponent(k), n).toByteArray(), em = new byte[256];
        System.arraycopy(raw, Math.max(0, raw.length - 256), em, Math.max(0, 256 - raw.length), Math.min(256, raw.length));
        byte[] h = Arrays.copyOfRange(em, 223, 255), db = Arrays.copyOf(em, 223);
        for (int i = 0; i < 223; ++i) db[i] ^= LanWire.hash("SHA-256", h, new byte[] {0, 0, 0, (byte) (i / 32)})[i % 32];
        db[0] &= 0x7f;
        int i = 0; while (db[i] == 0) ++i;
        return em[255] == (byte) 0xbc && db[i] == 1 ? 222 - i : -1;
    }
    private static Integer asked(InetAddress ip) throws Exception {
        try (java.net.DatagramSocket u = new java.net.DatagramSocket(new java.net.InetSocketAddress(ip, 0))) {
            u.setSoTimeout(2000); u.send(new java.net.DatagramPacket(new byte[] {20, 2, 0}, 3, ip, LanServer.LOBBY));
            java.net.DatagramPacket p = new java.net.DatagramPacket(new byte[64], 64); u.receive(p); return (int) p.getData()[0];
        } catch (java.net.SocketTimeoutException e) { return null; }
    }
    public static void main(String[] a) throws Exception {
        if (a.length == 0) { System.out.println("salt of a signature here: " + salt(LanWire.newKey()) + " bytes"); return; } // also run on a phone
        InetAddress ip = InetAddress.getByName(a[0]);
        long[] now = {System.currentTimeMillis()};
        LanRoom room = new LanRoom("Host_1", GameInfo.USA, "b1", () -> now[0]);
        LanServer s = new LanServer(room, ip, Integer.parseInt(a[1]), 0, LanServer.LOBBY, LanWire.newKey(), x -> { });
        try {
            WifiClient.Dial d = Socket::new;
            WifiClient.Link l = new WifiClient.Link(ip, s.httpPort, room.codeKey(), WifiClient.print(s.modulus()));
            String qr = l.toString();
            check("the code's text: " + qr.length() + " letters", qr.length() == 58 && qr.equals(WifiClient.Link.of(" " + qr + "\n").toString()));
            check("the drawn code leads to the same place", qr.equals(new String(Qr.read(Qr.draw(qr.getBytes())))));
            for (String bad : new String[] {null, "", "https://example.com", "CTRNF1:", "CTRNF1:AAAA", qr.substring(0, 50), qr + "AAAA", "CTRNF1:####" + qr.substring(11)}) check("no code: " + bad, WifiClient.Link.of(bad) == null);
            try (java.net.ServerSocket there = new java.net.ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) { // 192.0.2.1 and 2001:db8:: never answer
                InetAddress six = InetAddress.getByName("2001:db8::1"), dead = InetAddress.getByName("192.0.2.1"), good = InetAddress.getByName("127.0.0.1");
                long t = System.nanoTime();
                try (Socket x = RelayLink.dial(new InetAddress[] {six, good}, there.getLocalPort(), 1500)) { check("a dead IPv6 address first: not waited for", x.getInetAddress().equals(good) && System.nanoTime() - t < 1_000_000_000L); }
                try (Socket x = RelayLink.dial(new InetAddress[] {dead, good}, there.getLocalPort(), 700)) { check("a dead address: the next one", x.getInetAddress().equals(good)); }
            }
            String far = new WifiClient.Link(RelayLink.address(1), 8080, l.code, l.print, Arrays.copyOf(l.print, 16)).toString();
            WifiClient.Link away = WifiClient.Link.of(far);
            check("an internet room's code: " + far.length() + " letters", far.startsWith("CTRNF2:") && far.length() == 74 && away.toString().equals(far) && away.host.equals(RelayLink.address(1)) && far.equals(new String(Qr.read(Qr.draw(far.getBytes())))));
            check("no mixed codes", WifiClient.Link.of(far.replace("F2", "F1")) == null && WifiClient.Link.of(qr.replace("F1", "F2")) == null && WifiClient.Link.of(new WifiClient.Link(RelayLink.address(1), 80, l.code, l.print).toString()) == null);
            String own = new WifiClient.Link(RelayLink.address(1), 8080, l.code, l.print, Arrays.copyOf(l.print, 16), "ctr-rooms.name.workers.dev").toString(); WifiClient.Link there2 = WifiClient.Link.of(own);
            check("a code with the host's own relay: " + own.length() + " letters", own.equals(far + "@ctr-rooms.name.workers.dev") && there2.service.equals("ctr-rooms.name.workers.dev") && Arrays.equals(there2.secret, away.secret) && away.service == null && own.equals(new String(Qr.read(Qr.draw(own.getBytes())))));
            for (String bad : new String[] {far + "@", far + "@a", far + "@127.0.0.1", far + "@[::1]", far + "@a.b@c.de", far + "@user:x@a.de", far + "@a.de/x", far + "@a.de:0", far + "@a.de:70000", far + "@a..de", far + "@-a.de", far + "@" + "a".repeat(64) + ".de", far + "@a b.de", qr + "@a.de"}) check("no code: ..." + bad.substring(bad.indexOf('@')), WifiClient.Link.of(bad) == null);
            check("a relay's address as typed", "ctr-rooms.x.workers.dev".equals(WifiClient.service(" https://CTR-rooms.x.workers.dev/ ")) && "a.de:8443".equals(WifiClient.service("wss://a.de:8443")) && WifiClient.service("http://a.de") == null && WifiClient.service("localhost") == null && WifiClient.service(null) == null);
            LanRoom pcs = new LanRoom("Host", GameInfo.USA, "b1", () -> now[0]); String pk = "ab".repeat(32);
            check("computers: not allowed", no(() -> pcs.ask("pc_a", pk, "10.0.0.2")).equals("computers"));
            pcs.computers(LanRoom.ASK); LanRoom.Player pa = pcs.ask("pc_a", pk, "10.0.0.2"); check("computers: the host is asked first", pa.asked && !pa.ready && pcs.get("pc_a") == null);
            check("computers: the one that waits is named to the host in the game", "pc_a".equals(pcs.waiting()));
            pcs.computers(LanRoom.ALWAYS); check("computers: always, also the one that waits", !pa.asked && pa.ready && pcs.get("pc_a") == pa);
            check("computers: nobody waits any more", pcs.waiting() == null);
            LanRoom.Player pb = pcs.ask("pc_b", "cd".repeat(32), "10.0.0.3"); check("computers: always, without a question", !pb.asked && pb.ready && pcs.get("pc_b") == pb);
            check("computers: always, but nobody's name is taken over", no(() -> pcs.ask("pc_a", "ef".repeat(32), "10.0.0.4")).equals("taken") && no(() -> pcs.ask("Host", pk, "10.0.0.4")).equals("taken"));
            pcs.computers(LanRoom.NO); check("computers: not allowed again, those inside stay", no(() -> pcs.ask("pc_c", pk, "10.0.0.5")).equals("computers") && pcs.get("pc_b") == pb);
            check("a public address is refused", WifiClient.Link.of(new WifiClient.Link(InetAddress.getByName("8.8.8.8"), 80, l.code, l.print).toString()) == null);

            WifiClient one = WifiClient.join(l, d, "Sara K", GameInfo.USA, "b1"), two = WifiClient.join(l, d, "sara_k", GameInfo.USA, "b1");
            check("names: " + one.name + " " + two.name, one.name.equals("Sara_K") && two.name.equals("sara_k_2") && one.host.equals("Host_1"));
            check("the host's key arrives", Arrays.equals(one.modulus, s.modulus()));
            check("both sides made the same key for the player, no two alike", room.get("Sara_K").key.equals(one.key) && room.get("sara_k_2").key.equals(two.key) && !one.key.equals(two.key));
            check("the key's bytes never went over the network", !one.key.contains(room.code()));
            check("signatures without salt, as the game wants them: " + salt(LanWire.newKey()), salt(LanWire.newKey()) == 0);
            // Android breaks the listening sockets when the Wi-Fi goes: here they are closed from outside
            for (String f : new String[] {"http", "lobby", "nat"}) { java.lang.reflect.Field x = LanServer.class.getDeclaredField(f); x.setAccessible(true); ((java.io.Closeable) x.get(s)).close(); }
            Thread.sleep(200); // a request at the very moment of closing may still get through
            boolean cut; try { two.state(false); cut = false; } catch (java.io.IOException e) { cut = true; }
            Thread.sleep(2500);
            check("listening sockets broken from outside come back, and the player is still in the room", cut && two.state(false).contains("Sara_K"));
            try (Socket t = new Socket(ip, LanServer.LOBBY)) { check("the lobby too", t.isConnected()); }
            check("and the address questions", Integer.valueOf(21).equals(asked(ip)));
            one.ready(true);
            check("everyone sees who is ready", two.state(false).contains("\"name\":\"Sara_K\",\"kind\":\"phone\",\"host\":false,\"ready\":true"));
            check("no key and no code in what is shown", !two.room.contains(one.key) && !two.room.contains(room.code()));
            byte[] wrong = l.code.clone(); wrong[3] ^= 1;
            check("another code", no(() -> WifiClient.join(new WifiClient.Link(ip, s.httpPort, wrong, l.print), d, "x", GameInfo.USA, "b1")).equals("code"));
            byte[] print = l.print.clone(); print[0] ^= 1;
            check("another host's key", no(() -> WifiClient.join(new WifiClient.Link(ip, s.httpPort, l.code, print), d, "xyz", GameInfo.USA, "b1")).equals("code"));
            room.leave("xyz");
            check("another edition", no(() -> WifiClient.join(l, d, "x", GameInfo.EUROPE, "b1")).equals("edition"));
            check("another version", no(() -> WifiClient.join(l, d, "x", GameInfo.USA, "b2")).equals("version"));
            for (int i = 0; i < 5; ++i) WifiClient.join(l, d, "P" + i, GameInfo.USA, "b1");
            check("eight at most", room.players().size() == 8 && no(() -> WifiClient.join(l, d, "x", GameInfo.USA, "b1")).equals("full"));
            for (int i = 0; i < 5; ++i) room.leave(LanRoom.gameName("P" + i));
            two.leave();
            check("left: " + no(() -> two.state(false)), room.players().size() == 2 && no(() -> two.state(false)).equals("gone"));

            now[0] += LanRoom.JOIN_MS + 1;
            check("the code runs out", no(() -> WifiClient.join(l, d, "late", GameInfo.USA, "b1")).equals("expired"));
            check("who is in stays in", one.state(false).contains("Sara_K"));
            room.newCode();
            check("the old code stays bad after a new one", no(() -> WifiClient.join(l, d, "late", GameInfo.USA, "b1")).equals("code"));
            WifiClient.Link l2 = new WifiClient.Link(ip, s.httpPort, room.codeKey(), l.print);
            room.start(true);
            check("not while they race", no(() -> WifiClient.join(l2, d, "late", GameInfo.USA, "b1")).equals("started") && one.state(true).contains("\"started\""));
            room.start(false);

            // away and back: a minute without a word keeps the place, two and a half do not
            now[0] += 60_000; room.sweep(); check("a minute away: still in", room.get("Sara_K") != null);
            now[0] += 100_000; room.sweep(); check("playing: never put out", room.get("Sara_K") != null);
            one.state(false); now[0] += 130_000; room.sweep(); check("two minutes away: out", room.get("Sara_K") == null && no(() -> one.state(false)).equals("gone"));

            // someone else answers in the host's place
            try (ServerSocket fake = new ServerSocket(0, 5, ip)) {
                Thread t = new Thread(() -> { try { for (;;) try (Socket c = fake.accept()) { c.getInputStream().read(new byte[2000]); String b = "{\"name\":\"abc\",\"room\":{}}"; c.getOutputStream().write(("HTTP/1.1 200 OK\r\nX-Wifi-Proof: 00 00\r\n\r\n" + b).getBytes()); } } catch (Exception e) { } });
                t.setDaemon(true); t.start();
                check("a false host is noticed", no(() -> WifiClient.join(new WifiClient.Link(ip, fake.getLocalPort(), l.code, l.print), d, "x", GameInfo.USA, "b1")).equals("code"));
            }
            byte[] junk = new byte[5000]; new Random(3).nextBytes(junk);
            for (int i = 0; i < 40; ++i) for (int port : new int[] {s.httpPort, LanServer.LOBBY}) try (Socket c = new Socket(ip, port)) { c.getOutputStream().write(junk, i * 10, 1 + i * 50); } catch (Exception e) { }
            WifiClient again = WifiClient.join(l2, d, "after", GameInfo.USA, "b1");
            check("rubbish on both ports: the room goes on", again.state(false).contains("after"));
            s.close();
            String gone = no(() -> again.state(false));
            check("the host closed: " + gone, gone.matches("(Connect|Socket|EOF|IO)Exception")); // refused, or cut in the moment of closing
            LanServer t = new LanServer(new LanRoom("Host_1", GameInfo.USA, "b1", () -> now[0]), ip, 20, 0, LanServer.LOBBY, LanWire.newKey(), x -> { });
            check("a new room at once on the same ports", t.lobbyPort == LanServer.LOBBY);
            t.close();
        } finally { s.close(); }
        for (String bad : new String[] {"8.8.8.8", "127.0.0.1", "100.64.0.1", "0.0.0.0", "169.254.1.1"}) {
            boolean refused = false;
            try { new LanServer(new LanRoom("Host_1", "x", "y", System::currentTimeMillis), InetAddress.getByName(bad), 24, 0, 0, LanWire.newKey(), x -> { }).close(); } catch (java.io.IOException e) { refused = true; }
            check("never opens on " + bad, refused);
        }

        for (int i = 2; i + 1 < a.length; i += 2) { // the player's own copies, only read
            File e = new File(a[i]);
            BootMaker.Elf elf = new BootMaker.Elf("eboot.bin", BootMaker.map(e));
            byte[] m = new byte[256]; new Random(i).nextBytes(m); m[0] |= (byte) 0x80;
            byte[] p = WifiPatch.make(elf, a[i + 1], m);
            java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(p).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            boolean usa = a[i + 1].equals(GameInfo.USA);
            check(a[i + 1] + ": four writes at the known places", p.length == 24 + 16 + 256 + 16 + 1 + 16 + 5 + 16 + 12 && b.getLong(16) == 4 && b.getLong(24) == (usa ? 0x1becfa1 : 0x1becf61) && b.getLong(32) == 256
                && Arrays.equals(Arrays.copyOfRange(p, 40, 296), m) && b.getLong(296) == 0x195ac4 && b.getLong(304) == 1 && p[312] == 1 && b.getLong(313) == 0xa22ff4 && b.getLong(321) == 5 && b.getLong(334) == 0xa22bd1 && b.getLong(342) == 12);
            check("an unknown track: the call goes to the free bytes, and from there to the game's own way out", (p[329] & 0xff) == 0xe8 && 0xa22ff4 + 5 + b.getInt(330) == 0xa22bd1
                && (p[356] & 0xff) == 0xe9 && 0xa22bd1 + 11 + b.getInt(357) == 0xa233bc && p[354] == 6 && (p[361] & 0xff) == 0xc3);
            byte[] pic = java.nio.ByteBuffer.allocate(24 + 16 + 4).order(java.nio.ByteOrder.LITTLE_ENDIAN).put(p, 0, 16).putLong(1).putLong(0x1000).putLong(4).putInt(7).array(), both = WifiPatch.merge(pic, p);
            check("two patch files as one", both.length == pic.length + p.length - 24 && both[16] == 5 && Arrays.equals(Arrays.copyOfRange(both, pic.length, both.length), Arrays.copyOfRange(p, 24, p.length)));
            check("never the same bytes twice", no(() -> WifiPatch.merge(p, p)).equals("IOException"));
            String other = usa ? GameInfo.EUROPE : GameInfo.USA;
            check("not with the other edition's places", no(() -> WifiPatch.make(elf, other, m)).equals("IOException"));
            check("nor for an unknown edition", no(() -> WifiPatch.make(elf, "CUSA00000", m)).equals("IOException"));
        }
        System.out.println("WifiTest: " + passed + " passed, " + failed + " failed");
        System.exit(failed > 0 ? 1 : 0);
    }
}

package dev.ctrnf.testapp;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

/** A phone in someone else's Wi-Fi room: what the QR code says, joining with it, and the room as the host tells it. Every
 *  request and every answer is proved with the code or the player's own key (LanServer), so nobody else on the network can
 *  join, answer in the host's place or put a player out. Plain sockets, plain Java. */
final class WifiClient {
    /** What the QR code holds: where the host is, the join code, and the first half of the fingerprint of the host's key. For an
     *  internet room (RelayLink) there is no address but the room's secret, and the host is always player 1; where the host uses a
     *  relay of their own, "@" and its address follow, so that the others need not set anything. */
    static final class Link {
        static final String MARK = "CTRNF1:";
        static final String FAR = "CTRNF2:";
        final InetAddress host; final int port; final byte[] code, print, secret; // secret: null on Wi-Fi
        final String service; // the relay; null: the app's own
        Link(InetAddress host, int port, byte[] code, byte[] print) { this(host, port, code, print, null, null); }
        Link(InetAddress host, int port, byte[] code, byte[] print, byte[] secret) { this(host, port, code, print, secret, null); }
        Link(InetAddress host, int port, byte[] code, byte[] print, byte[] secret, String service) { this.service = service; this.host = host; this.port = port; this.code = code; this.print = print; this.secret = secret; }
        @Override public String toString() {
            return (secret == null ? MARK : FAR) + Base64.getUrlEncoder().withoutPadding().encodeToString(LanWire.join(secret == null ? host.getAddress() : secret, new byte[] {(byte) (port >> 8), (byte) port}, code, print)) + (service == null ? "" : "@" + service);
        }
        boolean sameRoom(byte[] other) { return secret != null && Arrays.equals(secret, other); }
        /** null: no code of this app's rooms, or one that leads off the private network. */
        static Link of(String text) {
            text = text == null ? "" : text.trim();
            boolean far = text.startsWith(FAR);
            if (!far && !text.startsWith(MARK)) return null;
            int at = text.indexOf('@');
            String service = at < 0 ? null : service(text.substring(at + 1));
            if (at >= 0 && (!far || service == null)) return null;
            if (at >= 0) text = text.substring(0, at);
            try {
                byte[] b = Base64.getUrlDecoder().decode(text.substring(MARK.length()));
                if (b.length != (far ? 50 : 38)) return null;
                if (far) {
                    int p = (b[16] & 0xff) << 8 | b[17] & 0xff;
                    return p > 1023 ? new Link(RelayLink.address(1), p, Arrays.copyOfRange(b, 18, 34), Arrays.copyOfRange(b, 34, 50), Arrays.copyOf(b, 16), service) : null;
                }
                InetAddress a = InetAddress.getByAddress(Arrays.copyOf(b, 4));
                int port = (b[4] & 0xff) << 8 | b[5] & 0xff;
                return LanServer.allowed(a) && !LanServer.relayed(a) && port > 0 ? new Link(a, port, Arrays.copyOfRange(b, 6, 22), Arrays.copyOfRange(b, 22, 38)) : null;
            } catch (IllegalArgumentException | java.net.UnknownHostException e) { return null; }
        }
    }
    /** A relay's address as typed or pasted, cleaned: a host name, perhaps with a port. null: not one. Only names, so that its
     *  certificate can be checked; the connection is always wss. */
    static String service(String typed) {
        String s = typed == null ? "" : typed.trim().toLowerCase(java.util.Locale.ROOT).replaceFirst("^(https|wss)://", "").replaceFirst("/$", "");
        if (s.length() > 120 || !s.matches("([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z][a-z0-9-]{0,61}[a-z0-9](:[0-9]{1,5})?")) return null;
        int c = s.indexOf(':');
        return c < 0 || Integer.parseInt(s.substring(c + 1)) > 0 && Integer.parseInt(s.substring(c + 1)) < 65536 ? s : null;
    }
    static byte[] print(byte[] modulus) { return Arrays.copyOf(LanWire.hash("SHA-256", modulus), 16); }

    /** why: expired, code, edition, version, full, started, closed, gone, or "" where the host was reached but said nothing we know. */
    static final class No extends Exception { final String why; No(String why) { super(why); this.why = why; } }
    interface Dial { Socket open() throws IOException; }

    final Link link; final String name, host, key; final byte[] modulus; final int lobby;
    volatile String room; // the last LanRoom.json
    /** Everyone's way to the host, as the host last said. */
    volatile java.util.List<Quality.Way> ways = new java.util.ArrayList<>();
    private final Dial dial;

    private WifiClient(Link link, Dial dial, String name, String host, String key, byte[] modulus, int lobby, String room) {
        this.link = link; this.dial = dial; this.name = name; this.host = host; this.key = key; this.modulus = modulus; this.lobby = lobby; this.room = room;
    }

    static WifiClient join(Link l, Dial dial, String name, String edition, String build) throws IOException, No {
        String nonce = LanWire.hex(LanWire.random(16));
        String body = "{\"name\":" + LanWire.json(name) + ",\"edition\":" + LanWire.json(edition) + ",\"build\":" + LanWire.json(build) + "}";
        Map<String, Object> a = ask(l, dial, l.code, nonce, "", "/wifi/join", body);
        String given = MiniJson.text(a, "name"), hex = MiniJson.text(a, "modulus"), host = MiniJson.text(a, "host");
        if (!hex.matches("[0-9a-f]{512}") || !given.matches("[A-Za-z0-9_-]{3,16}") || !host.matches("[A-Za-z0-9_-]{3,16}")) throw new No("");
        byte[] modulus = LanWire.unhex(hex);
        if (!LanWire.same(LanWire.hex(print(modulus)), LanWire.hex(l.print))) throw new No("code");
        int lobby = (int) MiniJson.number(a, "lobby", 0);
        if (lobby != LanServer.LOBBY) throw new No("version");
        return new WifiClient(l, dial, given, host, LanRoom.key(l.code, nonce, given), modulus, lobby, "{}").room(a);
    }
    private WifiClient room(Map<String, Object> a) { room = write(a.get("room")); return this; }

    /** The room now; also says that this player is still here. */
    String state(boolean playing) throws IOException, No { Map<String, Object> a = ask("/wifi/state?playing=" + (playing ? 1 : 0)); ways = ways(a); return room = write(a); }
    static java.util.List<Quality.Way> ways(Map<String, Object> a) {
        java.util.List<Quality.Way> all = new java.util.ArrayList<>();
        for (Object x : MiniJson.array(a.get("ways"))) {
            Map<String, Object> m = MiniJson.object(x);
            if (!MiniJson.text(m, "name").matches("[A-Za-z0-9_-]{3,16}") || all.size() == LanRoom.MAX) continue;
            Quality.Way w = new Quality.Way(MiniJson.text(m, "name"), (int) MiniJson.number(m, "at", 0));
            w.ping = (int) MiniJson.number(m, "ping", -1); w.jitter = (int) MiniJson.number(m, "jitter", -1);
            w.playing = Boolean.TRUE.equals(m.get("playing"));
            all.add(w);
        }
        return all;
    }
    void ready(boolean on) throws IOException, No { room = write(ask("/wifi/ready?on=" + (on ? 1 : 0))); }
    void leave() throws IOException, No { ask("/wifi/leave"); }
    private Map<String, Object> ask(String path) throws IOException, No { return ask(link, dial, key.getBytes(StandardCharsets.US_ASCII), LanWire.hex(LanWire.random(16)), name, path, ""); }

    private static Map<String, Object> ask(Link l, Dial dial, byte[] with, String nonce, String name, String path, String body) throws IOException, No {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        try (Socket s = dial.open()) {
            s.connect(new InetSocketAddress(l.host, l.port), 4000);
            s.setSoTimeout(5000);
            s.getOutputStream().write(LanWire.join(("POST " + path + " HTTP/1.1\r\nHost: " + l.host.getHostAddress() + "\r\n" + (name.isEmpty() ? "" : "X-Wifi-Name: " + name + "\r\n")
                + LanServer.PROOF + ": " + nonce + " " + LanWire.proof(with, "POST", path, nonce, body) + "\r\nContent-Length: " + b.length + "\r\n\r\n").getBytes(StandardCharsets.ISO_8859_1), b));
            s.getOutputStream().flush();
            InputStream in = new BufferedInputStream(s.getInputStream());
            String first = line(in), proof = "";
            for (String h; !(h = line(in)).isEmpty(); ) if (h.regionMatches(true, 0, LanServer.PROOF + ":", 0, LanServer.PROOF.length() + 1)) proof = h.substring(LanServer.PROOF.length() + 1).trim();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] part = new byte[4096];
            for (int n; (n = in.read(part)) > 0; ) { o.write(part, 0, n); if (o.size() > 1 << 16) throw new IOException("too long an answer"); }
            String text = new String(o.toByteArray(), StandardCharsets.UTF_8);
            Map<String, Object> a;
            try { a = MiniJson.object(MiniJson.parse(text)); } catch (IllegalArgumentException e) { throw new IOException("not the app at the other end"); }
            boolean good = proof.equals(nonce + " " + LanWire.proof(with, "reply", nonce, text));
            if (first.contains(" 200 ") && good) return a;
            if (first.contains(" 200 ")) throw new No("code"); // an answer that the host did not make
            throw new No(MiniJson.text(a, "why"));
        }
    }
    private static String line(InputStream in) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int c; (c = in.read()) != '\n'; ) { if (c < 0 || b.length() > 4096) throw new IOException("an answer cut short"); if (c != '\r') b.append((char) c); }
        return b.toString();
    }
    /** The parsed answer as JSON text again (the room's own fields only). */
    private static String write(Object v) {
        Map<String, Object> m = MiniJson.object(v);
        StringBuilder b = new StringBuilder("{\"state\":" + LanWire.json(MiniJson.text(m, "state")) + ",\"players\":[");
        String comma = "";
        for (Object x : MiniJson.array(m.get("players"))) {
            Map<String, Object> p = MiniJson.object(x);
            b.append(comma).append("{\"name\":").append(LanWire.json(MiniJson.text(p, "name"))).append(",\"kind\":").append(LanWire.json(MiniJson.text(p, "kind")));
            for (String k : new String[] {"host", "ready", "playing"}) b.append(",\"").append(k).append("\":").append(Boolean.TRUE.equals(p.get(k)));
            b.append('}');
            comma = ",";
        }
        return b.append("]}").toString();
    }
}

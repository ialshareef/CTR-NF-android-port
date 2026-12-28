package dev.ctrnf.testapp;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** A room over the internet, for a game that only knows a local network.
 *
 *  Every phone keeps one WebSocket to a small relay (relay/). Player k of the room is 127.77.0.k on EVERY phone: what the game
 *  sends there is carried to that player's phone and comes out as if player k had sent it from the same address and port. The
 *  host is player 1, and his LanServer listens on 127.77.0.1 as it otherwise does on his Wi-Fi address. No VPN, no root, and no
 *  change to the game.
 *
 *  Where two phones can reach each other straight, the game's quick messages skip the relay (DirectPath).
 *
 *  A line that breaks for some seconds is not the end of the game's connections: what goes through them is numbered, kept until the
 *  other phone has it, and sent again when both are back (Kept).
 *
 *  The relay passes on what it cannot read: everything is encrypted with a key made from the room's secret, which only the
 *  players have (AES-GCM; who it is from and for, and its number, are part of what is checked). Plain Java (no Android). */
final class RelayLink implements AutoCloseable {
    interface Log { void line(String s); }
    static final int MOST = 8;
    private static final int UDP = 1, OPEN = 2, DATA = 3, END = 4, DATA_BACK = 5, END_BACK = 6, ECHO = 7, ECHO_BACK = 8, WHERE = 9, SURE = 10, HAVE = 11, HELLO = 12, BYE = 13;
    private static final int FULL = 256 << 10, LATE = 48 << 10, GATHER_MS = 4, MOST_MESSAGE = 1 << 17, MOST_PART = 8 << 10;

    /** The refusal of the relay: its HTTP status (404 no such room, 409 full or taken, 410 ended for this version, 429 too many or the day's share used up). */
    static final class Refused extends IOException { final int status; Refused(int s) { super("the relay said " + s); status = s; } }

    static InetAddress address(int player) {
        try { return InetAddress.getByAddress(new byte[] {127, 77, 0, (byte) player}); } catch (java.net.UnknownHostException e) { throw new AssertionError(e); }
    }
    /** The game's own port, another one for each player: on this phone 127.77.0.k must be free on the port of player k. */
    static int gamePort(int player) { return 3100 + 20 * player; }

    final int me;
    private final byte[] secret;
    private final SecretKeySpec key;
    private final String token = LanWire.hex(LanWire.random(16));
    private final URI relay;
    private final int[] tcp;
    private final Log log;
    private volatile boolean stopped;
    private volatile Socket line;
    private volatile OutputStream out;
    private final Map<Integer, DatagramSocket> doors = new ConcurrentHashMap<>(); // player << 16 | port
    private final Map<Integer, Socket> mine = new ConcurrentHashMap<>(), theirs = new ConcurrentHashMap<>(); // player << 16 | number
    private final AtomicInteger numbers = new AtomicInteger();
    private final long[] sent = new long[256], got = new long[256];
    private final boolean[] here = new boolean[256];
    private final java.util.List<ServerSocket> listeners = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Who tells a phone how it is seen from outside; null: everything over the relay (tests). */
    static volatile String stun = "stun.cloudflare.com:3478,turn.cloudflare.com:3478";
    private volatile DirectPath direct;
    /** Of these messages, straight to the other phones. */
    volatile long straight;
    volatile long messagesOut, bytesOut, bytesIn, dropped;
    /** ms to the relay and back, -1 while unknown. */
    volatile int ping = -1;
    private volatile long asked;
    /** ms to each player and back, through the relay and both phones' lines: what the players feel. By player, with the time of the answer. */
    private final int[] trip = new int[MOST + 1];
    private final long[] answered = new long[MOST + 1];
    private static final long ECHO_NS = 1_500_000_000L;
    private final Quality[] quality = new Quality[MOST + 1];
    { for (int k = 1; k <= MOST; k++) quality[k] = new Quality(3_000_000_000L); }
    /** The farthest player of those here, ms there and back; -1: nobody here, or no answer in the last ten seconds. */
    int trip() {
        int most = -1;
        for (int k = 1; k <= MOST; k++) most = Math.max(most, trip(k));
        return most;
    }
    /** The same for one player. */
    int trip(int k) {
        DirectPath p = direct;
        int ms = p == null ? -1 : p.trip(k);
        if (ms < 0 && out != null) synchronized (trip) { if (here[k] && answered[k] != 0 && System.nanoTime() - answered[k] < 10_000_000_000L) ms = trip[k]; }
        return ms;
    }
    /** Ping, jitter and loss, each of the player where it is worst. */
    Quality.Health health() {
        Quality.Health h = new Quality.Health();
        DirectPath p = direct;
        long now = System.nanoTime();
        h.ping = trip();
        h.connected = connected();
        for (int k = 1; k <= MOST; k++) {
            Quality q = p == null ? null : p.quality(k);
            if (q != null) h.near++;
            else if (here[k]) q = quality[k];
            else continue;
            h.players++;
            Quality.Way w = new Quality.Way("Player " + k, k);
            w.near = p != null && p.quality(k) != null;
            w.ping = trip(k); w.jitter = q.jitter(); w.loss = q.loss(now);
            h.ways.add(w);
            h.jitter = Math.max(h.jitter, w.jitter);
            h.loss = Math.max(h.loss, w.loss);
        }
        return h;
    }
    /** How many players are reached without the relay now. */
    int near() {
        DirectPath p = direct;
        int n = 0;
        if (p != null) for (int k = 1; k <= MOST; k++) if (p.trip(k) >= 0) n++;
        return n;
    }

    /** The game's connections to one player. Each piece has a number and stays here until he says that he has it. When a line broke, both
     *  say hello: which count they are in (a name made at random) and which number they expect; the rest goes out again. Guarded by waiting. */
    private static final class Kept {
        final ArrayDeque<byte[]> all = new ArrayDeque<>(); // the oldest first
        int bytes;
        long first, next, want, had, hadAt; // numbers: of the oldest kept, of the next new one, of the one expected from him; what he was told of that, and when
        long mine = name(), his; // 0: he has not said hello yet
        boolean ready; // he has said hello on this line
        long lost; // since when he, or this phone, is away
        static long name() { return 1 + (new java.security.SecureRandom().nextLong() >>> 1); }
        void had(long n) { while (first < n && !all.isEmpty()) { bytes -= all.poll().length; first++; } }
        void restart() { all.clear(); bytes = 0; first = next = want = had = his = 0; ready = false; }
    }
    private final Kept[] kept = new Kept[MOST + 1];
    { for (int k = 1; k <= MOST; k++) kept[k] = new Kept(); }
    static final long AWAY_NS = 20_000_000_000L;

    /** What waits to be sent, by player. Guarded by itself. */
    private final Map<Integer, ArrayDeque<byte[]>> waiting = new java.util.TreeMap<>();
    private int waitingBytes;

    /** relay: wss://host (or ws:// for tests). tcp: the host's ports a guest's game may connect to. */
    RelayLink(URI relay, byte[] secret, boolean host, int[] tcp, Log log) throws IOException {
        if (secret.length != 16) throw new IllegalArgumentException("secret");
        this.relay = relay; this.secret = secret.clone(); this.tcp = tcp.clone(); this.log = log;
        key = new SecretKeySpec(LanWire.sha256mac(secret, "CTRNF relay key".getBytes(StandardCharsets.US_ASCII)), "AES");
        int place = 0;
        for (int i = 1; place == 0; i++) try { place = connect(host); } // the first tries may meet Cloudflare on the wrong foot
        catch (Refused | java.net.UnknownHostException e) { throw e; }
        catch (IOException e) { if (i == 3) throw e; try { Thread.sleep(1000); } catch (InterruptedException x) { throw e; } }
        me = place;
        try {
            if (me != 1) {
                for (int port : tcp) listen(port);
                door(1, LanServer.LOBBY);
            }
            for (int k = 1; k <= MOST; k++) if (k != me) door(k, gamePort(k));
        } catch (IOException e) { close(); throw e; }
        if (stun != null) try {
            direct = new DirectPath(me, key, new DatagramSocket(), stun, null, new DirectPath.Relay() {
                @Override public void tell(int k, byte[] where) { put(k, record(WHERE, 0, 0, where, where.length)); }
                @Override public void taken(int from, byte[] r) {
                    ByteBuffer b = ByteBuffer.wrap(r);
                    if (r.length < 7 || b.get() != UDP) return;
                    int x = b.getShort() & 0xffff, y = b.getShort() & 0xffff;
                    if ((b.getShort() & 0xffff) == r.length - 7) record(from, UDP, x, y, Arrays.copyOfRange(r, 7, r.length));
                }
                @Override public void log(String s) { log.line(s); }
            });
        } catch (IOException e) { log.line("direct: not here: " + e.getMessage()); }
        run("relay-in", () -> reading(host));
        run("relay-out", this::writing);
    }
    static String room(byte[] secret) { return LanWire.hex(Arrays.copyOf(LanWire.sha256mac(secret, "CTRNF relay room".getBytes(StandardCharsets.US_ASCII)), 16)); }
    private static void run(String name, Runnable r) { Thread t = new Thread(r, name); t.setDaemon(true); t.start(); }
    private static void shut(java.io.Closeable c) { if (c != null) try { c.close(); } catch (IOException ignored) { } }
    boolean connected() { return out != null; }
    /** How often the relay was reached: what it was told before the last time, it has forgotten. */
    volatile int lines;
    /** The host's word to the relay itself (a public room). Not on the UI thread. */
    void say(String text) throws IOException { OutputStream o = out; if (o == null) throw new IOException("not connected"); frame(o, 1, text.getBytes(StandardCharsets.US_ASCII)); }
    /** Given up: a minute without the relay, or it no longer knows the room. */
    boolean over() { return stopped; }

    // ---- the WebSocket (RFC 6455, client side) ----
    /** The first address that answers, IPv4 before IPv6: home networks often hand out IPv6 addresses that lead nowhere. */
    static Socket dial(java.net.InetAddress[] all, int port, int ms) throws IOException {
        java.net.InetAddress[] order = all.clone();
        java.util.Arrays.sort(order, java.util.Comparator.comparing(a -> !(a instanceof java.net.Inet4Address))); // keeps the order within each kind
        IOException last = new java.net.UnknownHostException("no address");
        for (java.net.InetAddress a : order) {
            Socket s = new Socket();
            try { s.connect(new InetSocketAddress(a, port), ms); return s; }
            catch (IOException e) { shut(s); last = e; }
        }
        throw last;
    }
    private int connect(boolean host) throws IOException {
        boolean tls = "wss".equals(relay.getScheme());
        int port = relay.getPort() > 0 ? relay.getPort() : tls ? 443 : 80;
        Socket s = dial(java.net.InetAddress.getAllByName(relay.getHost()), port, 4000);
        try {
            s.setTcpNoDelay(true);
            s.setSoTimeout(10_000);
            if (tls) {
                javax.net.ssl.SSLSocket t = (javax.net.ssl.SSLSocket) ((javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault()).createSocket(s, relay.getHost(), port, true);
                javax.net.ssl.SSLParameters p = t.getSSLParameters();
                p.setEndpointIdentificationAlgorithm("HTTPS"); // the certificate must be this host's
                t.setSSLParameters(p);
                t.startHandshake();
                s = t;
            }
            String nonce = Base64.getEncoder().encodeToString(LanWire.random(16));
            s.getOutputStream().write(("GET /r/" + room(secret) + " HTTP/1.1\r\nHost: " + relay.getHost() + (relay.getPort() > 0 ? ":" + port : "")
                + "\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: " + nonce
                + "\r\nX-Room-Token: " + token + "\r\nX-Room-Role: " + (host ? "host" : "guest") + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(s.getInputStream()));
            String[] first = headline(in).split(" ");
            int status = first.length > 1 && first[1].matches("[0-9]{3}") ? Integer.parseInt(first[1]) : 0;
            String accept = "", h;
            boolean words = false;
            while (!(h = headline(in)).isEmpty()) {
                String low = h.toLowerCase(java.util.Locale.ROOT);
                if (low.startsWith("sec-websocket-accept:")) accept = h.substring(21).trim();
                else if (low.startsWith("content-length:")) words = !low.substring(15).trim().equals("0");
                else if (low.startsWith("transfer-encoding:")) words = true;
            }
            // the relay refuses without a word; "error code: 1042" and the like are Cloudflare's own, and pass
            if (status != 101) { if (status == 429) throw new Refused(status); if (words || status >= 500 || status == 0) throw new IOException("the relay is not ready (" + status + ")"); throw new Refused(status); }
            if (!accept.equals(Base64.getEncoder().encodeToString(LanWire.hash("SHA-1", (nonce + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII))))) throw new IOException("not a WebSocket");
            input = in;
            byte[] hello = message(s.getOutputStream());
            String[] w = new String(hello, StandardCharsets.US_ASCII).split(" ");
            int k = text && w.length == 2 && w[0].equals("me") && w[1].matches("[1-8]") ? Integer.parseInt(w[1]) : 0;
            if (k == 0 || host != (k == 1) || had != 0 && k != had) throw new IOException("the relay gave no place");
            s.setSoTimeout(45_000); // a ping goes out every 15 seconds, so silence means the line is dead
            line = s; out = s.getOutputStream(); had = k; lines++;
            if (stopped) throw new IOException("closed");
            return k;
        } catch (IOException | RuntimeException e) { shut(s); throw e; }
    }
    private static String headline(InputStream in) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int c; (c = in.read()) != '\n'; ) { if (c < 0 || b.length() > 4096) throw new IOException("no answer"); if (c != '\r') b.append((char) c); }
        return b.toString();
    }
    private int had; // the place given the first time
    private DataInputStream input;
    private boolean text; // the kind of the message read last
    /** The next whole message; answers pings on the way. */
    private byte[] message(OutputStream o) throws IOException {
        java.io.ByteArrayOutputStream whole = new java.io.ByteArrayOutputStream();
        while (true) {
            int a = input.readUnsignedByte(), b = input.readUnsignedByte(), op = a & 15;
            long n = b & 127;
            if (n == 126) n = input.readUnsignedShort(); else if (n == 127) n = input.readLong();
            if ((b & 128) != 0 || n < 0 || n + whole.size() > MOST_MESSAGE) throw new IOException("a wrong frame");
            byte[] d = new byte[(int) n];
            input.readFully(d);
            if (op == 8) throw new IOException("closed by the relay");
            if (op == 9) { frame(o, 10, d); continue; }
            if (op == 10) { if (asked != 0) ping = (int) ((System.nanoTime() - asked) / 1_000_000); continue; }
            if (op != 0) text = op == 1;
            whole.write(d);
            if ((a & 128) != 0) return whole.toByteArray();
        }
    }
    private static void frame(OutputStream o, int op, byte[] d) throws IOException {
        byte[] mask = LanWire.random(4);
        ByteBuffer b = ByteBuffer.allocate(d.length + 14);
        b.put((byte) (128 | op));
        if (d.length < 126) b.put((byte) (128 | d.length)); else if (d.length < 65536) b.put((byte) 254).putShort((short) d.length); else b.put((byte) 255).putLong(d.length);
        b.put(mask);
        for (int i = 0; i < d.length; i++) b.put((byte) (d[i] ^ mask[i & 3]));
        synchronized (o) { o.write(b.array(), 0, b.position()); o.flush(); }
    }

    private void reading(boolean host) {
        long lost = 0;
        while (!stopped) {
            try {
                if (out == null) { connect(host); lost = 0; log.line("relay: connected again"); }
                byte[] d = message(out);
                if (text) told(new String(d, StandardCharsets.US_ASCII)); else { bytesIn += d.length; taken(d); }
            } catch (IOException | RuntimeException e) {
                if (stopped) return;
                shut(line);
                if (out != null) { log.line("relay: the line is lost: " + e.getMessage()); lost = System.nanoTime(); }
                out = null;
                for (int k = 1; k <= MOST; k++) away(k);
                if (e instanceof Refused && ((Refused) e).status != 429 && !(((Refused) e).status == 404 && System.nanoTime() - lost < AWAY_NS) /* the host's line broke too */ || System.nanoTime() - lost > 60_000_000_000L) { log.line("relay: given up"); close(); return; }
                try { Thread.sleep(System.nanoTime() - lost < 300_000_000L ? 200 : 1000); } catch (InterruptedException x) { return; }
            }
        }
    }
    /** "in 3", "out 3": who is at the relay. */
    private void told(String s) {
        String[] w = s.split(" ");
        if (w.length != 2 || !w[1].matches("[1-8]")) return;
        int k = Integer.parseInt(w[1]);
        synchronized (trip) { answered[k] = 0; }
        if (k <= MOST) quality[k].clear();
        if (w[0].equals("in")) { hello(k); synchronized (got) { got[k] = 0; here[k] = true; } }
        else if (w[0].equals("out")) { away(k); here[k] = false; }
        if (direct != null) direct.here(k, w[0].equals("in"));
        log.line("relay: player " + k + " " + w[0]);
    }
    /** He, or this phone, has no line for now. */
    private void away(int k) {
        synchronized (waiting) {
            if (kept[k].lost == 0 && (kept[k].his != 0 || here[k])) kept[k].lost = System.nanoTime();
            kept[k].ready = false;
            unsent(k);
        }
    }
    private void hello(int k) {
        synchronized (waiting) {
            Kept p = kept[k];
            p.lost = 0; p.ready = false;
            unsent(k);
            queue(k, record(HELLO, 0, 0, ByteBuffer.allocate(24).putLong(p.mine).putLong(p.his).putLong(p.want).array(), 24));
        }
    }
    private void hello(int k, long name, long knows, long wants) {
        Kept p = kept[k];
        boolean other;
        synchronized (waiting) { other = p.his != 0 && p.his != name; }
        if (other) gone(k); // another phone in his place, or he has given the old connections up
        synchronized (waiting) {
            if (other) p.restart();
            p.his = name;
            p.had(knows == p.mine ? wants : 0);
            ArrayDeque<byte[]> q = waiting.get(k);
            if (q != null) for (java.util.Iterator<byte[]> i = q.iterator(); i.hasNext(); ) { byte[] r = i.next(); if (r[0] == SURE) { i.remove(); waitingBytes -= r.length; } }
            for (byte[] r : p.all) queue(k, r);
            p.ready = true;
        }
    }
    /** He does not come back: the connections end, and a new count begins. */
    private void over(int k) { gone(k); synchronized (waiting) { kept[k].restart(); kept[k].mine = Kept.name(); kept[k].lost = 0; } }
    private void unsent(int k) { ArrayDeque<byte[]> q = waiting.remove(k); if (q != null) { for (byte[] r : q) waitingBytes -= r.length; waiting.notifyAll(); } }
    private void queue(int k, byte[] r) { waiting.computeIfAbsent(k, x -> new ArrayDeque<>()).add(r); waitingBytes += r.length; waiting.notifyAll(); }
    /** What must arrive. */
    private void sure(int to, byte[] record, boolean mayWait) {
        synchronized (waiting) {
            Kept p = kept[to];
            while (mayWait && p.bytes > FULL && !stopped) try { waiting.wait(1000); } catch (InterruptedException e) { return; }
            byte[] r = record(SURE, 0, 0, LanWire.join(ByteBuffer.allocate(8).putLong(p.next++).array(), record), 8 + record.length);
            p.all.add(r); p.bytes += r.length;
            if (p.ready) queue(to, r);
        }
    }
    private void gone(int k) {
        for (Map<Integer, Socket> m : java.util.List.of(mine, theirs)) for (Map.Entry<Integer, Socket> e : m.entrySet()) if (e.getKey() >> 16 == k) { m.remove(e.getKey()); shut(e.getValue()); }
        synchronized (waiting) { unsent(k); }
    }

    // ---- sending ----
    private static byte[] record(int kind, int a, int b, byte[] d, int n) {
        ByteBuffer r = ByteBuffer.allocate(7 + n);
        r.put((byte) kind).putShort((short) a).putShort((short) b).putShort((short) n).put(d, 0, n);
        return r.array();
    }
    private void put(int to, byte[] record) {
        synchronized (waiting) {
            if (waitingBytes > LATE || out == null) { dropped++; return; } // a late position is worth nothing: the next is on its way
            queue(to, record);
        }
    }
    /** One of the game's quick messages: straight where that works; over the relay where not, and over both while in doubt. */
    private void send(int to, byte[] record) {
        DirectPath p = direct;
        if (p != null && p.send(to, record)) { straight++; return; }
        put(to, record);
    }
    /** What gathers within a few milliseconds leaves as one message: the relay's free share is counted in messages. */
    private void writing() {
        long pinged = System.nanoTime(), echoed = 0;
        while (!stopped) try {
            OutputStream o;
            Map<Integer, byte[]> parts = new java.util.TreeMap<>();
            synchronized (waiting) { if (waiting.isEmpty()) waiting.wait(1000); }
            Thread.sleep(GATHER_MS);
            o = out;
            for (int k = 1; k <= MOST; k++) {
                boolean end;
                synchronized (waiting) {
                    Kept p = kept[k];
                    end = p.lost != 0 && System.nanoTime() - p.lost > AWAY_NS;
                    if (p.ready && p.want != p.had && (p.want - p.had >= 8 || System.nanoTime() - p.hadAt > 2_000_000_000L)) { p.had = p.want; p.hadAt = System.nanoTime(); queue(k, record(HAVE, 0, 0, ByteBuffer.allocate(8).putLong(p.want).array(), 8)); }
                }
                if (end) over(k);
            }
            if (o != null && System.nanoTime() - pinged > 15_000_000_000L) { asked = pinged = System.nanoTime(); frame(o, 9, new byte[0]); }
            if (o == null) continue;
            if (System.nanoTime() - echoed > ECHO_NS) {
                echoed = System.nanoTime();
                byte[] now = ByteBuffer.allocate(8).putLong(echoed).array();
                for (int k = 1; k <= MOST; k++) if (k != me && here[k] && !(direct != null && direct.trip(k) >= 0)) { quality[k].asked(echoed); put(k, record(ECHO, 0, 0, now, 8)); }
            }
            synchronized (waiting) {
                for (java.util.Iterator<Map.Entry<Integer, ArrayDeque<byte[]>>> i = waiting.entrySet().iterator(); i.hasNext(); ) {
                    Map.Entry<Integer, ArrayDeque<byte[]>> e = i.next();
                    java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                    while (!e.getValue().isEmpty() && (b.size() == 0 || b.size() + e.getValue().peek().length <= MOST_PART)) { byte[] r = e.getValue().poll(); waitingBytes -= r.length; b.write(r, 0, r.length); }
                    if (e.getValue().isEmpty()) i.remove();
                    parts.put(e.getKey(), b.toByteArray());
                }
                waiting.notifyAll();
            }
            java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
            for (Map.Entry<Integer, byte[]> e : parts.entrySet()) {
                byte[] c = seal(e.getKey(), e.getValue());
                all.write(e.getKey()); all.write(c.length >> 8); all.write(c.length); all.write(c, 0, c.length);
            }
            if (all.size() == 0) continue;
            messagesOut++; bytesOut += all.size();
            frame(o, 2, all.toByteArray());
        } catch (IOException e) { shut(line); /* the reader connects again */ try { Thread.sleep(200); } catch (InterruptedException x) { return; } }
        catch (InterruptedException e) { return; }
    }
    private synchronized byte[] seal(int to, byte[] records) {
        try {
            byte[] nonce = LanWire.random(12);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            c.updateAAD(new byte[] {(byte) me, (byte) to});
            return LanWire.join(nonce, c.doFinal(LanWire.join(ByteBuffer.allocate(8).putLong(++sent[to]).array(), records)));
        } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    // ---- receiving ----
    private void taken(byte[] d) throws IOException {
        for (int at = 0; at + 3 <= d.length; ) {
            int from = d[at] & 0xff, n = (d[at + 1] & 0xff) << 8 | d[at + 2] & 0xff;
            if (at + 3 + n > d.length || from < 1 || from > MOST || from == me || n < 36) throw new IOException("a wrong message");
            byte[] open;
            try {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, d, at + 3, 12));
                c.updateAAD(new byte[] {(byte) from, (byte) me});
                open = c.doFinal(d, at + 15, n - 12);
            } catch (java.security.GeneralSecurityException e) { throw new IOException("a message nobody here wrote"); }
            at += 3 + n;
            ByteBuffer b = ByteBuffer.wrap(open);
            long number = b.getLong();
            synchronized (got) { if (number <= got[from]) continue; got[from] = number; } // never the same one twice
            while (b.remaining() >= 7) {
                int kind = b.get(), x = b.getShort() & 0xffff, y = b.getShort() & 0xffff;
                byte[] r = new byte[Math.min(b.getShort() & 0xffff, b.remaining())];
                b.get(r);
                record(from, kind, x, y, r);
            }
        }
    }
    private void record(int from, int kind, int x, int y, byte[] d) {
        int id = from << 16 | x;
        switch (kind) {
            case UDP: // only to the room's introductions (at the host) and to the game
                if (!(y == LanServer.LOBBY && me == 1) && y < 3075 || y > 3300 || x < 1024) return;
                try { door(from, x).send(new DatagramPacket(d, d.length, address(me), y)); } catch (IOException | RuntimeException e) { dropped++; }
                return;
            case OPEN: {
                boolean known = false;
                for (int p : tcp) known |= p == y;
                if (me != 1 || !known || theirs.size() >= 48) { sure(from, record(END_BACK, x, 0, d, 0), false); return; }
                Socket s = new Socket();
                try {
                    s.bind(new InetSocketAddress(address(from), 0)); // the server sees which player it is
                    s.connect(new InetSocketAddress(address(1), y), 2000);
                    s.setTcpNoDelay(true);
                } catch (IOException e) { shut(s); sure(from, record(END_BACK, x, 0, d, 0), false); return; }
                theirs.put(id, s);
                run("relay-tcp", () -> pump(s, from, x, DATA_BACK, END_BACK, theirs));
                return;
            }
            case DATA: case DATA_BACK: {
                Socket s = (kind == DATA ? theirs : mine).get(id);
                if (s != null) try { s.getOutputStream().write(d); } catch (IOException e) { shut(s); }
                return;
            }
            case SURE: {
                if (d.length < 15) return;
                ByteBuffer b = ByteBuffer.wrap(d);
                synchronized (waiting) { if (b.getLong() != kept[from].want) return; kept[from].want++; } // had already, or a piece before it is missing: it comes again
                int k = b.get(), n = b.getShort() & 0xffff, m = b.getShort() & 0xffff;
                if ((b.getShort() & 0xffff) == d.length - 15 && k >= OPEN && k <= END_BACK) record(from, k, n, m, Arrays.copyOfRange(d, 15, d.length));
                return;
            }
            case HAVE: if (d.length == 8) synchronized (waiting) { kept[from].had(ByteBuffer.wrap(d).getLong()); waiting.notifyAll(); } return;
            case HELLO: if (d.length == 24) { ByteBuffer b = ByteBuffer.wrap(d); hello(from, b.getLong(), b.getLong(), b.getLong()); } return;
            case BYE: over(from); return;
            case WHERE: if (direct != null) direct.told(from, d); return;
            case ECHO: if (d.length == 8) put(from, record(ECHO_BACK, 0, 0, d, 8)); return;
            case ECHO_BACK: {
                long ms = d.length == 8 ? (System.nanoTime() - ByteBuffer.wrap(d).getLong()) / 1_000_000 : -1;
                if (ms < 0 || ms > 60_000) return;
                quality[from].answered(ByteBuffer.wrap(d).getLong(), System.nanoTime());
                synchronized (trip) { trip[from] = (int) (answered[from] == 0 ? ms : (trip[from] + ms) / 2); answered[from] = System.nanoTime(); }
                return;
            }
            case END: case END_BACK: shut((kind == END ? theirs : mine).remove(id)); return;
            default:
        }
    }

    // ---- this phone's side: the other players' addresses ----
    private DatagramSocket door(int player, int port) throws IOException {
        int id = player << 16 | port;
        synchronized (doors) {
            DatagramSocket had = doors.get(id);
            if (had != null) return had;
            if (stopped || doors.size() >= 64) throw new IOException("no more doors");
            DatagramSocket s = new DatagramSocket(new InetSocketAddress(address(player), port));
            doors.put(id, s);
            run("relay-udp", () -> {
                byte[] b = new byte[2048];
                while (!stopped) try {
                    DatagramPacket p = new DatagramPacket(b, b.length);
                    s.receive(p);
                    if (p.getAddress().isLoopbackAddress()) send(player, record(UDP, p.getPort(), port, b, p.getLength()));
                } catch (IOException e) { if (s.isClosed()) return; }
            });
            return s;
        }
    }
    private void listen(int port) throws IOException {
        ServerSocket l = new ServerSocket();
        l.setReuseAddress(true);
        try { l.bind(new InetSocketAddress(address(1), port), 16); } catch (IOException e) { shut(l); throw e; }
        listeners.add(l);
        run("relay-listen", () -> {
            while (!stopped) try {
                Socket s = l.accept();
                s.setTcpNoDelay(true);
                int n = numbers.incrementAndGet() & 0xffff;
                mine.put(1 << 16 | n, s);
                sure(1, record(OPEN, n, port, new byte[0], 0), true);
                run("relay-tcp", () -> pump(s, 1, n, DATA, END, mine));
            } catch (IOException e) { if (l.isClosed()) return; }
        });
    }
    private void pump(Socket s, int to, int number, int data, int end, Map<Integer, Socket> in) {
        byte[] b = new byte[4096];
        try { for (int n; (n = s.getInputStream().read(b)) >= 0; ) sure(to, record(data, number, 0, b, n), true); } catch (IOException ignored) { }
        shut(s);
        if (in.remove(to << 16 | number, s)) sure(to, record(end, number, 0, b, 0), false);
    }

    @Override public void close() {
        if (stopped) return;
        stopped = true;
        OutputStream o = out;
        out = null;
        if (o != null) try { // the others need not wait for this phone to come back
            java.io.ByteArrayOutputStream all = new java.io.ByteArrayOutputStream();
            for (int k = 1; k <= MOST; k++) if (here[k]) { byte[] c = seal(k, record(BYE, 0, 0, new byte[0], 0)); all.write(k); all.write(c.length >> 8); all.write(c.length); all.write(c, 0, c.length); }
            if (all.size() > 0) frame(o, 2, all.toByteArray());
        } catch (IOException ignored) { }
        if (o != null) try { frame(o, 8, new byte[] {3, (byte) 232}); } catch (IOException ignored) { }
        shut(line);
        if (direct != null) direct.close();
        synchronized (doors) { for (DatagramSocket s : doors.values()) s.close(); }
        for (ServerSocket l : listeners) shut(l);
        for (Socket s : mine.values()) shut(s);
        for (Socket s : theirs.values()) shut(s);
        synchronized (waiting) { waiting.notifyAll(); }
    }
}

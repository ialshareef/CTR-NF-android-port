package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** The project's own server for a room on one Wi-Fi network: the game's login, its lobby connection, its list of rooms and
 *  the introduction of two players to each other. It never sees a race: those packets go from phone to phone.
 *
 *  Written for this app. It holds no accounts, no items, no statistics and no public matchmaking, and it answers the game's
 *  requests for those with "nothing there". It listens on one private address, answers only addresses of that network, and
 *  lets the game in only as a player of the LanRoom who proves it with its own key. Plain Java (no Android). */
final class LanServer implements AutoCloseable {
    interface Log { void line(String s); }
    static final int LOBBY = 3074;
    private static final int MOST_BODY = 1 << 16, MOST_FRAME = 1 << 16, MOST_OPEN = 48;
    private static final String TEXT = "text/plain; charset=utf-8", JSON = "application/json";

    final LanRoom room;
    final InetAddress address;
    final int httpPort, lobbyPort;
    private final int prefix;
    private final KeyPair key;
    private final Log log;
    private volatile ServerSocket http, lobby;
    private volatile DatagramSocket nat;
    private final ExecutorService threads = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r, "lan-room"); t.setDaemon(true); return t; });
    private final AtomicInteger open = new AtomicInteger();
    private volatile boolean stopped;

    /** One of the game's own rooms, as its host described it: address, kind, places, and fields only the game knows. */
    private static final class Listed { byte[] id, address, rest; long kind, places, players, owner; String context; }
    private static final class Ticket { LanRoom.Player player; byte[] session; String address; }
    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();
    private final Map<String, Listed> rooms = new TreeMap<>(); // guarded by itself
    private final Map<String, String> kinds = new ConcurrentHashMap<>(); // host's name -> kind of room, for the PC version
    private final Map<Long, Link> links = new ConcurrentHashMap<>();

    LanServer(LanRoom room, InetAddress address, int prefix, int httpPort, int lobbyPort, KeyPair key, Log log) throws IOException {
        if (!allowed(address)) throw new IOException("not a private Wi-Fi address");
        this.room = room; this.address = address; this.prefix = prefix; this.key = key; this.log = log; this.lobbyPort = lobbyPort;
        ServerSocket h = null, l = null;
        try {
            h = listen(httpPort);
            l = listen(lobbyPort);
            nat = new DatagramSocket(new InetSocketAddress(address, lobbyPort));
        } catch (IOException e) { shut(h); shut(l); throw e; }
        http = h; lobby = l; this.httpPort = h.getLocalPort();
        room.host().address = address.getHostAddress();
        threads.execute(() -> accept(true, this::web));
        threads.execute(() -> accept(false, s -> new Link(s).run()));
        threads.execute(this::introductions);
        log.line("room open on ports " + this.httpPort + " and " + lobbyPort);
    }
    private ServerSocket listen(int port) throws IOException {
        ServerSocket s = new ServerSocket();
        try { s.setReuseAddress(true); s.bind(new InetSocketAddress(address, port), 16); return s; } catch (IOException e) { shut(s); throw e; }
    }
    /** When the Wi-Fi goes, Android breaks every socket on its address, the listening ones too, and they stay broken when it comes
     *  back. So a socket that fails is opened again on the same port, tried once a second; false once the room is closed. */
    private boolean again(String what, Reopen open) {
        for (boolean told = false; !stopped; ) {
            try { Thread.sleep(1000); } catch (InterruptedException e) { return false; }
            try { open.run(); } catch (IOException e) { if (!told && !stopped) log.line(what + ": waiting to listen again"); told = true; continue; }
            synchronized (this) { if (!stopped) { log.line(what + ": listening again"); return true; } }
            shut(http); shut(lobby); nat.close();
        }
        return false;
    }
    private interface Reopen { void run() throws IOException; }
    private static void shut(java.io.Closeable c) { if (c != null) try { c.close(); } catch (IOException ignored) { } }

    static boolean allowed(InetAddress a) { return a instanceof Inet4Address && (a.isSiteLocalAddress() || relayed(a)); }
    /** 127.77.0.k: player k of an internet room, on this phone (RelayLink). */
    static boolean relayed(InetAddress a) { byte[] b = a.getAddress(); return b.length == 4 && b[0] == 127 && b[1] == 77 && b[2] == 0; }
    /** In an internet room the host's own game comes from 127.0.0.1: it is the host. */
    private InetAddress from(InetAddress a) { return relayed(address) && a.isLoopbackAddress() && !relayed(a) ? address : a; }
    private static int number(InetAddress a) { return ByteBuffer.wrap(a.getAddress()).getInt(); }
    /** An address of the same network as this one. */
    private boolean near(InetAddress a) {
        if (!allowed(a)) return false;
        int mask = prefix <= 0 ? 0 : -1 << (32 - Math.min(32, prefix));
        return (number(a) & mask) == (number(address) & mask);
    }

    @Override public void close() {
        synchronized (this) { if (stopped) return; stopped = true; }
        room.close();
        shut(http); shut(lobby); nat.close();
        for (Link l : links.values()) shut(l.socket);
        threads.shutdownNow();
        log.line("room closed");
    }
    byte[] modulus() { return LanWire.modulus(key); }
    /** The lobby connections open now. */
    int connected() { return links.size(); }

    private interface Serve { void run(Socket s) throws Exception; }
    private void accept(boolean web, Serve what) {
        while (!stopped) {
            Socket s;
            ServerSocket on = web ? http : lobby;
            try { s = on.accept(); }
            catch (IOException e) {
                shut(on);
                if (stopped || !again(web ? "web" : "lobby", () -> { if (web) http = listen(httpPort); else lobby = listen(lobbyPort); })) return;
                continue;
            }
            if (!near(from(s.getInetAddress()))) { log.line("refused: an address of another network"); shut(s); continue; }
            if (open.incrementAndGet() > MOST_OPEN) { open.decrementAndGet(); shut(s); continue; }
            try {
                threads.execute(() -> {
                    try { what.run(s); } catch (Exception e) { if (!stopped) log.line("connection: " + e); }
                    finally { open.decrementAndGet(); shut(s); }
                });
            } catch (java.util.concurrent.RejectedExecutionException e) { open.decrementAndGet(); shut(s); }
        }
    }

    // ---- requests ----
    static final class Request {
        String method, target, path; byte[] body = new byte[0];
        final Map<String, String> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER), query = new HashMap<>();
        String header(String n) { return headers.getOrDefault(n, ""); }
        String asked(String n) { return query.getOrDefault(n, ""); }
    }
    static final class Reply {
        final int code; final String type; final byte[] body; final List<String> headers = new ArrayList<>();
        Reply(int code, String type, byte[] body) { this.code = code; this.type = type; this.body = body; }
        Reply(int code, String type, String body) { this(code, type, body.getBytes(StandardCharsets.UTF_8)); }
    }
    private static String line(InputStream in, int[] left) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int c; (c = in.read()) != '\n'; ) { if (c < 0 || --left[0] < 0) throw new IOException("a request cut short or too long"); if (c != '\r') b.append((char) c); }
        return b.toString();
    }
    static Request read(InputStream in) throws IOException {
        Request r = new Request();
        int[] left = {16384};
        String[] first = line(in, left).split(" ");
        if (first.length != 3) throw new IOException("not HTTP");
        r.method = first[0]; r.target = first[1];
        for (String l; !(l = line(in, left)).isEmpty(); ) { int c = l.indexOf(':'); if (c > 0) r.headers.put(l.substring(0, c).trim(), l.substring(c + 1).trim()); }
        String n = r.header("Content-Length");
        if (!n.isEmpty()) {
            if (!n.matches("\\d{1,6}") || Integer.parseInt(n) > MOST_BODY) throw new IOException("body too long");
            r.body = new byte[Integer.parseInt(n)];
            new DataInputStream(in).readFully(r.body);
        }
        String t = r.target; // the game may name the whole address
        int scheme = t.indexOf("://");
        if (scheme > 0) { int slash = t.indexOf('/', scheme + 3); t = slash < 0 ? "/" : t.substring(slash); }
        int q = t.indexOf('?');
        r.path = q < 0 ? t : t.substring(0, q);
        if (q >= 0) for (String p : t.substring(q + 1).split("&")) {
            int e = p.indexOf('=');
            try { if (e > 0) r.query.put(p.substring(0, e), URLDecoder.decode(p.substring(e + 1), "UTF-8")); } catch (IllegalArgumentException x) { throw new IOException("a bad address"); }
        }
        return r;
    }
    private void web(Socket s) throws IOException {
        s.setSoTimeout(8000);
        InputStream in = new java.io.BufferedInputStream(s.getInputStream());
        Request r = read(in);
        Reply a;
        try { a = answer(r, from(s.getInetAddress()).getHostAddress()); }
        catch (RuntimeException | GeneralSecurityException e) { log.line("bad request " + r.path + ": " + e); a = new Reply(400, JSON, "{}"); }
        StringBuilder h = new StringBuilder("HTTP/1.1 " + a.code + (a.code == 200 ? " OK" : " No") + "\r\nContent-Type: " + a.type + "\r\nContent-Length: " + a.body.length + "\r\nConnection: close\r\nCache-Control: no-store\r\n");
        String stamp = r.header("X-RyuNET-Clock"); // the loader sets its clock for the proofs by this answer
        if (stamp.matches("[0-9a-fA-F]{1,64}")) h.append("X-RyuNET-Time: ").append(System.currentTimeMillis() / 1000).append(' ').append(stamp).append("\r\n");
        for (String x : a.headers) h.append(x).append("\r\n");
        LanRoom.Player p = relayed(address) ? null : room.known(r.header("X-Wifi-Name").isEmpty() ? r.asked("name") : r.header("X-Wifi-Name"));
        long at = System.nanoTime();
        s.getOutputStream().write(LanWire.join(h.append("\r\n").toString().getBytes(StandardCharsets.ISO_8859_1), a.body));
        s.getOutputStream().flush();
        s.shutdownOutput();
        // Its ping: the other side closes when it has the whole answer. Any program does that, so a computer needs nothing of ours.
        if (p == null || p.host || p.asked || !p.address.equals(s.getInetAddress().getHostAddress())) return;
        s.setSoTimeout(2000);
        try { for (int n = 0; in.read() >= 0; ) if (++n > 4096) return; } catch (IOException e) { return; }
        room.trip(p, (int) ((System.nanoTime() - at) / 1_000_000));
    }

    private Reply answer(Request r, String from) throws GeneralSecurityException {
        String p = r.path;
        if (p.equals("/auth/") && r.method.equals("POST")) return login(r, from);
        if (p.startsWith("/wifi/")) return app(r, from);
        if (p.startsWith("/v1.0/tokens/")) return token(r);
        if (p.startsWith("/v2/messages/")) return new Reply(200, JSON, "{}"); // what the game would tell its maker: dropped unread
        if (p.equals("/ryunet/nick")) { LanRoom.Player x = room.known(r.asked("name")); return new Reply(200, JSON, "{\"status\":\"" + (x == null ? "free" : proved(r, x) ? "yours" : "taken") + "\"}"); }
        if (p.equals("/ryunet/nick/claim")) return claim(r, from);
        if (p.equals("/ryunet/room-mode")) return kind(r);
        if (p.equals("/ryunet/ways")) { LanRoom.Player x = room.get(r.asked("name")); return x != null && proved(r, x) ? new Reply(200, JSON, room.jsonWithWays()) : new Reply(403, JSON, "{}"); }
        if (p.equals("/ryunet/friends") && r.method.equals("GET")) return friends(r);
        if (trace && !p.startsWith("/ryunet/ranked-")) log.line("no answer for " + r.method + " " + r.target);
        return new Reply(404, JSON, "{}");
    }

    /** The proof the loader puts on its requests: "1.time.nonce.mac", made with the player's own key. */
    private boolean proved(Request r, LanRoom.Player p) {
        String[] x = r.header("X-RyuNET-Proof").split("\\.");
        return x.length == 4 && x[0].equals("1") && LanWire.same(x[3], LanWire.proof(p.key.getBytes(StandardCharsets.US_ASCII), x[1], x[2], r.method, r.target)) && room.fresh(x[2]);
    }

    /** The PC version registers its name with a key of its own: it becomes a question to the host (LanRoom.ask). */
    private Reply claim(Request r, String from) {
        String k = r.header("X-RyuNET-Key-Hash");
        try {
            if (room.computers() == LanRoom.NO) return new Reply(403, JSON, "{\"status\":\"computers\"}");
            LanRoom.Player asks = new LanRoom.Player(r.asked("name"), LanRoom.PC, k);
            if (!proved(r, asks)) return new Reply(403, JSON, "{\"status\":\"refused\"}");
            LanRoom.Player x = room.ask(r.asked("name"), k, from);
            log.line("a computer asks to join");
            return new Reply(200, JSON, "{\"status\":\"" + (x.asked ? "waiting" : "yours") + "\"}");
        } catch (LanRoom.Refused e) { return new Reply(403, JSON, "{\"status\":\"" + e.getMessage() + "\"}"); }
    }
    /** OCTR's PC version tells which kind of room it hosts and asks for it again before the race. */
    private Reply kind(Request r) {
        if (r.method.equals("POST")) {
            LanRoom.Player p = room.get(r.asked("name"));
            if (p == null || !proved(r, p) || !r.asked("mode").matches("normal|speed|nsane|elimination")) return new Reply(403, TEXT, "status refused\n");
            kinds.put(p.name.toLowerCase(java.util.Locale.ROOT), r.asked("mode"));
            return new Reply(200, TEXT, "status ok\n");
        }
        return new Reply(200, TEXT, "mode " + kinds.getOrDefault(r.asked("host").toLowerCase(java.util.Locale.ROOT), "normal") + "\n");
    }

    /** The token for the web accounts of the game's maker: one that means nothing, since nothing here asks for it. The game wants its player's account listed. */
    private Reply token(Request r) {
        byte[] t;
        try { t = Base64.getDecoder().decode(MiniJson.text(MiniJson.object(MiniJson.parse(new String(r.body, StandardCharsets.UTF_8))), "ticket")); }
        catch (RuntimeException e) { t = new byte[0]; }
        long account = t.length == 128 ? ByteBuffer.wrap(t).order(ByteOrder.LITTLE_ENDIAN).getLong(17) : 0;
        for (LanRoom.Player x : room.players()) if (x.account == account)
            return new Reply(200, JSON, "{\"accessToken\":\"wifi-room\",\"refreshToken\":\"wifi-room\",\"expires\":" + (System.currentTimeMillis() / 1000 + 86400) + ",\"umbrellaID\":" + account
                + ",\"accounts\":[{\"provider\":\"psn\",\"username\":" + LanWire.json(x.name) + ",\"accountID\":" + account + ",\"authorized\":true}]}");
        return new Reply(403, JSON, "{}");
    }

    /** The PC version's friends are the players of this room: "friend online places-taken places name". */
    private Reply friends(Request r) {
        LanRoom.Player me = room.get(r.asked("name"));
        if (me == null || !proved(r, me)) return new Reply(403, TEXT, "status refused\n");
        StringBuilder b = new StringBuilder();
        for (LanRoom.Player x : room.players()) if (x != me && !x.asked) {
            long taken = 0, places = 0;
            synchronized (rooms) { for (Listed l : rooms.values()) if (l.owner == x.account) { taken = l.players; places = l.places; } }
            b.append("friend ").append(x.playing ? 1 : 0).append(' ').append(taken).append(' ').append(places).append(' ').append(x.name).append('\n');
        }
        return new Reply(200, TEXT, b.toString());
    }

    // ---- the game's login ----
    private Reply login(Request r, String from) throws GeneralSecurityException {
        Map<String, Object> q = MiniJson.object(MiniJson.parse(new String(r.body, StandardCharsets.UTF_8)));
        Map<String, Object> extra = nested(q.get("extra_data")), token = nested(extra.get("token"));
        String name = MiniJson.text(token, "id_token");
        LanRoom.Player p = room.get(name);
        if (p == null || !proved(r, p)) { log.line("login refused: " + (p == null ? "not a player of this room" : "no proof")); return new Reply(403, JSON, "{\"code\":\"403\"}"); }
        long now = System.currentTimeMillis() / 1000;
        long task = MiniJson.number(q, "auth_task", 0), title = MiniJson.number(q, "title_id", 0);
        byte[] session = LanWire.random(24), user = new byte[64], written = p.name.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(written, 0, user, 0, written.length);
        // the game's own 128-byte ticket: mark, kind, title, from, until, player's number twice, name, session key
        byte[] t = LanWire.join(LanWire.le32(0xefbdaddeL), new byte[] {0}, LanWire.le32(title), LanWire.le32(now), LanWire.le32(now + 86400),
            LanWire.le64(p.account), LanWire.le64(p.account), user, session, LanWire.random(7));
        Ticket k = new Ticket();
        k.player = p; k.session = session; k.address = from;
        tickets.values().removeIf(x -> x.player == p);
        tickets.put(LanWire.hex(LanWire.hash("SHA-256", t)), k);
        room.seen(p, from);
        String b64 = Base64.getEncoder().encodeToString(t);
        // extra_data: the PS4 edition refuses a login whose extended_data is not there (a text; what it says is not looked at)
        // No "identity": with it the game would mix the public key into the session key first.
        byte[] body = ("{\"auth_task\":\"" + (task + 1) + "\",\"code\":\"700\",\"iv_seed\":" + LanWire.json(MiniJson.text(q, "iv_seed")) + ",\"client_ticket\":\"" + b64
            + "\",\"server_ticket\":\"" + b64 + "\",\"client_id\":\"\",\"account_type\":\"psn\",\"crossplay_enabled\":false,\"loginqueue_enabled\":false,\"lsg_endpoint\":null,\"extra_data\":" + LanWire.json("{\"extended_data\":\"{}\"}") + "}")
            .getBytes(StandardCharsets.UTF_8);
        Reply a = new Reply(200, JSON, body);
        a.headers.add("X-Signature: " + Base64.getEncoder().encodeToString(LanWire.sign(key, body)));
        log.line("login: " + p.name);
        return a;
    }
    private static Map<String, Object> nested(Object v) { return v instanceof String ? MiniJson.object(MiniJson.parse((String) v)) : MiniJson.object(v); }

    // ---- the app's own requests: joining, and what the room looks like (WifiClient) ----
    static final String PROOF = "X-Wifi-Proof"; // "nonce mac"
    /** The answer carries a proof too: only the phone that showed the code could have made it. */
    static Reply sealed(byte[] with, String nonce, int code, String body) {
        Reply a = new Reply(code, JSON, body);
        a.headers.add(PROOF + ": " + nonce + " " + LanWire.proof(with, "reply", nonce, body));
        return a;
    }
    private Reply app(Request r, String from) {
        String[] x = r.header(PROOF).split(" ");
        String body = new String(r.body, StandardCharsets.UTF_8);
        if (x.length != 2) return new Reply(403, JSON, "{}");
        if (r.path.equals("/wifi/join")) {
            byte[] with;
            try { with = room.codeKey(); } catch (LanRoom.Refused e) { return new Reply(403, JSON, "{\"why\":\"" + e.getMessage() + "\"}"); }
            if (!LanWire.same(x[1], LanWire.proof(with, r.method, r.target, x[0], body)) || !room.fresh(x[0])) return new Reply(403, JSON, "{\"why\":\"code\"}");
            Map<String, Object> q = MiniJson.object(MiniJson.parse(body));
            try {
                LanRoom.Player p = room.join(MiniJson.text(q, "name"), MiniJson.text(q, "edition"), MiniJson.text(q, "build"), x[0], from);
                log.line("joined: " + p.name);
                return sealed(with, x[0], 200, "{\"name\":" + LanWire.json(p.name) + ",\"modulus\":\"" + LanWire.hex(LanWire.modulus(key)) + "\",\"host\":" + LanWire.json(room.host().name)
                    + ",\"lobby\":" + lobbyPort + ",\"room\":" + room.json() + "}");
            } catch (LanRoom.Refused e) { return sealed(with, x[0], 409, "{\"why\":\"" + e.getMessage() + "\"}"); }
        }
        LanRoom.Player p = room.known(r.header("X-Wifi-Name"));
        if (p == null || p.asked) return new Reply(410, JSON, "{\"why\":\"" + (room.closed() ? "closed" : "gone") + "\"}");
        byte[] with = p.key.getBytes(StandardCharsets.US_ASCII);
        if (!LanWire.same(x[1], LanWire.proof(with, r.method, r.target, x[0], body)) || !room.fresh(x[0])) return new Reply(403, JSON, "{}");
        room.seen(p, from);
        switch (r.path) {
            case "/wifi/state": room.playing(p, "1".equals(r.asked("playing"))); break;
            case "/wifi/ready": room.ready(p, "1".equals(r.asked("on"))); break;
            case "/wifi/leave": room.leave(p.name); break;
            default: return new Reply(404, JSON, "{}");
        }
        return sealed(with, x[0], 200, r.path.equals("/wifi/state") ? room.jsonWithWays() : room.json());
    }

    // ---- the lobby connection ----
    /** The ticket in the game's packed greeting. Its fields stand bit after bit, the lowest first: nine fixed bits, then a mark of
     *  five bits (8: a number of 32) and the title, the same mark and the login's seed, then the ticket's 128 bytes. */
    static byte[] ticket(byte[] packed) {
        if (bits(packed, 0, 9) != 0x107 || bits(packed, 9, 5) != 8 || bits(packed, 46, 5) != 8) return null;
        byte[] t = new byte[128];
        for (int i = 0; i < 128; ++i) t[i] = (byte) bits(packed, 83 + 8 * i, 8);
        return t;
    }
    private static int bits(byte[] d, int at, int n) { int v = 0; for (int i = 0; i < n; ++i) v |= (d[(at + i) >> 3] >> ((at + i) & 7) & 1) << i; return v; }

    private final class Link {
        final Socket socket; private DataInputStream in;
        private LanRoom.Player player; private LanWire.Keys keys; private long sent, got;
        Link(Socket s) { socket = s; }
        private byte[] frame() throws IOException {
            for (;;) {
                int n = Integer.reverseBytes(in.readInt());
                if (n == 0) { // "still there?", every 40 s: the game hangs up when it hears nothing for two minutes
                    if (player != null) { room.seen(player, null); write(new byte[4]); }
                    continue;
                }
                if (n < 0 || n > MOST_FRAME) throw new IOException("frame of " + n);
                byte[] f = new byte[n];
                in.readFully(f);
                return f;
            }
        }
        private synchronized void write(byte[] d) throws IOException { socket.getOutputStream().write(d); socket.getOutputStream().flush(); }

        void run() throws Exception {
            socket.setTcpNoDelay(true);
            socket.setKeepAlive(true);
            socket.setSoTimeout(10_000);
            in = new DataInputStream(new java.io.BufferedInputStream(socket.getInputStream()));
            byte[] hello = new byte[28];
            in.readFully(hello);
            ByteBuffer h = ByteBuffer.wrap(hello).order(ByteOrder.LITTLE_ENDIAN);
            if (h.getInt(0) != 200 || h.getInt(4) != 200) throw new IOException("not the game");
            // the versions and the largest frame it named, back, and a number of our own
            byte[] mine = LanWire.join(new byte[] {(byte) 0xab, (byte) 0x81}, java.util.Arrays.copyOfRange(hello, 8, 16), LanWire.le32(Math.min(h.getInt(16) & 0xffffffffL, MOST_FRAME)), LanWire.random(8));
            write(LanWire.join(LanWire.le32(mine.length), mine));
            byte[] f = frame();
            byte[] ticket = f.length == 149 && (f[0] & 0xff) == 0xab && (f[1] & 0xff) == 0x82 ? ticket(java.util.Arrays.copyOfRange(f, 2, 141)) : null;
            if (ticket == null) throw new IOException("not a ticket");
            Ticket t = tickets.remove(LanWire.hex(LanWire.hash("SHA-256", ticket))); // good once
            if (t == null || !t.address.equals(from(socket.getInetAddress()).getHostAddress()) || room.get(t.player.name) != t.player) throw new IOException("a ticket of nobody here");
            byte[] said = LanWire.join(java.util.Arrays.copyOfRange(hello, 8, 28), LanWire.le32(mine.length), mine, LanWire.le32(f.length), java.util.Arrays.copyOf(f, 141));
            keys = new LanWire.Keys(t.session, said);
            if (!java.security.MessageDigest.isEqual(java.util.Arrays.copyOf(keys.challenge, 8), java.util.Arrays.copyOfRange(f, 141, 149))) throw new IOException("wrong session key");
            player = t.player;
            write(LanWire.join(LanWire.le32(10), new byte[] {(byte) 0xab, (byte) 0x83}, java.util.Arrays.copyOfRange(keys.challenge, 8, 16)));
            Link before = links.put(player.account, this);
            if (before != null) shut(before.socket);
            room.playing(player, true);
            log.line("in the game: " + player.name);
            // Nothing for five minutes: gone. A phone whose Wi-Fi drops for a moment keeps its place, TCP sends again.
            socket.setSoTimeout(300_000);
            try {
                while (!stopped) {
                    byte[] m = LanWire.open(keys.clientMac, keys.clientKey, ++got, frame());
                    room.seen(player, null);
                    if ((m[0] & 0xff) != 0x86 || m.length < 2) continue;
                    synchronized (this) { // a message of the server's own must not come between an answer and its number
                    byte[] a;
                    try { a = task(m[1] & 0xff, java.util.Arrays.copyOfRange(m, 2, m.length)); }
                    catch (IllegalArgumentException e) { log.line("service " + (m[1] & 0xff) + ": " + e.getMessage() + (trace ? " in " + LanWire.hex(java.util.Arrays.copyOfRange(m, 2, m.length)) : "")); a = result(0, 0, 0); }
                    write(LanWire.seal(keys.serverMac, keys.serverKey, ++sent, 1, a));
                    }
                }
            } catch (java.io.EOFException | java.net.SocketException e) { if (!stopped) log.line("left the game: " + player.name); }
            finally {
                if (links.remove(player.account, this)) {
                    room.seen(player, null); // first: who has just left the game is not one that went silent
                    room.playing(player, false);
                    synchronized (rooms) { rooms.values().removeIf(x -> x.owner == player.account); }
                    matched.gone(this, true);
                }
            }
        }

        /** An answer: its number, no error, the task, how many results and in all, then the results. */
        private byte[] result(int task, long error, int n, byte[]... results) {
            LanWire.Out o = new LanWire.Out().u64(sent + 1).u32(error).u8(task).u32(n).u32(n);
            for (byte[] r : results) o.raw(r);
            return o.bytes();
        }

        private byte[] task(int service, byte[] args) {
            LanWire.In a = new LanWire.In(args);
            int task = a.u8();
            if (service == 12 && task == 6) return result(task, 0, 1, new LanWire.Out().u32(System.currentTimeMillis() / 1000).bytes());
            if (service == 12 && task == 10) { // which numbers these names (the friends) stand for; without them the game finds nobody's room
                List<byte[]> found = new ArrayList<>();
                for (long n = Math.min(a.u32(), 256); n > 0; --n) {
                    LanRoom.Player x = room.get(a.text());
                    if (x != null) found.add(new LanWire.Out().u64(x.account).text(x.name).bytes());
                }
                if (trace) log.line("names asked: " + found.size() + " known");
                return result(task, 0, found.size(), found.toArray(new byte[0][]));
            }
            if (service == 138) return matches(task, a);
            if (service == 145) return search(task, a);
            if (args.length > 7 && args[2] == 23) return carried(service, task, java.util.Arrays.copyOfRange(args, 8, args.length));
            if (trace) log.line("service " + service + " task " + task + ": " + LanWire.hex(a.rest()));
            return result(task, 0, 0);
        }

        /** A web request carried over this connection (fields of a protocol buffer: 1 method, 2 address). The answer has no count of
         *  results: one structure (mark 0x17, its length) with the fields 2, the status, and 3, the body. */
        private byte[] carried(int service, int task, byte[] request) {
            String url = web(request);
            String body = null;
            if (url.contains("/enrollments/")) body = "{\"expiresIn\":86400,\"ABToken\":\"none\",\"enrollments\":[]}"; // no trials of new features here
            if (trace) log.line("carried " + service + "/" + task + " " + url + (body == null ? " (nothing there)" : ""));
            if (!url.contains("://")) return new LanWire.Out().u64(sent + 1).u32(0).u8(task).raw(new byte[] {0x17}).u32(0).bytes(); // no web request: an empty structure
            byte[] text = (body == null ? "{}" : body).getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream f = new ByteArrayOutputStream();
            f.write(16); varint(f, body == null ? 404 : 200);
            f.write(26); varint(f, text.length); f.write(text, 0, text.length);
            return new LanWire.Out().u64(sent + 1).u32(0).u8(task).raw(new byte[] {0x17}).u32(f.size()).raw(f.toByteArray()).bytes();
        }
        private void varint(ByteArrayOutputStream o, int v) {
            for (; v > 127; v >>>= 7) o.write(v & 127 | 128);
            o.write(v);
        }
        private String web(byte[] d) {
            for (int at = 0; at < d.length; ) {
                int tag = d[at++] & 0xff, n = 0;
                for (int shift = 0; at < d.length && shift < 28; shift += 7) { int b = d[at++]; n |= (b & 127) << shift; if (b >= 0) break; }
                if ((tag & 7) == 0) continue;
                if ((tag & 7) != 2 || n > d.length - at) break;
                if (tag == 18) return new String(d, at, n, StandardCharsets.UTF_8);
                at += n;
            }
            return "?";
        }

        private synchronized void push(int event, LanWire.Out fields) {
            try { write(LanWire.seal(keys.serverMac, keys.serverKey, ++sent, 2, LanWire.join(new LanWire.Out().u32(event).bytes(), fields.bytes()))); }
            catch (Exception e) { log.line("not told: " + player.name + ": " + e); }
        }
        /** The game's Matchmaking: it leaves its own address (2), takes a word for itself (3) and searches (18). Whom it plays with
         *  is told later, in a message of its own (Match). */
        private byte[] search(int task, LanWire.In a) {
            if (task == 2) { matched.about(this, a.text()); return result(task, 0, 0); }
            if (task == 3) return result(task, 0, 1, new LanWire.Out().u64(player.account).bytes());
            if (task == 18) return result(task, 0, 1, new LanWire.Out().u64(matched.search(this, a.text())).bytes());
            if (task == 15) {
                long id = a.u64(), version = a.u64();
                String front = a.text();
                if (trace) log.line("lobby of " + player.name + ": " + id + " " + version + " " + front + " then " + LanWire.hex(a.rest()));
                matched.described(this, id, front);
                return result(task, 0, 1, new LanWire.Out().u64(1).bytes());
            }
            if (task == 8 || task == 10) { long id = a.u64(); if (trace) log.line((task == 8 ? "search ended by " : "lobby left by ") + player.name + " " + id); matched.gone(this, task == 10); return result(task, 0, 0); }
            if (trace) log.line("search " + task + " of " + player.name + ": " + LanWire.hex(a.rest()));
            return result(task, 0, 0);
        }

        /** The game's list of rooms: it reserves an id, describes its room, renews the number of players, closes it, and looks
         *  for the rooms of players by their numbers. A search for strangers finds nothing here. */
        private byte[] matches(int task, LanWire.In a) {
            String context = a.text();
            if (task == 19) return result(task, 0, 1, new LanWire.Out().blob(LanWire.random(8)).bytes());
            if (task == 1 || task == 2 || task == 20 || task == 12) { // 1: a new room, its id from here; 20: a new one, its id reserved before; 2: described anew
                Listed r = new Listed();
                r.context = context; r.id = task == 1 ? LanWire.random(8) : a.blob(); r.owner = player.account;
                if (r.id.length != 8) throw new IllegalArgumentException("room id");
                String id = LanWire.hex(r.id);
                synchronized (rooms) {
                    Listed had = rooms.get(id);
                    if (had != null && had.owner != player.account || had == null && (task == 12 || task == 2)) return result(task, 1, 0);
                    r.players = task == 12 ? a.u32() : had != null ? had.players : 1;
                    r.address = a.blob(); r.kind = a.u32(); r.places = a.u32(); r.rest = a.blob(); // the game sends its own fields packed in one block, and reads them back without it
                    if (task == 1) { // the game asks again when an answer is late: one room of a kind for each player, and never a pile of them
                        rooms.values().removeIf(x -> x.owner == player.account && x.context.equals(context) && x.kind == r.kind);
                        if (rooms.values().stream().filter(x -> x.owner == player.account).count() >= 4) return result(task, 1, 0);
                    }
                    rooms.put(id, r);
                }
                if (trace) log.line("room of " + player.name + " (" + task + "): " + r.players + "/" + r.places + " " + id + " kind " + r.kind + " address " + r.address.length + " rest " + LanWire.hex(r.rest));
                return task == 1 ? result(task, 0, 1, new LanWire.Out().blob(r.id).bytes()) : result(task, 0, 0);
            }
            if (task == 3) {
                String id = LanWire.hex(a.blob());
                synchronized (rooms) { Listed had = rooms.get(id); if (had != null && had.owner == player.account) rooms.remove(id); }
                return result(task, 0, 0);
            }
            if (task == 14) {
                java.util.Set<Long> of = new java.util.HashSet<>();
                while (a.isU64()) of.add(a.u64());
                List<byte[]> found = new ArrayList<>();
                synchronized (rooms) {
                    for (Listed r : rooms.values()) if (of.contains(r.owner) && r.context.equals(context))
                        found.add(new LanWire.Out().blob(r.address).blob(r.id).u32(r.kind).u32(r.places).u32(r.players).raw(r.rest).bytes());
                }
                if (trace) log.line("rooms of " + of.size() + " players asked: " + found.size() + " there");
                return result(task, 0, found.size(), found.toArray(new byte[0][]));
            }
            if (trace) log.line("rooms task " + task + " " + context + ": " + LanWire.hex(a.rest()));
            return result(task, 0, 0);
        }
    }
    /** Also logs what the game asks for and does not get. For tests: the fields may hold names. */
    volatile boolean trace;

    private final Match matched = new Match();
    /** Who plays with whom in the game's Matchmaking: whoever searches first opens a lobby, the next ones are sent to it.
     *  The lobby's host draws the tracks of the vote, and OCTR's PC version has tracks of its own that no phone has. So a phone
     *  opens the lobby where it can: a computer alone waits for one that is in the room, and is sent over once its lobby stands. */
    private final class Match {
        private final class Lobby {
            final long id = 1 + (java.nio.ByteBuffer.wrap(LanWire.random(8)).getLong() >>> 12), since = System.currentTimeMillis() / 1000;
            final Map<Long, Long> members = new java.util.LinkedHashMap<>(); // account -> its search
            long host, version = 1, playlist; String front; boolean open = true, computer; // computer: its host is one
            boolean may(String what) { return front != null && Boolean.TRUE.equals(MiniJson.object(MiniJson.object(MiniJson.parse(front)).get("ruleset_payload")).get(what)); }
        }
        private final Map<Long, Map<String, Object>> about = new HashMap<>();
        private final Map<Long, Lobby> lobbies = new java.util.LinkedHashMap<>();
        private final Map<Long, long[]> waiting = new java.util.LinkedHashMap<>(); // account -> search, playlist, since
        /** The game itself gives up a search without an answer after three minutes and some. */
        private final long HOLD_MS = Long.getLong("lan.hold", 150_000); // shorter in the tests

        synchronized void about(Link l, String text) { about.put(l.player.account, MiniJson.object(MiniJson.parse(text))); }
        private Map<String, Object> listen(long account) { return MiniJson.object(about.getOrDefault(account, new HashMap<>()).get("listen_server")); }

        synchronized long search(Link l, String text) {
            if (trace) log.line("search of " + l.player.name + ": " + text);
            Map<String, Object> q = MiniJson.object(MiniJson.parse(text));
            long id = 1 + (java.nio.ByteBuffer.wrap(LanWire.random(8)).getLong() >>> 12);
            List<Runnable> say = leave(l.player.account);
            long[] mine = {id, MiniJson.number(MiniJson.object(MiniJson.object(q.get("ruleset_payload")).get("filter")), "playlist_id", 0), System.nanoTime()};
            waiting.put(l.player.account, mine);
            threads.execute(() -> { for (Runnable r : say) r.run(); pair(); });
            threads.execute(() -> { try { Thread.sleep(HOLD_MS + 500); } catch (InterruptedException e) { return; } if (waits(l.player.account, mine)) pair(); });
            return id;
        }
        private boolean computer(long account) { Link l = links.get(account); return l != null && LanRoom.PC.equals(l.player.kind); }
        private boolean phoneHere() { for (long x : links.keySet()) if (!computer(x)) return true; return false; }
        private synchronized boolean waits(long who, long[] as) { return waiting.get(who) == as; }
        private void pair() {
            List<Runnable> say = new ArrayList<>();
            synchronized (this) {
                waiting.keySet().removeIf(x -> links.get(x) == null);
                List<Long> order = new ArrayList<>(waiting.keySet());
                order.sort(java.util.Comparator.comparing(this::computer)); // the phones first, each kind as it came
                for (long who : order) {
                    Link l = links.get(who);
                    if (l == null) continue; // just gone: gone() pairs again
                    long search = waiting.get(who)[0], playlist = waiting.get(who)[1];
                    boolean pc = computer(who), early = waiting.size() == 1 && System.nanoTime() - waiting.get(who)[2] < HOLD_MS * 1_000_000;
                    Lobby to = null; boolean opening = false, racing = false;
                    for (Lobby x : lobbies.values()) if (x.playlist == playlist && x.members.size() < LanRoom.MAX) {
                        if (!x.open) racing = true; else if (x.front == null) opening = true; else if (to == null || to.computer && !x.computer) to = x;
                    }
                    // its host is just opening it, or one alone would wait in a lobby of its own while all others race or, for a computer, while a phone may
                    // still come: a search, described() and gone() pair again
                    if (to == null && (opening || early && (racing || pc && phoneHere()))) continue;
                    waiting.remove(who);
                    if (to == null) {
                        Lobby n = new Lobby();
                        n.host = who; n.computer = pc; n.playlist = playlist; n.members.put(who, search);
                        lobbies.put(n.id, n);
                        String front = first(n), back = back(n);
                        say.add(() -> { log.line("matchmaking: " + l.player.name + " opens a lobby"); l.push(2005, new LanWire.Out().u64(search).u64(n.id).u64(n.version).text(front).text(back)); });
                    } else {
                        to.members.put(who, search); ++to.version;
                        long id = to.id; String front = to.front, back = back(to);
                        say.add(() -> { log.line("matchmaking: " + l.player.name + " joins a lobby"); l.push(2001, new LanWire.Out().u64(search).u64(id).text(front).text(back)); });
                        tell(to, who, say);
                    }
                }
                merge(say);
            }
            for (Runnable r : say) r.run();
        }
        /** Two open lobbies whose games both agree become one: the smaller goes over to the larger, the younger to the older. */
        private void merge(List<Runnable> say) {
            for (Lobby from : new ArrayList<>(lobbies.values())) for (Lobby to : lobbies.values()) {
                if (from == to || from.playlist != to.playlist || !from.open || !to.open || !from.may("is_merge_src") || !to.may("is_merge_dst")) continue;
                int a = from.members.size(), b = to.members.size();
                if (a + b > LanRoom.MAX || a > b || a == b && from.id != younger(from, to).id) continue;
                lobbies.remove(from.id);
                List<Long> old = new ArrayList<>(to.members.keySet());
                to.members.putAll(from.members); ++to.version;
                String front = to.front, back = back(to);
                log.line("matchmaking: two lobbies become one");
                from.members.forEach((m, search) -> { Link l = links.get(m); if (l != null) say.add(() -> l.push(2008, new LanWire.Out().u64(search).u64(from.id).u64(to.id).text(front).text(back))); });
                long version = to.version;
                for (long m : old) { Link l = links.get(m); if (l != null) say.add(() -> l.push(2006, new LanWire.Out().u64(to.id).u64(version).text(front).text(back))); }
                return;
            }
        }
        private Lobby younger(Lobby a, Lobby b) { for (Lobby x : lobbies.values()) if (x == a) return b; else if (x == b) return a; return a; }
        /** Everyone else in the lobby hears how it is now. */
        private void tell(Lobby x, long but, List<Runnable> say) {
            String front = x.front == null ? first(x) : x.front, back = back(x);
            long version = x.version;
            for (long m : x.members.keySet()) { Link l = links.get(m); if (m != but && l != null) say.add(() -> l.push(2006, new LanWire.Out().u64(x.id).u64(version).text(front).text(back))); }
        }
        void described(Link l, long id, String front) {
            synchronized (this) {
                Lobby x = lobbies.get(id);
                if (x == null || x.host != l.player.account) return;
                x.front = front;
                x.open = !Boolean.FALSE.equals(MiniJson.object(MiniJson.parse(front)).get("lobby_open"));
            }
            threads.execute(() -> { List<Runnable> say = new ArrayList<>(); synchronized (this) { Lobby x = lobbies.get(id); if (x != null) { ++x.version; tell(x, l.player.account, say); } } for (Runnable r : say) r.run(); pair(); });
        }
        void gone(Link l, boolean left) {
            List<Runnable> say = new ArrayList<>();
            synchronized (this) { waiting.remove(l.player.account); if (left) say = leave(l.player.account); }
            List<Runnable> all = say;
            if (!stopped) threads.execute(() -> { for (Runnable r : all) r.run(); pair(); });
        }
        private List<Runnable> leave(long who) {
            List<Runnable> say = new ArrayList<>();
            for (java.util.Iterator<Lobby> i = lobbies.values().iterator(); i.hasNext(); ) {
                Lobby x = i.next();
                if (x.members.remove(who) == null) continue;
                ++x.version;
                if (x.members.isEmpty() || x.host == who) {
                    for (long m : x.members.keySet()) { Link l = links.get(m); if (l != null) say.add(() -> l.push(2007, new LanWire.Out().u64(x.id).text("host left"))); }
                    i.remove();
                } else tell(x, who, say);
            }
            return say;
        }

        private String first(Lobby x) {
            StringBuilder p = new StringBuilder();
            for (long m : x.members.keySet()) p.append(p.length() == 0 ? "" : ",").append('"').append(m).append("\":0");
            return "{\"update_time\":" + x.since + ",\"update_id\":" + x.version + ",\"lobby_open\":true,\"lobby_open_for_pres_join\":true,\"player_state\":{" + p
                + "},\"listen_server\":{\"host_address\":" + LanWire.json(MiniJson.text(listen(x.host), "local_address")) + ",\"host_player_id\":" + x.host
                + "},\"team_balance\":{\"can_change_teams\":false},\"ruleset_payload\":{\"is_merge_src\":false,\"is_merge_dst\":false}}";
        }
        private String back(Lobby x) {
            StringBuilder p = new StringBuilder();
            for (long m : x.members.keySet()) p.append(p.length() == 0 ? "" : ",").append('"').append(m).append("\":\"expected\"");
            Map<String, Object> h = listen(x.host);
            return "{\"update_id\":" + x.version + ",\"update_time\":" + System.currentTimeMillis() / 1000 + ",\"lobby_id\":" + x.id + ",\"create_time\":" + x.since + ",\"players\":{" + p
                + "},\"dtls\":{\"security_id\":" + LanWire.json(MiniJson.text(h, "security_id")) + ",\"security_key\":" + LanWire.json(MiniJson.text(h, "security_key"))
                + "},\"ruleset_payload\":{\"filter\":{\"playlist_id\":" + x.playlist + "}}}";
        }
    }

    // ---- which address am I seen at, and the introduction ----
    private void introductions() {
        byte[] buffer = new byte[1500];
        while (!stopped) try {
            DatagramPacket p = new DatagramPacket(buffer, buffer.length);
            nat.receive(p);
            InetAddress who = from(p.getAddress());
            if (p.getLength() < 3 || !near(who) || !room.address(who.getHostAddress())) continue;
            byte[] d = java.util.Arrays.copyOf(p.getData(), p.getLength());
            byte[] seen = place(who, p.getPort());
            if (d[0] == 20) send(LanWire.join(new byte[] {21, 2, 0}, seen, place(address, lobbyPort)), p.getAddress(), p.getPort());
            else if (d[0] == 30) send(LanWire.join(new byte[] {31, 2, 0}, seen), p.getAddress(), p.getPort());
            else if (d[0] == 10 && d.length >= 29) { // to: the last six bytes; only a player of this room is written to
                InetAddress to = InetAddress.getByAddress(java.util.Arrays.copyOfRange(d, 23, 27));
                int port = (d[27] & 0xff) | (d[28] & 0xff) << 8;
                if (port == 0 || !near(to) || !room.address(to.getHostAddress())) continue;
                d[0] = 11;
                send(d, to, port);
            }
        } catch (IOException e) {
            nat.close();
            if (stopped || !again("introductions", () -> nat = new DatagramSocket(new InetSocketAddress(address, lobbyPort)))) return;
        }
    }
    private static byte[] place(InetAddress a, int port) { return LanWire.join(a.getAddress(), new byte[] {(byte) port, (byte) (port >> 8)}); }
    private void send(byte[] d, InetAddress to, int port) throws IOException { nat.send(new DatagramPacket(d, d.length, to, port)); }
}

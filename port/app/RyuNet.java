package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** What OCTR's run.py does before an online game (setup_online and what it calls, v0.9.14): the key of this installation, the
 *  player's name on the server, signed requests, and what the server announces for every player. The same requests in the same
 *  order; tests/ryunet compares the results with run.py's own.
 *
 *  CLOSED. RyuNET's owner allows this app only after they have prepared the server for it, so this class has no address of a
 *  server and takes only one on this device itself (a test's, OnlineStart.server).
 *
 *  Plain Java (no Android). */
final class RyuNet {
    /** The server, once its owner has said that it is ready for this app. */
    static final String SERVER = null;
    /** What the app says it is. The part before the "-" is the OCTR release that it is made from. */
    static final String VERSION = "0.9.14-android";
    private static final String SALT = "octr-machine-v1/";
    private static final List<String> RESERVED = java.util.Arrays.asList("ryupc", "ryunet", "player", "jugador", "guest");
    private static final SecureRandom RANDOM = new SecureRandom();

    final String host;
    final int port;
    private final File files;
    private final String machine;
    /** Seconds to add to this device's clock to get the server's: signatures carry the time. */
    private long clock;
    private boolean stamps;

    /** FILES: a folder only this app reads and that no backup copies: the key in it is this installation's alone.
     *  MACHINE: machine(...), or "" for none. */
    RyuNet(String host, int port, File files, String machine) throws IOException {
        if (!allowed(host)) throw new IOException("RyuNET is not open for this app yet");
        this.host = host; this.port = port; this.files = files; this.machine = machine;
    }
    static boolean allowed(String host) { return host.equals("127.0.0.1") || SERVER != null && host.equals(SERVER); }

    static boolean nameOk(String name) {
        return name.matches("[A-Za-z0-9_-]{3,16}") && !RESERVED.contains(name.toLowerCase(java.util.Locale.ROOT));
    }
    /** For the server's bans, as scripts/machine_id.py: a digest of the number Android gives this app on this device (another
     *  app gets another number); it says nothing else about the device. There is no second part ("board") here. */
    static String machine(String androidId) {
        return androidId == null || androidId.length() < 8 ? "" : hex(sha(SALT + "system/" + androidId.toLowerCase(java.util.Locale.ROOT))).substring(0, 32) + ".-";
    }

    // ---- the key ----
    private File keyFile() { return new File(files, "ryunet_online.key"); }
    /** Made here once, from the system's random numbers. It never leaves the device: a server sees only what is derived for it. */
    String key() throws IOException {
        synchronized (RyuNet.class) {
            File f = keyFile();
            if (f.exists()) {
                String k = new String(Files.readAllBytes(f.toPath()), StandardCharsets.US_ASCII).trim();
                if (!k.matches("[0-9a-f]{64}")) throw new IOException("the online key is damaged"); // a new one would lose the name: say it instead
                return k;
            }
            return store(random(32));
        }
    }
    private String store(String k) throws IOException {
        files.mkdirs();
        File part = new File(files, "ryunet_online.key.part");
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(part)) { o.write((k + "\n").getBytes(StandardCharsets.US_ASCII)); o.getFD().sync(); }
        Files.move(part.toPath(), keyFile().toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        return k;
    }
    /** HMAC-SHA256(key, host): one server cannot use what it sees on another. Then its hash, which signs. */
    static String hash(String key, String host) {
        return hex(sha(hex(hmac(unhex(key), host.trim().toLowerCase(java.util.Locale.ROOT)))));
    }
    static String proof(String hash, String method, String target, long time, String nonce) {
        return "1." + time + "." + nonce + "." + hex(hmac(hash.getBytes(StandardCharsets.US_ASCII), time + "\n" + nonce + "\n" + method + "\n" + target));
    }

    // ---- requests ----
    private Map<String, Object> ask(String method, String target, int timeout, String hash, String... more) throws IOException {
        IOException last = null;
        // As run.py: HTTPS by the server's name first, so that nothing on the way can change it; then the server's own port.
        for (String at : host.equals("127.0.0.1") ? new String[] {"http://" + host + ":" + port} : new String[] {"https://" + host, "http://" + host + ":" + port}) {
            HttpURLConnection c = (HttpURLConnection) new URL(at + target).openConnection(java.net.Proxy.NO_PROXY);
            try {
                String token = random(8);
                c.setRequestMethod(method);
                c.setConnectTimeout(timeout); c.setReadTimeout(timeout);
                c.setInstanceFollowRedirects(false); // the server never redirects: that is something on the way
                c.setUseCaches(false);
                c.setRequestProperty("X-RyuNET-Clock", token);
                c.setRequestProperty("Cache-Control", "no-cache");
                if (!machine.isEmpty()) c.setRequestProperty("X-RyuNET-Machine", machine);
                if (hash != null) c.setRequestProperty("X-RyuNET-Proof", proof(hash, method, target, System.currentTimeMillis() / 1000 + clock, random(16)));
                for (int i = 0; i + 1 < more.length; i += 2) c.setRequestProperty(more[i], more[i + 1]);
                if (method.equals("POST")) { c.setDoOutput(true); c.setFixedLengthStreamingMode(0); c.getOutputStream().close(); }
                int code = c.getResponseCode();
                String type = c.getContentType();
                if (type == null || !type.contains("json")) { last = new IOException("answered by something on the way, not the server (" + code + ")"); continue; }
                if (code != 200) throw new Refused(code);
                time(c, token);
                try (InputStream in = c.getInputStream()) { return MiniJson.object(MiniJson.parse(read(in))); }
                catch (IllegalArgumentException e) { throw new IOException("damaged answer", e); }
            } catch (Refused e) { throw e; }
            catch (IOException e) { last = e; }
            finally { c.disconnect(); }
        }
        throw last;
    }
    static final class Refused extends IOException {
        final int code;
        Refused(int code) { super("the server answered " + code); this.code = code; }
    }
    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > 1 << 16) throw new IOException("too long an answer"); }
        return o.toString("UTF-8");
    }
    /** The server's time, from an answer to the question just asked and not from a kept one. */
    private void time(HttpURLConnection c, String token) {
        String stamp = c.getHeaderField("X-RyuNET-Time");
        long server;
        if (stamp != null) {
            stamps = true;
            String[] w = stamp.trim().split("\\s+");
            if (w.length != 2 || !w[0].matches("\\d{1,12}") || !w[1].equals(token)) return;
            server = Long.parseLong(w[0]);
        } else {
            if (stamps || c.getHeaderField("Age") != null || c.getDate() == 0) return;
            server = c.getDate() / 1000;
        }
        long off = Math.round(server - System.currentTimeMillis() / 1000.0);
        clock = Math.abs(off) > 5 ? off : 0;
    }

    // ---- before a game ----
    /** What the server gave with the last prepare(), for ItemRules. */
    Map<String, Object> items = new TreeMap<>();

    /** Everything for one start: the names and values the loader reads (run.py's environment). NOTES gets what to tell the player. */
    Map<String, String> prepare(String name, String content, List<String> notes) throws IOException {
        if (!nameOk(name)) throw new IOException("not a name for online");
        Map<String, Object> said = new LinkedHashMap<>();
        for (int i = 0; i < 2; ++i) {
            try { said = ask("GET", "/ryunet/theme?nick=" + name, i == 0 ? 3000 : 4000, null); break; }
            catch (IOException e) { if (i == 1) throw new IOException("the server did not answer: " + e.getMessage(), e); }
        }
        String key = key(), hash = hash(key, host);
        Map<String, Object> is = ask("GET", nick("", name), 4000, hash);
        String renamed = MiniJson.text(is, "renamed");
        if (nameOk(renamed) && !renamed.equals(name)) { notes.add("renamed " + renamed); name = renamed; is = ask("GET", nick("", name), 4000, hash); }
        String status = MiniJson.text(is, "status");
        File waiting = new File(files, "ryunet_online.key.next");
        if (status.equals("taken") && waiting.exists()) { // the server changed the key and its answer was lost on the way
            String k = new String(Files.readAllBytes(waiting.toPath()), StandardCharsets.US_ASCII).trim();
            if (k.matches("[0-9a-f]{64}") && MiniJson.text(ask("GET", nick("", name), 4000, hash(k, host)), "status").equals("yours")) { store(k); hash = hash(k, host); status = "yours"; }
        }
        if (status.equals("yours") && Boolean.TRUE.equals(is.get("shared_key"))) { // the server wants a key that only this installation has
            String fresh = random(32), next = hash(fresh, host);
            Files.write(waiting.toPath(), (fresh + "\n").getBytes(StandardCharsets.US_ASCII)); // if the answer is lost
            if (MiniJson.text(ask("POST", nick("/rekey", name) + "&bind=" + hex(sha(next)), 6000, hash, "X-RyuNET-New-Key", next), "status").equals("changed")) { store(fresh); hash = next; Files.deleteIfExists(waiting.toPath()); }
        } else if (status.equals("free")) {
            status = MiniJson.text(ask("POST", nick("/claim", name), 4000, hash, "X-RyuNET-Key-Hash", hash), "status");
            notes.add("claimed " + name + ": " + status);
        } else if (status.equals("taken")) throw new IOException("the name belongs to another player");

        Map<String, String> e = new LinkedHashMap<>();
        e.put("BB_ONLINE", "1");
        e.put("BB_ONLINE_SERVER", host);
        e.put("BB_ONLINE_HTTP_PORT", String.valueOf(port));
        e.put("BB_ONLINE_NAME", name);
        e.put("BB_USER_NAME", name);
        e.put("BB_ONLINE_KEYHASH", hash);
        e.put("BB_PUBLIC_ITEMLESS", MiniJson.text(said, "itemless_matchmaking").equals("1") ? "1" : "0");
        if (clock != 0) e.put("BB_ONLINE_CLOCK_OFFSET", String.valueOf(clock));
        e.put("BB_OCTR_VERSION", VERSION);
        if (!machine.isEmpty()) e.put("BB_MACHINE_ID", machine);
        e.put("BB_ONLINE_CONTENT", content);
        String theme = MiniJson.text(said, "theme");
        if (theme.matches("default|halloween|golden|christmas")) e.put("BB_THEME", theme);
        if (whole(said.get("hidden_objects"), 0, 2)) e.put("BB_HIDDEN_OBJECTS", MiniJson.text(said, "hidden_objects"));
        List<Object> odds = MiniJson.array(said.get("golden_odds"));
        if (odds.size() == 3) {
            List<String> w = new ArrayList<>();
            for (Object o : odds) if (o instanceof Double && (Double) o >= 0 && (Double) o <= 1) w.add(o.toString());
            if (w.size() == 3) e.put("BB_GOLDEN_ODDS", String.join(",", w));
        }
        Object end = said.get("end_race_timeout");
        if (end instanceof Double && (Double) end >= 10 && (Double) end <= 120) e.put("BB_END_RACE_TIMEOUT", MiniJson.text(said, "end_race_timeout"));
        if (whole(said.get("gp_end"), 1, 1L << 52)) e.put("BB_GP_END", MiniJson.text(said, "gp_end"));
        // The rules for items come only from the server. Mods.itemRules puts them into the start; without that it must not say it has them.
        boolean rules = !(items = MiniJson.object(said.get("items"))).isEmpty();
        String id = MiniJson.text(said, "items_id");
        e.put("BB_ITEM_RULES_SERVER_ID", !id.matches("[A-Za-z0-9]+") ? "" : rules ? id : "none");
        if (rules) notes.add("item rules " + id);
        return e;
    }
    /** What OCTR's scripts get of prepare()'s values: they are written to a file, so not what signs, nor the device's number. */
    static Map<String, String> forScripts(Map<String, String> got) {
        Map<String, String> e = new LinkedHashMap<>(got);
        e.keySet().removeAll(java.util.Arrays.asList("BB_ONLINE_KEYHASH", "BB_MACHINE_ID"));
        return e;
    }
    private static boolean whole(Object v, long from, long to) { return v instanceof Double && (Double) v % 1 == 0 && (Double) v >= from && (Double) v <= to; }
    private static String nick(String what, String name) throws IOException { return "/ryunet/nick" + what + "?name=" + URLEncoder.encode(name, "UTF-8"); }

    /** host_overrides.json: every name that the game knows goes to this server, and to no other. */
    String overrides() {
        String web = "http://" + host + ":" + port;
        StringBuilder s = new StringBuilder("{");
        for (String kind : new String[] {"prod", "cert", "dev"}) {
            line(s, "lavender-ps4-auth3." + kind, web); line(s, kind + ".umbrella", web); line(s, kind + ".uno", web); line(s, "lavender-ps4-lobby." + kind, host);
        }
        for (String place : new String[] {"us", "eu", "jp", "au"}) line(s, "stun." + place, host);
        for (String other : new String[] {"pipes-prod-glutton.public.aws", "objectstore.prod", "friends.dev"}) line(s, other, web);
        return s.append("\n}\n").toString();
    }
    private static void line(StringBuilder s, String name, String to) {
        s.append(s.length() > 1 ? ",\n  \"" : "\n  \"").append(name).append(".demonware.net\": \"").append(to).append('"');
    }

    // ---- small ----
    private static String random(int bytes) { byte[] b = new byte[bytes]; RANDOM.nextBytes(b); return hex(b); }
    private static byte[] sha(String s) {
        try { return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)); }
        catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    private static byte[] hmac(byte[] key, String s) {
        try { Mac m = Mac.getInstance("HmacSHA256"); m.init(new SecretKeySpec(key, "HmacSHA256")); return m.doFinal(s.getBytes(StandardCharsets.UTF_8)); }
        catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    private static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16)); return s.toString(); }
    private static byte[] unhex(String s) { byte[] b = new byte[s.length() / 2]; for (int i = 0; i < b.length; ++i) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16); return b; }
}

package dev.ctrnf.testapp;
import java.net.*; import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.util.*;
/** Each player's ping on a computer: asks the room's host once a second, with the proof the PC version uses, for everyone's name and way
 *  (/ryunet/ways). By being asked the host also measures this computer. PcWays SERVER PORT NAME KEYFILE [SECONDS]: the window over a game in a
 *  room on the same Wi-Fi; KEYFILE is the PC version's ryunet_online.key. */
final class PcWays {
    volatile List<Quality.Way> ways = new ArrayList<>();
    volatile long heard = System.nanoTime();
    PcWays(String server, int port, String name, String hash) {
        Thread t = new Thread(() -> { for (;; ) {
            try { ways = ask(server, port, name, hash); heard = System.nanoTime(); } catch (Exception e) { }
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
        } }, "ways");
        t.setDaemon(true); t.start();
    }
    /** The PC version's own way: a key of its own for each server, of which only the hash is sent. */
    static String hash(String key, String server) throws Exception {
        return LanWire.hex(LanWire.hash("SHA-256", LanWire.hex(LanWire.sha256mac(LanWire.unhex(key), server.getBytes(StandardCharsets.US_ASCII))).getBytes(StandardCharsets.US_ASCII)));
    }
    static List<Quality.Way> ask(String server, int port, String name, String hash) throws Exception {
        String target = "/ryunet/ways?name=" + name, time = "" + System.currentTimeMillis() / 1000, nonce = LanWire.hex(LanWire.random(16));
        HttpURLConnection h = (HttpURLConnection) new URL("http://" + server + ":" + port + target).openConnection(Proxy.NO_PROXY);
        h.setConnectTimeout(3000); h.setReadTimeout(3000);
        h.setRequestProperty("X-RyuNET-Proof", "1." + time + "." + nonce + "." + LanWire.proof(hash.getBytes(StandardCharsets.US_ASCII), time, nonce, "GET", target));
        try (java.io.InputStream in = h.getInputStream()) { return WifiClient.ways(MiniJson.object(MiniJson.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)))); }
    }
    Map<Integer, String> names() { Map<Integer, String> m = new HashMap<>(); for (Quality.Way w : ways) m.put(w.at, w.name); return m; }
    Quality.Health wifi(String me) { return Quality.Health.wifi(ways, me, false, System.nanoTime() - heard < 8_000_000_000L); }

    public static void main(String[] a) throws Exception {
        String key = new String(Files.readAllBytes(Paths.get(a[3])), StandardCharsets.US_ASCII).trim().toLowerCase();
        PcWays w = new PcWays(a[0], Integer.parseInt(a[1]), a[2], hash(key, a[0]));
        PingWindow.show(() -> w.wifi(a[2]));
        long end = System.currentTimeMillis() + 1000L * (a.length > 4 ? Integer.parseInt(a[4]) : 3600);
        while (System.currentTimeMillis() < end) {
            Thread.sleep(5000);
            StringBuilder b = new StringBuilder(); for (Quality.Way x : w.wifi(a[2]).ways) b.append(x.name).append(' ').append(x.text()).append("  ");
            System.out.println(java.time.LocalTime.now().withNano(0) + " " + b);
        }
        System.exit(0);
    }
}

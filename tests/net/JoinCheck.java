package dev.ctrnf.testapp;
import java.net.*; import java.util.*;
/** JoinCheck RELAY_URL CODE usa|eu SECONDS : a guest without a game: joins as the app does, says ready, asks for the room every second, leaves. */
public final class JoinCheck {
    public static void main(String[] a) throws Exception {
        WifiClient.Link l = WifiClient.Link.of(a[1]);
        RelayLink r = new RelayLink(new URI(a[0]), l.secret, false, new int[] {l.port, LanServer.LOBBY}, System.out::println);
        long t = System.nanoTime(); WifiClient c = WifiClient.join(l, Socket::new, "guest_check", a[2].equals("eu") ? "CUSA14876" : "CUSA13795", "net-1");
        System.out.println("joined as player " + r.me + " in " + (System.nanoTime() - t) / 1_000_000 + " ms: " + c.room); c.ready(true);
        List<Long> ms = new ArrayList<>(); for (int i = 0; i < Integer.parseInt(a[3]); i++) { t = System.nanoTime(); c.state(false); ms.add((System.nanoTime() - t) / 1_000_000); Thread.sleep(1000); }
        Collections.sort(ms); System.out.println("the room asked " + ms.size() + " times, ms: " + ms + "; ping " + r.ping); c.leave(); Thread.sleep(500); r.close(); System.out.println("left"); System.exit(0);
    }
}

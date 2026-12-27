package dev.ctrnf.testapp;
import java.net.*; import java.nio.ByteBuffer; import java.util.*;
/** One phone of an internet room, without the game. NetPlayer RELAY SECRET host|guest SECONDS PLAYERS : its "game" is a UDP socket on every
 *  address and its own port, as the game's is; it sends 200 bytes to every other player 12 times a second and measures the way there and back.
 *  "relay": nothing straight. With "only" as the last word it is only the bridge (for lan_test.py). */
public final class NetPlayer {
    public static void main(String[] a) throws Exception {
        boolean host = a[2].equals("host"); int secs = Integer.parseInt(a[3]), players = Integer.parseInt(a[4]);
        String stun = System.getProperty("stun"); if (stun != null) RelayLink.stun = stun.equals("none") ? null : stun;
        RelayLink r = new RelayLink(new URI(a[0]), LanWire.unhex(a[1]), host, new int[] {8080, 3074}, s -> { System.out.println(s); System.out.flush(); });
        System.out.println("place " + r.me); System.out.flush();
        if (a.length > 5) { Thread.sleep(secs * 1000L); return; }
        DatagramSocket g = new DatagramSocket(RelayLink.gamePort(r.me)); g.setSoTimeout(200);
        List<Double> trips = Collections.synchronizedList(new ArrayList<>()); int[] wrong = {0}, sent = {0};
        Thread t = new Thread(() -> { byte[] b = new byte[2048]; while (true) try {
            DatagramPacket p = new DatagramPacket(b, b.length); g.receive(p); ByteBuffer q = ByteBuffer.wrap(b); int kind = q.get(), of = q.get(); long at = q.getLong(); int k = p.getAddress().getAddress()[3];
            if (!RelayLink.address(k).equals(p.getAddress()) || p.getPort() != RelayLink.gamePort(k) || p.getLength() != 200 || kind == 1 && of != k || kind == 2 && of != r.me) { wrong[0]++; continue; }
            if (kind == 1) { b[0] = 2; g.send(new DatagramPacket(b, 200, p.getAddress(), p.getPort())); } else trips.add((System.nanoTime() - at) / 1e6);
        } catch (SocketTimeoutException e) { } catch (Exception e) { return; } }); t.setDaemon(true); t.start();
        Thread.sleep(3000); long m0 = r.messagesOut, b0 = r.bytesOut;
        for (long end = System.nanoTime() + secs * 1_000_000_000L; System.nanoTime() < end; Thread.sleep(83)) for (int k = 1; k <= players; k++) if (k != r.me) { byte[] d = ByteBuffer.allocate(200).put((byte) 1).put((byte) r.me).putLong(System.nanoTime()).array(); g.send(new DatagramPacket(d, 200, RelayLink.address(k), RelayLink.gamePort(k))); sent[0]++; }
        long m1 = r.messagesOut, b1 = r.bytesOut; int shown = r.trip(); Thread.sleep(2500);
        List<Double> s = new ArrayList<>(trips); Collections.sort(s); int n = s.size();
        System.out.printf("player %d: %d of %d came back, wrong address %d, dropped %d, straight " + r.straight + ", round trip ms middle %.0f, 95%% %.0f, most %.0f; %.1f messages/s, %.1f KB/s out%n", r.me, n, sent[0], wrong[0], r.dropped, n > 0 ? s.get(n / 2) : 0, n > 0 ? s.get(n * 95 / 100) : 0, n > 0 ? s.get(n - 1) : 0, (m1 - m0) / (double) secs, (b1 - b0) / 1024.0 / secs);
        boolean fair = n > 0 && shown >= 0 && Math.abs(shown - s.get(n / 2)) < 80;
        System.out.println("player " + r.me + ": the ping shown is " + shown + " ms" + (fair ? "" : ": WRONG"));
        System.out.flush(); r.close(); System.exit(n >= sent[0] * (RelayLink.stun == null ? 0.98 : 0.9) && wrong[0] == 0 && fair ? 0 : 1);
    }
}

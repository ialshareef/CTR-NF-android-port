package dev.ctrnf.testapp;
import java.io.*; import java.net.*;
/** One connection of the game through an internet room whose lines break. StreamTest RELAY SECRET host|guest SECONDS go|end : the host sends back what
 *  comes; the guest sends numbers and checks that each comes back, once and in order ("go"), or that the connection ends when he is away too long and
 *  that a new one works ("end"). */
public final class StreamTest {
    public static void main(String[] a) throws Exception {
        RelayLink.stun = null; boolean host = a[2].equals("host"), go = a[4].equals("go"); int secs = Integer.parseInt(a[3]);
        if (host) { ServerSocket l = new ServerSocket(); l.bind(new InetSocketAddress("127.77.0.1", 8080)); Thread t = new Thread(() -> { while (true) try { Socket s = l.accept(); System.out.println("host: opened"); new Thread(() -> { try { byte[] b = new byte[3000]; for (int n; (n = s.getInputStream().read(b)) > 0; ) s.getOutputStream().write(b, 0, n); s.close(); } catch (IOException e) { } System.out.println("host: ended"); }).start(); } catch (IOException e) { return; } }); t.setDaemon(true); t.start(); }
        RelayLink r = new RelayLink(new URI(a[0]), LanWire.unhex(a[1]), host, new int[] {8080, 3074}, s -> System.out.println(a[2] + ": " + s));
        if (host) { Thread.sleep(secs * 1000L + 4000); r.close(); System.exit(0); }
        long end = System.nanoTime() + secs * 1_000_000_000L; int[] sent = {0}; int back = 0, longest = 0; boolean ended = false;
        Socket s = new Socket("127.77.0.1", 8080); DataOutputStream o = new DataOutputStream(s.getOutputStream()); DataInputStream in = new DataInputStream(s.getInputStream());
        Thread w = new Thread(() -> { byte[] fill = new byte[400]; try { while (System.nanoTime() < end) { synchronized (o) { o.writeInt(sent[0]++); o.write(fill); } Thread.sleep(20); } } catch (Exception e) { } }); w.start();
        s.setSoTimeout(15_000); long last = System.nanoTime();
        try { while (true) { if (go && System.nanoTime() > end + 200_000_000L && back == sent[0]) { ended = true; break; } int n = in.readInt(); in.readFully(new byte[400]); if (n != back) { System.out.println("FAIL number " + n + " instead of " + back); System.exit(1); } back++; longest = Math.max(longest, (int) ((System.nanoTime() - last) / 1_000_000)); last = System.nanoTime(); } }
        catch (SocketTimeoutException e) { System.out.println("silence"); } catch (IOException e) { ended = true; }
        w.interrupt(); boolean ok;
        if (go) { ok = ended && back == sent[0] && back > secs * 20; System.out.println((ok ? "PASS" : "FAIL") + " through " + (r.lines - 1) + " breaks of its own line and the host's: " + back + " of " + sent[0] + " back in order, longest wait " + longest + " ms"); }
        else { boolean lost = back < sent[0]; int c = -1; for (int i = 0; i < 40 && c < 0; i++) try (Socket t = new Socket("127.77.0.1", 8080)) { t.setSoTimeout(4000); t.getOutputStream().write(7); c = t.getInputStream().read(); } catch (IOException e) { Thread.sleep(500); }
            ok = lost && c == 7; System.out.println((ok ? "PASS" : "FAIL") + " away too long: the old connection ends, a new one works (" + lost + " " + c + ")"); }
        r.close(); System.exit(ok ? 0 : 1);
    }
}

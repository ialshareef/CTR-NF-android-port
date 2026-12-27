package dev.ctrnf.testapp;
import java.io.IOException; import java.net.*; import java.nio.ByteBuffer; import java.util.*; import java.util.concurrent.*; import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.spec.SecretKeySpec;
/** DirectPath behind pretended home routers, all on this computer, about 20 seconds. No network is used. */
public final class DirectTest {
    static final AtomicInteger good = new AtomicInteger(), bad = new AtomicInteger();
    static void check(String what, boolean ok) { (ok ? good : bad).incrementAndGet(); if (!ok) System.out.println("FAIL " + what); }
    enum Router { OPEN, HOME, HARD, NEXT } // HOME: one outside port, lets in only whom we wrote to. HARD: another outside port for everyone we write to. NEXT: the same, but always the next one
    static final class Ports { int next; Ports(int n) { next = n; } synchronized DatagramSocket take() throws IOException { while (true) try { return new DatagramSocket(next++, InetAddress.getByName("127.0.0.1")); } catch (BindException e) { /* taken: the next */ } } }
    /** A phone's socket behind a router: the real sockets are the router's outside ports. */
    static final class Behind extends DatagramSocket {
        final Router kind; final Map<Object, DatagramSocket> outside = new ConcurrentHashMap<>(); final Set<String> wrote = ConcurrentHashMap.newKeySet();
        final BlockingQueue<DatagramPacket> in = new LinkedBlockingQueue<>(); volatile boolean cut, shut; volatile byte[] last; volatile InetSocketAddress lastTo;
        final Ports ports; int timeout;
        Behind(Router k, Ports p) throws IOException { super((SocketAddress) null); kind = k; ports = p; }
        @Override public void setSoTimeout(int ms) { timeout = ms; }
        @Override public void send(DatagramPacket p) throws IOException {
            InetSocketAddress to = (InetSocketAddress) p.getSocketAddress(); if (cut || !to.getAddress().isLoopbackAddress()) return;
            DatagramSocket o; synchronized (this) { Object key = kind == Router.HARD || kind == Router.NEXT ? to : "one"; o = outside.get(key); if (o == null) { o = kind == Router.NEXT ? ports.take() : new DatagramSocket(0, InetAddress.getByName("127.0.0.1")); outside.put(key, o); pump(o); } }
            wrote.add(o.getLocalPort() + ">" + to); last = p.getData().clone(); lastTo = to; o.send(p);
        }
        void pump(DatagramSocket o) { Thread t = new Thread(() -> { while (true) try { DatagramPacket p = new DatagramPacket(new byte[2048], 2048); o.receive(p); if (!cut && (kind == Router.OPEN || wrote.contains(o.getLocalPort() + ">" + p.getSocketAddress()))) in.add(p); } catch (IOException e) { return; } }); t.setDaemon(true); t.start(); }
        @Override public void receive(DatagramPacket p) throws IOException { long end = System.currentTimeMillis() + timeout; try { while (true) { if (timeout > 0 && System.currentTimeMillis() > end) throw new SocketTimeoutException(); if (shut) throw new SocketException("closed"); DatagramPacket g = in.poll(100, TimeUnit.MILLISECONDS); if (g == null) continue; System.arraycopy(g.getData(), 0, p.getData(), 0, g.getLength()); p.setLength(g.getLength()); p.setSocketAddress(g.getSocketAddress()); return; } } catch (InterruptedException e) { throw new IOException(e); } }
        @Override public int getLocalPort() { return 5000; }
        @Override public void close() { shut = true; if (outside != null) for (DatagramSocket o : outside.values()) o.close(); super.close(); }
    }
    static final class Phone {
        final int me; final Behind net; final DirectPath path; volatile Phone other; final List<String> got = Collections.synchronizedList(new ArrayList<>());
        Phone(int me, Router r, byte[] key) throws IOException {
            this.me = me; Ports ports = new Ports(20000 + new Random().nextInt(20000)); net = new Behind(r, ports);
            path = new DirectPath(me, new SecretKeySpec(key, "AES"), net, "127.0.0.1:" + stun + ",127.0.0.1:" + (me == 2 && r == Router.NEXT ? silent : stun2), List.of(new InetSocketAddress("192.168.77." + me, 5000)), new DirectPath.Relay() {
                public void tell(int k, byte[] w) { Phone o = other; if (o != null) pool.schedule(() -> o.path.told(me, w), 40, TimeUnit.MILLISECONDS); }
                public DatagramSocket another() throws IOException { return new Behind(r, ports); }
                public void taken(int k, byte[] r) { got.add(new String(r)); }
                public void log(String s) { if (s.contains("xception")) { System.out.println(s); bad.incrementAndGet(); } } });
        }
    }
    static final ScheduledExecutorService pool = Executors.newScheduledThreadPool(2, r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
    static int stun, stun2, silent; static DatagramSocket mute; // silent: a server that never answers
    static int server() throws IOException { DatagramSocket s = new DatagramSocket(0, InetAddress.getByName("127.0.0.1")); Thread st = new Thread(() -> { while (true) try { DatagramPacket p = new DatagramPacket(new byte[100], 100); s.receive(p); ByteBuffer b = ByteBuffer.allocate(40).putShort((short) 0x101).putShort((short) 20).put(p.getData(), 4, 16);
        b.putShort((short) 0x8022).putShort((short) 3).putInt(0x41414100); // a padded word before the one that counts
        b.putShort((short) 0x20).putShort((short) 8).putShort((short) 1).putShort((short) (p.getPort() ^ 0x2112)).putInt(ByteBuffer.wrap(p.getAddress().getAddress()).getInt() ^ 0x2112A442); s.send(new DatagramPacket(b.array(), 40, p.getSocketAddress())); } catch (IOException e) { return; } }); st.setDaemon(true); st.start(); return s.getLocalPort(); }
    static void meet(Phone a, Phone b) { a.other = b; b.other = a; a.path.here(b.me, true); b.path.here(a.me, true); }
    static boolean reached(Phone a, Phone b, int ms) throws Exception { long end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (a.path.trip(b.me) >= 0 && b.path.trip(a.me) >= 0) return true; Thread.sleep(50); } return false; }
    static byte[] key() { return LanWire.random(32); }
    interface Case { void run() throws Exception; }
    public static void main(String[] x) throws Exception {
        stun = server(); stun2 = server(); mute = new DatagramSocket(0, InetAddress.getByName("127.0.0.1")); silent = mute.getLocalPort();
        Case[] all = {
            () -> { byte[] k = key(); Phone a = new Phone(1, Router.HOME, k), b = new Phone(2, Router.HOME, k); meet(a, b);
                check("two home routers", reached(a, b, 8000)); int ok = 0; for (int i = 0; i < 300; i++) { if (a.path.send(2, ("m" + i).getBytes())) ok++; Thread.sleep(3); } Thread.sleep(300);
                check("all sent straight: " + ok, ok == 300); check("all there, once: " + b.got.size(), b.got.size() == 300 && new HashSet<>(b.got).size() == 300);
                check("too big goes over the relay", !a.path.send(2, new byte[1301])); check("nobody there", !a.path.send(3, new byte[10]));
                // the same packet again, a changed one, and a stranger's
                a.path.send(2, "once".getBytes()); byte[] was = a.net.last; InetSocketAddress to = a.net.lastTo; Thread.sleep(200); int n = b.got.size(); DatagramSocket o = a.net.outside.get("one");
                for (int i = 0; i < 5; i++) o.send(new DatagramPacket(was, was.length, to)); byte[] c = was.clone(); c[c.length - 1] ^= 1; o.send(new DatagramPacket(c, c.length, to)); for (int i = 0; i < 40; i++) { byte[] z = LanWire.random(i * 7 + 1); if (i % 2 == 0) { z[0] = (byte) 0xC7; if (z.length > 1) z[1] = 1; } else z[0] = 1; o.send(new DatagramPacket(z, z.length, to)); } Thread.sleep(300);
                check("replayed, changed and foreign packets are left out", b.got.size() == n && b.path.trip(1) >= 0);
                // the line is cut, and comes back
                a.net.cut = true; Thread.sleep(1300); check("in doubt: the relay too", !a.path.send(2, "x".getBytes())); Thread.sleep(1500); check("silent: given up", a.path.trip(2) < 0 && b.path.trip(1) < 0); a.net.cut = false; check("back again", reached(a, b, 8000)); a.path.close(); b.path.close(); },
            () -> { byte[] k = key(); Phone a = new Phone(1, Router.HARD, k), b = new Phone(2, Router.OPEN, k); meet(a, b); check("a hard router and an open one", reached(a, b, 9000)); a.path.close(); b.path.close(); },
            () -> { byte[] k = key(); Phone a = new Phone(1, Router.NEXT, k), b = new Phone(2, Router.HOME, k); meet(a, b); check("the next port each time, against a home router", reached(a, b, 9000)); a.path.send(2, "hi".getBytes()); b.path.send(1, "ho".getBytes()); Thread.sleep(200); check("both hear", b.got.contains("hi") && a.got.contains("ho"));
                a.net.cut = true; Thread.sleep(2800); a.net.cut = false; check("and again after a cut", reached(a, b, 8000)); a.path.close(); b.path.close(); },
            () -> { byte[] k = key(); Phone a = new Phone(1, Router.HOME, k), b = new Phone(2, Router.NEXT, k); meet(a, b); check("the other way round, and the second server silent", reached(a, b, 9000)); a.path.close(); b.path.close(); },
            () -> { byte[] k = key(); Phone a = new Phone(1, Router.HARD, k), b = new Phone(2, Router.HARD, k); meet(a, b); check("two hard routers: over the relay, without harm", !reached(a, b, 9000) && !a.path.send(2, new byte[5])); a.path.close(); b.path.close(); },
            () -> { Phone a = new Phone(1, Router.OPEN, key()), b = new Phone(2, Router.OPEN, key()); meet(a, b); check("another room's key", !reached(a, b, 6000)); a.path.close(); b.path.close(); },
            () -> { byte[] k = key(); Phone a = new Phone(1, Router.HOME, k), b = new Phone(2, Router.HOME, k); meet(a, b); check("before the restart", reached(a, b, 8000)); b.path.close(); Phone c = new Phone(2, Router.HOME, k); a.other = c; c.other = a; a.path.here(2, false); a.path.here(2, true); c.path.here(1, true); Thread.sleep(2500); check("a player who came again", reached(a, c, 9000)); a.path.send(2, "hi".getBytes()); Thread.sleep(200); check("and hears", c.got.contains("hi")); a.path.close(); c.path.close(); },
            () -> { byte[] k = key(); Phone a = new Phone(1, Router.HOME, k); for (int i = 0; i < 200; i++) a.path.told(2, LanWire.random(i % 60)); Thread.sleep(500); check("wrong words", a.path.trip(2) < 0); a.path.close(); }};
        List<Thread> run = new ArrayList<>(); for (Case c : all) { Thread t = new Thread(() -> { try { c.run(); } catch (Throwable e) { e.printStackTrace(System.out); bad.incrementAndGet(); } }); t.start(); run.add(t); } for (Thread t : run) t.join();
        System.out.println("DirectTest: " + good + " passed, " + bad + " failed"); System.exit(bad.get() == 0 ? 0 : 1);
    }
}

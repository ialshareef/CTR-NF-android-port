package dev.ctrnf.testapp;
import java.io.*; import java.net.*; import java.util.*; import java.util.concurrent.*;
/** The relay (relay/src/worker.js) on this computer, for tests: the same words, plus a delay. TestRelay PORT ONE_WAY_MS JITTER_MS [CUT_MS [OUT_AT_MS OUT_MS]]:
 *  every CUT_MS the line of one phone after the other breaks; from OUT_AT_MS after the first guest nobody but the host is let in for OUT_MS. */
public final class TestRelay {
    static final class Phone { int place; String token, role; Socket s; final BlockingQueue<Object[]> q = new LinkedBlockingQueue<>(); long last;
        synchronized void say(int op, byte[] d) { long at = System.nanoTime() + (long) ((delay + Math.random() * jitter) * 1e6); last = Math.max(last, at); q.add(new Object[] {last, op, d}); } }
    static double delay, jitter; static final Map<String, Map<Integer, Phone>> ROOMS = new HashMap<>();
    static String line(InputStream in) throws IOException { StringBuilder b = new StringBuilder(); for (int c; (c = in.read()) != '\n'; ) { if (c < 0) throw new EOFException(); if (c != '\r') b.append((char) c); } return b.toString(); }
    static long out0, out1; static volatile boolean guest;
    static void cut(String[] a) { long every = Long.parseLong(a[3]); int n = 0;
        try { while (!guest) Thread.sleep(50); if (a.length > 5) { out0 = System.nanoTime() + Long.parseLong(a[4]) * 1_000_000; out1 = out0 + Long.parseLong(a[5]) * 1_000_000; }
            while (true) { if (every > 0) Thread.sleep(every); else Thread.sleep(200);
                List<Phone> all = new ArrayList<>(); synchronized (ROOMS) { for (Map<Integer, Phone> r : ROOMS.values()) all.addAll(r.values()); }
                for (Phone p : all) if (every == 0 && p.place != 1 && away()) p.s.close();
                if (every > 0 && !all.isEmpty()) { Phone p = all.get(n++ % all.size()); System.out.println("cut " + p.place); p.s.close(); } } } catch (Exception e) { e.printStackTrace(); } }
    static boolean away() { long t = System.nanoTime(); return out0 != 0 && t > out0 && t < out1; }
    public static void main(String[] a) throws Exception {
        if (a.length > 3) { Thread t = new Thread(() -> cut(a)); t.setDaemon(true); t.start(); }
        delay = Double.parseDouble(a[1]); jitter = Double.parseDouble(a[2]);
        ServerSocket l = new ServerSocket(Integer.parseInt(a[0])); System.out.println("relay ready");
        while (true) { Socket s = l.accept(); new Thread(() -> { try { serve(s); } catch (Exception e) { } finally { try { s.close(); } catch (IOException e) { } } }).start(); }
    }
    static void serve(Socket s) throws Exception {
        s.setTcpNoDelay(true);
        DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream())); OutputStream o = s.getOutputStream();
        String room = line(in).split(" ")[1].substring(3), h; Map<String, String> hs = new HashMap<>();
        while (!(h = line(in)).isEmpty()) hs.put(h.split(": ")[0], h.split(": ")[1]);
        Phone p = new Phone(); p.s = s; p.token = hs.get("X-Room-Token"); p.role = hs.get("X-Room-Role");
        Map<Integer, Phone> r; int no = 0; if (p.role.equals("guest")) { if (away()) return; guest = true; }
        synchronized (ROOMS) {
            r = ROOMS.computeIfAbsent(room, x -> new ConcurrentHashMap<>());
            for (Phone x : r.values()) if (x.token.equals(p.token)) { p.place = x.place; x.s.close(); }
            if (p.place == 0) { if (p.role.equals("host")) { if (r.containsKey(1)) no = 409; else p.place = 1; } else if (!r.containsKey(1)) no = 404; else { for (int k = 2; k <= 8 && p.place == 0; k++) if (!r.containsKey(k)) p.place = k; if (p.place == 0) no = 409; } }
            if (no == 0) r.put(p.place, p);
        }
        if (no != 0) { o.write(("HTTP/1.1 " + no + " no\r\n\r\n").getBytes()); return; }
        o.write(("HTTP/1.1 101 ok\r\nSec-WebSocket-Accept: " + Base64.getEncoder().encodeToString(LanWire.hash("SHA-1", (hs.get("Sec-WebSocket-Key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes())) + "\r\n\r\n").getBytes());
        new Thread(() -> { try { while (true) { Object[] m = p.q.take(); long w = (Long) m[0] - System.nanoTime(); if (w > 0) TimeUnit.NANOSECONDS.sleep(w); byte[] d = (byte[]) m[2];
            ByteArrayOutputStream b = new ByteArrayOutputStream(); b.write(128 | (Integer) m[1]); if (d.length < 126) b.write(d.length); else { b.write(126); b.write(d.length >> 8); b.write(d.length); } b.write(d); o.write(b.toByteArray()); } } catch (Exception e) { } }).start();
        p.say(1, ("me " + p.place).getBytes());
        for (Phone x : r.values()) if (x != p) { p.say(1, ("in " + x.place).getBytes()); x.say(1, ("in " + p.place).getBytes()); }
        try { while (true) {
            int op = in.readUnsignedByte() & 15, n = in.readUnsignedByte() & 127; if (n == 126) n = in.readUnsignedShort(); byte[] m = new byte[4]; in.readFully(m); byte[] d = new byte[n]; in.readFully(d); for (int i = 0; i < n; i++) d[i] ^= m[i & 3];
            if (op == 9) p.say(10, d); if (op == 8) break; if (op != 2) continue;
            for (int at = 0; at + 3 <= n; ) { int e = at + 3 + ((d[at + 1] & 255) << 8 | d[at + 2] & 255); byte[] part = Arrays.copyOfRange(d, at, e); Phone x = r.get((int) part[0]); part[0] = (byte) p.place; if (x != null) x.say(2, part); at = e; }
        } } finally { if (r.remove(p.place, p)) for (Phone x : r.values()) x.say(1, ("out " + p.place).getBytes()); }
    }
}

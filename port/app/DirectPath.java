package dev.ctrnf.testapp;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** The short way between two phones of an internet room (RelayLink): straight from one to the other, without the relay.
 *
 *  Each phone asks a STUN server how it is seen from outside, and tells the others through the relay, encrypted, where it may be
 *  reached. Then both send to each other at once, which opens most home routers for exactly these two. Only a way that has
 *  answered is used, and one that is silent for two seconds is left: the relay is always there. Only the game's own quick
 *  messages go this way (they may be lost or come twice); the connections stay with the relay.
 *
 *  Some routers take another outside port for everyone one writes to, mostly the next one. Such a phone looks which port its
 *  router gives just before and just after its first word to the other, and tells it these: the other knocks at all between.
 *
 *  Everything is encrypted and checked as on the relay's way (AES-GCM with the room's key), with a number that is taken once
 *  only, and bound to this run of both phones. Plain Java (no Android). */
final class DirectPath implements AutoCloseable {
    interface Relay {
        /** To this player, over the relay. */
        void tell(int player, byte[] where);
        /** Came straight from this player. */
        void taken(int player, byte[] record);
        void log(String s);
        /** One more socket behind the same router. */
        default DatagramSocket another() throws IOException { return new DatagramSocket(); }
    }
    static final int MOST_PACKET = 1300;
    private static final int MARK = 0xC7, PING = 1, PONG = 2, DATA = 3, COOKIE = 0x2112A442, WAYS = 10, MOST_DOORS = 200;
    private static final long MS = 1_000_000, DOUBT = 1000 * MS, DEAD = 2000 * MS, TRYING = 12_000 * MS;

    private static final class Peer {
        final byte[] run;
        final List<InetSocketAddress> ways = new ArrayList<>();
        final List<InetSocketAddress> later = new ArrayList<>(); // outside addresses not written to before our router is known
        volatile InetSocketAddress[] doors; // where a router with changing ports may let us in
        volatile byte[] ours; // what we tell this player of our own changing ports
        long knocked;
        volatile InetSocketAddress on; // the way that answers; null: none
        volatile int trip;
        final Quality quality = new Quality(1000 * MS);
        volatile long heard;
        long since = System.nanoTime(), tried;
        final AtomicLong sent = new AtomicLong();
        long top, seen; // the highest number taken, and which of the 64 before it
        Peer(byte[] run) { this.run = run; }
        synchronized boolean fresh(long n) {
            if (n <= 0 || n <= top - 64) return false;
            if (n > top) { long by = n - top; seen = by >= 64 ? 0 : seen << by; top = n; seen |= 1; return true; }
            long bit = 1L << (top - n);
            if ((seen & bit) != 0) return false;
            seen |= bit;
            return true;
        }
    }

    private final int me;
    private final SecretKey key;
    private final DatagramSocket socket;
    private final String stun;
    private final Relay relay;
    private final byte[] run = LanWire.random(8);
    private final Peer[] peers = new Peer[RelayLink.MOST + 1];
    private final boolean[] here = new boolean[RelayLink.MOST + 1];
    private final long[] told = new long[RelayLink.MOST + 1];
    private final byte[] question = LanWire.random(12), second = LanWire.random(12);
    private volatile int port1, port2; // our outside port as two servers see it
    private final long start = System.nanoTime();
    private volatile InetSocketAddress outside;
    private volatile List<InetSocketAddress> inside;
    private volatile boolean stopped;
    private final boolean system; // false: a test, where the other phones are on this computer too

    /** stun: "host:port,host:port" (two different addresses). inside: this phone's own addresses, for tests; null: asked of the system. */
    DirectPath(int me, SecretKey key, DatagramSocket socket, String stun, List<InetSocketAddress> inside, Relay relay) {
        this.me = me; this.key = key; this.socket = socket; this.stun = stun; this.relay = relay; this.inside = inside; system = inside == null;
        run("direct-in", this::reading);
        run("direct-out", this::ticking);
    }
    private static void run(String name, Runnable r) { Thread t = new Thread(r, name); t.setDaemon(true); t.start(); }

    /** At the relay, or no longer. A straight way that works stays: the other may only have lost the relay. */
    void here(int k, boolean is) { synchronized (told) { here[k] = is; told[k] = 0; } }

    /** Straight to player k. False: not, or not surely, there: it has to go over the relay (too). */
    boolean send(int k, byte[] record) {
        Peer p = peers[k];
        InetSocketAddress to = p == null ? null : p.on;
        if (to == null || record.length > MOST_PACKET) return false;
        long silent = System.nanoTime() - p.heard;
        if (silent > DEAD) return false;
        return packet(k, p, to, DATA, record) && silent < DOUBT;
    }
    /** ms to player k and back, -1: no straight way now. */
    Quality quality(int k) { return trip(k) < 0 ? null : peers[k].quality; }
    int trip(int k) { Peer p = peers[k]; return p == null || p.on == null || System.nanoTime() - p.heard > DEAD ? -1 : p.trip; }

    // ---- where one may be reached ----
    private byte[] where() {
        List<InetSocketAddress> all = new ArrayList<>();
        InetSocketAddress o = outside;
        if (o != null) all.add(o);
        List<InetSocketAddress> in = inside;
        if (in != null) for (InetSocketAddress a : in) if (!all.contains(a) && all.size() < 8) all.add(a);
        ByteBuffer b = ByteBuffer.allocate(9 + all.size() * 19);
        b.put(run).put((byte) all.size());
        for (InetSocketAddress a : all) { byte[] d = a.getAddress().getAddress(); b.put((byte) d.length).put(d).putShort((short) a.getPort()); }
        return Arrays.copyOf(b.array(), b.position());
    }
    /** What another player told of itself. */
    void told(int from, byte[] d) {
        try {
            ByteBuffer b = ByteBuffer.wrap(d);
            byte[] its = new byte[8];
            b.get(its);
            Peer p;
            synchronized (peers) { p = peers[from]; if (p == null || !Arrays.equals(p.run, its)) peers[from] = p = new Peer(its); }
            for (int n = Math.min(b.get(), 8); n > 0; n--) {
                byte[] a = new byte[b.get() == 4 ? 4 : 16];
                b.get(a);
                InetSocketAddress at = new InetSocketAddress(InetAddress.getByAddress(a), b.getShort() & 0xffff);
                if (at.getAddress() instanceof Inet4Address && !at.getAddress().isSiteLocalAddress())
                    synchronized (p.ways) { if (!p.ways.contains(at) && !p.later.contains(at) && p.later.size() < 4) p.later.add(at); }
                else way(p, at);
            }
            if (b.remaining() >= 8) { // its router's ports: address, lowest, highest
                byte[] a = new byte[4];
                b.get(a);
                InetAddress i = InetAddress.getByAddress(a);
                int low = Math.max(1024, b.getShort() & 0xffff), high = b.getShort() & 0xffff;
                if (high >= low && high - low <= MOST_DOORS && right(new InetSocketAddress(i, low))) {
                    InetSocketAddress[] all = new InetSocketAddress[high - low + 1];
                    for (int j = 0; j < all.length; j++) all[j] = new InetSocketAddress(i, low + j);
                    if (!Arrays.equals(all, p.doors)) { p.doors = all; p.since = System.nanoTime(); }
                }
            }
        } catch (java.nio.BufferUnderflowException | IOException e) { relay.log("direct: a wrong word from player " + from); }
    }
    private boolean right(InetSocketAddress a) {
        InetAddress i = a.getAddress();
        return a.getPort() >= 1024 && !i.isAnyLocalAddress() && !i.isMulticastAddress() && !(i.isLoopbackAddress() && system) && !Arrays.equals(i.getAddress(), new byte[] {-1, -1, -1, -1});
    }
    private void way(Peer p, InetSocketAddress a) {
        if (!right(a)) return;
        synchronized (p.ways) { if (p.ways.contains(a)) return; if (p.ways.size() >= WAYS) p.ways.remove(0); p.ways.add(a); }
        p.since = System.nanoTime();
    }
    private static List<InetSocketAddress> own(int port) {
        List<InetSocketAddress> four = new ArrayList<>(), six = new ArrayList<>();
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isUp() && !n.isLoopback()) for (InetAddress a : Collections.list(n.getInetAddresses())) {
                if (a.isLinkLocalAddress() || a.isLoopbackAddress()) continue;
                if (a instanceof Inet4Address) four.add(new InetSocketAddress(a, port));
                else if (a instanceof Inet6Address && (a.getAddress()[0] & 0xe0) == 0x20 && six.size() < 2) six.add(new InetSocketAddress(InetAddress.getByAddress(a.getAddress()), port));
            }
        } catch (IOException e) { /* then only as seen from outside */ }
        four.addAll(Math.min(four.size(), 4), six);
        return four;
    }

    /** Does our router take another port for everyone? */
    private boolean changing() { return port1 != 0 && port2 != 0 && port1 != port2; }
    /** It surely does not. The second server does not always answer; then we look as if it did change: that harms nothing. */
    private boolean steady() { return port1 != 0 && port1 == port2; }
    /** The first word to an outside address. */
    private void first(int k, Peer p) {
        List<InetSocketAddress> all;
        synchronized (p.ways) {
            if (p.later.isEmpty() || (port1 == 0 || port2 == 0) && System.nanoTime() - start < 1500 * MS) return;
            all = new ArrayList<>(p.later);
            p.later.clear();
        }
        if (steady() || port1 == 0) { for (InetSocketAddress a : all) way(p, a); return; }
        run("direct-look", () -> {
            for (InetSocketAddress a : all) {
                int before = look();
                way(p, a);
                if (right(a)) packet(k, p, a, PING, ByteBuffer.allocate(8).putLong(System.nanoTime()).array());
                int after = look();
                InetSocketAddress o = outside;
                int low = Math.min(before, after) - 4, high = Math.max(before, after) + 4;
                if (before == 0 || after == 0 || o == null || high - low > MOST_DOORS) continue;
                p.ours = ByteBuffer.allocate(8).put(o.getAddress().getAddress()).putShort((short) Math.max(1024, low)).putShort((short) Math.min(65535, high)).array();
                relay.log("direct: this router's ports " + (changing() ? "change; " : "may change; ") + (high - low + 1) + " told to player " + k);
                relay.tell(k, LanWire.join(where(), p.ours));
            }
        });
    }
    /** The outside port a new socket gets now, 0: no answer. */
    private int look() {
        try (DatagramSocket s = relay.another()) {
            s.setSoTimeout(400);
            InetSocketAddress to = servers[0];
            byte[] q = LanWire.random(12), ask = stunAsk(q);
            for (int i = 0; i < 3 && to != null; i++) try {
                s.send(new DatagramPacket(ask, ask.length, to));
                DatagramPacket p = new DatagramPacket(new byte[600], 600);
                s.receive(p);
                InetSocketAddress o = answer(p.getData(), p.getLength(), q);
                if (o != null) return o.getPort();
            } catch (java.net.SocketTimeoutException e) { /* once more */ }
        } catch (IOException e) { /* unknown */ }
        return 0;
    }
    private final InetSocketAddress[] servers = new InetSocketAddress[2];
    private void askOutside() {
        String[] two = stun.split(",");
        for (int i = 0; i < Math.min(2, two.length); i++) try {
            int c = two[i].lastIndexOf(':');
            if (servers[i] == null) for (InetAddress a : InetAddress.getAllByName(two[i].substring(0, c))) if (a instanceof Inet4Address) { servers[i] = new InetSocketAddress(a, Integer.parseInt(two[i].substring(c + 1))); break; }
            if (servers[i] != null) out(stunAsk(i == 0 ? question : second), servers[i]);
        } catch (IOException e) { /* asked again */ }
    }

    // ---- the clock ----
    private void ticking() {
        long asked = 0, looked = 0, times = 0;
        byte[] last = null;
        while (!stopped) try {
            long now = System.nanoTime();
            if (system && (looked == 0 || now - looked > 10_000 * MS)) { looked = now; inside = own(socket.getLocalPort()); }
            if (asked == 0 || now - asked > (outside != null && (port2 != 0 || times > 10) ? 20_000 : times < 10 ? 500 : 5000) * MS) {
                asked = now; times++;
                askOutside();
            }
            byte[] mine = where();
            boolean news = !Arrays.equals(mine, last);
            last = mine;
            for (int k = 1; k <= RelayLink.MOST; k++) if (k != me) {
                Peer p = peers[k];
                boolean on = p != null && p.on != null, tell;
                synchronized (told) {
                    tell = here[k] && (told[k] == 0 || news || !on && now - told[k] > (p != null && now - p.since > 60_000 * MS ? 30_000 : 5000) * MS);
                    if (tell) told[k] = now;
                }
                if (tell) relay.tell(k, p != null && p.ours != null ? LanWire.join(mine, p.ours) : mine);
                if (p != null) { first(k, p); tend(k, p, now); }
            }
            Thread.sleep(250);
        } catch (InterruptedException e) { return; }
        catch (RuntimeException e) { relay.log("direct: " + e); try { Thread.sleep(1000); } catch (InterruptedException x) { return; } }
    }
    private void tend(int k, Peer p, long now) {
        InetSocketAddress on = p.on;
        if (on != null && now - p.heard > DEAD) { p.on = on = null; p.quality.clear(); p.since = now; relay.log("direct: player " + k + " is silent; over the relay again"); }
        boolean trying = now - p.since < TRYING;
        InetSocketAddress[] doors = p.doors;
        if (on == null && trying && doors != null && !changing() && now - p.knocked > 1000 * MS) {
            p.knocked = now;
            byte[] t = ByteBuffer.allocate(8).putLong(now).array();
            for (InetSocketAddress a : doors) packet(k, p, a, PING, t);
        }
        if (on == null && !trying && now - p.tried < 5000 * MS || on != null && now - p.tried < 500 * MS) return;
        p.tried = now;
        byte[] t = ByteBuffer.allocate(8).putLong(now).array();
        List<InetSocketAddress> all;
        synchronized (p.ways) { all = on != null && !trying ? List.of(on) : new ArrayList<>(p.ways); }
        if (on != null && !all.contains(on)) all.add(on);
        if (on != null) p.quality.asked(now);
        for (InetSocketAddress a : all) packet(k, p, a, PING, t);
    }

    // ---- packets: mark, from, nonce, encrypted (number, kind, what) ----
    private byte[] bound(int from, int to, byte[] a, byte[] b) { return LanWire.join(new byte[] {2, (byte) from, (byte) to}, a, b); }
    private boolean packet(int k, Peer p, InetSocketAddress to, int kind, byte[] d) {
        try {
            byte[] nonce = LanWire.random(12);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            c.updateAAD(bound(me, k, run, p.run));
            byte[] s = c.doFinal(ByteBuffer.allocate(9 + d.length).putLong(p.sent.incrementAndGet()).put((byte) kind).put(d).array());
            return out(LanWire.join(new byte[] {(byte) MARK, (byte) me}, nonce, s), to);
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    private boolean out(byte[] b, InetSocketAddress to) {
        try { socket.send(new DatagramPacket(b, b.length, to)); return true; }
        catch (IOException | RuntimeException e) { return false; } // no way there from this network
    }
    private void reading() {
        byte[] b = new byte[2048];
        while (!stopped) try {
            DatagramPacket p = new DatagramPacket(b, b.length);
            socket.receive(p);
            int n = p.getLength();
            if (n >= 20 && b[0] == 1 && b[1] == 1) seen(b, n);
            else if (n >= 39 && (b[0] & 0xff) == MARK) came(b, n, (InetSocketAddress) p.getSocketAddress());
        } catch (IOException e) {
            if (stopped || socket.isClosed()) return;
            try { Thread.sleep(20); } catch (InterruptedException x) { return; }
        } catch (RuntimeException e) { relay.log("direct: " + e); }
    }
    private void came(byte[] b, int n, InetSocketAddress at) {
        int from = b[1];
        Peer p = from < 1 || from > RelayLink.MOST || from == me ? null : peers[from];
        if (p == null) return;
        ByteBuffer d;
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, b, 2, 12));
            c.updateAAD(bound(from, me, p.run, run));
            d = ByteBuffer.wrap(c.doFinal(b, 14, n - 14));
        } catch (GeneralSecurityException e) { return; } // not from a player of this room
        if (!p.fresh(d.getLong())) return;
        int kind = d.get();
        byte[] what = new byte[d.remaining()];
        d.get(what);
        if (kind == DATA) relay.taken(from, what);
        else if (kind == PING && what.length == 8) {
            boolean known;
            synchronized (p.ways) { known = p.ways.contains(at); }
            if (!known) way(p, at); // its router gave it another door for us
            packet(from, p, at, PONG, what);
        } else if (kind == PONG && what.length == 8) {
            long now = System.nanoTime(), ns = now - ByteBuffer.wrap(what).getLong();
            if (ns < 0 || ns > 5000 * MS) return;
            int ms = (int) (ns / MS);
            InetSocketAddress on = p.on;
            if (at.equals(on)) { p.quality.answered(now - ns, now); p.trip = (p.trip + ms) / 2; p.heard = now; return; }
            if (on != null && ms >= p.trip * 0.7 - 2) return;
            p.trip = ms; p.heard = now; p.on = at;
            relay.log("direct: player " + from + (on == null ? " reached" : ", a shorter way") + ", " + ms + " ms there and back");
        }
    }

    // ---- as seen from outside (STUN, RFC 8489) ----
    private byte[] stunAsk(byte[] question) { return ByteBuffer.allocate(20).putShort((short) 1).putShort((short) 0).putInt(COOKIE).put(question).array(); }
    private void seen(byte[] b, int n) {
        InetSocketAddress o = answer(b, n, question);
        if (o != null) { if (outside == null) relay.log("direct: seen from outside"); port1 = o.getPort(); outside = o; }
        else if ((o = answer(b, n, second)) != null) port2 = o.getPort();
    }
    private static InetSocketAddress answer(byte[] b, int n, byte[] question) {
        if (n < 20 || b[0] != 1 || b[1] != 1) return null;
        ByteBuffer d = ByteBuffer.wrap(b, 0, n);
        d.getInt();
        byte[] q = new byte[12];
        if (d.getInt() != COOKIE) return null;
        d.get(q);
        if (!Arrays.equals(q, question)) return null;
        while (d.remaining() >= 4) {
            int kind = d.getShort() & 0xffff, size = d.getShort() & 0xffff, at = d.position();
            if (size > d.remaining()) return null;
            if (kind == 0x20 && size == 8 && d.get(at + 1) == 1) {
                int port = (d.getShort(at + 2) & 0xffff) ^ COOKIE >>> 16, ip = d.getInt(at + 4) ^ COOKIE;
                try {
                    return new InetSocketAddress(InetAddress.getByAddress(ByteBuffer.allocate(4).putInt(ip).array()), port);
                } catch (java.net.UnknownHostException e) { throw new AssertionError(e); }
            }
            d.position(Math.min(d.limit(), at + (size + 3 & ~3)));
        }
        return null;
    }
    @Override public void close() { stopped = true; socket.close(); }
}

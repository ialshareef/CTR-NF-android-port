package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Who may be in a Wi-Fi room: the join code of the moment, the players, and each one's own key.
 *
 *  The code (128 random bits, in the QR code) is good for joining only, for JOIN_MS or until the host makes a new one or
 *  closes the room. A join gives the player a key of its own, made from the code and the join; it never crosses the network.
 *  Everything later, the game's login too, is proved with that key. Plain Java; all methods hold the room's lock. */
final class LanRoom {
    static final int MAX = 8;
    static final long JOIN_MS = 10 * 60_000, GONE_MS = 120_000;
    static final String PHONE = "phone", PC = "pc";

    static final class Player {
        final String name, kind; final long account; final String key; // 64 hex digits
        boolean host, ready, playing, asked; // asked: a computer that waits for the host's yes
        String address = "";
        long seen;
        private final int[] trips = new int[5]; private int tripped, ping = -1; private double jitter = -1; private long pinged;
        Player(String name, String kind, String key) { this.name = name; this.kind = kind; this.key = key; account = LanWire.account(name); }
    }
    static final class Refused extends Exception { Refused(String why) { super(why); } }

    final String edition, build;
    private byte[] code;
    private long codeUntil;
    private boolean started, closed;
    static final int NO = 0, ASK = 1, ALWAYS = 2; // what a computer meets that wants to join
    private int computers;
    private final Map<String, Player> players = new LinkedHashMap<>();
    private final Set<String> used = new HashSet<>();
    private final java.util.function.LongSupplier clock;
    private Runnable changed = () -> { };

    LanRoom(String hostName, String edition, String build, java.util.function.LongSupplier clock) {
        this.edition = edition; this.build = build; this.clock = clock;
        newCode();
        Player h = new Player(hostName, PHONE, LanWire.hex(LanWire.random(32)));
        h.host = true; h.ready = true; h.seen = clock.getAsLong();
        players.put(id(hostName), h);
    }
    void whenChanged(Runnable r) { changed = r; }
    private static String id(String name) { return name.toLowerCase(Locale.ROOT); }

    private boolean everyone;
    /** A public room: its code does not run out, and one may join at any time, also while others race. */
    synchronized void everyone() { everyone = true; }
    synchronized boolean forEveryone() { return everyone; }
    synchronized String newCode() { code = LanWire.random(16); codeUntil = clock.getAsLong() + JOIN_MS; return LanWire.hex(code); }
    synchronized String code() { return LanWire.hex(code); }
    synchronized long codeLeft() { return closed ? 0 : Math.max(0, codeUntil - clock.getAsLong()); }
    synchronized byte[] codeKey() throws Refused {
        if (closed) throw new Refused("closed");
        if (!everyone && clock.getAsLong() >= codeUntil) throw new Refused("expired");
        return code.clone();
    }
    /** true once for each word of a proof: the same request sent again by someone who listened is refused. */
    synchronized boolean fresh(String nonce) {
        if (nonce == null || !nonce.matches("[0-9a-f]{16,64}") || used.size() > 200_000) return false;
        return used.add(nonce);
    }

    /** The name the game goes online with: 3 to 16 letters, digits, _ or -. */
    static String gameName(String typed) {
        String n = typed.trim().replace(' ', '_').replaceAll("[^A-Za-z0-9_-]", "");
        if (n.length() > 16) n = n.substring(0, 16);
        while (n.length() < 3) n += "_";
        return n;
    }
    private String free(String name) {
        if (!players.containsKey(id(name))) return name;
        for (int i = 2; ; ++i) {
            String end = "_" + i, n = name.substring(0, Math.min(name.length(), 16 - end.length())) + end;
            if (!players.containsKey(id(n))) return n;
        }
    }
    static String key(byte[] code, String nonce, String name) { return LanWire.proof(code, "player", nonce, name); }

    /** A phone that showed the code. The name may get a number so that no two are the same. */
    synchronized Player join(String wanted, String edition, String build, String nonce, String address) throws Refused {
        byte[] k = codeKey();
        if (!this.edition.equals(edition)) throw new Refused("edition");
        if (!this.build.equals(build)) throw new Refused("version");
        if (started && !everyone) throw new Refused("started");
        sweep();
        if (players.size() >= MAX) throw new Refused("full");
        String name = free(gameName(wanted));
        Player p = new Player(name, PHONE, key(k, nonce, name));
        p.address = address; p.seen = clock.getAsLong();
        players.put(id(name), p);
        changed.run();
        return p;
    }
    /** A computer asks with its own key, as OCTR registers a nickname; the host has to say yes on the phone. */
    synchronized Player ask(String name, String key, String address) throws Refused {
        if (closed) throw new Refused("closed");
        if (computers == NO) throw new Refused("computers");
        if (!name.matches("[A-Za-z0-9_-]{3,16}") || !key.matches("[0-9a-f]{64}")) throw new Refused("name");
        Player had = players.get(id(name));
        if (had != null) { if (had.kind.equals(PC) && LanWire.same(had.key, key)) return had; throw new Refused("taken"); }
        if (players.size() >= MAX) throw new Refused("full");
        Player p = new Player(name, PC, key);
        p.asked = computers != ALWAYS; p.ready = !p.asked; p.address = address; p.seen = clock.getAsLong();
        players.put(id(name), p);
        changed.run();
        return p;
    }
    /** The first computer that waits for the host's answer, else null. */
    synchronized String waiting() { if (!closed) for (Player p : players.values()) if (p.asked) return p.name; return null; }
    synchronized void answer(String name, boolean yes) {
        Player p = players.get(id(name));
        if (p == null || !p.asked) return;
        if (yes) { p.asked = false; p.ready = true; } else players.remove(id(name));
        changed.run();
    }
    /** ALWAYS also lets those in who are waiting for an answer. */
    synchronized void computers(int how) {
        computers = how;
        boolean in = false;
        if (how == ALWAYS) for (Player p : players.values()) if (p.asked) { p.asked = false; p.ready = in = true; }
        if (in) changed.run();
    }
    synchronized int computers() { return computers; }

    /** The player with this name if it may play now, else null. */
    synchronized Player get(String name) { Player p = name == null ? null : players.get(id(name)); return p == null || p.asked || closed ? null : p; }
    synchronized Player known(String name) { return name == null ? null : players.get(id(name)); }
    synchronized Player host() { for (Player p : players.values()) if (p.host) return p; throw new IllegalStateException(); }
    synchronized boolean address(String ip) { if (closed) return false; for (Player p : players.values()) if (!p.asked && p.address.equals(ip)) return true; return false; }
    synchronized void seen(Player p, String address) { p.seen = clock.getAsLong(); if (address != null && !address.equals(p.address)) { p.address = address; changed.run(); } }
    synchronized void ready(Player p, boolean on) { if (p.ready != on) { p.ready = on; changed.run(); } }
    synchronized void playing(Player p, boolean on) { if (p.playing != on) { p.playing = on; changed.run(); } }
    synchronized void leave(String name) { Player p = players.get(id(name)); if (p != null && !p.host) { players.remove(id(name)); changed.run(); } }
    /** Players that have said nothing for two minutes, and are not in the game, are out. */
    synchronized void sweep() {
        long now = clock.getAsLong();
        if (players.values().removeIf(p -> !p.host && !p.playing && now - p.seen > GONE_MS)) changed.run();
    }
    /** How long the host's answer took to this player and the word that it arrived back, in ms. */
    synchronized void trip(Player p, int ms) {
        if (p.tripped > 0) { double d = Math.abs(ms - p.trips[(p.tripped - 1) % 5]); p.jitter = p.jitter < 0 ? d : p.jitter + (d - p.jitter) / 6; }
        p.trips[p.tripped++ % 5] = ms;
        int[] some = java.util.Arrays.copyOf(p.trips, Math.min(p.tripped, 5));
        java.util.Arrays.sort(some);
        p.ping = some[some.length / 2]; // one slow answer is the program's, not the way's
        p.pinged = clock.getAsLong();
    }
    /** Everyone's way to the host, and the place in an internet room (the last number of 127.77.0.x). For all to see. */
    synchronized List<Quality.Way> ways() {
        List<Quality.Way> all = new ArrayList<>();
        for (Player p : players.values()) if (!p.asked) {
            Quality.Way w = new Quality.Way(p.name, p.host ? 1 : p.address.matches("127\\.77\\.0\\.[2-8]") ? p.address.charAt(9) - '0' : 0);
            w.playing = p.playing;
            if (p.tripped > 0 && clock.getAsLong() - p.pinged < 15_000) { w.ping = p.ping; w.jitter = p.tripped < 3 ? -1 : (int) Math.round(p.jitter); }
            all.add(w);
        }
        return all;
    }
    /** json() and the ways, for the room's players. */
    synchronized String jsonWithWays() {
        StringBuilder b = new StringBuilder(json());
        b.setLength(b.length() - 1);
        b.append(",\"ways\":[");
        String comma = "";
        for (Quality.Way w : ways()) { b.append(comma).append("{\"name\":").append(LanWire.json(w.name)).append(",\"at\":").append(w.at).append(",\"ping\":").append(w.ping).append(",\"jitter\":").append(w.jitter).append(",\"playing\":").append(w.playing).append('}'); comma = ","; }
        return b.append("]}").toString();
    }
    synchronized void start(boolean on) { started = on; changed.run(); }
    synchronized boolean started() { return started; }
    synchronized void close() { closed = true; changed.run(); }
    synchronized boolean closed() { return closed; }
    synchronized List<Player> players() { return new ArrayList<>(players.values()); }
    synchronized String names() {
        List<String> n = new ArrayList<>();
        for (Player p : players.values()) if (!p.asked) n.add(p.name);
        return String.join(",", n);
    }
    /** What every player's screen shows. */
    synchronized String json() {
        StringBuilder b = new StringBuilder("{\"state\":\"" + (closed ? "closed" : started ? "started" : "open") + "\",\"players\":[");
        String comma = "";
        for (Player p : players.values()) {
            if (p.asked) continue;
            b.append(comma).append("{\"name\":").append(LanWire.json(p.name)).append(",\"kind\":\"").append(p.kind).append("\",\"host\":").append(p.host)
                .append(",\"ready\":").append(p.ready).append(",\"playing\":").append(p.playing).append('}');
            comma = ",";
        }
        return b.append("]}").toString();
    }
}

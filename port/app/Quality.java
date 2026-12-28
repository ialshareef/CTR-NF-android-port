package dev.ctrnf.testapp;

/** How steady the way to one player is, from the questions sent there and their answers: how much the time changes from one
 *  answer to the next (jitter), and how many of the last 20 seconds' questions were never answered (loss). Plain Java. */
final class Quality {
    private static final int KEEP = 64;
    private static final long WINDOW = 20_000_000_000L;
    private final long[] asked = new long[KEEP]; // the time of asking is also the question's name
    private final boolean[] back = new boolean[KEEP];
    private final long patience;
    private int next;
    private double jitter = -1;
    private long last = -1;

    /** patience: ns after which an answer counts as lost. */
    Quality(long patience) { this.patience = patience; }

    synchronized void asked(long at) { asked[next] = at; back[next] = false; next = (next + 1) % KEEP; }
    synchronized void answered(long at, long now) {
        for (int i = 0; i < KEEP; i++) if (asked[i] == at && at != 0) {
            if (back[i]) return;
            back[i] = true;
            long trip = now - at;
            if (last >= 0) { double d = Math.abs(trip - last) / 1e6; jitter = jitter < 0 ? d : jitter + (d - jitter) / 6; }
            last = trip;
            return;
        }
    }
    synchronized void clear() { java.util.Arrays.fill(asked, 0); jitter = last = -1; }
    /** ms, -1: not known yet. */
    synchronized int jitter() { return jitter < 0 ? -1 : (int) Math.round(jitter); }
    /** Percent, -1: not known yet. */
    synchronized int loss(long now) {
        int all = 0, lost = 0;
        for (int i = 0; i < KEEP; i++) {
            long age = now - asked[i];
            if (asked[i] == 0 || age > WINDOW || !back[i] && age < patience) continue;
            all++;
            if (!back[i]) lost++;
        }
        return all < 5 ? -1 : lost * 100 / all;
    }

    /** 1 to 4 bars; -1: not known yet. */
    static int bars(int ping, int jitter, int loss) {
        if (ping < 0) return -1;
        int b = ping < 80 ? 4 : ping < 150 ? 3 : ping < 250 ? 2 : 1;
        if (jitter >= 60 || loss >= 12) b -= 2; else if (jitter >= 30 || loss >= 6) b--;
        return Math.max(1, b);
    }
    /** One other player's connection. */
    static final class Way {
        String name; final int at; int ping = -1, jitter = -1, loss = -1; boolean near, playing;
        Way(String name, int at) { this.name = name; this.at = at; }
        int bars() { return Quality.bars(ping, jitter, loss); }
        /** The ping, and what else is wrong with it. */
        String text() { return (ping < 0 ? "…" : ping + "ms") + (jitter >= 30 ? " JITTER " + jitter : "") + (loss >= 6 ? " LOSS " + loss + "%" : ""); }
    }
    /** The connection of a room as the player feels it: of all players the worst value. -1: not known. */
    static final class Health {
        int ping = -1, jitter = -1, loss = -1, players, near;
        boolean connected;
        /** On one Wi-Fi there is no other way than the direct one, and nothing is counted that got lost. */
        boolean wifi;
        /** Each of the other players by itself. */
        final java.util.List<Way> ways = new java.util.ArrayList<>();
        /** 0 to 4 bars; -1: nothing to show (nobody else is here yet). */
        int bars() {
            if (lost()) return 0;
            return Quality.bars(ping, jitter, loss);
        }
        /** A room on one Wi-Fi. The host measures; a guest's line to the host is what the host measured of that guest, and of the
         *  other guests it sees how they reach the host. */
        static Health wifi(java.util.List<Way> all, String me, boolean host, boolean connected) {
            Health h = new Health();
            h.wifi = true;
            h.connected = connected;
            Way mine = null;
            for (Way w : all) if (w.name.equals(me)) mine = w;
            for (Way w : all) if (w != mine) {
                Way of = !host && w.at == 1 && mine != null ? mine : w, v = new Way(w.name, w.at);
                v.ping = of.ping; v.jitter = of.jitter; v.near = true; v.playing = w.playing;
                h.ways.add(v);
                h.players++;
                if (host || of == mine) { h.ping = Math.max(h.ping, v.ping); h.jitter = Math.max(h.jitter, v.jitter); }
            }
            h.near = connected ? h.players : 0;
            return h;
        }
        /** The players' names by their place in the internet room; who has none yet stands as "Player 3". */
        Health named(java.util.List<Way> room) {
            for (Way w : ways) for (Way x : room) if (x.at == w.at) { w.name = x.name; w.playing = x.playing; }
            return this;
        }
        /** The players, the best connection first, those not known yet last. */
        java.util.List<Way> sorted() {
            java.util.List<Way> all = new java.util.ArrayList<>(ways);
            all.sort((a, b) -> a.ping < 0 || b.ping < 0 ? Integer.compare(b.ping < 0 ? 0 : 1, a.ping < 0 ? 0 : 1) : Integer.compare(a.ping, b.ping));
            return all;
        }
        boolean lost() { return !connected && near == 0; }
    }

    /** The list of players stands over the game only for some seconds, when somebody has come into the game. */
    static final class Came {
        static final long SHOW = 8_000_000_000L;
        private final java.util.Set<String> in = new java.util.HashSet<>();
        private long until;
        private boolean any;
        boolean look(Health h, long now) {
            java.util.Set<String> here = new java.util.HashSet<>();
            if (h != null) for (Way w : h.ways) if (w.playing) here.add(w.name);
            for (String s : here) if (!in.contains(s)) { until = now + SHOW; any = true; }
            in.clear(); in.addAll(here);
            return any && !here.isEmpty() && now - until < 0;
        }
    }

    /** What is wrong, in one word or two. A sign once shown stays for some seconds, so that it can be read. */
    static final class Trouble {
        static final int NONE = 0, PING = 1, JITTER = 2, LOSS = 3, GONE = 4;
        private static final long HOLD = 5_000_000_000L;
        int kind = NONE;
        boolean bad; // red instead of orange
        int value;
        /** Whose connection it is, where there are several others; "": nobody's in particular. */
        String who = "";
        private long seen;
        private static int rank(int kind, boolean bad) { return kind == NONE ? 0 : kind + (bad ? 10 : 0); }
        void look(Health h, long now) {
            int k = NONE, v = 0;
            boolean b = false;
            if (h != null) {
                if (h.lost()) { k = GONE; b = true; }
                else {
                    int[][] all = {{LOSS, h.loss, 6, 12}, {JITTER, h.jitter, 30, 60}, {PING, h.ping, 250, 400}};
                    for (int[] x : all) if (x[1] >= x[2] && rank(x[0], x[1] >= x[3]) > rank(k, b)) { k = x[0]; v = x[1]; b = x[1] >= x[3]; }
                }
            }
            if (h != null && k == NONE && kind != NONE && kind != GONE && now - seen < HOLD) return;
            if (k != NONE) seen = now;
            kind = k; bad = b; value = v; who = "";
            if (h != null && h.ways.size() > 1) for (Way w : h.ways) if (v > 0 && v == (k == PING ? w.ping : k == JITTER ? w.jitter : k == LOSS ? w.loss : -1)) who = w.name;
        }
    }
}

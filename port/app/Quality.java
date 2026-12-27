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

    /** The connection of a room as the player feels it: of all players the worst value. -1: not known. */
    static final class Health {
        int ping = -1, jitter = -1, loss = -1, players, near;
        boolean connected;
        /** 0 to 4 bars; -1: nothing to show (nobody else is here yet). */
        int bars() {
            if (lost()) return 0;
            if (ping < 0) return -1;
            int b = ping < 80 ? 4 : ping < 150 ? 3 : ping < 250 ? 2 : 1;
            if (jitter >= 60 || loss >= 12) b -= 2; else if (jitter >= 30 || loss >= 6) b--;
            return Math.max(1, b);
        }
        boolean lost() { return !connected && near == 0; }
    }

    /** What is wrong, in one word or two. A sign once shown stays for some seconds, so that it can be read. */
    static final class Trouble {
        static final int NONE = 0, PING = 1, JITTER = 2, LOSS = 3, GONE = 4;
        private static final long HOLD = 5_000_000_000L;
        int kind = NONE;
        boolean bad; // red instead of orange
        int value;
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
            kind = k; bad = b; value = v;
        }
    }
}

package dev.ctrnf.testapp;

import java.util.Properties;

/** Jitter, loss, the signal bars and the warning (Quality), and the player's choice of readings (Readings). Run: tests/launcher/run.sh */
public class QualityTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final long MS = 1_000_000L, S = 1000 * MS;

    static Quality.Health health(int ping, int jitter, int loss) {
        Quality.Health h = new Quality.Health();
        h.ping = ping; h.jitter = jitter; h.loss = loss; h.connected = true; h.players = 1;
        return h;
    }
    public static void main(String[] args) {
        Quality q = new Quality(S);
        long t = 5 * S;
        check(q.jitter() == -1 && q.loss(t) == -1, "nothing asked: nothing known");
        for (int i = 0; i < 20; i++, t += S / 2) { q.asked(t); q.answered(t, t + 40 * MS); }
        check(q.jitter() == 0 && q.loss(t) == 0, "always 40 ms: no jitter, no loss: " + q.jitter() + " " + q.loss(t));
        for (int i = 0; i < 40; i++, t += S / 2) { q.asked(t); q.answered(t, t + (i % 2 == 0 ? 40 : 100) * MS); }
        check(Math.abs(q.jitter() - 60) <= 2, "40 and 100 ms in turn: 60 ms of jitter: " + q.jitter());
        for (int i = 0; i < 40; i++, t += S / 2) { q.asked(t); if (i % 4 != 0) { q.answered(t, t + 50 * MS); q.answered(t, t + 900 * MS); } }
        check(Math.abs(q.loss(t) - 25) <= 2 && q.jitter() < 5, "every fourth lost; an answer that comes twice counts once: " + q.loss(t) + " " + q.jitter());
        int before = q.loss(t);
        q.asked(t); q.answered(t - 7, t);
        check(Math.abs(q.loss(t + 500 * MS) - before) <= 3, "one still on its way is not lost; an unknown answer is ignored");
        check(q.loss(t + 30 * S) == -1, "old questions are forgotten");
        q.clear();
        check(q.jitter() == -1 && q.loss(t) == -1, "cleared");
        Quality few = new Quality(S);
        for (int i = 1; i <= 4; i++) few.asked(i * S);
        check(few.loss(10 * S) == -1, "four questions say nothing yet");

        int[][] bars = {{20, 1, 0, 4}, {100, 5, 0, 3}, {200, 5, 0, 2}, {500, 5, 0, 1}, {20, 35, 0, 3}, {20, 70, 0, 2}, {20, 1, 7, 3}, {20, 1, 50, 2}, {300, 80, 50, 1}, {20, -1, -1, 4}, {-1, -1, -1, -1}};
        for (int[] b : bars) check(health(b[0], b[1], b[2]).bars() == b[3], "bars at " + b[0] + " ms, jitter " + b[1] + ", loss " + b[2] + ": " + health(b[0], b[1], b[2]).bars());
        Quality.Health off = health(-1, -1, -1); off.connected = false;
        check(off.bars() == 0 && off.lost(), "no line: no bars");
        off.near = 1; off.ping = 30;
        check(!off.lost() && off.bars() == 4, "the relay is gone, but the direct way works");

        Quality.Trouble w = new Quality.Trouble();
        w.look(health(60, 5, 0), t); check(w.kind == Quality.Trouble.NONE, "a good connection: no warning");
        w.look(health(60, 35, 0), t); check(w.kind == Quality.Trouble.JITTER && !w.bad, "jitter");
        w.look(health(60, 35, 8), t); check(w.kind == Quality.Trouble.LOSS && !w.bad, "loss is said before jitter");
        w.look(health(450, 35, 8), t); check(w.kind == Quality.Trouble.PING && w.bad, "what is bad is said before what is only poor");
        w.look(health(60, 5, 0), t + 2 * S); check(w.kind == Quality.Trouble.PING, "it stays for some seconds");
        w.look(health(60, 5, 0), t + 6 * S); check(w.kind == Quality.Trouble.NONE, "and then goes");
        Quality.Health gone = health(-1, -1, -1); gone.connected = false;
        w.look(gone, t); check(w.kind == Quality.Trouble.GONE && w.bad, "no connection");
        w.look(health(60, -1, -1), t + S); check(w.kind == Quality.Trouble.NONE, "that one goes at once when the line is back");
        w.look(health(60, 35, 0), t); w.look(null, t); check(w.kind == Quality.Trouble.NONE, "the room is over: nothing stays");
        w.look(health(-1, -1, -1), t); check(w.kind == Quality.Trouble.NONE, "alone in the room: nothing is wrong");

        java.util.List<Quality.Way> all = new java.util.ArrayList<>();
        int[][] ways = {{1, -1, -1}, {0, 12, 2}, {0, 300, 40}};
        String[] who = {"Host", "Ann", "Ben"};
        for (int i = 0; i < 3; i++) { Quality.Way v = new Quality.Way(who[i], ways[i][0]); v.ping = ways[i][1]; v.jitter = ways[i][2]; all.add(v); }
        Quality.Health host = Quality.Health.wifi(all, "Host", true, true), ann = Quality.Health.wifi(all, "Ann", false, true);
        check(host.players == 2 && host.ping == 300 && host.ways.get(0).name.equals("Ann") && host.ways.get(0).ping == 12 && host.ways.get(1).bars() == 1, "the host sees each guest's own ping");
        check(ann.ways.get(0).name.equals("Host") && ann.ways.get(0).ping == 12 && ann.ways.get(1).ping == 300 && ann.ping == 12, "a guest sees its own way to the host, and how the other reaches it");
        check(host.ways.get(1).text().equals("300ms JITTER 40") && ann.ways.get(0).text().equals("12ms"), "in words, what is wrong is added");
        Quality.Trouble whose = new Quality.Trouble(); whose.look(host, t); check(whose.kind == Quality.Trouble.JITTER || whose.kind == Quality.Trouble.PING, "Ben's line is poor"); check(whose.who.equals("Ben"), "and the warning names Ben: " + whose.who);
        check(Quality.Health.wifi(all, "Ann", false, false).lost(), "the Wi-Fi gone: no connection");
        java.util.List<Quality.Way> named = new java.util.ArrayList<>(); named.add(new Quality.Way("Cat", 3)); named.get(0).playing = true;
        Quality.Health far = health(90, 5, 0); far.ways.add(new Quality.Way("Player 2", 2)); far.ways.add(new Quality.Way("Player 3", 3)); far.named(named);
        check(far.ways.get(0).name.equals("Player 2") && far.ways.get(1).name.equals("Cat") && far.ways.get(1).playing && !far.ways.get(0).playing, "names by their place in an internet room");

        Quality.Way unknown = new Quality.Way("Dan", 0); host.ways.add(0, unknown); java.util.Collections.swap(host.ways, 1, 2);
        check(host.sorted().get(0).name.equals("Ann") && host.sorted().get(1).name.equals("Ben") && host.sorted().get(2) == unknown, "the list: the best first, the unknown last");
        Quality.Came came = new Quality.Came();
        check(!came.look(null, t) && !came.look(host, t), "nobody in the game yet: no list over it");
        host.ways.get(0).playing = true;
        check(came.look(host, t) && came.look(host, t + 7 * S) && !came.look(host, t + 9 * S), "one comes in: some seconds, then it goes");
        host.ways.get(1).playing = true;
        check(came.look(host, t + 60 * S) && !came.look(host, t + 69 * S), "the next one: again");
        host.ways.get(1).playing = false; check(!came.look(host, t + 70 * S), "one leaves: nothing");
        host.ways.get(1).playing = true; check(came.look(host, t + 80 * S), "and comes back: again");

        Properties p = new Properties();
        check(Readings.chosen(p).equals(new java.util.HashSet<>(java.util.Arrays.asList("fps", "use", "clock", "cpu", "gpu", "ping", "trouble", "people"))) && Readings.count() == 16,
            "never chosen: the speed, the CPU's and GPU's use, clock and temperature, and in rooms the ping, the warning and who joined: " + Readings.chosen(p));
        p.setProperty(Readings.setting("ram"), "1"); check(Readings.chosen(p).contains("ram"), "one turned on");
        p.setProperty(Readings.setting("ping"), "0"); p.setProperty(Readings.setting("cpu"), "0"); p.setProperty(Readings.setting("fps"), "1");
        check(!Readings.chosen(p).contains("ping") && !Readings.chosen(p).contains("cpu") && Readings.chosen(p).contains("fps") && Readings.chosen(p).size() == 7, "two turned off");
        java.util.Set<String> names = new java.util.HashSet<>();
        for (String[] g : Readings.GROUPS) for (String k : g) names.add(Readings.name(k));
        check(names.size() == 16, "each has a name of its own");
        System.out.println("QualityTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

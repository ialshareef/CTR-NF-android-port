package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;

/** The FPS chip at the top of the game screen: its number, its colour, and N/A while paused. Run: tests/launcher/run.sh */
public class IndicatorsTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static void shows(Indicators.Gauge g, float fps, boolean paused, String value, int color, String what) {
        Indicators.speed(g, fps, paused);
        check(g.value.equals(value) && g.color() == color, what + ": " + g.value + " " + Integer.toHexString(g.color()));
    }
    public static void main(String[] args) throws Exception {
        Indicators.Gauge g = new Indicators.Gauge("fps");
        g.hyst = 1.5;
        shows(g, -1, false, "…", Indicators.NA_COLOR, "nothing reported yet");
        shows(g, 30, false, "30", Indicators.GREEN, "full speed");
        shows(g, 30, true, "N/A", Indicators.NA_COLOR, "paused, although an old speed is still there");
        shows(g, -1, true, "N/A", Indicators.NA_COLOR, "paused, the old speed cleared");
        shows(g, Float.NaN, false, "…", Indicators.NA_COLOR, "an unreadable speed");
        shows(g, -1, false, "…", Indicators.NA_COLOR, "continued, no new speed yet");
        shows(g, 30, false, "30", Indicators.GREEN, "continued, back to full speed");
        shows(g, 0, false, "0", Indicators.RED, "running with no frames is a real 0, not N/A");
        shows(new Indicators.Gauge("fps"), 28, false, "28", Indicators.WHITE, "a little under the target");
        shows(new Indicators.Gauge("fps"), 22, false, "22", Indicators.ORANGE, "well under the target");
        shows(new Indicators.Gauge("fps"), 60, false, "60", Indicators.GREEN, "60 FPS option");
        for (int[] x : new int[][] {{45, Indicators.GREEN}, {44, Indicators.WHITE}, {38, Indicators.ORANGE}, {28, Indicators.RED}}) {
            Indicators.Gauge g45 = new Indicators.Gauge("fps");
            Indicators.speed(g45, x[0], false, 45);
            check(g45.color() == x[1] && g45.limits.contains("45"), "45 FPS option at " + x[0] + ": " + Integer.toHexString(g45.color()) + " " + g45.limits);
        }
        Indicators.Gauge p = new Indicators.Gauge("ping");
        p.up = new double[] {150, 250, 400}; p.hyst = 15;
        for (int[] x : new int[][] {{-1, Indicators.NA_COLOR}, {90, Indicators.GREEN}, {240, Indicators.WHITE}, {260, Indicators.ORANGE}, {240, Indicators.ORANGE}, {500, Indicators.RED}, {-1, Indicators.NA_COLOR}, {90, Indicators.GREEN}}) {
            Indicators.ping(p, x[0]);
            check(p.color() == x[1] && p.value.equals(x[0] < 0 ? "…" : x[0] + "ms"), "ping " + x[0] + ": " + p.value + " " + Integer.toHexString(p.color()));
        }
        check(Indicators.part(50, 100) == .5f && Indicators.part(130, 95) == 1 && Indicators.part(-5, 95) == 0 && Indicators.part(5, 0) == 0, "a line's bar: full at its red limit, never beyond");
        check(Indicators.ticks("812 (my (game) x) S 1 2 3 4 5 6 7 8 9 10 1500 250 0 0 20 0") == 1750 && Indicators.ticks("812 (x) S 1") == -1 && Indicators.ticks(null) == -1, "a process's time, also with brackets in its name");
        check(Indicators.busy(" 990 1000") == 99 && Indicators.busy("0 0") == 0 && Indicators.busy("5 4") == 100 && Indicators.busy("x") == -1 && Indicators.busy(null) == -1, "how busy the GPU is");
        float[] first = Indicators.Card.at(""), kept = Indicators.Card.at("0.5000,0.2500");
        check(kept[0] == .5f && kept[1] == .25f, "the card's place is kept");
        for (String bad : new String[] {"x", "0.5", "2,0", "0.1,-1", "0.1,0.1,0.1", "NaN,0"}) check(java.util.Arrays.equals(Indicators.Card.at(bad), first), "no place that is not on the screen: " + bad);
        // The rest needs Android: that a pause clears the old speed and tells the chip at once is read from the source.
        String app = System.getProperty("ctrnf.app"), game = Files.readString(new File(app, "Game.java").toPath()), main = Files.readString(new File(app, "MainActivity.java").toPath());
        String pause = game.substring(game.indexOf("void pause(boolean on"), game.indexOf("void kill()"));
        check(pause.indexOf("stopped = on") > 0 && pause.indexOf("fps = -1") > pause.indexOf("stopped = on"), "a pause clears the old speed");
        check(!Indicators.countable(true, false, false), "starting up: the black frames before the game's first picture are not counted (58 FPS on the phone, 2026-12-22)");
        check(Indicators.countable(true, false, true), "the game draws: every frame counts, fast or slow");
        check(!Indicators.countable(true, true, true) && !Indicators.countable(false, false, true), "paused or ended: not counted");
        String line = game.substring(game.indexOf("startsWith(\"Frame stats"), game.indexOf("ended with code"));
        check(line.indexOf("drawing = true") > 0 && line.indexOf("drawing = true") < line.indexOf("if (spansPause)"), "the game's first line starts it, also one that holds a pause");
        String apply = main.substring(main.indexOf("private void apply()"), main.indexOf("protected void onResume()"));
        check(apply.indexOf("indicators.paused()") > apply.indexOf("Game.current.pause("), "the chip is told right after the pause");
        System.out.println("IndicatorsTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

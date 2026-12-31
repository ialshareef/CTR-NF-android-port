package dev.ctrnf.testapp;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.TreeMap;
import java.util.TreeSet;

/** Sticky Hold and ordinary touches along the way a touch really takes: touch events into the app's own pad view (Controls.onTouchEvent) and
 *  game screen (MainActivity), and out of them the pad file, read here by the loader's rules (read_inject in
 *  runtime_pad.c): that file is all the game knows of the touch controls. Whether there is a race is told as the loader
 *  tells it, by its own lines (Game.line); that side itself is tests/race-state. Android itself is stood in for by the small
 *  classes beside this file, so what a phone does with fingers and windows is still to be tried on one.
 *  Run: tests/launcher/run.sh */
public class TouchPathTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static void same(Object got, Object want, String what) { check(got.equals(want), what + ": " + got + ", expected " + want); }
    static final int CROSS = 0, SQUARE = 2, L2 = 4, R1 = 7, DOWN = 9, OPTIONS = 13;

    static File pad;
    static Controls c;
    /** The fingers on the screen: id -> place. */
    static final TreeMap<Integer, float[]> fingers = new TreeMap<>();
    /** What the game saw change, in order: "+cross" pressed, "-cross" released. */
    static final List<String> seen = new ArrayList<>();
    static TreeSet<String> pressed = new TreeSet<>();
    static int writes;
    /** What the loader itself sees: a held button counts only then, and one held when it stops is gone until the file says it anew. */
    static boolean race;
    static final TreeSet<String> dropped = new TreeSet<>();
    static Object fileKey;

    /** One look of the game at the pad file, after every event. */
    static void look() throws Exception {
        if (!pad.isFile()) return;
        Object key = Files.readAttributes(pad.toPath(), "unix:ino,ctime").toString();
        if (!key.equals(fileKey)) { ++writes; fileKey = key; }
        String text = new String(Files.readAllBytes(pad.toPath()), "US-ASCII");
        List<String> names = Arrays.asList(Controls.NAMES).subList(0, 16);
        TreeSet<String> now = new TreeSet<>(), hold = new TreeSet<>();
        for (String t : text.trim().split("\\s+")) {
            if (names.contains(t)) check(now.add(t), "a button is named once in the pad file: " + text.trim());
            else if (t.startsWith("hold=") && names.contains(t.substring(5))) check(hold.add(t.substring(5)), "a held button is named once: " + text.trim());
            else check(t.matches("(lx|ly|rx|ry|l2|r2|tilt)=\\d+"), "a word the game knows: " + t);
        }
        check(!hold.contains("options"), "OPTIONS is never held");
        dropped.retainAll(hold);
        if (race) { for (String b : hold) if (!dropped.contains(b)) now.add(b); } else dropped.addAll(hold);
        for (String b : now) if (!pressed.contains(b)) seen.add("+" + b);
        for (String b : pressed) if (!now.contains(b)) seen.add("-" + b);
        pressed = now;
    }
    static String log() { String s = String.join(" ", seen); seen.clear(); return s; }
    static String now() { return String.join(" ", pressed); }

    /** Sends the event to the pad view, or to the game screen when there is one, and looks at the file. */
    static MainActivity screen;
    static void send(int action, int finger) throws Exception {
        int n = fingers.size(), k = 0, index = 0;
        int[] id = new int[n];
        float[] x = new float[n], y = new float[n];
        for (Map.Entry<Integer, float[]> f : fingers.entrySet()) { id[k] = f.getKey(); x[k] = f.getValue()[0]; y[k] = f.getValue()[1]; if (f.getKey() == finger) index = k; ++k; }
        MotionEvent e = new MotionEvent(action, index, id, x, y);
        if (screen != null) screen.dispatchTouchEvent(e); else c.dispatchTouchEvent(e);
        look();
    }
    static void down(int finger, float x, float y) throws Exception { fingers.put(finger, new float[] {x, y}); send(fingers.size() == 1 ? MotionEvent.DOWN : MotionEvent.POINTER_DOWN, finger); }
    static void down(int finger, int control) throws Exception { down(finger, c.px(control), c.py(control)); }
    static void move(int finger, float x, float y) throws Exception { fingers.put(finger, new float[] {x, y}); send(MotionEvent.MOVE, finger); }
    static void up(int finger) throws Exception { send(fingers.size() == 1 ? MotionEvent.UP : MotionEvent.POINTER_UP, finger); fingers.remove(finger); }
    static void tap(int finger, int control) throws Exception { down(finger, control); up(finger); }

    /** The loader sees that a race goes on, or not; the app hears it, at once or later (tell). */
    static void sees(boolean now) throws Exception { race = now; look(); }
    static void race(boolean now) throws Exception { sees(now); c.racing(now); look(); }
    static void turn() throws Exception { tap(0, Controls.SWITCH); }
    static boolean drawn(String text) { Canvas k = new Canvas(); c.draw(k); return k.texts.contains(text); }
    static boolean file(String word) throws Exception { return Arrays.asList(new String(Files.readAllBytes(pad.toPath()), "US-ASCII").trim().split("\\s+")).contains(word); }

    /** Every button chosen for Sticky Hold: what most of these tests are about. chosen(): what a choice of some changes. */
    static Controls.Layout all(Controls.Layout l) { for (int i = 0; i < 16; ++i) l.sticky[i] = i != OPTIONS; return l; }
    static File dir() { File d = Controls.layoutDir(new Context()); return d; }
    /** A new game screen, not in a race. */
    static void menu() throws Exception {
        Controls.save(dir(), "default", all(new Controls.Layout()));
        fingers.clear(); pressed.clear(); dropped.clear(); seen.clear(); fileKey = null; screen = null; race = false;
        View.later.clear();
        pad.delete();
        c = new Controls(new Context(), pad);
        c.size(2480, 1116);
        c.release();
        look();
        writes = 0;
    }
    /** In a race, Sticky Hold off; and on. */
    static void off() throws Exception { menu(); race(true); }
    static void on() throws Exception { off(); turn(); same(log(), "", "the switch sends nothing"); writes = 0; }

    /** The quick panel's swipe over a button at the right edge: the button is let go of and the panel opens once; a finger that holds
     *  the button, one that lands further in and one on a stick open nothing; the other finger goes on. */
    static void swipeOverButton() throws Exception {
        for (int b : new int[] {R1, SQUARE}) for (boolean sticky : new boolean[] {false, true}) {
            if (sticky) on(); else off();
            int[] opened = {0};
            c.onSwipe(44, new EdgeSwipe(124, 248), () -> ++opened[0]);
            // its place is moved to the edge
            Properties p = c.layout.toProperties();
            p.setProperty(Controls.NAMES[b], "-0.08,0.5,1.0,1.0,0");
            c.layout = Controls.Layout.from(p, c.layout);
            String name = Controls.NAMES[b], where = name + (sticky ? ", Sticky Hold on" : "");
            float y = c.py(b);
            check(c.hits(2470, y), "the button covers the edge, " + where);
            MotionEvent.clock = 1000; down(1, L2); String other = now(); log();
            down(0, 2470, y); check(pressed.contains(name), "pressed as always, " + where);
            MotionEvent.clock = 1080; move(0, 2400, y); same(opened[0], 0, "not far enough yet, " + where);
            MotionEvent.clock = 1160; move(0, 2300, y + 20); same(opened[0], 1, "a quick swipe opens the panel, " + where);
            same(now(), other, "and lets go of the button only, " + where);
            move(0, 2100, y); same(opened[0], 1, "once, " + where); same(now(), other, "it presses nothing more, " + where);
            up(0); same(now(), other, "nothing left held, " + where);
            MotionEvent.clock = 2000; down(0, 2470, y); MotionEvent.clock = 2600; move(0, 2300, y); same(opened[0], 1, "a finger that held it opens nothing, " + where); up(0);
            MotionEvent.clock = 3000; down(0, 2420, y); MotionEvent.clock = 3050; move(0, 2200, y); same(opened[0], 1, "nor one that landed further in, " + where); up(0);
            up(1); if (sticky) turn(); same(now(), "", "all let go, " + where);
        }
        off();
        int[] opened = {0};
        c.onSwipe(3000, new EdgeSwipe(124, 248), () -> ++opened[0]);
        down(0, Controls.RSTICK); MotionEvent.clock += 50; move(0, c.px(Controls.RSTICK) - 200, c.py(Controls.RSTICK)); same(opened[0], 0, "a stick keeps its finger"); up(0);
    }

    /** Wherever a layout has put the switch, it is on the screen during a race and lets go. */
    static void switchAlwaysAnswers() throws Exception {
        int sw = Controls.SWITCH;
        for (int[] size : new int[][] {{2480, 1116}, {1920, 1080}, {1280, 720}, {2400, 1080}, {1600, 1200}}) for (boolean compact : new boolean[] {false, true}) {
            off();
            c.size(size[0], size[1]);
            c.layout = all(compact ? Controls.Layout.compact() : new Controls.Layout());
            String where = size[0] + "x" + size[1] + (compact ? " compact" : "");
            check(c.px(sw) - c.pr(sw) >= 0 && c.px(sw) + c.pr(sw) <= size[0] && c.py(sw) - c.pr(sw) >= 0 && c.py(sw) + c.pr(sw) <= size[1], "the switch is whole on the screen, " + where);
            if (size[0] * 9 >= size[1] * 16) for (int[] p : c.overlaps()) // (on a 4:3 tablet the built-in layouts are crowded: there it answers first while on)
                check(p[0] != sw && p[1] != sw, "it has its place to itself, " + where);
            turn(); tap(0, CROSS); same(now(), "cross", "held, " + where); turn(); same(now(), "", "off lets go, " + where);
        }
        for (int over = 0; over < Controls.CONTROLS.length; ++over) { // put exactly on another control, small and faint, and set as hidden in the file
            if (over == sw) continue;
            int hold = over == L2 ? SQUARE : L2;
            off();
            Properties p = c.layout.toProperties();
            p.setProperty("toggle", c.layout.x[over] + "," + c.layout.y[over] + ",0.5,0.1,1");
            c.layout = Controls.Layout.from(p, new Controls.Layout());
            String o = Controls.NAMES[over];
            check(!c.layout.hidden[sw], "it cannot be hidden");
            check(Math.hypot(c.px(sw) - c.px(over), c.py(sw) - c.py(over)) >= c.pr(sw), "moved off " + o);
            if (over < 16) { tap(0, over); same(log(), "+" + o + " -" + o, o + " under it works as before"); }
            turn(); same(log(), "", "on, over " + o); tap(0, hold); same(now(), Controls.NAMES[hold], "held"); log();
            down(1, sw); same(now(), "", "off lets go"); same(log(), "-" + Controls.NAMES[hold], "and presses nothing else"); up(1); same(log(), "", "nothing after it");
        }
        on(); // a finger already on another button or steering
        tap(0, CROSS); turn(); down(0, Controls.LSTICK); down(1, R1); tap(2, sw); same(now(), "r1", "on with two other fingers down"); up(1); same(now(), "r1", "the button under a finger is now one that stays"); tap(2, sw); same(now(), "", "off"); up(0);
    }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        File home = Files.createTempDirectory("touch").toFile();
        Context.home = home;
        new File(home, "inner").mkdirs();
        pad = Game.pad(new Context());

        asked();
        normal();
        theSwitch();
        outsideARace();
        lateNews();
        fingersThatMove();
        switchAlwaysAnswers();
        swipeOverButton();
        releases();
        lifecycle();
        tilt(); views(); menus(); scenes(); drawing();
        chosen();
        editorPicks();
        random(false);
        random(true);

        try (java.util.stream.Stream<java.nio.file.Path> all = Files.walk(home.toPath())) { all.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        System.out.println("TouchPathTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    /** What was asked for: ✕ stays, D-pad down + jump beside it, ✕ again lets go. */
    static void asked() throws Exception {
        on();
        down(0, CROSS); same(log(), "+cross", "a touch on X presses it at once");
        up(0); same(log(), "", "the finger lifts: nothing changes"); same(now(), "cross", "X is still pressed"); turn(); same(log(), "-cross", "the switch lets go"); turn(); tap(0, CROSS); log();
        int w = writes;
        tap(0, DOWN); tap(1, R1); same(now(), "cross down r1", "D-pad down and jump held besides X");
        tap(1, R1); tap(0, DOWN); same(log(), "+down +r1 -r1 -down", "each released by its own second tap"); same(now(), "cross", "X still held after the U-turn");
        check(writes - w <= 8, "at most one new pad file for each finger that lands or lifts");
        down(0, CROSS); same(log(), "-cross", "the second touch releases X at once");
        up(0); same(log(), "", "and its finger lifting does nothing more"); same(now(), "", "nothing is pressed");
        tap(0, CROSS); tap(0, CROSS); tap(0, CROSS); same(log(), "+cross -cross +cross", "every tap turns it over once");
        for (String b : pressed) check(b.equals("cross"), "only X is ever sent by X");

        // The stick steers with one thumb meanwhile.
        on();
        down(0, Controls.LSTICK); tap(1, CROSS); move(0, c.px(16) - 150, c.py(16)); down(1, DOWN); down(2, R1);
        same(now(), "cross down r1", "held X, steering, D-pad down and jump");
        String text = new String(Files.readAllBytes(pad.toPath()));
        check(!text.contains("lx=128") && text.contains("ly=128"), "and the stick is off its middle: " + text.trim());
        up(2); up(1); up(0); same(now(), "cross down r1", "all fingers gone: all three held");
        check(new String(Files.readAllBytes(pad.toPath())).contains("lx=128"), "the stick is centred again");
    }

    /** Off in a race, and outside one: every button is pressed while a finger is on it, and never longer. */
    static void normal() throws Exception {
        for (boolean racing : new boolean[] {true, false}) {
            if (racing) off(); else menu();
            for (int round = 0; round < 3; ++round) for (int i = 0; i < 16; ++i) {
                String n = Controls.NAMES[i];
                down(0, i); same(now(), n, "pressed"); check(!file("hold=" + n), "by the finger alone: " + n);
                up(0); same(log(), "+" + n + " -" + n, "tapped, " + (racing ? "racing, off" : "no race"));
            }
            down(0, CROSS); down(1, DOWN); down(2, R1); same(now(), "cross down r1", "three at once"); up(0); up(1); up(2); same(now(), "", "none left");
            log();
        }
    }

    static void theSwitch() throws Exception {
        for (int i = 0; i < 16; ++i) { // any button can be held but OPTIONS
            on(); String n = Controls.NAMES[i];
            tap(0, i); same(log(), i == OPTIONS ? "+options -options" : "+" + n, "tapped while on"); if (i != OPTIONS) { tap(0, i); same(log(), "-" + n, "released"); }
        }
        on(); check(drawn("ON") && !drawn("OFF"), "it says ON");
        tap(0, CROSS); tap(0, L2); same(now(), "cross l2", "two held buttons");
        tap(0, CROSS); same(now(), "l2", "one released, the other stays");
        tap(0, SQUARE); tap(0, CROSS); same(now(), "cross l2 square", "three");
        same(log(), "+cross +l2 -cross +square +cross", "each on its own");
        down(0, Controls.SWITCH); same(now(), "", "off releases all of them at once"); same(log(), "-cross -l2 -square", "each once"); up(0); same(log(), "", "lifting off it does nothing");
        check(drawn("OFF") && !drawn("ON"), "it says OFF"); tap(0, CROSS); same(log(), "+cross -cross", "and X is ordinary again");
        for (int n = 0; n < 7; ++n) { turn(); same(log(), "", "turning it over sends nothing"); check(c.hold.on() == (n % 2 == 0), "every tap turns it over once"); }
        for (float dx : new float[] {-.9f, 0, .9f}) { down(0, c.px(Controls.SWITCH) + dx * c.pr(Controls.SWITCH), c.py(Controls.SWITCH)); up(0); same(log(), "", "anywhere on it: nothing sent"); }
        on(); down(0, Controls.SWITCH); move(0, c.px(CROSS), c.py(CROSS)); move(0, c.px(Controls.LSTICK), c.py(Controls.LSTICK)); same(log(), "", "a finger that slides from the switch onto X or a stick presses nothing"); check(file("lx=128") && file("ly=128"), "nor steers"); up(0);
        on(); down(0, SQUARE); move(0, c.px(Controls.SWITCH), c.py(Controls.SWITCH)); check(c.hold.on(), "a finger that slides onto it does not turn it over"); up(0);
        on(); down(0, CROSS); down(1, SQUARE); same(now(), "cross square", "two fingers at the same time"); up(1); up(0); same(now(), "cross square", "both held");
        off(); down(0, DOWN); tap(1, Controls.SWITCH); same(log(), "+down", "turned on under a finger: no second press"); up(0); same(now(), "down", "that button is held");
        down(0, CROSS); tap(1, Controls.SWITCH); same(now(), "cross", "turned off: a button a finger is still on stays pressed by it"); same(log(), "+cross -down", "without a gap"); up(0); same(now(), "", "until it is lifted");
        on(); tap(0, CROSS); log(); down(0, OPTIONS); same(log(), "+options -cross", "OPTIONS opens the game's own pause menu: held buttons go with it, in one change"); check(!c.hold.on(), "and Sticky Hold is off"); up(0);
    }

    /** What the loader says (runtime_race_state.c) in the game's screens, where no race is on. */
    static final String[] SCREENS = {"no race", "no race clock", "before the start", "paused", "finished", "the adventure hub", "a battle", "no kart", "no racer", "not the player's kart"};
    static Game game() throws Exception {
        Game g = (Game) raw(Game.class);
        set(g, Game.class, "main", new android.os.Handler()); set(g, Game.class, "loading", new LoadWatch()); set(g, Game.class, "tail", new java.util.ArrayDeque<String>()); set(g, Game.class, "log", new java.io.PrintWriter(new java.io.StringWriter()));
        return g;
    }
    static void run() throws Exception { while (!View.later.isEmpty()) View.later.poll().run(); look(); }
    static void downIsNormal(String where) throws Exception {
        for (int n = 0; n < 3; ++n) { down(0, DOWN); same(now(), "down", "D-pad down pressed, " + where); check(!file("hold=down"), "by the finger, " + where); up(0); same(now(), "", "D-pad down released, " + where); }
        same(log(), "+down -down +down -down +down -down", "D-pad down moves the menu once a tap, " + where);
    }
    /** Main menu, selection, loading, countdown, pause menu, results: no switch, nothing held, every button ordinary. */
    static void outsideARace() throws Exception {
        menu(); check(!drawn("ON") && !drawn("OFF"), "a new game screen shows no switch"); downIsNormal("before the loader says anything");
        for (String why : SCREENS) {
            menu(); Game g = game(); g.whenRacing(c::racing); look();
            g.line("Race state: not racing (" + why + ")"); run();
            for (int k = 0; k < 2; ++k) { // the screen as it comes, and after a race with everything held
                check(!drawn("ON") && !drawn("OFF") && !c.hold.on() && !c.hold.racing(), "no switch: " + why);
                down(0, Controls.SWITCH); check(!c.hold.on(), "its place turns nothing on: " + why); up(0); same(log(), "", "and presses nothing: " + why);
                check(!c.hits(c.px(Controls.SWITCH), c.py(Controls.SWITCH)), "its place belongs to whatever is under it: " + why);
                for (int i = 0; i < 16; ++i) { tap(0, i); same(log(), "+" + Controls.NAMES[i] + " -" + Controls.NAMES[i], "ordinary: " + why); }
                downIsNormal(why);
                if (k == 1) break;
                g.line("Race state: racing"); run(); race = true; look();
                check(drawn("OFF") && !c.hold.on(), "the race begins: the switch is there, off");
                turn(); for (int i = 0; i < 16; ++i) if (i != OPTIONS) tap(0, i);
                same(pressed.size(), 15, "everything held"); check(drawn("ON"), "on");
                down(0, DOWN); down(1, DOWN); log(); // held again by a finger that stays on it
                g.line("Race state: not racing (" + why + ")"); sees(false); same(now(), "down", "the loader stops passing them on, before the app has heard: " + why); check(c.hold.on(), "it has not"); log();
                run(); same(log(), "", "the app hears it: nothing more changes"); same(now(), "down", "the finger's button is still pressed: " + why);
                for (int i = 0; i < 16; ++i) check(!file("hold=" + Controls.NAMES[i]), "nothing held in the pad file: " + why);
                up(1); up(0); same(now(), "", "none left: " + why); log();
            }
        }
        // the race goes on after a pause: off, whatever it was
        menu(); Game g = game(); g.whenRacing(c::racing); g.line("Race state: racing"); run(); race = true;
        turn(); tap(0, CROSS); g.line("Race state: not racing (paused)"); g.line("Race state: racing"); sees(false); sees(true); same(now(), "", "a short pause: X is let go"); run();
        same(now(), "", "and not held again by itself"); check(!c.hold.on() && c.hold.racing() && !file("hold=cross"), "the app has heard both: there is a switch, off"); turn(); tap(0, CROSS); same(now(), "cross", "turned on again it works");
        g.line("Race state: not known for this executable"); run(); check(!c.hold.racing() && !file("hold=cross"), "any other word of the loader is no race");
        for (String odd : new String[] {"Race state: racing ", "race state: racing", "X Race state: racing", "Race state: racing (no)", "A| Race state: racing"}) { g.line(odd); run(); check(!c.hold.racing(), "not the word: " + odd); }
        g.line("Race state: racing"); run(); c = new Controls(new Context(), pad); c.size(2480, 1116); check(!c.hold.racing(), "a new pad view"); g.whenRacing(c::racing); check(c.hold.racing() && !c.hold.on(), "hears at once that there is a race");
        set(g, Game.class, "ended", true); g.whenRacing(c::racing); check(!c.hold.racing(), "a game that has ended has none");
    }
    /** The app hears of the race's end late: what a finger does meanwhile. */
    static void lateNews() throws Exception {
        on(); tap(0, CROSS); sees(false); same(now(), "", "gone at the loader's first look"); log();
        tap(0, DOWN); same(log(), "+down -down", "D-pad down tapped before the app has heard: an ordinary press, not held"); c.racing(false); look(); same(now(), "", "nothing left");
        on(); down(0, Controls.SWITCH); race(false); move(0, c.px(CROSS), c.py(CROSS)); same(log(), "", "a finger still on the switch when the race ends presses nothing any more"); up(0);
        on(); down(0, Controls.SWITCH); race(false); race(true); c.forget(0); check(!c.hold.on(), "nor turns the next race's on"); up(0);
        on(); tap(0, CROSS); down(0, CROSS); race(false); same(now(), "", "a finger that has just let go of X presses nothing"); up(0); same(now(), "", "nor lifted");
        off(); c.racing(true); check(!c.hold.on(), "said twice"); turn(); tap(0, CROSS); c.racing(true); check(c.hold.on() && file("hold=cross"), "said again in the middle: nothing changes");
    }

    static void fingersThatMove() throws Exception {
        on();
        float x = c.px(CROSS), y = c.py(CROSS), r = c.pr(CROSS);
        down(0, x, y); int w = writes;
        for (int i = 0; i < 40; ++i) move(0, x + (i % 5) * r / 10, y - (i % 3) * r / 10);
        same(writes - w, 0, "a finger that trembles on the button writes nothing"); up(0); same(log(), "+cross", "one tap");
        down(0, x, y); move(0, x + r * 1.1f, y); move(0, x, y); move(0, x, y + r * 3); up(0); same(log(), "-cross", "a finger that leaves the button and comes back is still one tap");
        down(0, SQUARE); move(0, x, y); same(now(), "cross square", "slid from square, now held, onto X: pressed while the finger is there"); up(0); same(log(), "+square +cross -cross", "and released with it"); tap(0, SQUARE);
        tap(0, CROSS); log(); down(0, SQUARE); move(0, x, y); move(0, c.px(SQUARE), c.py(SQUARE)); up(0); same(now(), "cross square", "sliding over a held X does not release it");
        same(log(), "+square", "and sends no second press of it"); tap(0, SQUARE);
        tap(0, CROSS); down(0, CROSS); move(0, c.px(1), c.py(1)); same(now(), "circle cross", "a tap that slides on to circle: X stays held, circle under the finger"); up(0); same(now(), "cross", "then X alone");
        log(); down(0, CROSS); down(1, CROSS); same(log(), "-cross +cross", "two fingers one after the other are two taps"); up(0); up(1); same(now(), "cross", "held after them");
        c.release(); look(); turn(); log();
        // The measurement panel takes a finger that turns out to be a drag.
        down(0, CROSS); c.forget(0); look(); same(now(), "", "a drag of the measurement panel leaves no button held"); up(0); same(now(), "", "nor when it ends");
        down(0, Controls.SWITCH); c.forget(0); look(); check(c.hold.on(), "nor turns the switch over"); up(0);
    }

    static final int CIRCLE = 1, L1 = 5;
    static void choose(int... buttons) { Arrays.fill(c.layout.sticky, false); for (int b : buttons) c.layout.sticky[b] = true; }
    /** Only the chosen buttons are held; the others are ordinary, also with Sticky Hold on and others held. */
    static void chosen() throws Exception {
        // X chosen: held while R1, L1 and circle are tapped, held down and pressed together beside it
        on(); choose(CROSS); tap(0, CROSS); same(log(), "+cross", "X held");
        for (int b : new int[] {R1, L1, CIRCLE, SQUARE, DOWN}) for (int n = 0; n < 3; ++n) {
            String o = Controls.NAMES[b];
            down(0, b); same(now(), new TreeSet<>(Arrays.asList("cross", o)).toString().replaceAll("[\\[\\],]", ""), "X and " + o); check(!file("hold=" + o), o + " by the finger alone");
            up(0); same(log(), "+" + o + " -" + o, o + " is momentary beside a held X");
        }
        down(1, R1); down(2, L1); down(3, CIRCLE); same(now(), "circle cross l1 r1", "all of them together"); up(2); same(now(), "circle cross r1", "each let go by its own finger"); up(1); up(3); same(now(), "cross", "X alone stays"); log();
        down(1, R1); tap(0, CROSS); same(now(), "r1", "X released while R1 is down"); tap(0, CROSS); same(now(), "cross r1", "and held again"); turn(); same(now(), "r1", "the switch releases X; R1 is still under its finger"); up(1); same(now(), "", "nothing left"); same(log(), "+r1 -cross +cross -cross -r1", "in that order");
        // turned on with fingers down: only the chosen one stays
        off(); choose(CROSS); down(0, CROSS); down(1, R1); tap(2, Controls.SWITCH); same(now(), "cross r1", "on under two fingers"); up(1); up(0); same(now(), "cross", "X stays, R1 does not"); log();
        // the race ends and the controls are taken away
        down(1, R1); race(false); same(now(), "r1", "the race ends: X released, R1 is an ordinary press"); up(1); same(now(), "", "none"); check(!drawn("ON") && !drawn("OFF"), "no switch"); log();
        tap(0, CROSS); same(log(), "+cross -cross", "after the race X is ordinary"); race(true); check(!c.hold.on(), "the next race starts off"); tap(0, CROSS); same(log(), "+cross -cross", "and X ordinary until it is turned on");
        turn(); tap(0, CROSS); down(1, L1); c.dispatchWindowFocusChanged(false); look(); same(now(), "", "the app loses the focus: chosen and others released"); fingers.clear(); c.dispatchWindowFocusChanged(true);
        // sliding between a chosen and an ordinary button
        on(); choose(CROSS); down(0, R1); move(0, c.px(CROSS), c.py(CROSS)); same(now(), "cross", "slid from R1 onto X: pressed by the finger"); up(0); same(now(), "", "not held: that was no tap"); log();
        down(0, CROSS); move(0, c.px(CIRCLE), c.py(CIRCLE)); up(0); same(now(), "cross", "slid from X on to circle: X held, circle gone with the finger"); log();
        // none and every single one; what they send never changes
        for (int only = -1; only < 16; ++only) {
            on(); choose(); if (only >= 0 && only != OPTIONS) c.layout.sticky[only] = true;
            for (int i = 0; i < 16; ++i) { if (i == OPTIONS) continue; String o = Controls.NAMES[i]; tap(0, i); same(log(), i == only ? "+" + o : "+" + o + " -" + o, "only " + only + " chosen, tapped " + i); check(c.hold.on(), "still on"); }
            turn(); same(now(), "", "off: all released, only " + only);
        }
        // seen: a lock on the chosen ones only while it is on (a lock is a rounded box)
        off(); choose(CROSS, R1); Canvas k = new Canvas(); c.draw(k); int offLocks = k.boxes; turn(); k = new Canvas(); c.draw(k); same(offLocks, 1, "off: the switch's lock alone"); same(k.boxes, 3, "on: the switch and the two chosen buttons");
        tap(0, CROSS); tap(0, CIRCLE); check(amber(CROSS) && !amber(R1) && !amber(CIRCLE), "held X is amber, the chosen R1 and circle are not");
        // over a restart of the game screen
        off(); choose(SQUARE, L1); Controls.save(dir(), "default", c.layout); c = new Controls(new Context(), pad); c.size(2480, 1116); c.racing(true); race = true; turn(); log();
        tap(0, SQUARE); tap(0, L1); tap(0, CROSS); same(now(), "l1 square", "the stored choice after a restart");
    }
    /** The editor's touches on the picture: they name a button and move nothing. */
    static void editorPicks() throws Exception {
        off(); c.editing = true; List<Integer> picked = new ArrayList<>(); c.onPick = picked::add;
        float x = c.layout.x[CROSS];
        down(0, CROSS); move(0, c.px(R1), c.py(R1)); up(0); same(picked.toString(), "[0]", "one pick for a touch, also a drag"); check(c.layout.x[CROSS] == x && c.selected == -1, "nothing moved or selected"); same(log(), "", "and nothing sent");
        c.onPick = null; down(0, CROSS); up(0); check(c.selected == CROSS, "without it the touch chooses the button as before"); c.editing = false;
    }

    interface Step { void run() throws Exception; }
    /** Two buttons held and one held under a finger; after the step the game must see nothing pressed, each released once, and Sticky Hold off. */
    static void lets(String what, Step step) throws Exception {
        MainActivity s = screen;
        fingers.clear();
        if (!c.hold.on()) turn();
        tap(0, CROSS); tap(0, L2); down(0, SQUARE); same(now(), "cross l2 square", what + ": before"); log();
        step.run(); look();
        same(now(), "", what + ": nothing pressed"); same(log(), "-cross -l2 -square", what + ": each released once"); check(!c.hold.on(), what + ": Sticky Hold is off");
        if (!fingers.isEmpty() && screen == s) { up(0); same(log(), "", what + ": the finger that lifts later releases nothing twice"); }
        fingers.clear();
        c.dispatchWindowFocusChanged(true);
    }
    /** The pad view alone. */
    static void releases() throws Exception {
        off();
        lets("touch cancelled by Android", () -> send(MotionEvent.CANCEL, 0));
        lets("window loses the focus", () -> c.dispatchWindowFocusChanged(false));
        lets("view hidden", () -> c.setVisibility(View.GONE)); c.setVisibility(View.VISIBLE);
        lets("view taken off the screen", () -> c.detach());
        lets("reload", () -> c.reload());
        lets("another layout chosen", () -> { Controls.setActive(dir(), "compact"); c.reload(); });
        Controls.setActive(dir(), "default"); c.reload(); look(); same(now(), "", "back in the first layout: nothing held"); turn(); tap(0, CROSS); tap(0, CROSS); same(log(), "+cross -cross", "and Sticky Hold works again");
        tap(0, CROSS); log(); c.gamepad(""); look(); same(log(), "-cross", "a controller is used: the hidden touch buttons hold nothing");
        down(0, Controls.LSTICK); up(0); check(!c.hold.on(), "and it is off"); turn(); tap(0, CROSS); c.gamepad("circle"); look(); same(now(), "circle", "a controller's own button goes on"); c.gamepad(""); look(); same(now(), "", "until it is let go");
    }

    static Object get(Object o, Class<?> k, String n) throws Exception { Field f = k.getDeclaredField(n); f.setAccessible(true); return f.get(o); }
    static void set(Object o, Class<?> k, String n, Object v) throws Exception { Field f = k.getDeclaredField(n); f.setAccessible(true); f.set(o, v); }
    static Object raw(Class<?> k) throws Exception { // without its constructor: the game's would start a program
        Class<?> u = Class.forName("sun.misc.Unsafe");
        Field f = u.getDeclaredField("theUnsafe"); f.setAccessible(true);
        return u.getMethod("allocateInstance", Class.class).invoke(f.get(null), k);
    }
    static java.util.function.Consumer<Boolean> paused;
    /** The game screen itself, over a game that "runs": pause menu, home, notification shade, editor, quick panel, exit. */
    static void lifecycle() throws Exception {
        off();
        Game game = game();
        Game.current = game;
        paused = on -> { try { set(game, Game.class, "stopped", on); } catch (Exception e) { throw new RuntimeException(e); } }; // the state it is about to be asked for: no signal to a process
        MainActivity a = screen = new MainActivity();
        FrameLayout root = new FrameLayout(a);
        c = new Controls(a, pad); c.size(2480, 1116);
        game.whenRacing(b -> c.racing(b)); game.line("Race state: racing"); run();
        root.size(2480, 1116); root.addView(c); a.content = c;
        java.lang.reflect.Method menu = MainActivity.class.getDeclaredMethod("showMenu"); menu.setAccessible(true);
        c.onMenu(() -> { try { menu.invoke(a); } catch (Exception e) { throw new RuntimeException(e.getCause()); } });
        set(a, MainActivity.class, "root", root); set(a, MainActivity.class, "controls", c); set(a, MainActivity.class, "gamepad", new Gamepad(a));
        QuickPanel[] quick = new QuickPanel[1];
        quick[0] = new QuickPanel(a, root, c, new QuickPanel.Host() { @Override public Friends friends() { return null; } @Override public boolean choice(String k) { return false; } @Override public void choice(String k, boolean on) { }
            @Override public boolean ready() { return true; }
            @Override public void touchView(int v) { c.view(v); } @Override public void auto(boolean on) { c.auto(on); }
            @Override public boolean indicators() { return false; }
            @Override public boolean reading(String key) { return true; } public void reading(String key, boolean on) { } public void indicators(boolean on) { }
            @Override public Quality.Health room() { return null; }
            @Override public PerfOverlay overlay() { return null; }
            @Override public Properties settings() { return new Properties(); }
            @Override public boolean canTilt() { return false; }
            @Override public void tilt(String key, String value) { }
            @Override public float tiltNow() { return Float.NaN; }
            @Override public float volume() { return 1; }
            @Override public void volume(float v) { }
        });
        set(a, MainActivity.class, "quick", quick[0]);
        Step front = () -> { paused.accept(!(Boolean) get(a, MainActivity.class, "focused")); a.onResume(); paused.accept(false); a.onWindowFocusChanged(true); c.dispatchWindowFocusChanged(true); look(); };
        front.run(); log();

        paused.accept(true);
        lets("notification shade or a dialog takes the focus", () -> a.onWindowFocusChanged(false)); front.run(); same(now(), "", "back: nothing held by itself");
        paused.accept(true);
        lets("home or a call: the app goes to the background", () -> a.onPause()); front.run(); same(now(), "", "back from the background: nothing held");
        paused.accept(true);
        lets("back gesture: the pause menu", () -> a.onBackPressed()); paused.accept(false); AlertDialog.last.choose(-1); look(); same(now(), "", "Continue: nothing held");

        turn(); tap(0, CROSS); log(); paused.accept(true);
        tap(0, Controls.MENU); run();
        same(log(), "-cross", "the menu button: X released"); same(now(), "", "in the menu nothing is pressed");
        AlertDialog.last.choose(1); check(Context.started != null && Context.started.to == ControlsEditor.class, "on to the editor"); a.onPause(); look(); same(now(), "", "in the editor nothing is pressed");
        Controls.Layout edited = all(new Controls.Layout()); edited.x[CROSS] = -.5f; Controls.save(dir(), "default", edited);
        front.run(); same(now(), "", "back with the edited layout: nothing held"); check(c.layout.x[CROSS] == -.5f && !c.hold.on() && c.hold.racing(), "the edited place counts; the switch is there, off"); log();

        lets("a controller key", () -> { a.dispatchKeyEvent(new KeyEvent(KeyEvent_DOWN, 96)); a.dispatchKeyEvent(new KeyEvent(KeyEvent_UP, 96)); c.release(); });
        turn(); tap(0, CROSS); tap(0, L2); down(1, DOWN); log(); quick[0].open(); look(); check(quick[0].isOpen(), "the quick panel opens"); same(log(), "-cross -l2", "the quick panel releases what is held, not what a finger presses"); check(!c.hold.on(), "off"); up(1); same(now(), "", "lifted");
        check(golden(root).equals("All buttons"), "the view in use is golden: " + golden(root)); int[] saw = {Controls.DRIVE, Controls.NOTHING, Controls.ALL}; String[] says = {"Driving view", "No buttons", "All buttons"};
        for (int i = 0; i < 3; ++i) { button(root, says[i]).performClick(); check(c.view() == saw[i] && golden(root).equals(says[i]) && quick[0].isOpen(), says[i] + ": one touch during the race, and the panel stays"); }
        quick[0].close(); log();

        turn(); tap(0, CROSS); tap(0, L2); log(); paused.accept(true); a.onBackPressed(); AlertDialog.last.choose(2); look(); same(log(), "-cross -l2", "Exit Game asks: released"); paused.accept(false); AlertDialog.last.yes(); look();
        same(now(), "", "while the game ends: nothing pressed"); check(c.getVisibility() == View.GONE, "the touch controls are gone");
        fingers.clear(); View.later.clear(); screen = null; Game.current = null;
    }
    static final int KeyEvent_DOWN = 0, KeyEvent_UP = 1;
    static void buttons(View in, java.util.List<android.widget.Button> out) {
        if (in instanceof android.widget.Button) out.add((android.widget.Button) in);
        if (in instanceof android.view.ViewGroup) for (View v : ((android.view.ViewGroup) in).children) buttons(v, out);
    }
    static android.widget.Button button(View in, String says) { java.util.List<android.widget.Button> all = new java.util.ArrayList<>(); buttons(in, all); for (android.widget.Button b : all) if (says.contentEquals(b.getText())) return b; throw new AssertionError("no button " + says); }
    /** The chosen one among the views' buttons. */
    static String golden(View in) { java.util.List<android.widget.Button> all = new java.util.ArrayList<>(); buttons(in, all); String s = ""; for (android.widget.Button b : all) if (b.isSelected() && (b.getText() + "").matches("Driving view|All buttons|No buttons")) s += b.getText(); return s; }

    static boolean amber(int control) {
        Canvas k = new Canvas(); c.draw(k);
        for (float[] p : k.amber) if (Math.hypot(p[0] - c.px(control), p[1] - c.py(control)) < 1) return true;
        return false;
    }
    /** The word for steering by tilt in the pad file now, "" without one. */
    static String tilted() throws Exception { look(); for (String t : new String(Files.readAllBytes(pad.toPath()), "US-ASCII").trim().split("\\s+")) if (t.startsWith("tilt=")) return t; return ""; }
    static void tilt() throws Exception {
        int LEFT = Controls.LEFT, RIGHT = Controls.RIGHT, STICK = Controls.LSTICK;
        same(Controls.NAMES[LEFT] + Controls.NAMES[RIGHT], "leftright", "their places");
        menu(); c.tilt(200); same(tilted(), "", "no race: the tilt is not told");
        race(true); same(tilted(), "tilt=200", "a race: it is"); check(file("lx=128"), "the stick itself stays centred");
        c.tilt(90); same(tilted(), "tilt=90", "and follows");
        down(0, CROSS); same(tilted(), "tilt=90", "buttons work beside it"); same(now(), "cross", "X"); down(1, DOWN); same(now(), "cross down", "and D-pad down"); up(1); up(0);
        c.tilt(60); selfDrive(CROSS);
        down(0, STICK); same(tilted(), "", "a finger on the left stick comes first"); move(0, c.px(STICK) + c.pr(STICK), c.py(STICK)); check(file("lx=255"), "it steers"); up(0); same(tilted(), "tilt=60", "lifted: the tilt again");
        down(0, Controls.RSTICK); same(tilted(), "tilt=60", "the right stick is another matter"); up(0);
        for (int b : new int[] {LEFT, RIGHT}) { down(0, b); same(tilted(), "", "so do the arrows"); up(0); same(tilted(), "tilt=60", "lifted"); }
        c.gamepad("lx=10"); same(tilted(), "", "a controller comes first"); c.gamepad(""); same(tilted(), "", "also when its stick is let go"); tap(0, CROSS); same(tilted(), "tilt=60", "the screen touched: the tilt again");
        c.hold("lx=0"); same(tilted(), "", "a test's word comes first"); c.hold("cross"); same(tilted(), "tilt=60", "without a stick it does not"); c.hold("");
        c.view(Controls.NOTHING); same(tilted(), "tilt=60", "hidden buttons: it goes on"); c.view(Controls.ALL);
        c.tilt(Tilt.NONE); same(tilted(), "", "off"); c.tilt(60); race(false); same(tilted(), "", "the race is over");
        c.tilt(Tilt.NONE); log();
    }
    /** Auto-drive, in the place of ON/OFF while the phone steers: on, gone, back, off. */
    static void selfDrive(int CROSS) throws Exception {
        String AUTO = "Auto-drive"; look(); log();
        check(drawn(AUTO) && !drawn("ON") && !drawn("OFF"), "auto-drive in the switch's place"); same(now(), "", "offered, not on");
        tap(0, Controls.SWITCH); same(log(), "+cross", "one touch: the gas"); check(file("hold=cross") && file("tilt=60"), "beside the tilt, as a word that counts in a race only"); check(drawn(AUTO), "still seen");
        c.vanish(); check(!drawn(AUTO), "then gone"); same(now(), "cross", "and the gas goes on");
        down(0, SQUARE); same(log(), "+square -cross", "the brake"); up(0); same(log(), "+cross -square", "lifted"); tap(0, 1); same(log(), "+circle -circle", "the other buttons as always");
        tap(0, Controls.SWITCH); same(log(), "", "its place touched: only back"); check(drawn(AUTO), "seen again"); c.vanish(); check(!drawn(AUTO), "left alone it goes again"); same(now(), "cross", "still on");
        tap(0, Controls.SWITCH); tap(0, Controls.SWITCH); same(log(), "-cross", "touched while it is seen: off"); c.vanish(); check(drawn(AUTO), "off, it stays to be found");
        tap(0, Controls.SWITCH); c.vanish(); c.view(Controls.NOTHING); same(now(), "cross", "the buttons hidden: it goes on"); c.auto(false); look(); same(now(), "cross", "whatever the driving view's setting"); c.auto(true); c.view(Controls.ALL);
        race(false); same(now(), "", "a pause: no gas"); check(!drawn(AUTO), "and no button"); race(true); same(now(), "cross", "the race goes on: on again"); check(drawn(AUTO), "and seen for a moment");
        c.tilt(Tilt.NONE); look(); same(now(), "", "no tilt, no auto-drive"); check(drawn("OFF"), "the switch is back"); turn(); tap(0, CROSS); c.tilt(60); look(); check(!c.hold.on() && drawn(AUTO), "and gives way with all it holds"); same(now(), "cross", "auto-drive as it was");
        c.gamepad("circle"); look(); same(now(), "circle", "a controller has its own gas"); c.gamepad(""); tap(0, 1); same(now(), "cross", "the screen again");
        c.vanish(); down(0, Controls.SWITCH); c.forget(0); same(now(), "cross", "a drag from its place turns nothing"); down(0, Controls.SWITCH); c.forget(0); look(); same(now(), "cross", "also while it is seen"); fingers.clear();
        tap(0, Controls.SWITCH); same(now(), "", "off at the end"); log();
    }
    /** Fewer buttons in a race, or none: what stays pressed, what a finger can reach, and ✕ without a finger. */
    static void views() throws Exception {
        int ALL = Controls.ALL, DRIVE = Controls.DRIVE, NOTHING = Controls.NOTHING, CIRCLE = 1, L1 = 5, STICK = Controls.LSTICK;
        Controls.Layout mine;
        same(Controls.nextView(ALL) + " " + Controls.nextView(DRIVE) + " " + Controls.nextView(NOTHING), DRIVE + " " + NOTHING + " " + ALL, "the button goes round");
        Properties app = new Properties(); same(Controls.view(app), DRIVE, "the driving view at first"); check(Controls.auto(app), "auto-accelerate at first");
        app.setProperty("touch_hidden", "1"); same(Controls.view(app), NOTHING, "hidden in an older version: still hidden"); app.setProperty("touch_hidden", "x"); same(Controls.view(app), DRIVE, "damaged"); app.setProperty(Controls.AUTO, "0"); check(!Controls.auto(app), "off");

        // what the player asked for: a held ✕ outlives the hiding
        off(); turn(); tap(0, CROSS); same(log(), "+cross", "X held");
        c.view(NOTHING); look(); same(log(), "", "hidden: X goes on, without a gap"); check(!drawn("ON") && !drawn("✕") && drawn("☰"), "nothing to see but the menu");
        tap(0, SQUARE); tap(0, CROSS); tap(0, Controls.SWITCH); same(log(), "", "and the screen presses nothing");
        c.view(ALL); look(); same(log(), "", "shown again: still held"); tap(0, CROSS); same(log(), "-cross", "and a tap lets go");
        tap(0, CROSS); c.view(NOTHING); race(false); same(now(), "", "not after the race"); race(true); same(now(), "", "nor in the next one"); c.view(ALL); log();
        down(0, SQUARE); c.view(NOTHING); look(); same(log(), "+square -square", "a finger's button is let go"); up(0); c.view(ALL); same(log(), "", "once");

        // hidden for a controller: no ✕ by itself; hidden for who tilts: there is
        off(); c.view(NOTHING); look(); same(now(), "", "hidden without tilt: nothing by itself");
        c.tilt(140); look(); same(now(), "cross", "with tilt: the gas"); check(file("hold=cross") && file("tilt=140"), "as a word that counts in a race only");
        c.auto(false); look(); same(now(), "", "turned off"); c.auto(true); look(); same(now(), "cross", "and on");
        c.gamepad("circle"); look(); same(now(), "circle", "a controller has its own gas"); c.gamepad(""); down(0, 5, 5); up(0); same(now(), "cross", "the screen touched: again");
        c.front(false); look(); same(now(), "", "another screen in front: no gas"); c.front(true); look(); same(now(), "cross", "back"); c.release(); look(); same(now(), "cross", "Sticky Hold let go is another matter");
        sees(false); same(now(), "", "the race stops: the game drops it at once"); sees(true); same(now(), "", "not before it is said anew"); c.racing(false); look(); c.racing(true); look(); same(now(), "cross", "then it is");
        race(false); same(now(), "", "no race, no gas"); c.tilt(Tilt.NONE); log();

        // the driving view
        off(); mine = c.layout; c.view(DRIVE); look(); same(now(), "cross", "the driving view presses the gas");
        for (String s : new String[] {"L1", "R1", "L2", "○", "□", "OPT", "☰"}) check(drawn(s), s + " is there");
        for (String s : new String[] {"✕", "△", "R2", "▲", "PAD", "ON", "OFF"}) check(!drawn(s), s + " is not");
        log(); tap(0, L1); tap(0, R1); tap(0, CIRCLE); tap(0, L2); same(log(), "+l1 -l1 +r1 -r1 +circle -circle +l2 -l2", "each its own button, the gas goes on");
        down(0, R1); down(1, CIRCLE); same(now(), "circle cross r1", "together"); up(1); up(0); log();
        down(0, SQUARE); same(log(), "+square -cross", "the brake stops the gas"); up(0); same(log(), "+cross -square", "until it is let go");
        down(0, STICK); move(0, c.px(STICK) + c.pr(STICK), c.py(STICK)); check(file("lx=255"), "without tilt the stick steers"); up(0);
        c.tilt(128); down(0, STICK); move(0, c.px(STICK) + c.pr(STICK), c.py(STICK)); check(!file("lx=255") && file("tilt=128"), "with tilt it is not in the way"); up(0);
        c.auto(false); look(); same(now(), "", "without auto-accelerate nothing is pressed"); c.auto(true); look();
        race(false); check(c.layout == mine && drawn("✕") && drawn("OPT") && !drawn("OFF"), "the race is over: all the buttons for the menus"); same(now(), "", "no gas"); log();
        tap(0, CROSS); same(log(), "+cross -cross", "✕ chooses in a menu");
        down(0, R1); race(true); same(now(), "cross", "a finger down when the race starts lets go"); up(0); check(!drawn("✕"), "and the driving view is back"); log();
        c.tilt(Tilt.NONE); c.view(ALL); look(); check(c.layout == mine, "the player's layout again"); same(now(), "", "whose gas is a finger's");
        turn(); tap(0, CROSS); tap(0, R1); log(); c.view(DRIVE); look(); same(log(), "-r1", "what has its own button there is let go, X goes on"); tap(0, R1); same(log(), "+r1 -r1", "and answers");
        c.view(NOTHING); c.view(ALL); look(); same(now(), "cross", "and is still held at the end"); log();
        c.view(DRIVE); c.reload(); check(c.layout != mine && drawn("R1") && !drawn("✕"), "after the editor: still the driving view"); c.view(ALL); check(drawn("✕"), "and the way back");

        Controls.Layout d = Controls.Layout.driving();
        for (int[] size : new int[][] {{2480, 1116}, {1920, 1080}, {1280, 720}, {1600, 1200}}) {
            c.size(size[0], size[1]); c.editing = true; c.layout = d.copy();
            same(c.overlaps().size(), 0, "its buttons are apart, " + size[0] + "x" + size[1]);
            for (int i = 0; i < Controls.CONTROLS.length; ++i) if (!d.hidden[i]) check(c.px(i) - c.pr(i) >= 0 && c.px(i) + c.pr(i) <= size[0] && c.py(i) - c.pr(i) >= 0 && c.py(i) + c.pr(i) <= size[1], Controls.NAMES[i] + " is whole on the screen");
        }
        Controls.Layout again = Controls.Layout.from(d.toProperties(), Controls.builtin(Controls.DRIVING)); check(EditorDraft.same(d, again), "stored and read"); check(again.hidden[Controls.SWITCH] && !again.hidden[Controls.MENU], "no switch, but the menu");
        for (float[] o : new float[][] {{.30f, .92f}, {.255f, .932f}}) { java.util.Properties p = d.toProperties(); p.setProperty("menu", o[0] + "," + o[1] + ",1.0,1.0,0"); Controls.Layout l = Controls.Layout.from(p, Controls.builtin(Controls.DRIVING)); check(l.y[Controls.MENU] == d.y[Controls.MENU], "the menu button leaves the race clock"); p.setProperty("menu", "0.3,0.9,1.0,1.0,0"); check(Controls.Layout.from(p, Controls.builtin(Controls.DRIVING)).y[Controls.MENU] == .9f, "but not a place the player chose"); }
        EditorDraft draft = new EditorDraft(dir(), Controls.DRIVING, s -> { }); String in = Controls.active(dir()); draft.layout.x[R1] = -.3f; draft.change(true);
        same(Controls.active(dir()), in, "changing it does not make it the main layout"); check(Controls.load(dir(), Controls.DRIVING).x[R1] == -.3f, "stored"); Controls.reset(dir(), Controls.DRIVING);
        fingers.clear(); log();
    }
    /** The game's menus: only what they use, and everything again wherever the sticks may be needed. */
    static void menus() throws Exception {
        final int ALL = Controls.ALL, DRIVE = Controls.DRIVE, NOTHING = Controls.NOTHING, STICK = Controls.LSTICK;
        off(); race(false); c.view(ALL); Controls.Layout mine = c.layout; check(drawn("▲") && drawn("◀"), "few not asked for: the arrows beside the stick too");
        c.screen(Controls.IN_MENU); check(c.layout == mine, "the player keeps all the buttons: nothing changes"); c.few(true); look();
        for (String s : new String[] {"✕", "○", "□", "△", "▲", "▼", "◀", "▶", "L1", "R1", "☰"}) check(drawn(s), s + " is there in a menu");
        for (String s : new String[] {"PAD", "OPT", "ON", "OFF"}) check(!drawn(s), s + " is not");
        check(c.layout.hidden[STICK] && c.layout.hidden[STICK + 1], "nor the sticks"); log();
        tap(0, 8); tap(0, 9); tap(0, Controls.LEFT); tap(0, Controls.RIGHT); tap(0, CROSS); same(log(), "+up -up +down -down +left -left +right -right +cross -cross", "arrows and ✕ answer where they are drawn");
        down(0, 9); c.screen(Controls.PLAY); look(); same(now(), "", "a finger that is down when the menu goes lets go"); up(0); check(c.layout == mine, "a battle or the hub: all the buttons"); log();
        down(0, CROSS); c.screen(Controls.IN_MENU); look(); same(now(), "cross", "✕ keeps its place, and the finger on it"); c.screen(Controls.PLAY); look(); same(now(), "cross", "both ways"); up(0); same(now(), "", "until it is lifted"); log();
        down(0, STICK); move(0, c.px(STICK) + c.pr(STICK), c.py(STICK)); check(file("lx=255"), "steering"); c.screen(Controls.IN_MENU); check(file("lx=128"), "the stick goes, and with it the steering"); up(0); c.screen(Controls.PLAY); log();
        c.screen(Controls.IN_MENU); race(true); check(c.layout == mine, "a race: all of them, whatever was said last"); c.view(DRIVE); check(drawn("R1") && !drawn("✕"), "or the driving view");
        race(false); c.screen(Controls.IN_MENU); look(); check(drawn("▲") && drawn("✕") && !drawn("PAD"), "the pause menu after it"); race(true); check(!drawn("▲"), "and back"); race(false);
        c.view(NOTHING); check(!drawn("▲") && !drawn("✕") && drawn("☰"), "hidden stays hidden"); c.view(ALL);
        c.reload(); look(); check(drawn("▲") && !drawn("PAD"), "after the editor still the menu's"); c.screen(Controls.PLAY); check(drawn("PAD"), "and all of them after it");
        Game g = game(); g.whenScreen(c::screen); g.line("Screen: menu"); run(); check(!drawn("PAD"), "the loader's word: a menu"); g.line("Screen: play"); run(); check(drawn("PAD"), "and play");
        g.line("Screen: menu"); run(); c.few(false); check(drawn("PAD"), "turned off in a menu"); g.line("Screen: play"); run();
        for (Controls.Layout base : new Controls.Layout[] {new Controls.Layout(), Controls.Layout.compact()}) for (int[] size : new int[][] {{2480, 1116}, {1920, 1080}, {1280, 720}, {1600, 1200}}) {
            Controls.Layout d = base.menus(); c.size(size[0], size[1]); c.editing = true; Controls.Layout was = c.layout; c.layout = d;
            for (int i = 0; i < Controls.CONTROLS.length; ++i) if (!d.hidden[i]) {
                check(c.px(i) - c.pr(i) >= 0 && c.px(i) + c.pr(i) <= size[0] && c.py(i) - c.pr(i) >= 0 && c.py(i) + c.pr(i) <= size[1], Controls.NAMES[i] + " is whole on the screen");
                for (int j = 0; j < i; ++j) if (!d.hidden[j]) check(Math.hypot(c.px(i) - c.px(j), c.py(i) - c.py(j)) >= c.pr(i) + c.pr(j), Controls.NAMES[i] + " and " + Controls.NAMES[j] + " are apart");
            }
            c.editing = false; c.layout = was;
        }
        fingers.clear(); log();
    }
    /** A scene of the game: △ alone; its loading: nothing; a touch beside it brings the way out for a while. The arrows beside the stick, and what the game draws at the edges. */
    static void scenes() throws Exception {
        final int STICK = Controls.LSTICK, TRIANGLE = 3; final String[] ALL = {"✕", "○", "□", "L1", "R1", "L2", "R2", "▲", "▼", "◀", "▶", "PAD", "OPT", "☰", "ON", "OFF"};
        off(); race(false); c.view(Controls.ALL); c.few(true); c.reload(); look(); Controls.Layout mine = c.layout; boolean[] quiet = {true}; c.whenQuiet(q -> quiet[0] = q); check(!quiet[0], "play: the button at the top stays");
        for (int i = 8; i < 12; ++i) { check(!drawn(Controls.CONTROLS[i].label), "no arrows beside the left stick"); down(0, i); same(now(), "", "nor do they answer"); up(0); }
        c.layout.hidden[STICK] = true; check(drawn("▲") && drawn("▶"), "without the stick they are there"); c.layout.hidden[STICK] = false; log();
        c.screen(Controls.SCENE); look(); check(quiet[0] && drawn("△"), "a scene: △"); for (String s : ALL) check(!drawn(s), s + " is gone");
        tap(0, TRIANGLE); same(log(), "+triangle -triangle", "△ skips it"); check(quiet[0], "and brings nothing else");
        float x = c.getWidth() * .5f, y = c.getHeight() * .5f; c.circles(); check(c.circles().size() > 10, "the measurement panel keeps clear of what comes back"); check(quiet[0] && !drawn("✕"), "asking changes nothing");
        down(5, x, y); check(!quiet[0] && drawn("✕") && drawn("☰") && drawn("▲"), "a touch beside it: the buttons of the menus"); same(now(), "", "it presses nothing");
        move(5, c.px(CROSS), c.py(CROSS)); same(now(), "", "nor when it slides onto one"); up(5);
        tap(0, CROSS); same(log(), "+cross -cross", "the next one does"); c.unpeek(); check(quiet[0] && !drawn("✕") && drawn("△"), "after a while they are gone again");
        c.screen(Controls.LOADING); look(); check(quiet[0] && !drawn("△"), "loading: not even △"); for (String s : ALL) check(!drawn(s), s + " is gone, loading");
        down(5, c.layout.x[CROSS] * c.getHeight() + c.getWidth(), (1 - c.layout.y[CROSS]) * c.getHeight()); same(now(), "", "a touch where a button will be brings it, pressing nothing"); check(drawn("✕"), "there"); up(5);
        c.screen(Controls.SCENE); check(quiet[0], "another screen: only what it needs"); c.screen(Controls.PLAY); check(!quiet[0] && c.layout == mine, "the countdown: all of them"); log();
        c.screen(Controls.SCENE); c.few(false); check(!quiet[0] && c.layout == mine && drawn("▲"), "who wants all the buttons has them"); c.few(true); race(true); check(!quiet[0] && c.layout == mine, "a race"); race(false); c.screen(Controls.PLAY);
        Game g = game(); set(g, Game.class, "screen", Controls.LOADING); g.whenScreen(c::screen); check(quiet[0], "until the loader says anything the program is loading"); for (String[] s : new String[][] {{"scene", "true"}, {"loading", "true"}, {"menu", "false"}, {"play", "false"}, {"scene", "true"}, {"something new", "false"}}) { g.line("Screen: " + s[0]); run(); check(quiet[0] == s[1].equals("true"), "the loader's word: " + s[0]); }
        /* the racers' pictures and the player's place: x to .24 of the height, from .34 down to the edge (seen on the phone) */
        for (Controls.Layout l : new Controls.Layout[] {new Controls.Layout(), Controls.Layout.driving()}) { Controls.Layout was = c.layout; c.size(2480, 1116); c.editing = true; c.layout = l;
            for (int i = 0; i < Controls.CONTROLS.length; ++i) if (!l.hidden[i] && c.px(i) < 1240) check(c.px(i) - c.pr(i) >= .235f * 1116 || c.py(i) + c.pr(i) <= .345f * 1116, Controls.NAMES[i] + " leaves the racers' pictures free");
            c.editing = false; c.layout = was; }
        java.util.Properties p = new Controls.Layout().toProperties(); p.setProperty("lstick", "0.27,0.3,1.2,1.0,0"); Controls.Layout l = Controls.Layout.from(p, new Controls.Layout()); check(l.x[STICK] == .41f && l.size[STICK] == 1.2f, "a layout saved with the old place gets the new one, and keeps its size");
        p.setProperty("lstick", "0.33,0.3,1.0,1.0,0"); check(Controls.Layout.from(p, new Controls.Layout()).x[STICK] == .33f, "a place the player chose stays");
        c.few(false); fingers.clear(); log();
    }
    static void drawing() throws Exception {
        off(); Canvas k = new Canvas(); c.draw(k);
        check(k.amber.isEmpty() && k.texts.contains("OFF") && !k.texts.contains("ON"), "off: the word OFF, no amber");
        down(0, SQUARE); check(!amber(SQUARE), "a pressed ordinary button is not amber"); up(0);
        turn(); check(amber(Controls.SWITCH) && !amber(CROSS), "on: the switch is amber, nothing else"); check(drawn("ON") && !drawn("OFF"), "the word ON");
        tap(0, CROSS); check(amber(CROSS) && !amber(L2) && drawn("✕"), "held X is amber and keeps its sign, L2 is not");
        turn(); check(!amber(CROSS) && !amber(Controls.SWITCH), "off: plain again");
        turn(); tap(0, CROSS); race(false); k = new Canvas(); c.draw(k); check(k.amber.isEmpty() && !k.texts.contains("ON") && !k.texts.contains("OFF"), "no race: no switch, no amber");
        c.editing = true; k = new Canvas(); c.draw(k); check(k.texts.contains("OFF"), "in the editor it is there to be moved");
    }

    /** Thousands of made-up touches, races that begin and end, against a plain model of who presses what. */
    static void random(boolean some) throws Exception {
        Random rnd = new Random(20261223);
        menu();
        if (some) for (int i = 0; i < 16; ++i) c.layout.sticky[i] = i != OPTIONS && i % 2 == 0;
        boolean[] st = c.layout.sticky;
        boolean racing = false, on = false;
        boolean[] held = new boolean[16];
        TreeMap<Integer, Integer> at = new TreeMap<>(); // finger -> the button it presses, or 100 + the button it tapped
        int bad = 0, presses = 0, lets = 0, races = 0, most = 0;
        for (int n = 0; n < 12000; ++n) {
            int f = rnd.nextInt(5), what = rnd.nextInt(200), b = -1;
            boolean end = false, stop = false; // end: Sticky Hold goes off; stop: everything is let go of
            if (what == 0) { c.release(); look(); fingers.clear(); stop = true; }
            else if (what == 1 && !fingers.isEmpty()) { send(MotionEvent.CANCEL, fingers.firstKey()); fingers.clear(); stop = true; }
            else if (what == 2 || what == 3 && !racing) { racing = !racing; race(racing); if (racing) ++races; end = true; }
            else if (fingers.containsKey(f)) { up(f); at.remove(f); }
            else {
                b = rnd.nextInt(17);
                down(f, b == 16 ? Controls.SWITCH : b);
                if (b == OPTIONS || b == 16 && on) end = true;
            }
            if (stop) { at.clear(); end = true; }
            if (end) { for (Map.Entry<Integer, Integer> e : at.entrySet()) if (e.getValue() >= 100 && held[e.getValue() - 100]) e.setValue(e.getValue() - 100); Arrays.fill(held, false); on = false; }
            else if (b == 16 && racing) { on = true; for (Map.Entry<Integer, Integer> e : at.entrySet()) if (e.getValue() < 100 && st[e.getValue()]) { held[e.getValue()] = true; e.setValue(100 + e.getValue()); } }
            if (b >= 0 && b < 16) { if (on && st[b]) { held[b] = !held[b]; at.put(f, 100 + b); } else at.put(f, b); }
            TreeSet<String> want = new TreeSet<>();
            int count = 0;
            for (int i = 0; i < 16; ++i) { if (held[i]) ++count; if (held[i] || at.containsValue(i)) want.add(Controls.NAMES[i]); }
            most = Math.max(most, count);
            if (!want.equals(pressed) || c.hold.on() != on || !racing && c.hold.anyHeld()) { if (++bad < 4) System.out.println("step " + n + ": " + pressed + ", expected " + want); }
        }
        c.release(); look();
        same(bad, 0, "random touches and races: the game sees exactly the held and the touched buttons");
        check(races > 20 && most > (some ? 2 : 4), races + " races, up to " + most + " buttons held at once");
        TreeSet<String> open = new TreeSet<>();
        for (String s : seen) { String b = s.substring(1); if (s.charAt(0) == '+') { ++presses; check(open.add(b), "no second press of " + b); } else { ++lets; check(open.remove(b), "no release without a press of " + b); } }
        check(open.isEmpty() && presses == lets && presses > 1000, presses + " presses, " + lets + " releases, none left over");
    }
}

/** Stand-in for the pause menu's own look: the same choices in a plain list, answered by the test. */
final class GameMenu {
    static void show(android.content.Context c, String title, String[] items, java.util.function.IntConsumer chosen, Runnable closed) {
        new Popup(c).setTitle(title).setItems(items, (d, i) -> chosen.accept(i)).setOnDismissListener(d -> closed.run()).show();
    }
}

/** Stand-ins for what is only looks: letters, leaning buttons and the moving picture. */
final class Look {
    static void title(android.widget.TextView t) { }
    static void menu(android.widget.TextView t, int size) { }
    static android.graphics.drawable.Drawable slant(android.content.Context c, int top, int bottom, int edge, boolean glow) { return null; }
}
final class PanelBack extends android.view.View { PanelBack(android.content.Context c, boolean side) { super(c); } }

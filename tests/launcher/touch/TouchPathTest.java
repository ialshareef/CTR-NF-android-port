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

/** Toggle Hold along the way a touch really takes: touch events into the app's own pad view (Controls.onTouchEvent) and
 *  game screen (MainActivity), and out of them the pad file, read here by the loader's rules (read_inject in
 *  runtime_pad.c): that file is all the game knows of the touch controls. Android itself is stood in for by the small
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
    static Object fileKey;

    /** One look of the game at the pad file, after every event. */
    static void look() throws Exception {
        if (!pad.isFile()) return;
        Object key = Files.readAttributes(pad.toPath(), "unix:ino,ctime").toString();
        if (!key.equals(fileKey)) { ++writes; fileKey = key; }
        String text = new String(Files.readAllBytes(pad.toPath()), "US-ASCII");
        List<String> names = Arrays.asList(Controls.NAMES).subList(0, 16);
        TreeSet<String> now = new TreeSet<>();
        for (String t : text.trim().split("\\s+")) {
            if (names.contains(t)) check(now.add(t), "a button is named once in the pad file: " + text.trim());
            else check(t.matches("(lx|ly|rx|ry|l2|r2)=\\d+"), "a word the game knows: " + t);
        }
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

    /** The stored layout with Toggle Hold on these buttons, and a new pad view reading it. */
    static Controls.Layout layout(int... hold) throws Exception {
        Controls.Layout l = new Controls.Layout();
        for (int b : hold) l.hold.set(b, true);
        Controls.save(dir(), "default", l);
        return l;
    }
    static File dir() { File d = Controls.layoutDir(new Context()); return d; }
    static void fresh(int... hold) throws Exception {
        layout(hold);
        fingers.clear(); pressed.clear(); seen.clear(); fileKey = null; screen = null;
        pad.delete();
        c = new Controls(new Context(), pad);
        c.size(2480, 1116);
        c.release();
        look();
        writes = 0;
    }

    /** The app cannot see the end of a race: wherever a layout has put OFF, it is on the screen and lets go. */
    static void offAlwaysAnswers() throws Exception {
        int off = Controls.RELEASE;
        for (int[] size : new int[][] {{2480, 1116}, {1920, 1080}, {1280, 720}, {2400, 1080}, {1600, 1200}}) for (boolean compact : new boolean[] {false, true}) {
            fresh(CROSS);
            c.size(size[0], size[1]);
            Controls.Layout l = compact ? Controls.Layout.compact() : new Controls.Layout();
            l.hold.set(CROSS, true);
            c.layout = l;
            String where = size[0] + "x" + size[1] + (compact ? " compact" : "");
            check(c.px(off) - c.pr(off) >= 0 && c.px(off) + c.pr(off) <= size[0] && c.py(off) - c.pr(off) >= 0 && c.py(off) + c.pr(off) <= size[1], "OFF is whole on the screen, " + where);
            if (size[0] * 9 >= size[1] * 16) for (int[] p : c.overlaps()) // (on a 4:3 tablet the built-in layouts are crowded: there OFF answers first)
                check(p[0] != off && p[1] != off, "OFF has its place to itself, " + where);
            tap(0, CROSS); same(now(), "cross", "held, " + where); tap(0, off); same(now(), "", "OFF lets go, " + where);
        }
        for (int over = 0; over < Controls.CONTROLS.length; ++over) { // put exactly on another control, small and faint, and set as hidden in the file
            if (over == off) continue;
            int hold = over == L2 ? SQUARE : L2;
            fresh(hold);
            Properties p = c.layout.toProperties();
            p.setProperty("toggle", c.layout.x[over] + "," + c.layout.y[over] + ",0.5,0.1,1");
            c.layout = Controls.Layout.from(p, new Controls.Layout());
            check(c.layout.shown(off), "OFF cannot be hidden");
            tap(0, hold); same(now(), Controls.NAMES[hold], "held"); log();
            down(1, off); same(now(), "", "OFF on top of " + Controls.NAMES[over] + " lets go"); same(log(), "-" + Controls.NAMES[hold], "and presses nothing else"); up(1); same(log(), "", "nothing after it");
            if (over < 16) { tap(0, over); same(log(), "+" + Controls.NAMES[over] + " -" + Controls.NAMES[over], "with nothing held, " + Controls.NAMES[over] + " under it works as before"); }
        }
        fresh(CROSS); // a finger already on another button or steering, in play when the race ends
        tap(0, CROSS); down(0, Controls.LSTICK); down(1, R1); tap(2, off); same(now(), "r1", "OFF with two other fingers down"); up(1); up(0);
    }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        File home = Files.createTempDirectory("touch").toFile();
        Context.home = home;
        new File(home, "inner").mkdirs();
        pad = Game.pad(new Context());

        asked();
        normal();
        independent();
        fingersThatMove();
        offAlwaysAnswers();
        releases();
        lifecycle();
        drawing();
        random();

        try (java.util.stream.Stream<java.nio.file.Path> all = Files.walk(home.toPath())) { all.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        System.out.println("TouchPathTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    /** What was asked for: ✕ stays, D-pad down + jump beside it, ✕ again lets go. */
    static void asked() throws Exception {
        fresh(CROSS);
        down(0, CROSS); same(log(), "+cross", "a touch on X presses it at once");
        up(0); same(log(), "", "the finger lifts: nothing changes"); same(now(), "cross", "X is still pressed");
        int w = writes;
        down(0, DOWN); down(1, R1); same(now(), "cross down r1", "D-pad down and jump together while X is held");
        up(1); up(0); same(log(), "+down +r1 -r1 -down", "both released, X untouched"); same(now(), "cross", "X still pressed after the U-turn");
        same(writes - w, 4, "one new pad file for each change");
        down(0, DOWN); tap(1, R1); tap(1, R1); up(0); same(log(), "+down +r1 -r1 +r1 -r1 -down", "jumping twice in the turn");
        down(0, CROSS); same(log(), "-cross", "the second touch releases X at once");
        up(0); same(log(), "", "and its finger lifting does nothing more"); same(now(), "", "nothing is pressed");
        tap(0, CROSS); tap(0, CROSS); tap(0, CROSS); same(log(), "+cross -cross +cross", "every tap turns it over once");
        for (String b : pressed) check(b.equals("cross"), "only X is ever sent by X");

        // The stick steers with one thumb meanwhile.
        fresh(CROSS);
        down(0, Controls.LSTICK); tap(1, CROSS); move(0, c.px(16) - 150, c.py(16)); down(1, DOWN); down(2, R1);
        same(now(), "cross down r1", "held X, steering, D-pad down and jump");
        String text = new String(Files.readAllBytes(pad.toPath()));
        check(!text.contains("lx=128") && text.contains("ly=128"), "and the stick is off its middle: " + text.trim());
        up(2); up(1); up(0); same(now(), "cross", "all fingers gone: X alone");
        check(new String(Files.readAllBytes(pad.toPath())).contains("lx=128"), "the stick is centred again");
    }

    static void normal() throws Exception {
        for (int[] hold : new int[][] {{}, {CROSS}}) {
            fresh(hold);
            for (int i = hold.length; i < 16; ++i) {
                String n = Controls.NAMES[i];
                down(0, i); same(now(), n, "normal button pressed");
                up(0); same(log(), "+" + n + " -" + n, "normal button, " + (hold.length == 0 ? "no" : "one") + " Toggle Hold button in the layout");
            }
        }
        fresh();
        check(!c.layout.shown(Controls.RELEASE), "no OFF button in a layout without Toggle Hold");
        down(0, Controls.RELEASE); same(log(), "", "and its place presses nothing"); up(0);
    }

    static void independent() throws Exception {
        for (int i = 0; i < 16; ++i) { // any button can be one
            fresh(i);
            tap(0, i); same(log(), "+" + Controls.NAMES[i], "held"); tap(0, i); same(log(), "-" + Controls.NAMES[i], "released");
        }
        fresh(CROSS, SQUARE, L2);
        tap(0, CROSS); tap(0, L2); same(now(), "cross l2", "two held buttons");
        tap(0, CROSS); same(now(), "l2", "one released, the other stays");
        tap(0, SQUARE); tap(0, CROSS); same(now(), "cross l2 square", "three");
        same(log(), "+cross +l2 -cross +square +cross", "each on its own");
        down(0, Controls.RELEASE); same(now(), "", "OFF releases all of them at once"); same(log(), "-cross -l2 -square", "each once"); up(0); same(log(), "", "lifting off OFF does nothing");
        down(0, CROSS); down(1, SQUARE); same(now(), "cross square", "two fingers at the same time"); up(1); up(0); same(now(), "cross square", "both held");
        down(0, DOWN); tap(1, Controls.RELEASE); same(now(), "down", "OFF leaves the button under a finger alone"); up(0); same(now(), "", "none");
        tap(0, CROSS); log(); tap(0, OPTIONS); same(log(), "+options -cross -options", "OPTIONS opens the game's own pause screen: held buttons go with it, in one change"); same(now(), "", "none held there");
        fresh(CROSS, OPTIONS); tap(0, CROSS); tap(0, OPTIONS); same(now(), "options", "OPTIONS itself can be held"); tap(0, OPTIONS); same(now(), "", "and released");
    }

    static void fingersThatMove() throws Exception {
        fresh(CROSS);
        float x = c.px(CROSS), y = c.py(CROSS), r = c.pr(CROSS);
        down(0, x, y); int w = writes;
        for (int i = 0; i < 40; ++i) move(0, x + (i % 5) * r / 10, y - (i % 3) * r / 10);
        same(writes - w, 0, "a finger that trembles on the button writes nothing"); up(0); same(log(), "+cross", "one tap");
        down(0, x, y); move(0, x + r * 1.1f, y); move(0, x, y); move(0, x, y + r * 3); up(0); same(log(), "-cross", "a finger that leaves the button and comes back is still one tap");
        down(0, SQUARE); move(0, x, y); same(now(), "cross", "slid from square onto X: pressed while the finger is there"); up(0); same(log(), "+square +cross -square -cross", "and released with it");
        tap(0, CROSS); log(); down(0, SQUARE); move(0, x, y); move(0, c.px(SQUARE), c.py(SQUARE)); up(0); same(now(), "cross", "sliding over a held X does not release it");
        same(log(), "+square -square +square -square", "and sends no second press of it");
        tap(0, CROSS); down(0, CROSS); move(0, c.px(1), c.py(1)); same(now(), "circle cross", "a tap that slides on to circle: X stays held, circle under the finger"); up(0); same(now(), "cross", "then X alone");
        log(); down(0, CROSS); down(1, CROSS); same(log(), "-cross +cross", "two fingers one after the other are two taps"); up(0); up(1); same(now(), "cross", "held after them");
        c.release(); look(); log();
        // The measurement panel takes a finger that turns out to be a drag.
        down(0, CROSS); c.forget(0); look(); same(now(), "", "a drag of the measurement panel leaves no button held"); up(0); same(now(), "", "nor when it ends");
    }

    interface Step { void run() throws Exception; }
    /** Two buttons held and one under a finger; after the step the game must see nothing pressed, each released once. */
    static void lets(String what, Step step) throws Exception {
        MainActivity s = screen;
        fingers.clear();
        tap(0, CROSS); tap(0, L2); down(0, SQUARE); same(now(), "cross l2 square", what + ": before"); log();
        step.run(); look();
        same(now(), "", what + ": nothing pressed"); same(log(), "-cross -l2 -square", what + ": each released once");
        if (!fingers.isEmpty() && screen == s) { up(0); same(log(), "", what + ": the finger that lifts later releases nothing twice"); }
        fingers.clear();
        c.dispatchWindowFocusChanged(true);
    }
    /** The pad view alone. */
    static void releases() throws Exception {
        fresh(CROSS, L2);
        lets("touch cancelled by Android", () -> send(MotionEvent.CANCEL, 0));
        lets("window loses the focus", () -> c.dispatchWindowFocusChanged(false));
        lets("view hidden", () -> c.setVisibility(View.GONE)); c.setVisibility(View.VISIBLE);
        lets("view taken off the screen", () -> c.detach());
        lets("touch controls hidden", () -> c.setTouchHidden(true));
        tap(0, CROSS); same(now(), "", "hidden: a tap holds nothing"); c.setTouchHidden(false); look(); same(now(), "", "shown again: still nothing held");
        lets("reload", () -> c.reload());
        lets("another layout chosen", () -> { Controls.setActive(dir(), "compact"); c.reload(); });
        check(!c.layout.hold.on(CROSS), "the other layout has its own choice"); down(0, CROSS); up(0); same(log(), "+cross -cross", "X is normal there");
        Controls.setActive(dir(), "default"); c.reload(); look(); same(now(), "", "back in the first layout: nothing held"); tap(0, CROSS); tap(0, CROSS); same(log(), "+cross -cross", "and Toggle Hold works again");
        tap(0, CROSS); log(); c.gamepad(""); look(); same(log(), "-cross", "a controller is used: the hidden touch buttons hold nothing");
        tap(0, CROSS); c.gamepad("circle"); look(); same(now(), "circle", "a controller's own button goes on"); c.gamepad(""); look(); same(now(), "", "until it is let go");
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
        fresh(CROSS, L2);
        Game game = (Game) raw(Game.class);
        Game.current = game;
        paused = on -> { try { set(game, Game.class, "stopped", on); } catch (Exception e) { throw new RuntimeException(e); } }; // the state it is about to be asked for: no signal to a process
        MainActivity a = screen = new MainActivity();
        FrameLayout root = new FrameLayout(a);
        c = new Controls(a, pad); c.size(2480, 1116);
        root.size(2480, 1116); root.addView(c); a.content = c;
        java.lang.reflect.Method menu = MainActivity.class.getDeclaredMethod("showMenu"); menu.setAccessible(true);
        c.onMenu(() -> { try { menu.invoke(a); } catch (Exception e) { throw new RuntimeException(e.getCause()); } });
        set(a, MainActivity.class, "root", root); set(a, MainActivity.class, "controls", c); set(a, MainActivity.class, "gamepad", new Gamepad(a));
        QuickPanel[] quick = new QuickPanel[1];
        quick[0] = new QuickPanel(a, root, c, new QuickPanel.Host() {
            @Override public boolean ready() { return true; }
            @Override public void toggleTouch() { c.setTouchHidden(!c.touchHidden()); }
            @Override public boolean indicators() { return false; }
            @Override public void indicators(boolean on) { }
            @Override public PerfOverlay overlay() { return null; }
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

        tap(0, CROSS); log(); paused.accept(true);
        tap(0, Controls.MENU); while (!View.later.isEmpty()) View.later.poll().run(); look();
        same(log(), "-cross", "the menu button: X released"); same(now(), "", "in the menu nothing is pressed");
        AlertDialog.last.choose(1); check(Context.started != null && Context.started.to == ControlsEditor.class, "on to the editor"); a.onPause(); look(); same(now(), "", "in the editor nothing is pressed");
        layout(R1); front.run(); same(now(), "", "back with the edited layout: nothing held"); log();
        tap(0, R1); tap(0, CROSS); same(log(), "+r1 +cross -cross", "the edited choice counts: R1 is held, X is normal"); tap(0, R1);
        layout(CROSS, L2); c.reload(); log();

        lets("a controller key", () -> { a.dispatchKeyEvent(new KeyEvent(KeyEvent_DOWN, 96)); a.dispatchKeyEvent(new KeyEvent(KeyEvent_UP, 96)); c.release(); });
        tap(0, CROSS); tap(0, L2); down(1, DOWN); log(); quick[0].open(); look(); check(quick[0].isOpen(), "the quick panel opens"); same(log(), "-cross -l2", "the quick panel releases what is held, not what a finger presses"); up(1); quick[0].close();

        tap(0, CROSS); tap(0, L2); log(); paused.accept(true); a.onBackPressed(); AlertDialog.last.choose(2); look(); same(log(), "-cross -l2", "Exit Game asks: released"); paused.accept(false); AlertDialog.last.yes(); look();
        same(now(), "", "while the game ends: nothing pressed"); check(c.getVisibility() == View.GONE, "the touch controls are gone");
        fingers.clear(); View.later.clear(); screen = null; Game.current = null;
    }
    static final int KeyEvent_DOWN = 0, KeyEvent_UP = 1;

    static boolean amber(int control) {
        Canvas k = new Canvas(); c.draw(k);
        for (float[] p : k.amber) if (Math.hypot(p[0] - c.px(control), p[1] - c.py(control)) < 1) return true;
        return false;
    }
    static void drawing() throws Exception {
        fresh(CROSS, L2);
        check(!amber(CROSS) && !amber(L2), "nothing held: no amber");
        tap(0, CROSS); check(amber(CROSS) && !amber(L2), "held X is amber, L2 is not");
        down(0, SQUARE); check(!amber(SQUARE), "a pressed normal button is not"); up(0);
        Canvas k = new Canvas(); c.draw(k); check(k.texts.contains("OFF") && k.texts.contains("✕"), "OFF is drawn, and X keeps its sign");
        tap(0, Controls.RELEASE); check(!amber(CROSS), "released: plain again");
        fresh(); k = new Canvas(); c.draw(k); check(!k.texts.contains("OFF") && k.amber.isEmpty(), "a layout without Toggle Hold is drawn without OFF");
    }

    /** Thousands of made-up touches against a plain model: what is pressed is what is held plus what a finger is on. */
    static void random() throws Exception {
        Random rnd = new Random(20261223);
        fresh(CROSS, L2, R1);
        boolean[] held = new boolean[16];
        TreeMap<Integer, Integer> on = new TreeMap<>(); // finger -> normal button under it
        int bad = 0, presses = 0, lets = 0;
        for (int n = 0; n < 6000; ++n) {
            int f = rnd.nextInt(5), what = rnd.nextInt(200);
            if (what == 0) { c.release(); look(); fingers.clear(); on.clear(); Arrays.fill(held, false); }
            else if (what == 1 && !fingers.isEmpty()) { send(MotionEvent.CANCEL, fingers.firstKey()); fingers.clear(); on.clear(); Arrays.fill(held, false); }
            else if (fingers.containsKey(f)) { up(f); on.remove(f); }
            else {
                int b = rnd.nextInt(17); if (b == 16) b = Controls.RELEASE;
                down(f, b);
                if (b == Controls.RELEASE) Arrays.fill(held, false);
                else { if (b == OPTIONS) Arrays.fill(held, false); if (b == CROSS || b == L2 || b == R1) held[b] = !held[b]; else on.put(f, b); }
            }
            TreeSet<String> want = new TreeSet<>();
            for (int b = 0; b < 16; ++b) if (held[b] || on.containsValue(b)) want.add(Controls.NAMES[b]);
            if (!want.equals(pressed)) ++bad;
        }
        c.release(); look();
        same(bad, 0, "random touches: the game sees exactly the held and the touched buttons");
        TreeSet<String> open = new TreeSet<>();
        for (String s : seen) { String b = s.substring(1); if (s.charAt(0) == '+') { ++presses; check(open.add(b), "no second press of " + b); } else { ++lets; check(open.remove(b), "no release without a press of " + b); } }
        check(open.isEmpty() && presses == lets && presses > 1000, presses + " presses, " + lets + " releases, none left over");
    }
}

package dev.ctrnf.testapp;

import java.util.Properties;

/** Sticky Hold's rules (HoldToggle): nothing without a race. And that touch layouts saved by any earlier version still
 *  open as they were. The touches themselves: touch/TouchPathTest.java. Run: tests/launcher/run.sh */
public class HoldToggleTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static String names(Controls.Layout l) { StringBuilder s = new StringBuilder(); for (int i = 0; i < 16; ++i) if (l.sticky[i]) s.append(s.length() == 0 ? "" : " ").append(Controls.NAMES[i]); return s.toString(); }
    static final int CROSS = 0, SQUARE = 2, R1 = 7, DOWN = 9;

    public static void main(String[] args) {
        check(Controls.NAMES[CROSS].equals("cross") && Controls.NAMES[DOWN].equals("down") && Controls.SWITCH >= HoldToggle.BUTTONS && Controls.LSTICK == HoldToggle.BUTTONS, "the switch, the sticks and the menu are no pad buttons");

        HoldToggle h = new HoldToggle(i -> true); // every button chosen
        check(!h.racing() && !h.on(), "at first: no race, off");
        h.turn(); check(!h.on(), "without a race it cannot be turned on");
        for (int i = 0; i < 16; ++i) { h.tap(i); check(!h.on(i) && !h.held(i), "nor anything held: " + i); }
        h.racing(true); check(h.racing() && !h.on() && !h.on(CROSS), "a race: there is a switch, and it is off");
        h.tap(CROSS); check(!h.held(CROSS) && !h.anyHeld(), "off: a tap holds nothing");
        h.turn(); check(h.on() && !h.anyHeld(), "on: nothing held by that alone");
        for (int i = -1; i <= Controls.SWITCH; ++i) check(h.on(i) == (i >= 0 && i < 16 && i != HoldToggle.OPTIONS), "on works on every pad button except OPTIONS: " + i);
        h.tap(CROSS); check(h.held(CROSS) && !h.held(R1) && h.anyHeld(), "a tap holds this one alone");
        h.tap(R1); h.tap(CROSS); check(!h.held(CROSS) && h.held(R1), "the second tap releases this one alone");
        h.tap(CROSS); h.turn(); check(!h.on() && !h.anyHeld(), "off: all released");
        h.turn(); h.tap(CROSS); h.off(); check(!h.on() && !h.anyHeld() && h.racing(), "off() is off, not a turn"); h.off(); check(!h.on(), "also twice");
        h.turn(); h.tap(CROSS); h.racing(false); check(!h.on() && !h.anyHeld() && !h.racing(), "the race is over: off, all released");
        h.racing(true); check(!h.on() && !h.anyHeld(), "the next race starts off, also when it was left on");
        h.turn(); h.tap(-1); h.tap(16); h.release(99); check(!h.held(16) && !h.held(-1) && !h.anyHeld(), "sticks and nothing: no effect");

        // ---- only the chosen buttons ----
        boolean[] want = new boolean[16];
        h = new HoldToggle(i -> want[i]);
        h.racing(true); h.turn();
        for (int i = 0; i < 16; ++i) { h.tap(i); check(!h.on(i) && !h.held(i), "on, none chosen: ordinary " + i); }
        for (int set = 0; set < 1 << 16; set += 97) { // any combination
            for (int i = 0; i < 16; ++i) want[i] = (set >> i & 1) != 0;
            h.off(); h.turn();
            boolean ok = true;
            for (int i = 0; i < 16; ++i) h.tap(i);
            for (int i = 0; i < 16; ++i) ok &= h.held(i) == (want[i] && i != HoldToggle.OPTIONS);
            if (!ok) check(false, "chosen " + Integer.toBinaryString(set));
        }
        h.turn(); check(!h.anyHeld(), "off releases whatever was chosen");

        // ---- the choice in a layout ----
        Controls.Layout c = new Controls.Layout();
        check(names(c).equals("cross") && names(Controls.Layout.compact()).equals("cross"), "at first the accelerator alone: " + names(c));
        for (String s : new String[] {"", "cross", "square r1", "cross circle square triangle l2 l1 r2 r1 up down left right touchpad l3 r3"}) {
            Properties q = c.toProperties();
            q.setProperty("sticky", s);
            Controls.Layout back = Controls.Layout.from(Controls.Layout.from(q, new Controls.Layout()).copy().toProperties(), Controls.Layout.compact());
            check(names(back).equals(s), "stored and read again: '" + s + "', " + names(back));
        }
        Properties q = c.toProperties();
        q.setProperty("sticky", " r1  options lstick toggle menu nonsense ");
        check(names(Controls.Layout.from(q, new Controls.Layout())).equals("r1"), "never OPTIONS, a stick or the app's own buttons");
        q.remove("sticky"); check(names(Controls.Layout.from(q, new Controls.Layout())).equals("cross"), "a layout from before the choice: the accelerator");
        q.setProperty("hold", ""); check(names(Controls.Layout.from(q, new Controls.Layout())).equals("cross"), "1.2.0-beta.2 without a choice: the same");
        q.setProperty("hold", "square down"); check(names(Controls.Layout.from(q, new Controls.Layout())).equals("square down"), "1.2.0-beta.2's choice is kept");
        q.setProperty("sticky", "r1"); check(names(Controls.Layout.from(q, new Controls.Layout())).equals("r1"), "the new choice wins");

        // ---- layouts ----
        Controls.Layout l = new Controls.Layout();
        l.x[Controls.SWITCH] = -.5f;
        Properties p = l.toProperties();
        check(Controls.Layout.from(p, new Controls.Layout()).x[Controls.SWITCH] == -.5f && !p.containsKey("hold"), "the switch's place is stored, its state never");
        p.setProperty(Controls.NAMES[Controls.SWITCH], "-0.42,0.09,1,1,1");
        check(!Controls.Layout.from(p, new Controls.Layout()).hidden[Controls.SWITCH], "the switch cannot be hidden");
        for (int version = 0; version < 3; ++version) {
            Properties old = new Properties();
            for (int i = 0; i <= Controls.MENU; ++i) old.setProperty(Controls.NAMES[i], (Controls.CONTROLS[i].x + .01f) + "," + Controls.CONTROLS[i].y + ",1.2,0.8," + (i == SQUARE ? 1 : 0));
            if (version > 0) old.setProperty("toggle", "-0.5,0.2,1.1,1,0");
            if (version == 1) { // 0.9.0 to 1.2.0-beta.1: X switched to D-pad down
                old.setProperty("toggle.on", "1"); old.setProperty("toggle.primary", "cross"); old.setProperty("toggle.secondary", "down");
                old.setProperty("toggle.mode", "tap"); old.setProperty("toggle.default", "secondary");
            }
            if (version == 2) old.setProperty("hold", "cross down"); // 1.2.0-beta.2: each button chosen on its own
            Controls.Layout o = Controls.Layout.from(old, new Controls.Layout());
            boolean places = true;
            for (int i = 0; i <= Controls.MENU; ++i) places &= Math.abs(o.x[i] - (Controls.CONTROLS[i].x + .01f)) < 1e-6 && Math.abs(o.size[i] - 1.2f) < 1e-6 && Math.abs(o.alpha[i] - .8f) < 1e-6 && o.hidden[i] == (i == SQUARE);
            check(places, "earlier layout " + version + ": every place, size and hidden button as saved");
            check(o.x[Controls.SWITCH] == (version == 0 ? Controls.CONTROLS[Controls.SWITCH].x : -.5f), "the small button keeps the place it was given " + version);
        }
        System.out.println("HoldToggleTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

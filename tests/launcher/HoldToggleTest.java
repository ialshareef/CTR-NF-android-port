package dev.ctrnf.testapp;

import java.util.Properties;

/** Toggle Hold's settings (HoldToggle) and the touch layouts they are stored with (Controls.Layout), also layouts
 *  saved before it. The touches themselves: touch/TouchPathTest.java. Run: tests/launcher/run.sh */
public class HoldToggleTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final int CROSS = 0, SQUARE = 2, R1 = 7, DOWN = 9;

    public static void main(String[] args) {
        check(Controls.NAMES[CROSS].equals("cross") && Controls.NAMES[DOWN].equals("down") && Controls.RELEASE >= HoldToggle.BUTTONS && Controls.LSTICK == HoldToggle.BUTTONS, "OFF, the sticks and the menu are no pad buttons");

        HoldToggle h = new HoldToggle();
        check(!h.used() && !h.on(CROSS), "every button is normal at first");
        h.tap(CROSS); check(!h.held(CROSS) && !h.anyHeld(), "a normal button is never held");
        h.set(CROSS, true); h.set(R1, true);
        h.tap(CROSS); check(h.held(CROSS) && !h.held(R1) && h.anyHeld(), "a tap holds this one alone");
        h.tap(R1); h.tap(CROSS); check(!h.held(CROSS) && h.held(R1), "the second tap releases this one alone");
        h.set(R1, false); check(!h.held(R1) && !h.anyHeld(), "made normal while held: released");
        h.tap(CROSS); h.release(); check(!h.anyHeld() && h.on(CROSS), "release: nothing held, the choice stays");
        h.tap(-1); h.tap(16); h.release(99); check(!h.on(-1) && !h.held(16), "sticks and nothing: no effect");

        // ---- stored with the layout ----
        Controls.Layout l = new Controls.Layout();
        check(!l.hold.used() && !l.shown(Controls.RELEASE) && !Controls.Layout.compact().hold.used(), "built-in layouts: all normal, no OFF");
        l.hold.set(CROSS, true); l.hold.set(DOWN, true); l.hold.tap(CROSS); l.x[Controls.RELEASE] = -.5f;
        Properties p = l.toProperties();
        check(p.getProperty("hold").equals("cross down"), "stored by name: " + p.getProperty("hold"));
        Controls.Layout back = Controls.Layout.from(p, new Controls.Layout());
        check(back.hold.on(CROSS) && back.hold.on(DOWN) && !back.hold.on(SQUARE) && back.shown(Controls.RELEASE) && back.x[Controls.RELEASE] == -.5f, "round trip");
        check(!back.hold.anyHeld() && !l.copy().hold.anyHeld(), "what is held is never stored or copied");
        Controls.Layout copy = back.copy(); copy.hold.set(SQUARE, true);
        check(!back.hold.on(SQUARE) && copy.hold.on(CROSS), "a copy has its own choice");
        check(!EditorDraft.same(back, copy) && EditorDraft.same(back, back.copy()), "the editor sees the change");
        p.setProperty("hold", " lstick nothing cross  menu "); back = Controls.Layout.from(p, new Controls.Layout());
        check(back.hold.on(CROSS) && !back.hold.on(DOWN) && back.hold.used(), "unknown names are left out");
        p.setProperty(Controls.NAMES[Controls.RELEASE], "-0.42,0.09,1,1,1");
        check(!Controls.Layout.from(p, new Controls.Layout()).hidden[Controls.RELEASE], "OFF cannot be hidden");

        // ---- layouts saved by earlier versions ----
        for (int version = 0; version < 2; ++version) {
            Properties old = new Properties();
            for (int i = 0; i <= Controls.MENU; ++i) old.setProperty(Controls.NAMES[i], (Controls.CONTROLS[i].x + .01f) + "," + Controls.CONTROLS[i].y + ",1.2,0.8," + (i == SQUARE ? 1 : 0));
            if (version == 1) { // 0.9.0 to 1.2.0-beta.1: X switched to D-pad down
                old.setProperty("toggle", "-0.5,0.2,1.1,1,0");
                old.setProperty("toggle.on", "1"); old.setProperty("toggle.primary", "cross"); old.setProperty("toggle.secondary", "down");
                old.setProperty("toggle.mode", "tap"); old.setProperty("toggle.default", "secondary");
            }
            Controls.Layout o = Controls.Layout.from(old, new Controls.Layout());
            boolean places = true;
            for (int i = 0; i <= Controls.MENU; ++i) places &= Math.abs(o.x[i] - (Controls.CONTROLS[i].x + .01f)) < 1e-6 && Math.abs(o.size[i] - 1.2f) < 1e-6 && Math.abs(o.alpha[i] - .8f) < 1e-6 && o.hidden[i] == (i == SQUARE);
            check(places && !o.hold.used() && !o.shown(Controls.RELEASE), "earlier layout " + version + ": every place, size and hidden button as saved, all buttons normal");
            if (version == 1) check(o.x[Controls.RELEASE] == -.5f, "the small button keeps the place it was given");
        }
        System.out.println("HoldToggleTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

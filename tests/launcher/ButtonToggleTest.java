package dev.ctrnf.testapp;

import java.util.Properties;

/** The touch Button Toggle (ButtonToggle) and the touch layouts it is stored with (Controls.Layout): tap to toggle,
 *  hold to switch, the default function, latching (no button turns into the other while down), release on focus
 *  loss / pause / leaving the race, settings round trips, invalid settings, and layouts saved before the toggle
 *  existed (they load exactly as before, with the toggle off). No Android: the pad view itself (Controls.onTouchEvent)
 *  feeds these same calls and is not run here. Run: tests/launcher/run.sh */
public class ButtonToggleTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static final int CROSS = 0, CIRCLE = 1, SQUARE = 2, DOWN = 9, R1 = 7, L1 = 5;

    static ButtonToggle on(String mode, boolean startSecondary) {
        ButtonToggle t = new ButtonToggle();
        t.enabled = true; t.primary = CROSS; t.secondary = DOWN; t.mode = mode; t.startSecondary = startSecondary;
        return t;
    }

    public static void main(String[] args) {
        check(Controls.NAMES[CROSS].equals("cross") && Controls.NAMES[DOWN].equals("down") && Controls.NAMES[Controls.TOGGLE].equals("toggle"), "control names");
        check(Controls.TOGGLE >= ButtonToggle.BUTTONS && Controls.TOGGLE >= Controls.LSTICK, "the switch is never a pad button (not written to the pad file)");

        // ---- tap to toggle ----
        ButtonToggle t = on(ButtonToggle.TAP, false);
        check(t.active() && t.now() == CROSS, "tap: primary first");
        t.switchDown(); check(t.now() == CROSS, "tap: nothing changes while the finger is down");
        t.switchUp(true); check(t.now() == DOWN && t.secondaryNow(), "tap: a tap switches to the second function");
        t.switchDown(); t.switchUp(true); check(t.now() == CROSS, "tap: a second tap returns to the primary");
        t.switchDown(); t.switchUp(false); check(t.now() == CROSS, "tap: a finger slid off the switch is not a tap");
        t.switchUp(true); check(t.now() == DOWN, "tap: an extra up without a down still flips once and never goes negative");
        t.reset();

        // ---- hold to switch ----
        ButtonToggle h = on(ButtonToggle.HOLD, false);
        check(h.now() == CROSS, "hold: primary when the switch is not held");
        h.switchDown(); check(h.now() == DOWN, "hold: second while held");
        h.switchDown(); h.switchUp(true); check(h.now() == DOWN, "hold: two fingers on the switch, one lifts: still second");
        h.switchUp(true); check(h.now() == CROSS, "hold: released: back to primary (a tap does not latch in hold mode)");
        h.switchUp(true); check(h.now() == CROSS, "hold: extra up keeps the count at zero");

        // ---- default function ----
        ButtonToggle d = on(ButtonToggle.TAP, true);
        check(d.now() == DOWN, "default secondary: second first");
        d.switchDown(); d.switchUp(true); check(d.now() == CROSS, "default secondary: a tap gives the primary");
        ButtonToggle dh = on(ButtonToggle.HOLD, true);
        dh.switchDown(); check(dh.now() == CROSS, "default secondary, hold: holding gives the primary");
        dh.switchUp(true); check(dh.now() == DOWN, "default secondary, hold: release returns to the default");

        // ---- latching: a finger keeps its function until it lifts ----
        ButtonToggle l = on(ButtonToggle.HOLD, false);
        l.switchDown();
        check(l.press(1) == DOWN && l.sends(DOWN) && !l.sends(CROSS), "latch: finger on the button sends D-pad down while the switch is held");
        l.switchUp(true);
        check(l.sending(1) == DOWN && !l.sends(CROSS), "latch: releasing the switch does not turn the held D-pad down into cross");
        check(l.press(2) == CROSS && l.sends(CROSS) && l.sends(DOWN), "latch: a second finger landing now sends cross");
        l.lift(1); check(!l.sends(DOWN) && l.sends(CROSS), "latch: lifting finger 1 releases D-pad down only");
        l.lift(2); check(!l.sends(CROSS) && l.sending(2) == -1, "latch: lifting finger 2 releases cross");
        l.lift(7); check(!l.sends(CROSS) && !l.sends(DOWN), "latch: lifting an unknown finger is harmless");
        ButtonToggle lt = on(ButtonToggle.TAP, false);
        lt.press(3); lt.switchDown(); lt.switchUp(true);
        check(lt.sending(3) == CROSS && lt.now() == DOWN, "latch (tap): flipping while held keeps cross for that finger; the next touch gets D-pad down");
        lt.lift(3); check(!lt.sends(CROSS), "latch (tap): lift releases");

        // ---- focus loss, pause menu, leaving the race: Controls.release() -> reset() ----
        ButtonToggle f = on(ButtonToggle.HOLD, false);
        f.switchDown(); f.press(1); f.press(2);
        f.reset();
        check(!f.sends(CROSS) && !f.sends(DOWN) && f.sending(1) == -1, "focus loss: no button stays down");
        check(f.now() == CROSS, "focus loss: a held switch whose up never came is let go");
        ButtonToggle p = on(ButtonToggle.TAP, false);
        p.switchDown(); p.switchUp(true); p.press(4);
        p.reset();
        check(p.now() == CROSS && !p.sends(DOWN), "pause menu: back to the default function, the menu is not entered on D-pad down");
        p.switchDown(); p.switchUp(true);
        check(p.now() == DOWN, "after the pause: the switch works again");
        // A race -> menu -> race sequence: the touch ends normally, then the pad is released when the menu opens.
        ButtonToggle r = on(ButtonToggle.TAP, false);
        r.switchDown(); r.switchUp(true); int a = r.press(5); r.lift(5); r.reset(); int b = r.press(6); r.lift(6);
        check(a == DOWN && b == CROSS && !r.sends(CROSS) && !r.sends(DOWN), "race -> menu -> race: D-pad down in the race, cross after the menu, nothing held");

        // ---- other pairs ----
        ButtonToggle o = new ButtonToggle();
        o.enabled = true; o.primary = R1; o.secondary = L1; o.mode = ButtonToggle.TAP;
        check(o.active() && o.now() == R1, "pair R1/L1");
        o.switchDown(); o.switchUp(true); check(o.now() == L1, "pair R1/L1 switches");
        ButtonToggle bad = new ButtonToggle(); bad.enabled = true; bad.primary = CIRCLE; bad.secondary = CIRCLE;
        check(!bad.active(), "same button twice is not active");
        bad.secondary = 16; check(!bad.valid(), "a stick index is not a button");
        bad.secondary = SQUARE; bad.mode = "double"; check(!bad.valid(), "unknown mode is invalid");

        // ---- settings round trip, and settings from a hand-edited file ----
        ButtonToggle s = on(ButtonToggle.HOLD, true); s.primary = SQUARE; s.secondary = R1;
        Properties sp = new Properties(); s.store(sp, Controls.NAMES);
        ButtonToggle back = ButtonToggle.from(sp, Controls.NAMES);
        check(back.enabled && back.primary == SQUARE && back.secondary == R1 && ButtonToggle.HOLD.equals(back.mode) && back.startSecondary, "settings round trip");
        Properties junk = new Properties();
        junk.setProperty("toggle.on", "1"); junk.setProperty("toggle.primary", "lstick"); junk.setProperty("toggle.secondary", "nothing"); junk.setProperty("toggle.mode", "x");
        ButtonToggle j = ButtonToggle.from(junk, Controls.NAMES);
        check(j.enabled && j.primary == CROSS && j.secondary == DOWN && ButtonToggle.TAP.equals(j.mode) && !j.startSecondary, "unknown names and modes fall back to cross / D-pad down / tap");
        Properties same = new Properties(); same.setProperty("toggle.on", "1"); same.setProperty("toggle.primary", "down");
        check(!ButtonToggle.from(same, Controls.NAMES).enabled, "a file naming the same button twice turns the toggle off");

        // ---- touch layouts: backward compatibility ----
        Controls.Layout def = new Controls.Layout();
        check(!def.toggle.enabled && !def.shown(Controls.TOGGLE), "built-in layout: toggle off, switch not shown");
        check(!Controls.Layout.compact().toggle.enabled, "compact layout: toggle off");
        // A layout saved by 0.8.3 (before the toggle): 19 controls, no toggle.* keys.
        Properties old = new Properties();
        for (int i = 0; i < Controls.MENU + 1; ++i) old.setProperty(Controls.NAMES[i], (Controls.CONTROLS[i].x + .01f) + "," + Controls.CONTROLS[i].y + ",1.2,0.8,0");
        old.setProperty("square", "-0.4,0.28,1.0,1.0,1");
        Controls.Layout ol = Controls.Layout.from(old, new Controls.Layout());
        boolean same19 = true;
        for (int i = 0; i < Controls.MENU + 1; ++i) same19 &= (i == 2 || Math.abs(ol.x[i] - (Controls.CONTROLS[i].x + .01f)) < 1e-6) && Math.abs(ol.size[i] - (i == 2 ? 1f : 1.2f)) < 1e-6;
        check(same19, "old layout: every control's place and size as saved");
        check(ol.hidden[2] && !ol.shown(2), "old layout: a hidden control stays hidden");
        check(!ol.toggle.enabled && !ol.shown(Controls.TOGGLE), "old layout: toggle off, switch not shown");
        check(ol.x[Controls.TOGGLE] == Controls.CONTROLS[Controls.TOGGLE].x, "old layout: the switch has its default place, ready if turned on");
        // Save and load again with the toggle on: everything comes back.
        ol.toggle = on(ButtonToggle.TAP, false);
        ol.x[Controls.TOGGLE] = -.5f;
        Properties saved = ol.toProperties();
        Controls.Layout again = Controls.Layout.from(saved, new Controls.Layout());
        check(again.toggle.active() && again.shown(Controls.TOGGLE) && again.x[Controls.TOGGLE] == -.5f && again.hidden[2], "layout round trip with the toggle on");
        Properties hideSwitch = (Properties) saved.clone();
        hideSwitch.setProperty("toggle.on", "1");
        hideSwitch.setProperty(Controls.NAMES[Controls.TOGGLE], "-0.42,0.09,1,1,1");
        check(!Controls.Layout.from(hideSwitch, new Controls.Layout()).hidden[Controls.TOGGLE], "the switch cannot be hidden while the toggle is on (turn the toggle off instead)");
        Controls.Layout copy = again.copy();
        copy.toggle.secondary = SQUARE;
        check(again.toggle.secondary == DOWN, "layout copy does not share the toggle's settings");

        System.out.println("ButtonToggleTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

package dev.ctrnf.testapp;

import java.util.Properties;

/** Button Toggle: one touch button that sends either of two pad buttons (for example ✕ while racing and D-pad down
 *  for a sharp turn), chosen with a separate switch control ("⇄", Controls.TOGGLE).
 *
 *  Modes: "tap" (a tap on the switch flips between the two functions and it stays so) and "hold" (the second
 *  function only while a finger is on the switch). "default" says which function is active when nothing was tapped
 *  or held. Stored per touch layout with the layout (toggle.on, toggle.primary, toggle.secondary, toggle.mode, toggle.default); off unless the player turns it on, so layouts
 *  saved before it work as before.
 *
 *  No stuck buttons: the function a finger on the button sends is fixed when it lands (latched) and lasts until that
 *  finger lifts or slides off, so flipping the switch meanwhile never turns one pad button into the other while it
 *  is down (no half press of either). reset() lets go of everything and goes back to the default function: the pad
 *  calls it whenever it lets go of the touches (pause menu, the app losing the focus, a cancelled touch, hiding the
 *  touch controls), so the game never sees a button that nobody holds and a menu is never entered on the second
 *  function by surprise.
 *
 *  Plain Java (no Android): tests/launcher/ButtonToggleTest.java. */
final class ButtonToggle {
    static final String TAP = "tap", HOLD = "hold";
    /** The pad buttons it can send: the face buttons, shoulders, D-pad, touchpad, options, L3 and R3 (Controls.CONTROLS
     *  0..15). Sticks and the app's own controls are not buttons. */
    static final int BUTTONS = 16;

    boolean enabled;
    int primary = 0, secondary = 9; // ✕ and D-pad down
    String mode = TAP;
    boolean startSecondary;

    private boolean flipped;   // tap mode: the switch was tapped an odd number of times since the last reset
    private int switchFingers; // hold mode: fingers on the switch
    private final java.util.HashMap<Integer, Integer> latched = new java.util.HashMap<>(); // finger -> button it sends

    /** Whether the settings make sense: two different buttons, a known mode. */
    boolean valid() { return primary >= 0 && primary < BUTTONS && secondary >= 0 && secondary < BUTTONS && primary != secondary && (TAP.equals(mode) || HOLD.equals(mode)); }
    boolean active() { return enabled && valid(); }

    /** Whether the second function is the one a new touch on the button sends now. */
    boolean secondaryNow() {
        boolean flip = HOLD.equals(mode) ? switchFingers > 0 : flipped;
        return startSecondary != flip;
    }
    /** The pad button a finger landing on the button sends now. */
    int now() { return secondaryNow() ? secondary : primary; }

    // ---- the switch ----
    void switchDown() { ++switchFingers; }
    /** A finger leaves the switch; "inside": it was lifted on the switch (a tap), not slid off it. */
    void switchUp(boolean inside) {
        if (switchFingers > 0) --switchFingers;
        if (TAP.equals(mode) && inside) flipped = !flipped;
    }

    // ---- the button ----
    /** A finger lands on (or slides onto) the button: the function is fixed for this finger. Returns it. */
    int press(int finger) { int b = now(); latched.put(finger, b); return b; }
    /** The finger lifts or slides off. */
    void lift(int finger) { latched.remove(finger); }
    /** The pad button this finger sends, or -1. */
    int sending(int finger) { Integer b = latched.get(finger); return b == null ? -1 : b; }
    /** Whether any finger sends pad button b through the toggle. */
    boolean sends(int b) { return latched.containsValue(b); }

    /** Lets go of everything and goes back to the default function. */
    void reset() { latched.clear(); switchFingers = 0; flipped = false; }

    // ---- settings (with the layout) ----
    void store(Properties p, String[] names) {
        p.setProperty("toggle.on", enabled ? "1" : "0"); // "toggle" itself is the switch control's place (Controls.Layout)
        p.setProperty("toggle.primary", names[primary]);
        p.setProperty("toggle.secondary", names[secondary]);
        p.setProperty("toggle.mode", mode);
        p.setProperty("toggle.default", startSecondary ? "secondary" : "primary");
    }
    /** From a layout's settings; anything missing or unknown keeps the built-in value (off, ✕ / D-pad down, tap). */
    static ButtonToggle from(Properties p, String[] names) {
        ButtonToggle t = new ButtonToggle();
        t.enabled = "1".equals(p.getProperty("toggle.on", "0").trim());
        int a = index(names, p.getProperty("toggle.primary")), b = index(names, p.getProperty("toggle.secondary"));
        if (a >= 0) t.primary = a;
        if (b >= 0) t.secondary = b;
        String m = p.getProperty("toggle.mode", TAP).trim();
        t.mode = HOLD.equals(m) ? HOLD : TAP;
        t.startSecondary = "secondary".equals(p.getProperty("toggle.default", "primary").trim());
        if (!t.valid()) t.enabled = false; // two equal buttons: off rather than a button that does one thing twice
        return t;
    }
    private static int index(String[] names, String name) {
        if (name == null) return -1;
        for (int i = 0; i < BUTTONS && i < names.length; ++i) if (names[i].equals(name.trim())) return i;
        return -1;
    }
    ButtonToggle copy() {
        ButtonToggle t = new ButtonToggle();
        t.enabled = enabled; t.primary = primary; t.secondary = secondary; t.mode = mode; t.startSecondary = startSecondary;
        return t;
    }
}

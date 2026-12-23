package dev.ctrnf.testapp;

import java.util.Properties;

/** Toggle Hold: a touch button that stays pressed after the finger is lifted. The first tap presses it and leaves it
 *  pressed, the next one releases it (for example ✕ to keep accelerating while the thumb does D-pad down and jump). It
 *  is chosen for each button of a touch layout and stored with it ("hold", the names of the buttons); every other
 *  button is pressed while a finger is on it, as always. What a button sends never changes: only how long it is pressed.
 *
 *  This class holds the choice (on) and what is held now (held). Controls asks it for every state it writes, and lets
 *  go of everything (release) whenever the player could not see or reach the buttons: the pause menu, the quick
 *  settings, the app losing the focus, hidden or reloaded controls, a controller in use, a cancelled touch.
 *
 *  Plain Java (no Android): tests/launcher/HoldToggleTest.java; with real touches: tests/launcher/touch/. */
final class HoldToggle {
    /** The pad buttons it can be chosen for: Controls.CONTROLS 0..15. Sticks and the app's own controls are not buttons. */
    static final int BUTTONS = 16;
    static final String KEY = "hold";

    private final boolean[] on = new boolean[BUTTONS], held = new boolean[BUTTONS];

    // ---- the choice ----
    boolean on(int button) { return button >= 0 && button < BUTTONS && on[button]; }
    void set(int button, boolean hold) { on[button] = hold; held[button] = false; }
    /** Whether any button of the layout is a Toggle Hold button. */
    boolean used() { return any(on); }

    // ---- what is held ----
    /** A finger lands on a Toggle Hold button: pressed if it was not, released if it was. */
    void tap(int button) { if (on(button)) held[button] = !held[button]; }
    boolean held(int button) { return button >= 0 && button < BUTTONS && held[button]; }
    boolean anyHeld() { return any(held); }
    void release(int button) { if (button >= 0 && button < BUTTONS) held[button] = false; }
    void release() { java.util.Arrays.fill(held, false); }

    private static boolean any(boolean[] a) { for (boolean b : a) if (b) return true; return false; }

    // ---- settings (with the layout) ----
    void store(Properties p, String[] names) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < BUTTONS; ++i) if (on[i]) s.append(s.length() > 0 ? " " : "").append(names[i]);
        p.setProperty(KEY, s.toString());
    }
    /** From a layout's settings: no key (a layout saved before this) or an unknown name means a normal button. */
    static HoldToggle from(Properties p, String[] names) {
        HoldToggle h = new HoldToggle();
        for (String n : p.getProperty(KEY, "").trim().split("\\s+"))
            for (int i = 0; i < BUTTONS && i < names.length; ++i) if (names[i].equals(n)) h.on[i] = true;
        return h;
    }
    /** The choice without what is held. */
    HoldToggle copy() {
        HoldToggle h = new HoldToggle();
        System.arraycopy(on, 0, h.on, 0, BUTTONS);
        return h;
    }
}

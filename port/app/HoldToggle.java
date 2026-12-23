package dev.ctrnf.testapp;

/** Sticky Hold: a switch on the screen (Controls.SWITCH), during a race only, for the buttons the player has chosen for it
 *  (Controls.Layout.sticky, in the editor). Off, a touch button is pressed while a finger is on it, as always. On, a tap leaves a chosen
 *  button pressed after the finger is lifted and the next tap releases it, any number of them at the same time (for example ✕ to keep
 *  accelerating while the thumb does D-pad down and jump). A button that is not chosen is an ordinary one whether it is on or off.
 *  Turning it off releases all of them. What a button sends never changes: only how long it is pressed.
 *
 *  Whether there is a race is the game's word (runtime_race_state.c in the loader, "Race state: ..." in its output,
 *  Game.line): until it says so, and from the moment it no longer does (a pause menu, the finish and the results, leaving,
 *  loading), there is no switch and nothing can be held. Each time a race goes on the switch starts off. It also goes
 *  off whenever the player could not see or reach the buttons: the app's own menus and quick settings, the app losing
 *  the focus, hidden or reloaded controls, a controller in use, a cancelled touch.
 *
 *  This class holds the race, the switch (on) and what is held now (held); Controls asks it for every state it writes.
 *
 *  Plain Java (no Android): tests/launcher/HoldToggleTest.java; with real touches: tests/launcher/touch/. */
final class HoldToggle {
    /** The pad buttons: Controls.CONTROLS 0..15. Sticks and the app's own controls are not buttons. */
    static final int BUTTONS = 16;
    /** OPTIONS opens the game's own pause screen: held, its next tap would only let go of it and not close that screen. */
    static final int OPTIONS = 13;

    private boolean racing, on;
    private final boolean[] held = new boolean[BUTTONS];
    private final java.util.function.IntPredicate chosen;

    /** chosen: whether the player wants this button to stay pressed; asked every time, only for those that can. */
    HoldToggle(java.util.function.IntPredicate chosen) { this.chosen = chosen; }

    /** Whether this button can stay pressed at all. */
    static boolean can(int button) { return button >= 0 && button < BUTTONS && button != OPTIONS; }

    // ---- the race and the switch ----
    void racing(boolean now) { racing = now; off(); }
    /** Whether there is a switch at all now. */
    boolean racing() { return racing; }
    boolean on() { return on; }
    /** Whether a tap on this button holds it now. */
    boolean on(int button) { return on && can(button) && chosen.test(button); }
    /** Off to on, in a race only, or on to off: then nothing is held any more. */
    void turn() { boolean next = racing && !on; off(); on = next; }
    void off() { on = false; release(); }

    // ---- what is held ----
    /** A finger lands on the button: held if it was not, released if it was. */
    void tap(int button) { if (on(button)) held[button] = !held[button]; }
    boolean held(int button) { return button >= 0 && button < BUTTONS && held[button]; }
    boolean anyHeld() { for (boolean b : held) if (b) return true; return false; }
    void release(int button) { if (button >= 0 && button < BUTTONS) held[button] = false; }
    private void release() { java.util.Arrays.fill(held, false); }
}

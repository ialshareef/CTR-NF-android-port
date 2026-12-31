package dev.ctrnf.testapp;

import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/** The phone's status bar (clock, notifications of other apps) is not shown over the app's pages and dialogs. A swipe down from the
 *  top shows it for a moment, as in the game. Every window has its own say while it is in front, so a dialog asks too. */
final class Bars {
    private Bars() { }
    static void hide(Window w) {
        if (w == null) return;
        w.getDecorView(); // before it the window has no controller yet
        WindowInsetsController c = w.getInsetsController();
        if (c == null) return;
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsets.Type.statusBars());
    }
}

package dev.ctrnf.testapp;

import android.graphics.drawable.GradientDrawable;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** The app's screens by controller: Android moves the focus with the D-pad and the left stick; here are the frame round
 *  what is chosen, the focus kept when a page is rebuilt, and the keys that press, go back and turn the pages. The
 *  buttons are the controller's own (✕ or A, ○ or B), whatever they are given in the game. */
final class PadFocus {
    private PadFocus() { }

    /** ✕ / A presses, ○ / B and PS / Home (which opened the pause menu) go back, as Android's own keys for it; any other key as it is. */
    static KeyEvent translate(KeyEvent e) {
        int to = !Gamepad.fromPad(e.getSource()) ? 0 : e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_A ? KeyEvent.KEYCODE_DPAD_CENTER
            : e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B || e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_MODE ? KeyEvent.KEYCODE_BACK : 0;
        return to == 0 ? e : new KeyEvent(e.getDownTime(), e.getEventTime(), e.getAction(), to, e.getRepeatCount(), e.getMetaState(),
            e.getDeviceId(), e.getScanCode(), e.getFlags(), e.getSource());
    }

    /** The page after L1 or R1: R1 goes to the one drawn after this one, which a right-to-left bar has on its left. */
    static int page(int at, int pages, boolean r1, boolean mirrored) { return Math.floorMod(at + (r1 != mirrored ? 1 : -1), pages); }

    /** Which of the rebuilt page's items is the one that had the focus: the same name, nearest to its old place; without
     *  one, the item in its place; -1: the page has none. */
    static int find(List<String> names, String name, int at) {
        int best = -1;
        for (int i = 0; i < names.size(); ++i)
            if (!name.isEmpty() && names.get(i).equals(name) && (best < 0 || Math.abs(i - at) < Math.abs(best - at))) best = i;
        return best >= 0 ? best : Math.max(-1, Math.min(at, names.size() - 1));
    }

    static String name(View v) {
        if (v.getContentDescription() != null) return v.getContentDescription().toString();
        return v instanceof TextView ? ((TextView) v).getText().toString() : "";
    }
    static List<View> items(View root) {
        List<View> out = new ArrayList<>();
        for (View v : root.getFocusables(View.FOCUS_FORWARD)) if (!(v instanceof android.widget.ScrollView)) out.add(v);
        return out;
    }

    /** What had the focus on a page that is about to be rebuilt. */
    static final class Kept {
        final String name; final int at;
        private Kept(String name, int at) { this.name = name; this.at = at; }
        static Kept of(View root, View focused) {
            int at = root == null || focused == null ? -1 : items(root).indexOf(focused);
            return at < 0 ? null : new Kept(PadFocus.name(focused), at);
        }
        void restore(View root) {
            List<View> now = items(root);
            List<String> names = new ArrayList<>();
            for (View v : now) names.add(PadFocus.name(v));
            int i = find(names, name, at);
            if (i >= 0) show(now.get(i));
        }
    }
    static void show(View v) {
        v.requestFocus();
        v.requestRectangleOnScreen(new android.graphics.Rect(0, 0, v.getWidth(), v.getHeight()), true);
    }

    /** Draws a white frame round the item that has the focus. By touch nothing has it, and nothing is drawn. */
    static void frame(ViewGroup root) {
        float d = root.getResources().getDisplayMetrics().density;
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> {
            if (was != null && was.getForeground() instanceof Frame) was.setForeground(null);
            if (now == null || now.isInTouchMode() || now instanceof android.widget.ScrollView || now.getForeground() != null) return;
            now.setForeground(new Frame(Math.round(2 * d), 10 * d));
        });
    }
    private static final class Frame extends GradientDrawable {
        Frame(int stroke, float radius) { setColor(0); setStroke(stroke, 0xffffffff); setCornerRadius(radius); }
    }
}

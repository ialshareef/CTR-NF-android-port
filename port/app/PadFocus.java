package dev.ctrnf.testapp;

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

    /** What a press of Back does on the start screen. A controller has several keys for it (○ / B, PS / Home, and View, which
     *  many send as Android's own Back), and some phones send Back besides the controller's own key. None of them closes
     *  the app, and one press is one step. The phone's own Back closes it from the main menu when it is pressed twice. */
    static final class Back {
        static final int NOTHING = 0, STEP = 1, ASK = 2, LEAVE = 3;
        static final long SAME_MS = 500, ASK_MS = 3000;
        private long padAt = Long.MIN_VALUE / 2, askedAt = Long.MIN_VALUE / 2;
        private int padKey;
        /** key: the controller's key, 0: the phone's Back; menu: there is no page to go back from. */
        int pressed(int key, boolean menu, long now) {
            boolean same = now - padAt < SAME_MS && key != padKey; // the press just acted on, sent again as another key
            if (same) return NOTHING;
            if (key != 0) { padKey = key; padAt = now; askedAt = Long.MIN_VALUE / 2; return menu ? NOTHING : STEP; }
            if (!menu) { askedAt = Long.MIN_VALUE / 2; return STEP; }
            if (now - askedAt < ASK_MS) return LEAVE;
            askedAt = now;
            return ASK;
        }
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
        int room = Math.round(16 * v.getResources().getDisplayMetrics().density); // for the frame and its glow
        v.requestRectangleOnScreen(new android.graphics.Rect(0, -room, v.getWidth(), v.getHeight() + room), true);
    }

    /** The item that has the focus: a little larger, in a glowing golden frame and with a shadow. By touch nothing has it, and nothing is
     *  drawn. moved: told of each move of the focus. */
    static void frame(ViewGroup root, Runnable moved) {
        float d = root.getResources().getDisplayMetrics().density;
        android.graphics.drawable.Drawable[] mine = {null};
        unclip(root);
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> {
            if (was != null && mine[0] != null && was.getForeground() == mine[0]) {
                was.setForeground(null);
                was.animate().scaleX(1).scaleY(1).translationZ(0).setDuration(120);
            }
            if (now == null || now.isInTouchMode() || now instanceof android.widget.ScrollView || now.getForeground() != null) return;
            now.setForeground(mine[0] = Look.focus(now, d));
            float s = scale(now.getWidth(), now.getHeight(), d);
            now.animate().scaleX(s).scaleY(s).translationZ(6 * d).setDuration(120);
            moved.run();
        });
    }
    /** 1.05, less for what is so large that it would grow out of the page: at most 9 dp on each side. */
    static float scale(int w, int h, float d) { return 1 + Math.min(.05f, 18 * d / Math.max(1, Math.max(w, h))); }
    /** What grows is not cut off by the row or panel it stands in. */
    private static void unclip(View v) {
        if (!(v instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) v;
        boolean scrolls = g instanceof android.widget.ScrollView;
        for (int i = 0; i < g.getChildCount(); ++i) scrolls |= g.getChildAt(i) instanceof android.widget.ScrollView; // what is scrolled away stays cut off
        if (!scrolls) { g.setClipChildren(false); g.setClipToPadding(false); }
        for (int i = 0; i < g.getChildCount(); ++i) unclip(g.getChildAt(i));
    }
}

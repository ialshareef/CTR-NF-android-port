package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.SparseArray;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** The PS4 pad on the screen. Every change replaces the pad file (BB_PAD_FILE), which the loader reads. Where each
 *  control is, how large, how opaque and whether it is shown come from a layout (Layout, settings/controls/), which
 *  the editor (ControlsEditor) changes with this same view in edit mode. The "menu" control is the app's own: it
 *  opens the pause menu and is never sent to the game. */
final class Controls extends View {
    /** x and y from the nearer side edge and the bottom (negative: right edge), in units of the screen's height. */
    static final class Control {
        final String name, label; final float x, y, r; final boolean stick;
        Control(String name, String label, double x, double y, double r, boolean stick) {
            this.name = name; this.label = label; this.x = (float) x; this.y = (float) y; this.r = (float) r; this.stick = stick;
        }
    }
    /** The default layout (as before layouts existed), then the two sticks (r: the radius of full travel), then the menu. */
    static final Control[] CONTROLS = {
        new Control("cross", "✕", -.26, .14, .085, false), new Control("circle", "○", -.12, .28, .085, false),
        new Control("square", "□", -.40, .28, .085, false), new Control("triangle", "△", -.26, .42, .085, false),
        new Control("l2", "L2", .10, .90, .07, false), new Control("l1", "L1", .10, .73, .07, false),
        new Control("r2", "R2", -.10, .90, .07, false), new Control("r1", "R1", -.10, .73, .07, false),
        new Control("up", "▲", .70, .25, .05, false), new Control("down", "▼", .70, .07, .05, false),
        new Control("left", "◀", .60, .16, .05, false), new Control("right", "▶", .80, .16, .05, false),
        new Control("touchpad", "PAD", .98, .07, .05, false), new Control("options", "OPT", -.98, .07, .05, false),
        new Control("l3", "L3", .30, .62, .045, false), new Control("r3", "R3", -.85, .34, .045, false),
        new Control("lstick", "", .27, .30, .17, true), new Control("rstick", "", -.72, .17, .12, true),
        new Control("menu", "☰", .30, .92, .045, false),
        new Control("toggle", "OFF", -.42, .09, .06, false), // releases the held buttons (HoldToggle); shown only when the layout has one (its name in the
                                                             // file is that of the switch which was here up to 1.2.0-beta.1: a place chosen for it is kept)
    };
    static final int LSTICK = 16, RSTICK = 17, MENU = 18, RELEASE = 19;
    private static final int OPTIONS = 13;
    /** The control names, by index (the pad file's button names for 0..15). */
    static final String[] NAMES = new String[CONTROLS.length];
    static { for (int i = 0; i < CONTROLS.length; ++i) NAMES[i] = CONTROLS[i].name; }
    /** Groups the editor's spacing control moves apart or together. */
    static final int[][] GROUPS = {{0, 1, 2, 3}, {8, 9, 10, 11}};

    /** One layout: per control its place (as CONTROLS), size and opacity factors and whether it is hidden. */
    static final class Layout {
        final float[] x = new float[CONTROLS.length], y = new float[CONTROLS.length], size = new float[CONTROLS.length], alpha = new float[CONTROLS.length];
        final boolean[] hidden = new boolean[CONTROLS.length];
        /** The buttons that stay pressed after a tap (none in the built-in layouts and in layouts saved before it). */
        HoldToggle hold = new HoldToggle();
        Layout() {
            for (int i = 0; i < CONTROLS.length; ++i) { x[i] = CONTROLS[i].x; y[i] = CONTROLS[i].y; size[i] = 1; alpha[i] = 1; }
        }
        Layout copy() {
            Layout l = new Layout();
            System.arraycopy(x, 0, l.x, 0, x.length); System.arraycopy(y, 0, l.y, 0, y.length);
            System.arraycopy(size, 0, l.size, 0, size.length); System.arraycopy(alpha, 0, l.alpha, 0, alpha.length);
            System.arraycopy(hidden, 0, l.hidden, 0, hidden.length);
            l.hold = hold.copy();
            return l;
        }
        /** Smaller controls, nearer the edges (and so further from the picture's middle). */
        static Layout compact() {
            Layout l = new Layout();
            for (int i = 0; i < CONTROLS.length; ++i) { l.x[i] *= .85f; l.y[i] = CONTROLS[i].y >= .5f ? 1 - (1 - CONTROLS[i].y) * .85f : CONTROLS[i].y * .85f; l.size[i] = .8f; }
            return l;
        }
        /** Whether control i is on the screen: not hidden, and OFF only when there can be a held button. */
        boolean shown(int i) { return !hidden[i] && (i != RELEASE || hold.used()); }
        Properties toProperties() {
            Properties p = new Properties();
            for (int i = 0; i < CONTROLS.length; ++i)
                p.setProperty(CONTROLS[i].name, x[i] + "," + y[i] + "," + size[i] + "," + alpha[i] + "," + (hidden[i] ? 1 : 0));
            hold.store(p, NAMES);
            return p;
        }
        static Layout from(Properties p, Layout base) {
            Layout l = base.copy();
            for (int i = 0; i < CONTROLS.length; ++i) {
                String v = p.getProperty(CONTROLS[i].name);
                if (v == null) continue;
                String[] f = v.split(",");
                try {
                    l.x[i] = Float.parseFloat(f[0]); l.y[i] = Float.parseFloat(f[1]);
                    l.size[i] = clamp(Float.parseFloat(f[2]), .5f, 2); l.alpha[i] = clamp(Float.parseFloat(f[3]), .1f, 1);
                    l.hidden[i] = f[4].trim().equals("1") && i != MENU && i != RELEASE; // the menu stays: it is the way to the editor and to Exit
                } catch (RuntimeException ignored) { }
            }
            l.hold = HoldToggle.from(p, NAMES);
            return l;
        }
    }
    /** A control's name for people: its sign, and words where the sign alone is not enough. */
    static String title(int i) {
        String word = i == 8 ? L.t("سهم أعلى", "D-pad up") : i == 9 ? L.t("سهم أسفل", "D-pad down") : i == 10 ? L.t("سهم أيسر", "D-pad left") : i == 11 ? L.t("سهم أيمن", "D-pad right")
            : i == 12 ? L.t("لوحة اللمس", "Touchpad") : i == LSTICK ? L.t("العصا اليسرى", "Left stick") : i == RSTICK ? L.t("العصا اليمنى", "Right stick")
            : i == MENU ? L.t("زر القائمة", "Menu button") : i == RELEASE ? L.t("إفلات الأزرار المثبّتة", "Release held buttons") : "";
        return i == 12 || CONTROLS[i].stick ? word : i == 13 ? "OPTIONS" : word.isEmpty() ? CONTROLS[i].label : CONTROLS[i].label + " " + word;
    }
    static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    // ---- the stored layouts: settings/controls/<id>.properties, the chosen one in settings/controls/active ----
    static final String[] LAYOUTS = {"default", "compact", "custom1", "custom2"};
    static String layoutName(int i) {
        return i == 0 ? L.t("الافتراضي", "Default") : i == 1 ? L.t("مدمج", "Compact") : L.t("مخصّص", "Custom") + " " + (i - 1);
    }
    static File layoutDir(Context c) { File d = new File(Mods.settingsDir(c), "controls"); d.mkdirs(); return d; }
    static String active(Context c) { return active(layoutDir(c)); }
    static String active(File dir) {
        String a = Mods.load(new File(dir, "active.properties")).getProperty("layout", "default");
        for (String id : LAYOUTS) if (id.equals(a)) return a;
        return "default";
    }
    static void setActive(Context c, String id) throws Exception { setActive(layoutDir(c), id); }
    static void setActive(File dir, String id) throws Exception {
        Properties p = new Properties();
        p.setProperty("layout", id);
        Mods.store(new File(dir, "active.properties"), p);
    }
    static Layout builtin(String id) { return id.equals("compact") ? Layout.compact() : new Layout(); }
    static boolean changed(Context c, String id) { return new File(layoutDir(c), id + ".properties").isFile(); }
    static Layout load(Context c, String id) { return load(layoutDir(c), id); }
    static Layout load(File dir, String id) {
        File f = new File(dir, id + ".properties");
        return f.isFile() ? Layout.from(Mods.load(f), builtin(id)) : builtin(id);
    }
    static void save(File dir, String id, Layout l) throws Exception { Mods.store(new File(dir, id + ".properties"), l.toProperties()); }
    /** The layout's original form again; the editor's unsaved work on it goes too, or it would come back later. */
    static void reset(Context c, String id) { reset(layoutDir(c), id); }
    static void reset(File dir, String id) {
        new File(dir, id + ".properties").delete();
        File draft = new File(dir, EditorDraft.FILE);
        if (draft.isFile() && id.equals(Mods.load(draft).getProperty("layout"))) draft.delete();
    }

    /** TAPPED + i: a finger that landed on Toggle Hold button i. Its landing changed what is held; the finger itself presses nothing. */
    private static final int NONE = -1, STICK = 100, TAPPED = 200;
    private final File file, next;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SparseArray<Integer> held = new SparseArray<>(); // pointer -> control index (sticks: STICK + 0 or 1)
    private final int[] axes = {128, 128, 128, 128};
    private String written = "";
    Layout layout;
    private Runnable onMenu;

    Controls(Context context, File file) {
        super(context);
        this.file = file;
        next = file == null ? null : new File(file.getPath() + ".new");
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        layout = load(context, active(context));
    }
    void onMenu(Runnable r) { onMenu = r; }
    /** The stored layout again (after the editor). */
    void reload() { release(); layout = load(getContext(), active(getContext())); invalidate(); }

    /** Lets go of everything: no button may stay down while nobody sees the screen. */
    void release() {
        held.clear();
        if (layout != null) layout.hold.release();
        axes[0] = axes[1] = axes[2] = axes[3] = 128;
        pad = "";
        hold("");
    }

    /** Lets go of the buttons that Toggle Hold keeps pressed; the fingers on the screen go on. */
    void releaseHeld() {
        if (!layout.hold.anyHeld()) return;
        layout.hold.release();
        publish();
    }
    // Whoever takes the screen away, and whether or not it says so first (MainActivity does): nothing stays pressed.
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (!focus) release(); }
    @Override protected void onVisibilityChanged(View of, int visibility) { super.onVisibilityChanged(of, visibility); if (visibility != VISIBLE && held != null) release(); }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); release(); }

    /** For tests by adb ("pad ..."): a held state besides the touches, in the pad file's own words (button names,
     *  lx= ly= rx= ry= l2= r2= from 0 to 255, 128 centred), until the next "pad" command; "ms=N" first lets go after
     *  N ms; "pad" alone lets go. The sticks written here win over the drawn sticks. Off unless a command asks. */
    private String script = "";
    private final Runnable letGo = () -> hold("");
    void hold(String tokens) {
        removeCallbacks(letGo);
        long ms = 0;
        tokens = tokens.trim();
        if (tokens.startsWith("ms=")) {
            int space = tokens.indexOf(' ');
            ms = Long.parseLong(space < 0 ? tokens.substring(3) : tokens.substring(3, space));
            tokens = space < 0 ? "" : tokens.substring(space + 1).trim();
        }
        script = tokens;
        publish();
        if (ms > 0 && !tokens.isEmpty()) postDelayed(letGo, ms);
    }

    // ---- geometry: the layout's place of control i, in pixels ----
    float px(int i) { float x = layout.x[i]; return x < 0 ? getWidth() + x * getHeight() : x * getHeight(); }
    float py(int i) { return (1 - layout.y[i]) * getHeight(); }
    float pr(int i) { return CONTROLS[i].r * layout.size[i] * getHeight(); }
    /** Puts control i's centre at pixel (cx, cy), kept whole on the screen, in the layout's units (from the nearer edge). */
    void place(int i, float cx, float cy) {
        float r = pr(i), w = getWidth(), h = getHeight();
        cx = clamp(cx, r, w - r); cy = clamp(cy, r, h - r);
        layout.x[i] = cx < w / 2 ? cx / h : -(w - cx) / h;
        layout.y[i] = 1 - cy / h;
    }

    /** Whether a finger landing here would press a control. */
    boolean hits(float x, float y) { return find(x, y) != NONE; }

    private int find(float x, float y) {
        if (touchHidden && !editing) return !layout.hidden[MENU] && Math.hypot(x - px(MENU), y - py(MENU)) < pr(MENU) * 1.25 ? MENU : NONE;
        // While a button is held, OFF comes before whatever a layout has put over it (a stick would take the touch): the app cannot see
        // the end of a race, so the way to let go must always answer.
        if (!editing && layout.hold.anyHeld() && Math.hypot(x - px(RELEASE), y - py(RELEASE)) < pr(RELEASE)) return RELEASE;
        for (int s = 0; s < 2; ++s) {
            int i = LSTICK + s;
            if (layout.shown(i) && Math.hypot(x - px(i), y - py(i)) < pr(i) * 1.15) return STICK + s;
        }
        int best = NONE;
        double nearest = 1.25; // a little beyond the drawn edge still counts
        for (int i = 0; i < CONTROLS.length; ++i) {
            if (CONTROLS[i].stick || !layout.shown(i)) continue;
            double d = Math.hypot(x - px(i), y - py(i)) / pr(i);
            if (d < nearest) { nearest = d; best = i; }
        }
        return best;
    }

    // ---- edit mode (ControlsEditor) ----
    boolean editing;
    /** A controller's words (Gamepad.java), after the touches'; while one is in use only the menu button is drawn. */
    private String pad = "";
    private boolean padMode;
    /** Hidden by the button at the top (the player's choice): nothing is drawn and the screen presses nothing but ☰.
     *  A controller goes on working, since its words are written apart from the touches. */
    private boolean touchHidden;
    boolean touchHidden() { return touchHidden; }
    void setTouchHidden(boolean hide) {
        touchHidden = hide;
        held.clear();
        layout.hold.release();
        axes[0] = axes[1] = axes[2] = axes[3] = 128;
        publish();
    }
    void gamepad(String words) {
        if (!padMode) { padMode = true; releaseHeld(); invalidate(); } // the touch buttons are not drawn now: none may stay held unseen
        if (words.equals(pad)) return;
        pad = words;
        publish();
    }
    int selected = NONE;
    private float grabX, grabY, downX, downY;
    private boolean moving;
    /** A control was chosen; a control was moved and let go. */
    Runnable onSelect, onMoved;

    /** Pairs of shown controls whose circles cross (a touch between them would be taken by either). */
    List<int[]> overlaps() {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < CONTROLS.length; ++i) for (int j = i + 1; j < CONTROLS.length; ++j) {
            if (!layout.shown(i) || !layout.shown(j)) continue;
            if (Math.hypot(px(i) - px(j), py(i) - py(j)) < pr(i) + pr(j)) out.add(new int[] {i, j});
        }
        return out;
    }
    private boolean overlapping(int i) {
        for (int[] p : overlaps()) if (p[0] == i || p[1] == i) return true;
        return false;
    }

    private boolean edit(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                int best = NONE;
                double nearest = 1.3;
                for (int i = 0; i < CONTROLS.length; ++i) {
                    if (i == RELEASE && !layout.hold.used()) continue;
                    double d = Math.hypot(x - px(i), y - py(i)) / Math.max(pr(i), Math.max(getHeight() * .04f, dp(16)));
                    if (d < nearest) { nearest = d; best = i; }
                }
                selected = best;
                downX = x; downY = y;
                moving = false;
                if (best != NONE) { grabX = px(best) - x; grabY = py(best) - y; }
                if (onSelect != null) onSelect.run();
                break;
            }
            case MotionEvent.ACTION_MOVE:
                if (selected != NONE && !moving && Math.hypot(x - downX, y - downY) > dp(6)) { // a touch that only chooses moves nothing
                    moving = true;
                    grabX = px(selected) - x; grabY = py(selected) - y; // from here: no jump
                }
                if (moving) place(selected, x + grabX, y + grabY);
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                if (moving && onMoved != null) onMoved.run();
                moving = false;
                break;
        }
        invalidate();
        return true;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (padMode && e.getActionMasked() == MotionEvent.ACTION_DOWN) { padMode = false; invalidate(); } // the screen again
        if (editing) return edit(e);
        int action = e.getActionMasked(), index = e.getActionIndex(), id = e.getPointerId(index);
        switch (action) {
            case MotionEvent.ACTION_DOWN: case MotionEvent.ACTION_POINTER_DOWN:
                requestUnbufferedDispatch(e); // not once per display refresh: as the screen reports them
                held.put(id, land(find(e.getX(index), e.getY(index))));
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP: {
                Integer was = held.get(id);
                if (was != null && was >= STICK && was < TAPPED) axes[(was - STICK) * 2] = axes[(was - STICK) * 2 + 1] = 128;
                held.remove(id);
                if (was != null && was == MENU && find(e.getX(index), e.getY(index)) == MENU && onMenu != null) post(onMenu);
                break;
            }
            case MotionEvent.ACTION_CANCEL: release(); return true;
        }
        for (int p = 0; p < e.getPointerCount(); ++p) {
            Integer what = held.get(e.getPointerId(p));
            if (what == null) continue;
            float x = e.getX(p), y = e.getY(p);
            if (what >= TAPPED || what < STICK) { // a finger may slide from button to button, but not into a stick or onto OFF
                int now = find(x, y);
                if (now >= STICK || (now == RELEASE) != (what == RELEASE)) continue;
                if (what >= TAPPED && (now == NONE || now == what - TAPPED)) continue; // still that tap, also a little beside the button
                held.put(e.getPointerId(p), now); // sliding is no tap: a Toggle Hold button is pressed while the finger is on it, and what is held stays
                continue;
            }
            int s = LSTICK + what - STICK;
            double dx = (x - px(s)) / pr(s), dy = (y - py(s)) / pr(s), far = Math.max(1, Math.hypot(dx, dy));
            axes[(what - STICK) * 2] = axis(dx / far);
            axes[(what - STICK) * 2 + 1] = axis(dy / far);
        }
        publish();
        return true;
    }
    /** A finger that drags the measurement panel: it lets go of what it slid onto and presses nothing more until it is
     *  lifted. The other fingers go on as before. */
    void forget(int finger) {
        Integer was = held.get(finger);
        held.remove(finger);
        if (was != null && was >= TAPPED) layout.hold.release(was - TAPPED); // it was a drag, no tap: it must not leave a button held
        publish();
    }
    /** A finger lands on control c: returns what it holds. A Toggle Hold button changes here, at once, and only here. */
    private int land(int c) {
        HoldToggle h = layout.hold;
        if (c == RELEASE) h.release();
        if (c == OPTIONS) { // the game's own pause screen, which the app cannot see: it is not entered with a button held
            boolean was = h.held(OPTIONS);
            h.release();
            if (was) h.tap(OPTIONS); // its own tap follows
        }
        if (!h.on(c)) return c;
        h.tap(c);
        return TAPPED + c;
    }
    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private static int axis(double v) { return Math.abs(v) < .08 ? 128 : (int) Math.max(0, Math.min(255, Math.round(127.5 + v * 127.5))); }

    /** For tests: one finger after the other on the named buttons, half a second together (or "ms=N" first: N ms), then off again. */
    void press(String... names) {
        long hold = 500;
        if (names.length > 1 && names[0].startsWith("ms=")) {
            hold = Long.parseLong(names[0].substring(3));
            names = java.util.Arrays.copyOfRange(names, 1, names.length);
        }
        final String[] pressed = names;
        MotionEvent.PointerProperties[] who = new MotionEvent.PointerProperties[names.length];
        MotionEvent.PointerCoords[] where = new MotionEvent.PointerCoords[names.length];
        for (int i = 0; i < names.length; ++i) {
            who[i] = new MotionEvent.PointerProperties();
            who[i].id = i;
            where[i] = new MotionEvent.PointerCoords();
            for (int k = 0; k < CONTROLS.length; ++k) if (CONTROLS[k].name.equals(names[i])) { where[i].x = px(k); where[i].y = py(k); }
            touch(i == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_POINTER_DOWN | i << MotionEvent.ACTION_POINTER_INDEX_SHIFT, i + 1, who, where);
        }
        postDelayed(() -> {
            for (int i = pressed.length - 1; i >= 0; --i)
                touch(i == 0 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_POINTER_UP | i << MotionEvent.ACTION_POINTER_INDEX_SHIFT, i + 1, who, where);
        }, hold);
    }
    private void touch(int action, int count, MotionEvent.PointerProperties[] who, MotionEvent.PointerCoords[] where) {
        long now = android.os.SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, count, who, where, 0, 0, 1, 1, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        dispatchTouchEvent(e);
        e.recycle();
    }

    /** Whether the pad's button is pressed: a finger is on it, or Toggle Hold keeps it. */
    private boolean down(int control) { return layout.hold.held(control) || touched(control); }
    private boolean touched(int control) {
        for (int i = 0; i < held.size(); ++i) if (held.valueAt(i) == control) return true;
        return false;
    }

    private void publish() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < LSTICK; ++i) if (down(i)) text.append(CONTROLS[i].name).append(' ');
        text.append("lx=").append(axes[0]).append(" ly=").append(axes[1]).append(" rx=").append(axes[2]).append(" ry=").append(axes[3]);
        if (!pad.isEmpty()) text.append(' ').append(pad);
        if (!script.isEmpty()) text.append(' ').append(script); // later words win in the loader
        text.append('\n');
        put(text.toString());
        invalidate();
    }

    /** A whole new file in the old one's place: the loader never reads half of a change. */
    synchronized void put(String text) {
        if (file == null || text.equals(written)) return;
        try (FileOutputStream out = new FileOutputStream(next)) {
            out.write(text.getBytes("US-ASCII"));
        } catch (java.io.IOException e) { return; }
        if (next.renameTo(file)) written = text;
    }

    @Override protected void onDraw(Canvas canvas) {
        for (int i = 0; i < CONTROLS.length; ++i) {
            if (i == RELEASE && !layout.hold.used()) continue;
            boolean hidden = layout.hidden[i];
            if (hidden && !editing) continue;
            if ((padMode || touchHidden) && !editing && i != MENU) continue;
            float x = px(i), y = py(i), r = pr(i), a = hidden ? .35f : layout.alpha[i];
            int ring = !editing ? 0xffffffff : i == selected ? 0xffffd54a : overlapping(i) ? 0xffff5050 : 0xffffffff;
            if (CONTROLS[i].stick) {
                int s = i - LSTICK;
                circle(canvas, x, y, r, false, a, ring, hidden);
                float kx = (axes[s * 2] - 128) / 128f * r, ky = (axes[s * 2 + 1] - 128) / 128f * r;
                circle(canvas, x + kx, y + ky, r * .42f, axes[s * 2] != 128 || axes[s * 2 + 1] != 128, a, ring, hidden);
                continue;
            }
            if (i == RELEASE) { // faint while there is nothing to release
                boolean any = editing || layout.hold.anyHeld();
                if (!editing && any) a = Math.max(a, OFF_SEEN); // however faint the layout has it, it is seen when it is needed
                circle(canvas, x, y, r, touched(i), any ? a : a * .5f, editing ? ring : any ? AMBER : ring, false);
                letters(canvas, paint, CONTROLS[i].label, x, y, r * .62f, scale(any ? 0xffffe0a0 : 0xe0ffffff, any ? a : a * .5f));
                continue;
            }
            if (layout.hold.on(i)) {
                boolean on = !editing && layout.hold.held(i);
                sticky(canvas, paint, x, y, r, CONTROLS[i].label, on, on || down(i), a, editing ? ring : 0, stroke(), hidden);
                continue;
            }
            circle(canvas, x, y, r, down(i), a, ring, hidden);
            letters(canvas, paint, CONTROLS[i].label, x, y, r * (CONTROLS[i].label.length() > 1 ? .7f : 1), scale(0xe0ffffff, a));
        }
    }
    private float stroke() { return Math.max(2, getHeight() / (editing ? 250f : 400f)); }

    private static final int AMBER = 0xffffb020;
    static final float OFF_SEEN = .7f;
    /** A Toggle Hold button: its sign as always, and a small lock under it, open or closed. Held, it differs by more than
     *  its colour: filled amber, a second ring, the lock closed. ring: its colour in the editor, 0 for the state's own. */
    static void sticky(Canvas canvas, Paint paint, float x, float y, float r, String label, boolean held, boolean down, float a, int ring, float stroke, boolean dashed) {
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(scale(held ? 0xb0ffa000 : down ? 0x90ffffff : 0x28ffffff, a));
        canvas.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(held ? stroke * 1.6f : stroke);
        paint.setColor(scale(ring != 0 ? (ring & 0xffffff) | 0xc0000000 : held ? 0xf0ffb020 : 0x80ffffff, a));
        if (dashed) paint.setPathEffect(new DashPathEffect(new float[] {12, 10}, 0));
        canvas.drawCircle(x, y, r, paint);
        paint.setPathEffect(null);
        if (held) { paint.setStrokeWidth(stroke); canvas.drawCircle(x, y, r * .86f, paint); }
        letters(canvas, paint, label, x, y - r * .14f, r * (label.length() > 1 ? .62f : .9f), scale(held ? 0xffffffff : 0xe0ffffff, a));
        // the lock: a body and a shackle, which stands open to the side while the button is free
        float w = r * .17f, top = y + r * .5f, open = held ? 0 : w * .9f;
        paint.setColor(scale(held ? 0xffffffff : 0xc0ffffff, a));
        paint.setStyle(Paint.Style.FILL);
        canvas.drawRoundRect(x - w, top, x + w, top + w * 1.5f, w * .3f, w * .3f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, w * .32f));
        canvas.drawArc(x - w * .65f + open, top - w * 1.1f, x + w * .65f + open, top + w * .5f, 180, 180, false, paint);
    }
    private static void letters(Canvas canvas, Paint paint, String s, float x, float middle, float size, int color) {
        paint.setPathEffect(null);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(size);
        canvas.drawText(s, x, middle - (paint.ascent() + paint.descent()) / 2, paint);
    }
    private static int scale(int argb, float a) { return ((int) ((argb >>> 24) * a) << 24) | (argb & 0xffffff); }
    private void circle(Canvas canvas, float x, float y, float r, boolean on, float a, int ring, boolean dashed) {
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(scale(on ? 0x90ffffff : 0x28ffffff, a));
        canvas.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke());
        paint.setColor(scale((ring & 0xffffff) | 0x80000000, editing ? 1 : a));
        if (dashed) paint.setPathEffect(new DashPathEffect(new float[] {12, 10}, 0));
        canvas.drawCircle(x, y, r, paint);
        paint.setPathEffect(null);
    }
}

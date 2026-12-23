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
        new Control("toggle", "⇄", -.42, .09, .06, false), // the Button Toggle's switch (ButtonToggle): shown only when it is on
    };
    static final int LSTICK = 16, RSTICK = 17, MENU = 18, TOGGLE = 19;
    /** The control names, by index (the pad file's button names for 0..15). */
    static final String[] NAMES = new String[CONTROLS.length];
    static { for (int i = 0; i < CONTROLS.length; ++i) NAMES[i] = CONTROLS[i].name; }
    /** Groups the editor's spacing control moves apart or together. */
    static final int[][] GROUPS = {{0, 1, 2, 3}, {8, 9, 10, 11}};

    /** One layout: per control its place (as CONTROLS), size and opacity factors and whether it is hidden. */
    static final class Layout {
        final float[] x = new float[CONTROLS.length], y = new float[CONTROLS.length], size = new float[CONTROLS.length], alpha = new float[CONTROLS.length];
        final boolean[] hidden = new boolean[CONTROLS.length];
        /** The Button Toggle's settings (off in the built-in layouts and in layouts saved before it). */
        ButtonToggle toggle = new ButtonToggle();
        Layout() {
            for (int i = 0; i < CONTROLS.length; ++i) { x[i] = CONTROLS[i].x; y[i] = CONTROLS[i].y; size[i] = 1; alpha[i] = 1; }
        }
        Layout copy() {
            Layout l = new Layout();
            System.arraycopy(x, 0, l.x, 0, x.length); System.arraycopy(y, 0, l.y, 0, y.length);
            System.arraycopy(size, 0, l.size, 0, size.length); System.arraycopy(alpha, 0, l.alpha, 0, alpha.length);
            System.arraycopy(hidden, 0, l.hidden, 0, hidden.length);
            l.toggle = toggle.copy();
            return l;
        }
        /** Smaller controls, nearer the edges (and so further from the picture's middle). */
        static Layout compact() {
            Layout l = new Layout();
            for (int i = 0; i < CONTROLS.length; ++i) { l.x[i] *= .85f; l.y[i] = CONTROLS[i].y >= .5f ? 1 - (1 - CONTROLS[i].y) * .85f : CONTROLS[i].y * .85f; l.size[i] = .8f; }
            return l;
        }
        /** Whether control i is on the screen: not hidden, and the toggle's switch only while the toggle is on. */
        boolean shown(int i) { return !hidden[i] && (i != TOGGLE || toggle.active()); }
        Properties toProperties() {
            Properties p = new Properties();
            for (int i = 0; i < CONTROLS.length; ++i)
                p.setProperty(CONTROLS[i].name, x[i] + "," + y[i] + "," + size[i] + "," + alpha[i] + "," + (hidden[i] ? 1 : 0));
            toggle.store(p, NAMES);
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
                    l.hidden[i] = f[4].trim().equals("1") && i != MENU && i != TOGGLE; // the menu stays: it is the way to the editor and to Exit
                } catch (RuntimeException ignored) { }
            }
            l.toggle = ButtonToggle.from(p, NAMES);
            return l;
        }
    }
    /** A control's name for people: its sign, and words where the sign alone is not enough. */
    static String title(int i) {
        String word = i == 8 ? L.t("سهم أعلى", "D-pad up") : i == 9 ? L.t("سهم أسفل", "D-pad down") : i == 10 ? L.t("سهم أيسر", "D-pad left") : i == 11 ? L.t("سهم أيمن", "D-pad right")
            : i == 12 ? L.t("لوحة اللمس", "Touchpad") : i == LSTICK ? L.t("العصا اليسرى", "Left stick") : i == RSTICK ? L.t("العصا اليمنى", "Right stick")
            : i == MENU ? L.t("زر القائمة", "Menu button") : i == TOGGLE ? L.t("زر التبديل", "Switch button") : "";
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

    /** held: a finger on the Button Toggle's button (what it sends: layout.toggle.sending(finger)). */
    private static final int NONE = -1, STICK = 100, DUAL = 200;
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
        second = layout.toggle.secondaryNow();
    }
    void onMenu(Runnable r) { onMenu = r; }
    /** The stored layout again (after the editor). */
    void reload() { release(); layout = load(getContext(), active(getContext())); second = layout.toggle.secondaryNow(); invalidate(); }

    /** Lets go of everything: no button may stay down while nobody sees the screen. */
    void release() {
        held.clear();
        if (layout != null) { layout.toggle.reset(); second = layout.toggle.secondaryNow(); }
        axes[0] = axes[1] = axes[2] = axes[3] = 128;
        pad = "";
        hold("");
    }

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
        layout.toggle.reset();
        second = layout.toggle.secondaryNow();
        axes[0] = axes[1] = axes[2] = axes[3] = 128;
        publish();
    }
    void gamepad(String words) {
        if (!padMode) { padMode = true; invalidate(); }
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
                    if (i == TOGGLE && !layout.toggle.active()) continue;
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
                held.put(id, land(id, find(e.getX(index), e.getY(index))));
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP: {
                Integer was = held.get(id);
                if (was != null && was >= STICK && was < DUAL) axes[(was - STICK) * 2] = axes[(was - STICK) * 2 + 1] = 128;
                held.remove(id);
                leave(id, was, was != null && was == TOGGLE && find(e.getX(index), e.getY(index)) == TOGGLE);
                if (was != null && was == MENU && find(e.getX(index), e.getY(index)) == MENU && onMenu != null) post(onMenu);
                break;
            }
            case MotionEvent.ACTION_CANCEL: release(); return true;
        }
        for (int p = 0; p < e.getPointerCount(); ++p) {
            Integer what = held.get(e.getPointerId(p));
            if (what == null) continue;
            float x = e.getX(p), y = e.getY(p);
            if (what == DUAL || what < STICK) { // a finger may slide from button to button, but not into a stick or the switch
                int now = find(x, y), finger = e.getPointerId(p);
                if (now >= STICK || (now == TOGGLE && what != TOGGLE) || (what == TOGGLE && now != TOGGLE)) continue;
                if (what == DUAL && now == layout.toggle.primary && layout.toggle.active()) continue; // still on the button: same function
                leave(finger, what, false);
                held.put(finger, land(finger, now));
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
        leave(finger, was, false);
        publish();
    }
    /** What a finger landing on control c holds: the toggle's button latches its function; the switch counts it. */
    private int land(int finger, int c) {
        ButtonToggle t = layout.toggle;
        if (!t.active() || editing) return c;
        if (c == t.primary) { t.press(finger); return DUAL; }
        if (c == TOGGLE) { t.switchDown(); switched(); }
        return c;
    }
    /** A finger leaving what it held ("tapped": lifted on the switch). */
    private void leave(int finger, Integer was, boolean tapped) {
        if (was == null) return;
        if (was == DUAL) layout.toggle.lift(finger);
        else if (was == TOGGLE) { layout.toggle.switchUp(tapped); switched(); invalidate(); }
    }
    /** The function shown last, and when the player last changed it: the button then says so for a moment. */
    private boolean second;
    private long switchedAt = -FLASH_MS;
    static final long FLASH_MS = 900;
    private void switched() {
        if (layout.toggle.secondaryNow() == second) return;
        second = !second;
        switchedAt = android.os.SystemClock.uptimeMillis();
        invalidate();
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

    private boolean down(int control) {
        for (int i = 0; i < held.size(); ++i) {
            int v = held.valueAt(i);
            if (v == control || (v == DUAL && layout.toggle.sending(held.keyAt(i)) == control)) return true;
        }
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
        if (editing && layout.toggle.active()) { // which button the switch belongs to
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke());
            paint.setColor(0x90ffb020);
            paint.setPathEffect(new DashPathEffect(new float[] {dp(5), dp(4)}, 0));
            canvas.drawLine(px(layout.toggle.primary), py(layout.toggle.primary), px(TOGGLE), py(TOGGLE), paint);
            paint.setPathEffect(null);
        }
        for (int i = 0; i < CONTROLS.length; ++i) {
            if (i == TOGGLE && !layout.toggle.active()) continue;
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
            ButtonToggle t = layout.toggle;
            boolean dual = t.active() && i == t.primary, second = !editing && t.active() && t.secondaryNow();
            if (dual || i == TOGGLE) {
                String now = i == TOGGLE ? CONTROLS[i].label : CONTROLS[second ? t.secondary : t.primary].label;
                twoWay(canvas, paint, x, y, r, now, i == TOGGLE ? "" : CONTROLS[second ? t.primary : t.secondary].label,
                    dual ? heldDual() : isDown(TOGGLE), second, a, editing ? ring : 0, stroke());
                if (editing && (overlapping(i) || i == selected)) circle(canvas, x, y, r * 1.06f, false, a, ring, false);
                continue;
            }
            circle(canvas, x, y, r, down(i), a, ring, hidden);
            letters(canvas, paint, CONTROLS[i].label, x, y, r * (CONTROLS[i].label.length() > 1 ? .7f : 1), scale(0xe0ffffff, a));
        }
        ButtonToggle t = layout.toggle;
        if (editing || padMode || touchHidden || !t.active() || layout.hidden[t.primary]) return;
        long since = android.os.SystemClock.uptimeMillis() - switchedAt;
        if (since < 0 || since >= FLASH_MS) return;
        changed(canvas, since / (float) FLASH_MS, t);
        postInvalidateOnAnimation();
    }
    private float stroke() { return Math.max(2, getHeight() / (editing ? 250f : 400f)); }

    /** The Button Toggle's button or its switch. The function a touch sends now is the large sign, the other one the
     *  small sign under it. The second function differs from the first by more than its colour: a filled amber button
     *  with a second ring. Also the editor's live example (ToggleViews). ring: its colour, 0 for the state's own. */
    static void twoWay(Canvas canvas, Paint paint, float x, float y, float r, String now, String other, boolean on, boolean second, float a, int ring, float stroke) {
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(scale(on ? second ? 0xc0ffb020 : 0x90ffffff : second ? 0x66ffa000 : 0x28ffffff, a));
        canvas.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(second ? stroke * 1.6f : stroke);
        paint.setColor(scale(ring != 0 ? (ring & 0xffffff) | 0xc0000000 : second ? 0xf0ffb020 : 0x80ffffff, a));
        canvas.drawCircle(x, y, r, paint);
        if (second) { paint.setStrokeWidth(stroke); canvas.drawCircle(x, y, r * .86f, paint); }
        boolean two = !other.isEmpty();
        letters(canvas, paint, now, x, two ? y - r * .12f : y, r * (now.length() > 1 ? .7f : 1), scale(second ? 0xffffe0a0 : 0xe0ffffff, a));
        if (two) letters(canvas, paint, "⇄ " + other, x, y + r * .62f, r * .38f, scale(0xc0ffffff, a));
    }
    private static void letters(Canvas canvas, Paint paint, String s, float x, float middle, float size, int color) {
        paint.setPathEffect(null);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(size);
        canvas.drawText(s, x, middle - (paint.ascent() + paint.descent()) / 2, paint);
    }
    /** For a moment after the function changed: a ring that opens around the button, and the new function above it,
     *  where the finger on the button does not cover it. It takes no touches. */
    private void changed(Canvas canvas, float at, ButtonToggle t) {
        float x = px(t.primary), y = py(t.primary), r = pr(t.primary), a = at < .6f ? 1 : (1 - at) / .4f;
        int color = second ? 0xffffb020 : 0xffffffff;
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke() * 2);
        paint.setColor(scale(color, 1 - at));
        canvas.drawCircle(x, y, r * (1 + .5f * at), paint);
        String s = CONTROLS[second ? t.secondary : t.primary].label;
        float h = r * .85f, w = Math.max(h * 1.5f, h * (.9f + .5f * s.length())), top = y - r * 1.35f - h;
        if (top < 0) top = y + r * 1.35f;
        float cx = clamp(x, w / 2, Math.max(w / 2, getWidth() - w / 2));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(scale(second ? 0xf0ffb020 : 0xf0ffffff, a));
        canvas.drawRoundRect(cx - w / 2, top, cx + w / 2, top + h, h / 2, h / 2, paint);
        letters(canvas, paint, s, cx, top + h / 2, h * .72f, scale(0xff101418, a));
    }
    private boolean isDown(int control) {
        for (int k = 0; k < held.size(); ++k) if (held.valueAt(k) == control) return true;
        return false;
    }
    private boolean heldDual() {
        for (int k = 0; k < held.size(); ++k) if (held.valueAt(k) == DUAL) return true;
        return false;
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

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
        new Control("lstick", "", .41, .30, .17, true), new Control("rstick", "", -.72, .17, .12, true),
        new Control("menu", "☰", .26, .76, .045, false), // under the race clock, above the racers' pictures
        new Control("toggle", "OFF", -.42, .09, .06, false), // the app's own too: Sticky Hold on or off (HoldToggle), never sent to the game
    };
    static final int LEFT = 10, RIGHT = 11, OPTIONS = 13;
    static final int LSTICK = 16, RSTICK = 17, MENU = 18, SWITCH = 19;
    /** The control names, by index (the pad file's button names for 0..15). */
    static final String[] NAMES = new String[CONTROLS.length];
    static { for (int i = 0; i < CONTROLS.length; ++i) NAMES[i] = CONTROLS[i].name; }
    /** Groups the editor's spacing control moves apart or together. */
    static final int[][] GROUPS = {{0, 1, 2, 3}, {8, 9, 10, 11}};

    /** One layout: per control its place (as CONTROLS), size and opacity factors and whether it is hidden; and which buttons
     *  Sticky Hold works on (sticky; HoldToggle.can), at first ✕ alone: the accelerator. */
    static final class Layout {
        final float[] x = new float[CONTROLS.length], y = new float[CONTROLS.length], size = new float[CONTROLS.length], alpha = new float[CONTROLS.length];
        final boolean[] hidden = new boolean[CONTROLS.length], sticky = new boolean[HoldToggle.BUTTONS];
        Layout() {
            sticky[0] = true;
            for (int i = 0; i < CONTROLS.length; ++i) { x[i] = CONTROLS[i].x; y[i] = CONTROLS[i].y; size[i] = 1; alpha[i] = 1; }
        }
        Layout copy() {
            Layout l = new Layout();
            System.arraycopy(x, 0, l.x, 0, x.length); System.arraycopy(y, 0, l.y, 0, y.length);
            System.arraycopy(size, 0, l.size, 0, size.length); System.arraycopy(alpha, 0, l.alpha, 0, alpha.length);
            System.arraycopy(hidden, 0, l.hidden, 0, hidden.length); System.arraycopy(sticky, 0, l.sticky, 0, sticky.length);
            return l;
        }
        /** Smaller controls, nearer the edges (and so further from the picture's middle). */
        static Layout compact() {
            Layout l = new Layout();
            for (int i = 0; i < CONTROLS.length; ++i) { l.x[i] *= .85f; l.y[i] = CONTROLS[i].y >= .5f ? 1 - (1 - CONTROLS[i].y) * .85f : CONTROLS[i].y * .85f; l.size[i] = .8f; }
            l.x[LSTICK] = .375f;
            return l;
        }
        Properties toProperties() {
            Properties p = new Properties();
            for (int i = 0; i < CONTROLS.length; ++i)
                p.setProperty(CONTROLS[i].name, x[i] + "," + y[i] + "," + size[i] + "," + alpha[i] + "," + (hidden[i] ? 1 : 0));
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < sticky.length; ++i) if (sticky[i]) s.append(s.length() == 0 ? "" : " ").append(CONTROLS[i].name);
            p.setProperty(STICKY, s.toString()); // empty: none was chosen, which is not the same as never asked
            p.setProperty(MADE, "2");
            return p;
        }
        /** The driving view: what the hands reach for while the phone is tilted. A jump on each side below, the weapon over the right one, the
         *  brake and the camera beside the left one, the game's pause (OPTIONS) at the top; ✕ is not needed (auto-accelerate). They leave free what the game draws at the edges: on the
         *  left the racers' pictures and the player's place (as far as .24), on the right the map and, below, the boost gauge. */
        static Layout driving() {
            Layout l = new Layout();
            java.util.Arrays.fill(l.hidden, true);
            java.util.Arrays.fill(l.sticky, false); // its switch is not there
            put(l, 5, .385f, .20f, 1.7f); put(l, 7, -.135f, .26f, 1.7f); // L1, R1
            put(l, 1, -.125f, .505f, 1.25f); put(l, 2, .60f, .13f, 1); // the weapon, the brake
            put(l, 4, .78f, .12f, .9f); // the camera
            put(l, OPTIONS, -.46f, .92f, 1.1f); // the game's own pause, between the fruit and the lap: on the left it would cover the race clock
            put(l, LSTICK, .60f, .42f, 1);
            l.hidden[MENU] = false;
            return l;
        }
        /** For the game's menus: this layout less what they do not use (the sticks, the pad's middle), with large arrows around the left
         *  stick's place. ✕ ○ □ △ are always there: a menu's own line at the bottom names them. */
        Layout menus() {
            Layout l = copy();
            for (int i : new int[] {12, 13, 14, 15, LSTICK, RSTICK}) l.hidden[i] = true;
            l.hidden[0] = l.hidden[1] = l.hidden[2] = l.hidden[3] = false;
            float cx = x[LSTICK] < 0 ? Math.min(x[LSTICK], -.27f) : Math.max(x[LSTICK] - .14f, .27f), cy = clamp(y[LSTICK], .27f, .73f), step = .155f;
            put(l, 8, cx, cy + step, 1.6f); put(l, 9, cx, cy - step, 1.6f); put(l, LEFT, cx - step, cy, 1.6f); put(l, RIGHT, cx + step, cy, 1.6f);
            return l;
        }
        /** For a scene of the game, which △ skips: this layout's △ alone. While the game loads: nothing at all. */
        Layout only(int button) {
            Layout l = copy();
            java.util.Arrays.fill(l.hidden, true);
            if (button != NONE) l.hidden[button] = false;
            return l;
        }
        private static void put(Layout l, int i, float x, float y, float size) { l.x[i] = x; l.y[i] = y; l.size[i] = size; l.hidden[i] = false; }
        static Layout from(Properties p, Layout base) {
            Layout l = base.copy();
            for (int i = 0; i < CONTROLS.length; ++i) {
                String v = p.getProperty(CONTROLS[i].name);
                if (v == null) continue;
                String[] f = v.split(",");
                try {
                    float ox = Float.parseFloat(f[0]), oy = Float.parseFloat(f[1]);
                    if (!(i == LSTICK && oldStick(ox, oy) || i == MENU && oldMenu(ox, oy))) { l.x[i] = ox; l.y[i] = oy; }
                    l.size[i] = clamp(Float.parseFloat(f[2]), .5f, 2); l.alpha[i] = clamp(Float.parseFloat(f[3]), .1f, 1);
                    l.hidden[i] = f[4].trim().equals("1") && i != MENU && i != SWITCH || i == SWITCH && base.hidden[i]; // the menu stays: it is the way to the editor and to Exit; so does the way to let go of held buttons (during a race)
                } catch (RuntimeException ignored) { }
            }
            // A driving view stored before its pause button existed (1.5.0-beta.3 and earlier) has OPTIONS hidden because nobody could see it there, not by choice.
            if (base.hidden[SWITCH] && p.getProperty(MADE) == null && l.hidden[OPTIONS]) put(l, OPTIONS, base.x[OPTIONS], base.y[OPTIONS], base.size[OPTIONS]);
            String s = p.getProperty(STICKY);
            if (s == null && !p.getProperty("hold", "").trim().isEmpty()) s = p.getProperty("hold"); // 1.2.0-beta.2's own choice of buttons
            if (s != null) {
                List<String> names = java.util.Arrays.asList(s.trim().split("\\s+"));
                for (int i = 0; i < l.sticky.length; ++i) l.sticky[i] = HoldToggle.can(i) && names.contains(CONTROLS[i].name);
            }
            return l;
        }
        /** Whether this is where ☰ stood until 1.5.0-beta.3 (the default layout, the compact one): on the race clock's numbers. */
        private static boolean oldMenu(float x, float y) { return Math.abs(x - .30f) < .0005f && Math.abs(y - .92f) < .0005f || Math.abs(x - .255f) < .0005f && Math.abs(y - .932f) < .0005f; }
        private static final String STICKY = "sticky", MADE = "made";
        /** Whether this is where the left stick stood until 1.4.0-beta.4, in a layout whose other buttons were changed: over the racers' pictures. */
        private static boolean oldStick(float x, float y) { return Math.abs(x - .27f) < .0005f && Math.abs(y - .30f) < .0005f || Math.abs(x - .2295f) < .0005f && Math.abs(y - .255f) < .0005f; }
    }
    /** A control's name for people: its sign, and words where the sign alone is not enough. */
    static String title(int i) {
        String word = i == 8 ? L.t("سهم أعلى", "D-pad up") : i == 9 ? L.t("سهم أسفل", "D-pad down") : i == 10 ? L.t("سهم أيسر", "D-pad left") : i == 11 ? L.t("سهم أيمن", "D-pad right")
            : i == 12 ? L.t("لوحة اللمس", "Touchpad") : i == LSTICK ? L.t("العصا اليسرى", "Left stick") : i == RSTICK ? L.t("العصا اليمنى", "Right stick")
            : i == MENU ? L.t("زر القائمة", "Menu button") : i == SWITCH ? L.t("مفتاح التثبيت باللمس", "Sticky Hold switch") : "";
        return i == 12 || i == SWITCH || CONTROLS[i].stick ? word : i == 13 ? "OPTIONS" : word.isEmpty() ? CONTROLS[i].label : CONTROLS[i].label + " " + word;
    }
    static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    // ---- the stored layouts: settings/controls/<id>.properties, the chosen one in settings/controls/active ----
    static final String[] LAYOUTS = {"default", "compact", "custom1", "custom2"};
    /** The driving view's own layout, used beside the chosen one; the editor changes it too (EDITED). */
    static final String DRIVING = "driving";
    static final String[] EDITED = {"default", "compact", "custom1", "custom2", DRIVING};
    static String layoutName(int i) {
        return i == 0 ? L.t("الافتراضي", "Default") : i == 1 ? L.t("مدمج", "Compact") : i == 4 ? L.t("عرض القيادة", "Driving view") : L.t("مخصّص", "Custom") + " " + (i - 1);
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
    static Layout builtin(String id) { return id.equals("compact") ? Layout.compact() : id.equals(DRIVING) ? Layout.driving() : new Layout(); }
    static boolean changed(Context c, String id) { return changed(layoutDir(c), id); }
    static boolean changed(File dir, String id) { return new File(dir, id + ".properties").isFile(); }
    static Layout load(Context c, String id) { return load(layoutDir(c), id); }
    static Layout load(File dir, String id) {
        File f = new File(dir, id + ".properties");
        return f.isFile() ? Layout.from(Mods.load(f), builtin(id)) : builtin(id);
    }
    static void save(File dir, String id, Layout l) throws Exception { Mods.store(new File(dir, id + ".properties"), l.toProperties()); }
    /** The layout's original form again; unsaved work of an earlier version's editor on it goes too, or it would come back later. */
    static void reset(Context c, String id) { reset(layoutDir(c), id); }
    static void reset(File dir, String id) {
        new File(dir, id + ".properties").delete();
        File draft = new File(dir, EditorDraft.FILE);
        if (draft.isFile() && id.equals(Mods.load(draft).getProperty("layout"))) draft.delete();
    }

    /** TAPPED + i: a finger that landed on button i while Sticky Hold is on and works on it. Its landing changed what is held; the finger itself presses nothing. */
    private static final int NONE = -1, STICK = 100, TAPPED = 200;
    private final File file, next;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SparseArray<Integer> held = new SparseArray<>(); // pointer -> control index (sticks: STICK + 0 or 1)
    private final int[] axes = {128, 128, 128, 128};
    private String written = "";
    Layout layout;
    /** Works only while the game says that a race is on (racing), and only on the layout's chosen buttons. */
    final HoldToggle hold = new HoldToggle(i -> layout.sticky[i]);
    private Runnable onMenu;

    Controls(Context context, File file) {
        super(context);
        this.file = file;
        next = file == null ? null : new File(file.getPath() + ".new");
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        layout = load(context, active(context));
        driving = load(context, DRIVING);
    }
    void onMenu(Runnable r) { onMenu = r; }
    /** The quick panel's swipe where a button covers the edge (in the driving view most of it): the button is pressed as always,
     *  and let go of when the finger goes on inward at once. A stick keeps its finger. */
    private EdgeSwipe swipe;
    private Runnable onSwipe;
    private float edge;
    private int swiping = NONE;
    private long landed;
    void onSwipe(float edge, EdgeSwipe s, Runnable open) { this.edge = edge; swipe = s; onSwipe = open; }
    /** The stored layout again (after the editor). */
    void reload() {
        release();
        layout = chosen = load(getContext(), active(getContext()));
        driving = load(getContext(), DRIVING);
        menus = scene = nothing = null;
        arrange();
        invalidate();
    }

    // ---- how much of the touch controls is on the screen: the player's choice, by the button at the top ----
    /** All of them; in a race only the few of the driving view (else all: menus, battles and the hub need them); none but ☰.
     *  The numbers are those of the setting VIEW, where 1 has meant "hidden" since 0.8. */
    static final int ALL = 0, NOTHING = 1, DRIVE = 2;
    static final String VIEW = "touch_hidden", AUTO = "auto_gas";
    static int view(Properties app) { String v = app.getProperty(VIEW, "2"); return v.equals("1") ? NOTHING : v.equals("0") ? ALL : DRIVE; }
    /** The layout whose buttons are on the screen in a race: what the editor opens. */
    static String inUse(Context c, Properties app) { return view(app) == DRIVE ? DRIVING : active(c); }
    /** The view in which a layout is seen in a race: after the editor changed it or chose it. */
    static int viewOf(String layout) { return layout.equals(DRIVING) ? DRIVE : ALL; }
    static boolean auto(Properties app) { return !app.getProperty(AUTO, "1").equals("0"); }
    static String viewName(int v) {
        return v == DRIVE ? L.t("عرض القيادة: أزرار قليلة", "Driving view: a few buttons") : v == NOTHING ? L.t("بلا أزرار", "No buttons") : L.t("كل الأزرار", "All buttons");
    }
    static String viewShort(int v) { return v == DRIVE ? L.t("عرض القيادة", "Driving view") : v == NOTHING ? L.t("بلا أزرار", "No buttons") : L.t("كل الأزرار", "All buttons"); }
    static int nextView(int v) { return v == ALL ? DRIVE : v == DRIVE ? NOTHING : ALL; }
    private int view = ALL;
    private Layout chosen, driving; // chosen: kept while the driving view's is in use
    int view() { return view; }
    /** Another view. The fingers let go of their buttons (they may be gone), but what Sticky Hold keeps goes on where its button is no longer
     *  shown: ✕ stays pressed when the buttons are hidden during a race. */
    void view(int to) {
        if (to == view) return;
        view = to;
        lift();
        arrange();
        publish();
    }
    private void lift() { held.clear(); axes[0] = axes[1] = axes[2] = axes[3] = 128; }
    /** Puts the layout of the driving view, or of the game's menus, in the chosen one's place, or back. */
    private void arrange() {
        if (layout != driving && layout != menus && layout != scene && layout != nothing) chosen = layout;
        Layout now = editing ? chosen : view == DRIVE && hold.racing() ? driving : !few || hold.racing() || screen == PLAY ? chosen
            : screen == IN_MENU || peek ? menus() : screen == SCENE ? scene() : nothing();
        if (onQuiet != null && still(now) != quiet) onQuiet.accept(quiet = still(now));
        if (now == layout) return;
        Layout was = layout;
        layout = now;
        for (int k = held.size() - 1; k >= 0; --k) { // a finger stays on a button that stays in its place (✕ held from the start's pictures into the countdown), else lets go
            int what = held.valueAt(k), i = what >= TAPPED ? what - TAPPED : what >= STICK ? what - STICK + LSTICK : what;
            if (shown(i) && was.x[i] == now.x[i] && was.y[i] == now.y[i] && was.size[i] == now.size[i]) continue;
            if (CONTROLS[i].stick) axes[(i - LSTICK) * 2] = axes[(i - LSTICK) * 2 + 1] = 128;
            held.remove(held.keyAt(k));
        }
        if (now == driving) for (int i = 0; i < HoldToggle.BUTTONS; ++i) if (shown(i)) hold.release(i); // it has its own button there, which a tap would not let go
    }
    /** In a menu of the game only the buttons that menus use (Layout.menus), in its scenes △ alone, while it loads none, if the player wants it
     *  so (the setting MENUS). */
    static final String MENUS = "menu_buttons";
    static boolean few(Properties app) { return !app.getProperty(MENUS, "few").equals("all"); }
    static final int PLAY = 0, IN_MENU = 1, SCENE = 2, LOADING = 3;
    private int screen = PLAY;
    private boolean few;
    private Layout menus, scene, nothing; // made from the chosen one when they are first needed
    private Layout menus() { return menus != null ? menus : (menus = chosen.menus()); }
    private Layout scene() { return scene != null ? scene : (scene = chosen.only(3)); }
    private Layout nothing() { return nothing != null ? nothing : (nothing = chosen.only(NONE)); }
    private boolean still(Layout l) { return l != null && (l == scene || l == nothing); }
    /** Told at once and at each change whether the screen is left to a scene of the game or to its loading: other things over the picture go too. */
    void whenQuiet(java.util.function.Consumer<Boolean> r) { onQuiet = r; r.accept(quiet); }
    private java.util.function.Consumer<Boolean> onQuiet;
    private boolean quiet;
    /** Then a touch beside △ brings the menus' buttons and ☰ for PEEK_MS after the last touch: the way out, and to anything the game may ask meanwhile. */
    static final long PEEK_MS = 4000;
    private boolean peek;
    private int peeking = NONE; // the finger that brought them
    private final Runnable peeked = this::unpeek;
    void unpeek() { if (peek) { peek = false; arrange(); publish(); } }
    private void peek() { removeCallbacks(peeked); postDelayed(peeked, PEEK_MS); if (!peek) { peek = true; arrange(); } }
    void few(boolean on) { if (on != few) { few = on; arrange(); publish(); } }
    /** The game says what is on its screen (Game.whenScreen). A loader that cannot tell never says it: PLAY, all the buttons. */
    void screen(int now) { if (now != screen) { screen = now; peek = false; removeCallbacks(peeked); arrange(); publish(); } }
    /** The arrows beside the left stick, which does the same: gone with the setting MENUS, they only cover the picture. */
    private boolean spare(int i) { return few && !editing && i >= 8 && i <= RIGHT && !layout.hidden[LSTICK]; }
    /** Whether control i is on the screen, for the eyes and for the fingers. */
    private boolean shown(int i) {
        if (editing) return !layout.hidden[i] || i != SWITCH && (ghosts || i == selected);
        if (layout.hidden[i] || spare(i) || view == NOTHING && i != MENU) return false;
        if (i == SWITCH) return hold.racing();
        return i != LSTICK || layout != driving || tilt == Tilt.NONE; // the phone itself steers
    }

    /** Auto-accelerate: in a race the game has ✕ pressed without a finger, when the buttons are few or hidden. Hidden, only for who steers by
     *  tilting: without that they are hidden for a controller, which has its own ✕. Never while the game screen is not in front. */
    private boolean auto = true, front = true;
    void auto(boolean on) { if (on != auto) { auto = on; publish(); } }
    void front(boolean is) { if (is != front) { front = is; publish(); } }
    private boolean gas() { return front && hold.racing() && !padMode && (selfDrive && tilt != Tilt.NONE || auto && (layout == driving || view == NOTHING && tilt != Tilt.NONE)); }

    // ---- auto-drive: while the phone steers by tilting, the button in the switch's place ----
    /** Touched once, ✕ stays pressed during races, and the button goes away after SEEN_MS. Its place still answers: a touch there brings it
     *  back for as long, and a touch while it is seen turns auto-drive off. It lasts over pauses and races, until the game screen closes; at each start
     *  of a race it is seen for a moment, so that nobody has to guess why the kart drives. */
    static final long SEEN_MS = 2000;
    private boolean selfDrive, seen, turned;
    private final Runnable away = this::vanish;
    void vanish() { seen = false; invalidate(); }
    private void reveal() { seen = true; removeCallbacks(away); postDelayed(away, SEEN_MS); invalidate(); }
    private boolean driveButton() { return tilt != Tilt.NONE && !editing; }
    private void touchDrive() {
        turned = !selfDrive || seen;
        if (turned) selfDrive = !selfDrive;
        reveal();
    }

    /** Lets go of everything: no button may stay down while nobody sees the screen. */
    void release() {
        held.clear();
        peeking = NONE;
        hold.off();
        axes[0] = axes[1] = axes[2] = axes[3] = 128;
        pad = "";
        hold("");
    }

    /** The game says that a race goes on now, or that it does not (Game.whenRacing): outside a race there is no Sticky
     *  Hold, and nothing of it is left. */
    void racing(boolean now) {
        if (now == hold.racing()) return;
        for (int i = held.size() - 1; i >= 0; --i) if (held.valueAt(i) == SWITCH) held.remove(held.keyAt(i)); // its switch is gone
        ordinary();
        hold.racing(now);
        if (now && selfDrive) reveal();
        arrange();
        publish();
    }
    /** Sticky Hold off: lets go of the buttons it keeps pressed; the fingers on the screen go on. */
    void holdOff() {
        if (!hold.on()) return;
        ordinary();
        hold.off();
        publish();
    }
    /** The fingers whose button is held become ordinary ones: lifted, they release it. */
    private void ordinary() {
        for (int i = 0; i < held.size(); ++i) {
            int what = held.valueAt(i);
            if (what >= TAPPED && hold.held(what - TAPPED)) held.put(held.keyAt(i), what - TAPPED);
        }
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
    float px(int i) { return i == SWITCH ? spot()[0] : ownX(i); }
    float py(int i) { return i == SWITCH ? spot()[1] : ownY(i); }
    private float ownX(int i) { float x = layout.x[i]; return x < 0 ? getWidth() + x * getHeight() : x * getHeight(); }
    private float ownY(int i) { return (1 - layout.y[i]) * getHeight(); }
    float pr(int i) { return CONTROLS[i].r * layout.size[i] * getHeight(); }
    /** Puts control i's centre at pixel (cx, cy), kept whole on the screen, in the layout's units (from the nearer edge). */
    void place(int i, float cx, float cy) {
        float r = pr(i), w = getWidth(), h = getHeight();
        cx = clamp(cx, r, w - r); cy = clamp(cy, r, h - r);
        layout.x[i] = cx < w / 2 ? cx / h : -(w - cx) / h;
        layout.y[i] = 1 - cy / h;
    }

    /** The switch's place: the layout's own, or the nearest free one where another control is already there (a button moved
     *  to it in a layout made before there was a switch, a 4:3 screen): it must neither take a button's touches
     *  nor be out of reach. In the editor only until the player has put the switch somewhere: then it stays there, in red. */
    private float[] spot() {
        int key = java.util.Arrays.hashCode(new int[] {getWidth(), getHeight(), editing ? 1 : 0, java.util.Arrays.hashCode(layout.x),
            java.util.Arrays.hashCode(layout.y), java.util.Arrays.hashCode(layout.size), java.util.Arrays.hashCode(layout.hidden)});
        if (spot != null && key == spotKey) return spot;
        float x = ownX(SWITCH), y = ownY(SWITCH), r = pr(SWITCH), w = getWidth(), h = getHeight(), step = h / 60;
        float[] at = {x, y};
        if (h > 0 && !free(x, y) && !(editing && moved())) {
            double nearest = Double.MAX_VALUE;
            for (float cy = r; cy <= h - r; cy += step) for (float cx = r; cx <= w - r; cx += step) {
                double d = Math.hypot(cx - x, cy - y);
                if (d < nearest && free(cx, cy)) { nearest = d; at = new float[] {cx, cy}; }
            }
        }
        spotKey = key;
        return spot = at;
    }
    private float[] spot;
    private int spotKey;
    /** Whether the switch would touch no other shown control here. */
    private boolean free(float x, float y) {
        for (int i = 0; i < SWITCH; ++i) if (!layout.hidden[i] && Math.hypot(x - ownX(i), y - ownY(i)) < pr(i) + pr(SWITCH)) return false;
        return true;
    }
    /** Whether the switch has another place than in the built-in layouts. */
    private boolean moved() {
        for (Layout l : new Layout[] {new Layout(), Layout.compact()})
            if (Math.abs(layout.x[SWITCH] - l.x[SWITCH]) < .001f && Math.abs(layout.y[SWITCH] - l.y[SWITCH]) < .001f) return false;
        return true;
    }

    /** The circles of the controls on the screen, {x, y, radius} each, for the measurement panel to keep clear of. The Sticky Hold switch counts outside
     *  a race too, and all of them while a controller is in use: they come back during play, and the panel should not jump then. */
    List<float[]> circles() {
        List<float[]> out = new ArrayList<>();
        Layout now = layout;
        if (still(now)) layout = menus(); // a scene or loading: they come back after it
        for (int i = 0; i < CONTROLS.length; ++i)
            if (getHeight() > 0 && !layout.hidden[i] && !spare(i) && (view != NOTHING || i == MENU)) out.add(new float[] {px(i), py(i), pr(i)});
        layout = now;
        return out;
    }
    /** Whether a finger landing here would press a control. */
    boolean hits(float x, float y) { return find(x, y) != NONE; }

    private int find(float x, float y) {
        // While Sticky Hold is on, its switch comes before whatever is over it on a screen without a free place (a stick would take the
        // touch): the way to let go must always answer.
        if (!editing && hold.on() && shown(SWITCH) && Math.hypot(x - px(SWITCH), y - py(SWITCH)) < pr(SWITCH)) return SWITCH;
        for (int s = 0; s < 2; ++s) {
            int i = LSTICK + s;
            if (shown(i) && Math.hypot(x - px(i), y - py(i)) < pr(i) * 1.15) return STICK + s;
        }
        int best = NONE;
        double nearest = 1.25; // a little beyond the drawn edge still counts
        for (int i = 0; i < CONTROLS.length; ++i) {
            if (CONTROLS[i].stick || !shown(i)) continue;
            double d = Math.hypot(x - px(i), y - py(i)) / pr(i);
            if (d < nearest) { nearest = d; best = i; }
        }
        return best;
    }

    // ---- edit mode (ControlsEditor) ----
    boolean editing;
    /** In the editor: hidden controls are drawn too, faintly, and can be touched. */
    boolean ghosts = true;
    /** A controller's words (Gamepad.java), after the touches'; while one is in use only the menu button is drawn. */
    private String pad = "";
    private boolean padMode;
    /** Where tilting the phone puts the left stick (Tilt.java), or Tilt.NONE. A finger on the left stick, on the D-pad's ◀ or ▶, a controller
     *  and a test's words come first. Written as a word of its own that the loader heeds in a race only, so the game's menus never feel it. */
    private int tilt = Tilt.NONE;
    private int drawn = 128;
    void tilt(int to) {
        if (to == tilt) return;
        if ((to == Tilt.NONE) != (tilt == Tilt.NONE)) invalidate(); // the driving view's stick, the auto-drive button
        if (tilt == Tilt.NONE) holdOff(); // its switch gives its place to auto-drive: nothing may stay held without a way to let go
        tilt = to;
        write();
        int now = steering() ? tilt : 128; // the drawn stick follows, in steps that can be seen
        if (now != drawn && (Math.abs(now - drawn) >= 8 || now == 128)) { drawn = now; invalidate(); }
    }
    private boolean steering() {
        return tilt != Tilt.NONE && hold.racing() && !padMode && !touched(STICK) && !touched(LEFT) && !touched(RIGHT) && !script.contains("lx=");
    }
    void gamepad(String words) {
        if (!padMode) { padMode = true; holdOff(); invalidate(); } // the touch buttons are not drawn now: none may stay held unseen
        if (words.equals(pad)) return;
        pad = words;
        publish();
    }
    int selected = NONE;
    private float grabX, grabY, downX, downY;
    private boolean moving;
    /** A control was chosen; a control was moved and let go. */
    Runnable onSelect, onMoved;
    /** Set: a touch in the editor only names a control to this and moves nothing (the choice of buttons for Sticky Hold). */
    java.util.function.IntConsumer onPick;

    /** Pairs of shown controls whose circles cross (a touch between them would be taken by either). */
    List<int[]> overlaps() {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < CONTROLS.length; ++i) for (int j = i + 1; j < CONTROLS.length; ++j) {
            if (layout.hidden[i] || layout.hidden[j]) continue;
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
                    if (!shown(i)) continue;
                    double d = Math.hypot(x - px(i), y - py(i)) / Math.max(pr(i), Math.max(getHeight() * .04f, dp(16)));
                    if (d < nearest) { nearest = d; best = i; }
                }
                if (onPick != null) { selected = NONE; if (best != NONE) onPick.accept(best); break; }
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
                if (peek || still(layout) && find(e.getX(index), e.getY(index)) == NONE) {
                    boolean first = !peek;
                    peek();
                    if (first) { peeking = id; held.put(id, NONE); break; } // this touch only brings them: it presses nothing that appears under it
                }
                held.put(id, land(find(e.getX(index), e.getY(index))));
                if (swipe != null && swiping == NONE && e.getX(index) >= getWidth() - edge && held.get(id) >= 0 && (held.get(id) < STICK || held.get(id) >= TAPPED)) {
                    swiping = id;
                    landed = e.getEventTime();
                    swipe.down(e.getX(index), e.getY(index));
                }
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP: {
                Integer was = held.get(id);
                if (id == peeking) peeking = NONE;
                if (id == swiping) swiping = NONE;
                if (was != null && was >= STICK && was < TAPPED) axes[(was - STICK) * 2] = axes[(was - STICK) * 2 + 1] = 128;
                held.remove(id);
                if (was != null && was == MENU && find(e.getX(index), e.getY(index)) == MENU && onMenu != null) post(onMenu);
                break;
            }
            case MotionEvent.ACTION_CANCEL: swiping = NONE; release(); return true;
        }
        if (swiping != NONE) {
            int p = e.findPointerIndex(swiping);
            if (p >= 0 && swipe.move(e.getX(p), e.getY(p), e.getEventTime() - landed)) {
                forget(swiping);
                swiping = NONE;
                onSwipe.run();
            }
        }
        for (int p = 0; p < e.getPointerCount(); ++p) {
            Integer what = held.get(e.getPointerId(p));
            if (what == null) continue;
            float x = e.getX(p), y = e.getY(p);
            if (what >= TAPPED || what < STICK) { // a finger may slide from button to button, but not into a stick or onto the switch
                int now = find(x, y);
                if (now >= STICK || (now == SWITCH) != (what == SWITCH) || e.getPointerId(p) == peeking) continue;
                if (what >= TAPPED && (now == NONE || now == what - TAPPED)) continue; // still that tap, also a little beside the button
                held.put(e.getPointerId(p), now); // sliding is no tap: the button is pressed while the finger is on it, and what is held stays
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
        if (was != null && was >= TAPPED) hold.release(was - TAPPED); // it was a drag, no tap: it must not leave a button held
        if (was != null && was == SWITCH) { if (!driveButton()) turn(); else if (turned) { selfDrive = !selfDrive; turned = false; } } // nor its switch turned over
        publish();
    }
    /** A finger lands on control c: returns what it holds. The switch and a held button change here, at once, and only here. */
    private int land(int c) {
        if (c == SWITCH) { if (driveButton()) touchDrive(); else turn(); }
        if (c == HoldToggle.OPTIONS) holdOff(); // the game's own pause menu: not a moment of it with a button held
        if (!hold.on(c)) return c;
        hold.tap(c);
        return TAPPED + c;
    }
    /** Sticky Hold on or off. A finger that is on a button meanwhile goes on pressing it: lifted, it leaves the button held
     *  when it is now on, and released when it is now off. */
    private void turn() {
        ordinary();
        hold.turn();
        for (int i = 0; i < held.size(); ++i) { // on: the ordinary ones hold
            int what = held.valueAt(i);
            if (!hold.on(what)) continue;
            if (!hold.held(what)) hold.tap(what);
            held.put(held.keyAt(i), TAPPED + what);
        }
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

    /** Whether the pad's button is pressed: a finger is on it, or Sticky Hold keeps it. */
    private boolean down(int control) { return hold.held(control) || touched(control); }
    private boolean touched(int control) {
        for (int i = 0; i < held.size(); ++i) if (held.valueAt(i) == control || held.valueAt(i) == TAPPED + control && hold.held(control)) return true;
        return false;
    }

    private void publish() { write(); invalidate(); }
    private void write() {
        StringBuilder text = new StringBuilder();
        boolean braking = touched(2) && (view != ALL || gas()); // □ against an ✕ that has no button here to let go of: the brake wins
        for (int i = 0; i < LSTICK; ++i) {
            if (touched(i)) text.append(CONTROLS[i].name).append(' ');
            if (i == 0 ? !braking && (hold.held(0) || gas()) : hold.held(i)) text.append("hold=").append(CONTROLS[i].name).append(' '); // the loader drops these the moment there is no race, before this app hears of it
        }
        text.append("lx=").append(axes[0]).append(" ly=").append(axes[1]).append(" rx=").append(axes[2]).append(" ry=").append(axes[3]);
        if (!pad.isEmpty()) text.append(' ').append(pad);
        if (!script.isEmpty()) text.append(' ').append(script); // later words win in the loader
        if (steering()) text.append(" tilt=").append(tilt);
        text.append('\n');
        put(text.toString());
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
            boolean hidden = layout.hidden[i];
            if (!shown(i) || padMode && !editing && i != MENU) continue;
            float x = px(i), y = py(i), r = pr(i), a = hidden ? .35f : layout.alpha[i];
            if (i == SWITCH && driveButton()) { if (seen || !selfDrive) driveButton(canvas, x, y, r, Math.max(a, selfDrive ? ON_SEEN : .7f)); continue; }
            if (art && PadArt.has(i)) { picture(canvas, i, x, y, r, a); continue; }
            int ring = !editing ? 0xffffffff : i == selected ? 0xffffd54a : overlapping(i) ? 0xffff5050 : 0xffffffff;
            if (CONTROLS[i].stick) {
                int s = i - LSTICK;
                circle(canvas, x, y, r, false, a, ring, hidden);
                int across = s == 0 && steering() ? tilt : axes[s * 2];
                float kx = (across - 128) / 128f * r, ky = (axes[s * 2 + 1] - 128) / 128f * r;
                circle(canvas, x + kx, y + ky, r * .42f, across != 128 || axes[s * 2 + 1] != 128, a, ring, hidden);
                continue;
            }
            // The switch says its state by its word, its colour and its lock; while it is on the buttons it works on have a lock, and the
            // others look as always. In the editor the chosen ones have it too.
            if (i == SWITCH || hold.on(i) || editing && i < HoldToggle.BUTTONS && layout.sticky[i]) {
                boolean on = i == SWITCH ? hold.on() : hold.held(i);
                if (i == SWITCH && !editing) a = Math.max(a, on ? ON_SEEN : OFF_SEEN);
                sticky(canvas, paint, x, y, r, i != SWITCH ? CONTROLS[i].label : on ? "ON" : "OFF", on, on || down(i), a, editing ? ring : 0, stroke(), hidden);
                continue;
            }
            circle(canvas, x, y, r, down(i), a, ring, hidden);
            letters(canvas, paint, CONTROLS[i].label, x, y, r * (CONTROLS[i].label.length() > 1 ? .7f : 1), scale(0xe0ffffff, a));
        }
    }
    private void driveButton(Canvas canvas, float x, float y, float r, float a) {
        circle(canvas, x, y, r, false, 1, 0xffffffff, false);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(scale(selfDrive ? 0xf0f08a00 : 0xd01d3f7d, a));
        canvas.drawCircle(x, y, r * .95f, paint);
        String[] words = L.t("القيادة الآلية", "Auto-drive").split(" ", 2);
        float size = r * .52f;
        paint.setTextSize(size);
        for (String w : words) size = Math.min(size, r * .52f * r * 1.65f / Math.max(1, paint.measureText(w)));
        for (int k = 0; k < words.length; ++k) letters(canvas, paint, words[k], x, y + (words.length == 1 ? 0 : (k - .5f) * size * 1.15f), size, 0xffffffff);
    }
    // ---- the racing look (PadArt.java) ----
    /** Set by the screens from the player's choice; the plain look needs nothing. */
    private boolean art;
    void art(boolean on) { if (on != art) { art = on; pictures = null; invalidate(); } }
    /** Per control its picture, drawn once for its size; then the two knobs; then the buttons as they are in the menus. */
    private android.graphics.Bitmap[] pictures;
    private android.graphics.RectF at;
    private void picture(Canvas canvas, int i, float x, float y, float r, float a) {
        int s = i - LSTICK;
        if (CONTROLS[i].stick) {
            put(canvas, i, i, x, y, r, a * .7f);
            int across = s == 0 && steering() ? tilt : axes[s * 2];
            float kx = (across - 128) / 128f * r, ky = (axes[s * 2 + 1] - 128) / 128f * r, turned = s == 0 ? (across - 128) / 128f * 80 : 0; // the wheel turns
            canvas.save();
            canvas.rotate(turned, x + kx * .55f, y + ky * .55f);
            put(canvas, CONTROLS.length + s, i, x + kx * .55f, y + ky * .55f, r * .5f, across != 128 || axes[s * 2 + 1] != 128 ? a : a * .85f);
            canvas.restore();
        } else {
            boolean down = down(i), kept = hold.held(i);
            put(canvas, layout == menus || layout == scene ? CONTROLS.length + 2 + i : i, i, x, y, down && !kept ? r * .92f : r, down || editing ? a : a * .7f); // the picture shows through
            if (down) { paint.setStyle(Paint.Style.FILL); paint.setPathEffect(null); paint.setColor(scale(kept ? 0x50ffa000 : 0x40ffffff, a)); canvas.drawCircle(x, y, r * .82f, paint); }
            if (hold.on(i) || editing && i < HoldToggle.BUTTONS && layout.sticky[i]) {
                if (kept) { ring(canvas, x, y, r * 1.06f, stroke() * 2.4f, scale(0xffffb020, Math.max(a, ON_SEEN))); }
                lock(canvas, paint, x - r * .62f, y - r * .72f, r * .19f, kept, a);
            }
        }
        if (editing) ring(canvas, x, y, r * 1.04f, stroke(), i == selected ? 0xffffd54a : overlapping(i) ? 0xffff5050 : 0x60ffffff);
    }
    private void ring(Canvas canvas, float x, float y, float r, float width, int color) {
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        canvas.drawCircle(x, y, r, paint);
    }
    private void put(Canvas canvas, int which, int i, float x, float y, float r, float a) {
        if (pictures == null) { pictures = new android.graphics.Bitmap[CONTROLS.length * 2 + 2]; at = new android.graphics.RectF(); }
        boolean knob = which == CONTROLS.length || which == CONTROLS.length + 1, sign = which > CONTROLS.length + 1; // a menu speaks of signs
        float whole = pr(i) * (knob ? .5f : 1);
        int side = Math.max(8, Math.round(whole * 2 * PadArt.ROOM));
        android.graphics.Bitmap b = pictures[which];
        if (b == null || Math.abs(b.getWidth() - side) > (editing ? side / 5 : 0)) { // in the editor a slider changes the size many times a second
            b = pictures[which] = android.graphics.Bitmap.createBitmap(side, side, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.scale(side / 2f / PadArt.ROOM, side / 2f / PadArt.ROOM);
            c.translate(PadArt.ROOM, PadArt.ROOM);
            if (knob) PadArt.knob(c, i == LSTICK); else if (sign) PadArt.sign(c, i, CONTROLS[i].label); else if (CONTROLS[i].stick) PadArt.ring(c, i == LSTICK); else PadArt.button(c, i, CONTROLS[i].label);
        }
        float half = r * PadArt.ROOM;
        at.set(x - half, y - half, x + half, y + half);
        over.setAlpha(Math.round(255 * a));
        canvas.drawBitmap(b, null, at, over);
    }
    private final Paint over = new Paint(Paint.FILTER_BITMAP_FLAG);

    private float stroke() { return Math.max(2, getHeight() / (editing ? 250f : 400f)); }

    /** However faint the layout has the switch, it is seen: well while it is on, enough to be found while it is off. */
    static final float ON_SEEN = .8f, OFF_SEEN = .5f;
    /** The switch, or a button that a tap holds: its sign as always, and a small lock under it, open or closed. Held, it differs by more than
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
        lock(canvas, paint, x, y + r * .5f, r * .17f, held, a);
    }
    /** A body and a shackle, which stands open to the side while the button is free. */
    private static void lock(Canvas canvas, Paint paint, float x, float top, float w, boolean held, float a) {
        float open = held ? 0 : w * .9f;
        paint.setPathEffect(null);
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

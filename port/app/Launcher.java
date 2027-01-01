package dev.ctrnf.testapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/** The app's start screen: a race game's main menu (PLAY, the other pages, the state of the
 *  next start) and five pages, with a bar at the bottom of a narrow screen and at the side of a wide one: Drivers, Graphics & Performance, Controls (touch, gamepad), Saves & Mods (saves,
 *  mods, DLC, achievements) and Settings & About (language, updates, logs, files, defaults, licences). What is rarely
 *  needed is folded under its title (fold, details). Every option is tied to what the game or the app really does; what the
 *  Android port cannot do is said so, never offered. Every choice is stored under settings/ (beside the saves, never
 *  in them). Tests by adb still start MainActivity directly with their own words, or this screen with the extra
 *  "progress" (a test save folder: then Play, Saves and Achievements use only that folder). */
public final class Launcher extends Activity implements InputManager.InputDeviceListener {
    private static final int PICK_DRIVER = 1, PICK_PICTURE = 40;
    private static final String[] PAGES = RaceIcon.NAMES;
    private static String[] pageNames() { return new String[] {L.t("اللعب", "Play"), L.t("مدير تعريفات الرسوم", "GPU Driver Manager"), L.t("الرسوم والأداء", "Graphics & Performance"), L.t("التحكم", "Controls"), L.t("الحفظ والمودات", "Saves & Mods"), L.t("الإعدادات وحول التطبيق", "Settings & About")}; }
    /** The names under the icons of the bottom bar and in the side menu: one or two words. */
    private static String[] navNames() { return new String[] {L.t("اللعب", "Play"), L.t("التعريفات", "Drivers"), L.t("الرسوم", "Graphics"), L.t("التحكم", "Controls"), L.t("الحفظ والمودات", "Saves & Mods"), L.t("الإعدادات", "Settings")}; }

    private final int white = Look.WHITE, grey = Look.GREY, warn = Look.WARN, good = Look.GOOD, bad = Look.BAD, card = Look.PANEL, rail = Look.RAIL, accent = Look.GOLD;
    private LinearLayout page;
    private ScrollView scroll;
    private String current = "play", controlsTab = "touch", savesTab = "saves", testProgress;
    private static String saveMessage; // the outcome of the last save action
    /** The start screen as it is now: turning the phone makes a new one, and work begun on the earlier one reports to this. */
    private static java.lang.ref.WeakReference<Launcher> front = new java.lang.ref.WeakReference<>(null);
    private static Launcher front() { Launcher l = front.get(); return l == null || l.isDestroyed() || l.isFinishing() ? null : l; }
    private boolean navOpen;
    private final java.util.Set<String> open = new java.util.HashSet<>(); // the folded parts that are open
    private Boolean navChoice; // the user's open/close of the navigation; else open on wide screens, closed on narrow
    private final Map<String, Integer> scrollAt = new HashMap<>();
    private String shown;
    // Gamepad page: the live test and the remapping
    private Gamepad padTest;
    private TextView padView;
    private String remapping, lastKey;

    /** An app crash goes to files/crash.txt (this phone, like many, has logcat off): Tools shows it, testers send it. */
    static void keepCrashes(android.content.Context c) {
        final Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
        if (next != null && next.getClass().getName().startsWith(Launcher.class.getName())) return;
        final File out = new File(c.getExternalFilesDir(null), "crash.txt");
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread t, Throwable e) {
                try (java.io.PrintWriter w = new java.io.PrintWriter(new java.io.FileWriter(out, true))) {
                    boolean vendor = t != android.os.Looper.getMainLooper().getThread() && vendorOnly(e);
                    w.println("--- " + new Date() + " (" + t.getName() + ")" + (vendor ? " phone maker's game assistant, ignored" : ""));
                    e.printStackTrace(w);
                } catch (Exception ignored) { }
                // nubia/ZTE phones load their game assistant into the app; on an activity's restart (rotation) its own
                // worker thread throws a NullPointerException (GameActivityStub.unregisterObserver). That thread is
                // theirs, not the app's: let it end instead of closing the app ("has stopped").
                if (t != android.os.Looper.getMainLooper().getThread() && vendorOnly(e)) return;
                if (next != null) next.uncaughtException(t, e);
            }
        });
    }

    /** True when the exception was thrown inside the phone maker's game assistant and not in the app's own code. */
    private static boolean vendorOnly(Throwable e) {
        StackTraceElement[] s = e.getStackTrace();
        if (s.length == 0 || !s[0].getClassName().startsWith("com.zte.gameassist.")) return false;
        for (StackTraceElement f : s) if (f.getClassName().startsWith("dev.ctrnf.")) return false;
        return true;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        front = new java.lang.ref.WeakReference<>(this);
        GameFolder.changed = () -> ui.post(() -> { Launcher l = front(); if (l != null) { l.build(); l.sayEdition(); } });
        keepCrashes(this);
        Mods.lookAtSettings(this);
        L.init(this);
        testProgress = getIntent().getStringExtra("progress");
        learnDrivers(); // before the first start: on a GPU that the bundled driver cannot drive, the phone's own is used
        if (!cacheWorking && (Game.current == null || !Game.current.running())) // an import cut short, or its question left open
            for (String t : GameFolder.EDITIONS) ShaderCache.recover(ShaderCache.folder(new File(getFilesDir(), "user"), t));
        if (Game.current == null || !Game.current.running()) // a restore of a save cut short
            for (Saves.Profile p : Saves.profiles(this, testProgress)) SaveBackup.recoverAll(p.root);
        // For screenshots by adb in both shapes without touching the phone's settings: "orientation" portrait|landscape.
        String o = getIntent().getStringExtra("orientation");
        if ("portrait".equals(o)) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        if ("landscape".equals(o)) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        if (state != null) {
            current = PAGES[index(state.getString("page", current))]; // a page of an older version: Play
            controlsTab = state.getString("controls", controlsTab);
            savesTab = state.getString("saves", savesTab);
            if (state.getStringArrayList("open") != null) open.addAll(state.getStringArrayList("open"));
            if (state.containsKey("nav")) navChoice = state.getBoolean("nav");
        }
        registerReceiver(installStatus, new android.content.IntentFilter(Updater.STATUS_ACTION), RECEIVER_NOT_EXPORTED);
        getWindow().setStatusBarColor(0); // the track goes on behind the phone's bars
        getWindow().setNavigationBarColor(0);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().getAttributes().layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; // beside the camera too, now that no bar is there
        Bars.hide(getWindow());
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("page", current);
        out.putString("controls", controlsTab);
        out.putString("saves", savesTab);
        out.putStringArrayList("open", new ArrayList<>(open));
        if (navChoice != null) out.putBoolean("nav", navChoice);
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) { byPad = false; SettingsLog.touched(this, e); return super.dispatchTouchEvent(e); }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus) Bars.hide(getWindow()); }
    @Override protected void onResume() {
        super.onResume();
        ((InputManager) getSystemService(INPUT_SERVICE)).registerInputDeviceListener(this, null);
        build();
        sayEdition();
        autoCheck();
    }
    /** Once, when the files in the player's folder turned out to be another edition's than when it was chosen. */
    private void sayEdition() {
        if (!GameFolder.editionNews || isFinishing()) return;
        GameFolder.editionNews = false;
        GameInfo g = GameInfo.read(this);
        new Popup(this).setTitle(L.t("تغيّرت نسخة اللعبة في مجلدك", "The game in your folder has changed"))
            .setMessage(L.t("المجلد يحوي الآن: ", "The folder now holds: ") + GameInfo.regionArabic(g.title) + " " + L.ltr(g.version) + "\n\n"
                + L.t("لكل نسخة حفظها وموداتها، ولم يُنقل أو يُحذف شيء.", "Each edition has its own saves and mods; nothing was moved or deleted."))
            .setPositiveButton(L.t("إغلاق", "Close"), null).show();
    }
    @Override protected void onPause() {
        super.onPause();
        ((InputManager) getSystemService(INPUT_SERVICE)).unregisterInputDeviceListener(this);
    }
    @Override protected void onStop() { super.onStop(); sound.close(); TrackView.forget(); }
    @Override public void onInputDeviceAdded(int id) { if (onGamepad()) build(); }
    @Override public void onInputDeviceRemoved(int id) { if (onGamepad()) build(); }
    @Override public void onInputDeviceChanged(int id) { }
    private boolean onGamepad() { return current.equals("controls") && controlsTab.equals("gamepad"); }

    private int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }
    /** Padding from where the chosen language starts reading. Not setPaddingRelative: before a view is on the screen Android can settle the
     *  sides too early, as left to right, and in Arabic the main menu then stood beside its panel until the page was next built. */
    static void pad(View v, int start, int top, int end, int bottom) {
        boolean rtl = L.direction() == View.LAYOUT_DIRECTION_RTL;
        v.setPadding(rtl ? end : start, top, rtl ? start : end, bottom);
    }
    /** A rail beside the page on screens 600 dp wide or more (landscape phones, tablets); a drawer otherwise. */
    private boolean wide() { return getResources().getConfiguration().screenWidthDp >= 600; }
    static GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    // ---- the shell: navigation, top bar, page ----
    private void build() {
        if (isDestroyed()) { // the phone was turned meanwhile
            Launcher l = front();
            if (l != null) l.build();
            return;
        }
        String before = shown;
        if (placed && scroll != null && shown != null) scrollAt.put(shown, scroll.getScrollY()); // the page that was on screen
        shown = current + "/" + (current.equals("controls") ? controlsTab : current.equals("saves") ? savesTab + (browsing() ? "/" + BROWSE : "") : fetching() ? FETCH : "");
        PadFocus.Kept kept = !byPad || turned ? null : placed || !shown.equals(before) ? PadFocus.Kept.of(shell, getCurrentFocus()) : unplaced;
        unplaced = kept;
        placed = false;
        sound.on = !Mods.load(appState(this)).getProperty(MenuSound.KEY, "1").equals("0");
        GameInfo g = GameInfo.read(this);
        boolean menu = atMenu(g), turnedPage = before != null && !before.equals(shown + (menu ? "/menu" : ""));
        if (menu) shown += "/menu";
        FrameLayout behind = new FrameLayout(this), root = new FrameLayout(this);
        behind.addView(new TrackView(this, menu, L.direction() == View.LAYOUT_DIRECTION_RTL), new FrameLayout.LayoutParams(-1, -1));
        behind.addView(root, new FrameLayout.LayoutParams(-1, -1));
        shell = root;
        root.setLayoutDirection(L.direction());
        root.setTextDirection(L.en() ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_RTL); // paragraphs follow the language, not their first letter
        root.setOnApplyWindowInsetsListener((v, in) -> { // Android 15 draws apps edge to edge: keep clear of the bars and the camera
            android.graphics.Insets i = in.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return android.view.WindowInsets.CONSUMED;
        });
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        boolean wide = wide();
        if (wide || menu) root.addView(row, new FrameLayout.LayoutParams(-1, -1));
        else { // the page with the bar of pages under it
            LinearLayout all = new LinearLayout(this);
            all.setOrientation(LinearLayout.VERTICAL);
            all.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            all.addView(bottomBar(), new LinearLayout.LayoutParams(-1, -2));
            root.addView(all, new FrameLayout.LayoutParams(-1, -1));
        }
        navOpen = navChoice != null ? navChoice : wide;
        boolean railed = wide && !menu;
        if (railed) row.addView(nav(navOpen), new LinearLayout.LayoutParams(navOpen ? dp(180) : dp(56), -1));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        row.addView(column, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        pad(bar, dp(railed ? 8 : 18), 0, dp(16), 0);
        bar.setMinimumHeight(dp(48));
        TextView drawer = new TextView(this);
        drawer.setText("☰");
        drawer.setTextSize(20);
        drawer.setTextColor(white);
        drawer.setPadding(dp(12), dp(4), dp(12), dp(4));
        finger(drawer);
        drawer.setContentDescription(L.t("القائمة", "Menu"));
        drawer.setOnClickListener(v -> { navChoice = !navOpen; build(); });
        if (railed) bar.addView(drawer);
        TextView back = null;
        if (!menu && !(current.equals("play") && !setupOpen)) { // every page goes back to the main menu, one inside a page to that page
            back = new TextView(this);
            back.setText(L.ar() ? "→" : "←");
            back.setTextSize(22);
            back.setTextColor(white);
            back.setPadding(dp(4), dp(4), dp(14), dp(4));
            finger(back);
            back.setContentDescription(L.t("رجوع", "Back"));
            back.setOnClickListener(v -> { if (steady()) goBack(); });
            bar.addView(back);
        }
        int at = index(current);
        TextView title = new TextView(this);
        title.setText(menu ? (pictured() ? "" : appName()) // a picture has the place to itself: the name is in the state bar
             : browsing() ? L.t("مودات GameBanana", "Mods on GameBanana") : fetching() ? L.t("تنزيل تعريفات", "Download drivers") : pageNames()[at]);
        title.setTextSize(menu ? 26 : 18);
        title.setTextColor(menu ? accent : white);
        Look.title(title);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView chip = new TextView(this);
        chip.setText(g.sfo ? GameInfo.regionArabic(g.title) + " " + g.version : L.t("لا لعبة", "No game"));
        chip.setTextColor(g.ready() ? good : warn);
        chip.setTextSize(12);
        chip.setPadding(dp(10), dp(4), dp(10), dp(4));
        chip.setBackground(round(card, dp(12)));
        if (!menu) bar.addView(chip); // the main menu's PLAY button says it
        TextView lang = new TextView(this); // the language, by its own name: a list of all (kept in settings/app.properties)
        lang.setText("🌐 " + L.current().nativeName);
        lang.setTextColor(white);
        lang.setTextSize(13);
        lang.setTypeface(Typeface.DEFAULT_BOLD);
        lang.setBackground(new android.graphics.drawable.InsetDrawable(Look.button(dp(1)), 0, dp(8), 0, dp(8))); // looks smaller than it is to touch
        lang.setPadding(dp(12), dp(4), dp(12), dp(4));
        finger(lang);
        lang.setContentDescription(L.t("اللغة: ", "Language: ") + L.current().nativeName);
        lang.setOnClickListener(v -> chooseLanguage());
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
        llp.setMarginStart(dp(8));
        bar.addView(lang, llp);
        if (menu && !wide && pictured()) lang.setVisibility(View.GONE); // upright it would cover the picture; the language is in Settings too
        fitTitle(title, new View[] {back, railed ? drawer : null}, chip, lang, railed ? navOpen ? 180 : 56 : 10);
        column.addView(bar);

        scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(4), dp(18), dp(40));
        if (menu && wide) pad(page, dp(getResources().getConfiguration().screenWidthDp * .545f), 0, dp(12), dp(24)); // on the blue panel, beside the track
        scroll.addView(page);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (menu) {
            column.addView(stateBar(), new LinearLayout.LayoutParams(-1, -2));
            column.setLayerType(View.LAYER_TYPE_HARDWARE, null); // kept as one picture while only the track behind it moves
        }
        switch (current) {
            case "play": if (menu) mainMenu(g); else setupPage(g); break;
            case "drivers": drivers(g); break;
            case "graphics": graphics(g); break;
            case "controls": controlsPage(); break;
            case "saves": savesAndMods(g); break;
            case "settings": settings(g); break;
        }
        localize(root);
        setContentView(behind);
        PadFocus.frame(root, () -> { if (byPad && android.os.SystemClock.uptimeMillis() - builtAt > 250) sound.play(MenuSound.MOVE); });
        builtAt = android.os.SystemClock.uptimeMillis();
        if (turnedPage) { // slides in from the side its button stands on
            float from = dp(28) * (index(current) >= index(before.split("/")[0]) ? 1 : -1) * (L.ar() ? -1 : 1);
            column.setAlpha(.4f); // seen at once
            column.setTranslationX(from);
            column.animate().alpha(1).translationX(0).setDuration(120).setInterpolator(new android.view.animation.DecelerateInterpolator());
        }
        Integer y = scrollAt.get(shown);
        ScrollView made = scroll;
        made.post(() -> {
            if (y != null) { made.scrollTo(0, y); settle(); }
            if (made == scroll) placed = true;
        });
        if (byPad) { // the focus stays where it was; on a page turned to with L1 or R1, on its first item
            LinearLayout top = page;
            scroll.post(() -> {
                View left = menu && cameFrom != null ? root.findViewWithTag(cameFrom) : null;
                cameFrom = null;
                if (left != null) PadFocus.show(left);
                else if (kept != null) kept.restore(root);
                else if (top.restoreDefaultFocus() && root.findFocus() != null) PadFocus.show(root.findFocus());
            });
        }
        turned = false;
        scroll.setOnScrollChangeListener((v, x1, y1, x0, y0) -> settle());
        settle();
        padTest = onGamepad() ? new Gamepad(this) : null;
    }
    /** Taps that come while the page is being rebuilt or scrolled are not acted on: what is under the finger then is
     *  not what the person saw when they aimed (a list that moved, a page that replaced another). */
    private static final long SETTLE_MS = 300;
    private long quietUntil;
    private int navY; // scroll position of the menu, kept across rebuilds
    private void settle() { quietUntil = android.os.SystemClock.uptimeMillis() + SETTLE_MS; }
    private FrameLayout shell;       // the screen as built last
    private boolean placed;          // it has its scroll position and focus back: rebuilt again before that, the earlier ones count
    private PadFocus.Kept unplaced;  // the focus it is to get
    private boolean byPad, turned;   // the last input was a controller's; the page was turned with L1 or R1
    private boolean steady() { return byPad || android.os.SystemClock.uptimeMillis() >= quietUntil; }

    /** Every text on the page shaped for the chosen language (the right Chinese, Japanese or Korean glyphs, which share
     *  code points but differ by locale), whatever the phone's own language is. */
    static void localize(View v) {
        if (v instanceof TextView) ((TextView) v).setTextLocale(L.locale());
        if (v instanceof android.view.ViewGroup)
            for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); ++i) localize(((android.view.ViewGroup) v).getChildAt(i));
    }
    /** The language list (sorted by English name), each in its own name and in English. Every
     *  language has every text; all but Arabic and English are AI-drafted, not yet reviewed (tools/i18n/REPORT.md). */
    private void chooseLanguage() {
        String[] names = new String[L.LANGUAGES.size()];
        int at = 0;
        for (int i = 0; i < names.length; ++i) {
            L.Lang x = L.LANGUAGES.get(i);
            names[i] = x.label();
            if (x.code.equals(L.code())) at = i;
        }
        new Popup(this).setTitle(L.t("اللغة", "Language"))
            .setSingleChoiceItems(names, at, (d, w) -> {
                d.dismiss();
                String to = L.LANGUAGES.get(w).code;
                act(io(() -> { L.set(this, to); build(); }));
            }).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }

    /** The game's own language, of those its edition has (GameLanguage): another thing than the language of this app. */
    private void chooseGameLanguage(String title) {
        List<GameLanguage.Choice> all = GameLanguage.of(title);
        String[] names = new String[all.size()];
        for (int i = 0; i < names.length; ++i) names[i] = all.get(i).nativeName;
        new Popup(this).setTitle(L.t("لغة اللعبة", "Game language"))
            .setSingleChoiceItems(names, all.indexOf(GameLanguage.get(Mods.load(appState(this)), title)), (d, w) -> {
                d.dismiss();
                setGameLanguage(title, all.get(w).code);
            }).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    private void setGameLanguage(String title, String to) {
        act(io(() -> { Properties a = Mods.load(appState(this)); GameLanguage.set(a, title, to); Mods.store(appState(this), a); build(); }));
    }
    private void gameLanguage(GameInfo g) {
        if (!GameFolder.known(g.title)) return;
        Properties a = Mods.load(appState(this));
        button("🎮 " + L.t("لغة اللعبة: ", "Game language: ") + GameLanguage.get(a, g.title).nativeName, v -> chooseGameLanguage(g.title));
        text(L.t("لغة النصوص والأصوات داخل اللعبة، منفصلة عن لغة هذا التطبيق. تُستعمل من التشغيل التالي، ولا تمس الحفظ.",
            "The texts and voices inside the game, apart from the language of this app. Used from the next PLAY; saves are not touched."), 12, grey);
        GameLanguage.Choice same = GameLanguage.sameAsLauncher(a, g.title, L.code());
        if (same != null && !GameLanguage.chosen(a, g.title)) button(L.t("اجعل اللعبة بهذه اللغة: ", "Play the game in this language: ") + same.nativeName, v -> setGameLanguage(g.title, same.code));
        else if (!GameLanguage.has(g.title, L.code())) text(L.t("نسخة لعبتك لا تحوي لغة هذا التطبيق.", "Your edition of the game does not have the language of this app."), 12, grey);
    }

    private static int index(String p) { for (int i = 0; i < PAGES.length; ++i) if (PAGES[i].equals(p)) return i; return 0; }

    private void turnTo(String p) { if (!steady()) return; sound.play(MenuSound.CHOOSE); turned = byPad; go(p); }
    private void go(String p) { current = p; setupOpen = false; open.remove(FETCH); open.remove(BROWSE); build(); }
    /** The main menu is on screen: a game was found, and its setup is not open. */
    private boolean atMenu(GameInfo g) { return current.equals("play") && !setupOpen && g.where.state.isEmpty(); }
    /** There is no page to go back from. */
    private boolean atStart() { return !fetching() && !browsing() && current.equals("play") && !setupOpen; }
    /** One step back: from a page inside a page to that page, from any other to the main menu. False: there is nothing to go back to. */
    private boolean goBack() {
        if (atStart()) return false;
        sound.play(MenuSound.BACK);
        if (fetching() || browsing()) leaveFetch(); else { setupNote = filesNote = null; cameFrom = current; turned = byPad; go("play"); }
        return true;
    }
    private final MenuSound sound = new MenuSound();
    private String cameFrom; // the page that was left for the main menu: a controller is put back on its button
    private long builtAt;

    /** The pages at the bottom of a narrow screen, always in reach of the thumb: icon and name. The names keep one
     *  size whatever the phone's font size, small enough for the longest of them, so that the bar stays a bar. */
    private View bottomBar() {
        LinearLayout l = new LinearLayout(this);
        l.setBackgroundColor(rail);
        l.setPadding(dp(4), dp(4), dp(4), dp(4));
        String[] names = navNames();
        float room = dp((getResources().getConfiguration().screenWidthDp - 8) / (float) PAGES.length - 6), size = dp(12);
        android.text.TextPaint p = new android.text.TextPaint();
        p.setTypeface(Typeface.DEFAULT_BOLD);
        for (String n : names) for (String w : n.split(" ")) for (p.setTextSize(size); size > dp(8) && p.measureText(w) > room; p.setTextSize(size)) size -= dp(.5f);
        for (int i = 0; i < PAGES.length; ++i) {
            final String to = PAGES[i];
            boolean here = to.equals(current);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setPadding(dp(2), dp(5), dp(2), dp(5));
            if (here) item.setBackground(Look.chosen(dp(1), 12));
            item.addView(icon(to, 24, here ? Look.NIGHT : white));
            TextView t = new TextView(this);
            t.setText(names[i]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            t.setTextColor(here ? Look.NIGHT : grey);
            if (here) t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setGravity(Gravity.CENTER);
            t.setMaxLines(2);
            item.addView(t, new LinearLayout.LayoutParams(-1, -2));
            item.setContentDescription(pageNames()[i]);
            item.setSelected(here);
            item.setOnClickListener(v -> turnTo(to));
            l.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return l;
    }

    private android.widget.ImageView icon(String name, int size, int color) {
        android.widget.ImageView i = new android.widget.ImageView(this);
        i.setImageDrawable(new RaceIcon(name, dp(size), color));
        return i;
    }

    private View nav(boolean labels) {
        ScrollView s = new ScrollView(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(8), dp(12), dp(8), dp(12));
        s.addView(l);
        s.setBackgroundColor(rail);
        // The menu keeps its scroll position when the page is rebuilt: if it went back to the top, the items would move
        // under the finger right after a choice, and the next tap would land on another item.
        s.setOnScrollChangeListener((v, x1, y1, x0, y0) -> { navY = y1; settle(); });
        final int keep = navY;
        s.post(() -> s.scrollTo(0, keep));
        TextView head = new TextView(this);
        head.setText(labels ? "CTR port" : "CTR");
        head.setTextColor(accent);
        Look.title(head);
        head.setTextSize(labels ? 17 : 12);
        head.setGravity(Gravity.CENTER);
        head.setPadding(0, dp(4), 0, dp(14));
        l.addView(head);
        for (int i = 0; i < PAGES.length; ++i) {
            final String p = PAGES[i];
            TextView t = new TextView(this);
            t.setText(labels ? navNames()[i] : "");
            t.setTextSize(14);
            if (labels) for (int sp = 13; sp >= 10 && t.getPaint().measureText(t.getText().toString()) > dp(180 - 36 - 34); --sp) t.setTextSize(sp); // the name stays beside its icon
            t.setTextColor(p.equals(current) ? Look.NIGHT : white);
            t.setCompoundDrawablesRelative(new RaceIcon(p, dp(22), p.equals(current) ? Look.NIGHT : white), null, null, null);
            t.setCompoundDrawablePadding(labels ? dp(12) : 0);
            t.setGravity(labels ? Gravity.CENTER_VERTICAL | Gravity.START : Gravity.CENTER);
            t.setPadding(dp(labels ? 10 : 9), dp(12), dp(labels ? 10 : 9), dp(12));
            t.setMinHeight(dp(46));
            t.setBackground(p.equals(current) ? Look.chosen(dp(1), 10) : null);
            t.setContentDescription(pageNames()[i]);
            t.setOnClickListener(v -> turnTo(p));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(4);
            l.addView(t, lp);
        }
        TextView ver = new TextView(this);
        ver.setText(labels ? L.t("الإصدار ", "Version ") + versionName() : "");
        ver.setTextColor(grey);
        ver.setTextSize(11);
        ver.setGravity(Gravity.CENTER);
        ver.setPadding(0, dp(16), 0, 0);
        l.addView(ver);
        return s;
    }
    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    // ---- building blocks (the settings sections below use the same ones) ----
    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0, dp(5), 0, dp(5));
        page.addView(t);
        return t;
    }
    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(white);
        b.setTextSize(14);
        b.setBackground(Look.button(dp(1)));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        page.addView(b, lp);
        return b;
    }
    private RadioButton radio(RadioGroup g, int id, String label, boolean on) {
        RadioButton r = new RadioButton(this);
        r.setId(id);
        r.setText(label);
        r.setTextColor(white);
        r.setPadding(dp(4), dp(6), dp(4), dp(6));
        g.addView(r);
        if (on) r.setChecked(true);
        return r;
    }
    /** A rounded panel; what is added while `inside` runs goes into it. */
    private LinearLayout panel(Runnable inside) {
        LinearLayout outer = page, p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(16), dp(10), dp(16), dp(12));
        p.setBackground(Look.panel(dp(1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        outer.addView(p, lp);
        page = p;
        try { inside.run(); } finally { page = outer; }
        return p;
    }
    /** A panel that shows only its title, and its present value under it, until it is touched. */
    private void fold(String key, String title, String value, int color, Runnable inside) {
        panel(() -> {
            boolean on = open.contains(key);
            LinearLayout head = new LinearLayout(this), outer = page;
            head.setOrientation(LinearLayout.VERTICAL);
            head.setPadding(0, dp(4), 0, dp(4));
            page = head;
            TextView t = text((on ? "▾  " : L.ar() ? "◂  " : "▸  ") + title, 16, white);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            if (value != null && !value.isEmpty()) text(value, 13, color).setPadding(dp(20), 0, 0, dp(2));
            page = outer;
            page.addView(head, new LinearLayout.LayoutParams(-1, -2));
            head.setOnClickListener(v -> toggle(key));
            if (on) inside.run();
        });
    }
    /** The long explanation of what stands above it, shown on request. */
    private void details(String key, Runnable inside) {
        boolean on = open.contains(key);
        TextView t = text((on ? "▾  " : L.ar() ? "◂  " : "▸  ") + L.t("التفاصيل", "Details"), 13, accent);
        t.setPadding(0, dp(8), 0, dp(8));
        t.setOnClickListener(v -> toggle(key));
        if (on) inside.run();
    }
    private void toggle(String key) { if (!steady()) return; if (!open.remove(key)) open.add(key); build(); }
    /** The parts of a page as buttons above it, all in sight: in one row where the names fit, else two to a row. */
    private void chips(String[] keys, String[] names, String at, java.util.function.Consumer<String> to) {
        android.text.TextPaint p = new android.text.TextPaint();
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14, getResources().getDisplayMetrics()));
        float widest = 0;
        for (String n : names) widest = Math.max(widest, p.measureText(n));
        float room = dp(getResources().getConfiguration().screenWidthDp - (wide() ? navOpen ? 180 : 56 : 0) - 36);
        int inRow = (widest + dp(28)) * keys.length <= room ? keys.length : 2;
        LinearLayout row = null;
        for (int i = 0; i < keys.length; ++i) {
            final String k = keys[i];
            if (i % inRow == 0) {
                row = new LinearLayout(this);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                rp.topMargin = i == 0 ? 0 : dp(6);
                page.addView(row, rp);
            }
            TextView c = new Words(this);
            c.setText(names[i]);
            c.setTextSize(14);
            c.setGravity(Gravity.CENTER);
            c.setTextColor(k.equals(at) ? Look.NIGHT : white);
            c.setPadding(dp(8), dp(9), dp(8), dp(9));
            c.setBackground(k.equals(at) ? Look.chosen(dp(1), 18) : Look.glass(Look.PANEL, Look.PANEL, dp(18), dp(1), Look.STEEL));
            c.setOnClickListener(v -> { if (!steady()) return; to.accept(k); build(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            if (i % inRow > 0) lp.setMarginStart(dp(6));
            row.addView(c, lp);
        }
    }
    private Switch toggleRow(String label, boolean on, boolean enabled, java.util.function.Consumer<Boolean> set) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(enabled ? white : grey);
        s.setTextSize(15);
        s.setPadding(0, dp(8), 0, dp(4));
        s.setChecked(on);
        s.setEnabled(enabled);
        s.setOnCheckedChangeListener((v, to) -> act(() -> set.accept(to)));
        page.addView(s, new LinearLayout.LayoutParams(-1, -2));
        return s;
    }
    private void head(String title) { Look.title(text(title, 17, white)); }

    /** A long page name in a long-worded language stays on one line, never cut inside a word: where it does not fit, the
     *  edition's chip goes first (the Play page's card and the Mods page say it too), then the letters get smaller. */
    /** At least 48 dp each way, the size Android asks for what is touched. */
    private void finger(TextView t) { t.setMinHeight(dp(48)); t.setMinWidth(dp(48)); t.setGravity(Gravity.CENTER); }
    private void fitTitle(TextView title, View[] before, TextView chip, TextView lang, int railDp) {
        int any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        for (View v : new View[] {chip, lang}) v.measure(any, any);
        float room = dp(getResources().getConfiguration().screenWidthDp - railDp - 8 - 16 - 8) - lang.getMeasuredWidth();
        for (View v : before) if (v != null) { v.measure(any, any); room -= v.getMeasuredWidth(); }
        String s = title.getText().toString();
        if (title.getPaint().measureText(s) > room - chip.getMeasuredWidth() - dp(6)) chip.setVisibility(View.GONE);
        else return;
        for (int sp = 16; sp >= 11 && title.getPaint().measureText(s) > room; --sp) title.setTextSize(sp);
    }
    /** A text whose longest word ("Bewegungsunschärfe") is never cut in the middle: where the word is wider than its
     *  column the letters get smaller, down to 11/13 of their size. What still does not fit (a long file name) keeps its size and wraps. */
    static final class Words extends TextView {
        private static final java.util.regex.Pattern PARTS = java.util.regex.Pattern.compile("[\\s/-]+");
        private float full, widest; // of the text measured last: a page asks for the same one several times
        private String of;
        private Typeface in;
        Words(android.content.Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) {
            if (full == 0) full = getTextSize();
            float room = View.MeasureSpec.getSize(w) - getPaddingLeft() - getPaddingRight();
            String text = getText().toString();
            boolean narrow = View.MeasureSpec.getMode(w) != View.MeasureSpec.UNSPECIFIED && room > 0;
            if (narrow && (!text.equals(of) || in != getTypeface())) {
                android.text.TextPaint p = new android.text.TextPaint(getPaint());
                p.setTextSize(full);
                of = text; in = getTypeface(); widest = 0;
                for (String s : PARTS.split(text)) if (!s.codePoints().anyMatch(c -> c >= 0x3040 && c <= 0x9FFF)) widest = Math.max(widest, p.measureText(s));
            }
            float size = fit(full, narrow ? widest : 0, room);
            if (size != getTextSize()) setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            super.onMeasure(w, h);
        }
        /** The letter size at which a word this wide at full size fits the room, or the full size where it fits or never would. */
        static float fit(float full, float widest, float room) {
            float size = (float) Math.floor(full * (room - 1) / widest);
            return widest <= room || size < full * 11 / 13 ? full : size;
        }
    }
    /** One "label: value" line with a state dot (good, warn, bad or neutral). */
    private void status(String label, String value, int color) {
        LinearLayout r = new LinearLayout(this);
        r.setPadding(0, dp(3), 0, dp(3));
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView dot = new TextView(this);
        dot.setText("●");
        dot.setTextColor(color);
        dot.setTextSize(11);
        dot.setPadding(0, 0, 0, 0);
        r.addView(dot);
        TextView l = new Words(this);
        l.setText(label);
        pad(l, dp(9), 0, dp(4), 0); // a second line starts under the first, not under the dot
        l.setTextColor(grey);
        l.setTextSize(13);
        r.addView(l, new LinearLayout.LayoutParams(dp(L.ar() ? 118 : L.code().equals("en") ? 140 : 150), -2)); // longer names wrap, never clip
        TextView v = new Words(this);
        v.setText(value);
        v.setTextColor(white);
        v.setTextSize(13);
        // an Arabic value may begin with a Latin name ("Turnip المدمج (Mesa …)"): it still reads right to left
        v.setTextDirection(Mods.arabicText(value) ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_FIRST_STRONG);
        v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        r.addView(v, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(r);
    }
    private TextView mono(String s) {
        TextView t = text(s, 11, Color.rgb(200, 208, 220));
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextDirection(View.TEXT_DIRECTION_LTR);
        t.setTextIsSelectable(true);
        return t;
    }
    private void act(Runnable r) {
        try { r.run(); } catch (RuntimeException e) { text(L.t("خطأ: ", "Error: ") + e.getMessage(), 14, bad); }
    }
    private interface Job { void run() throws Exception; }
    private Runnable io(Job j) { return () -> { try { j.run(); } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); } }; }
    private void confirm(String title, String message, Runnable yes) {
        new Popup(this).setTitle(title).setMessage(message).setNegativeButton(L.t("لا", "No"), null)
            .setPositiveButton(L.t("نعم", "Yes"), (d, w) -> act(yes)).show();
    }

    /** Performance settings: frame pacing in the presenter, the performance panel (BB_PERF). */
    static File appState(android.content.Context c) { return new File(Mods.settingsDir(c), "app.properties"); }

    // ================================ About and updates ================================
    private static boolean checkedThisRun; // the automatic check runs once per start of the app
    // Of the app, not of one start screen: a download goes on, and its file stays ready, when the phone is turned.
    private static boolean checking, installing;
    private static String updateNote; // About: the last action's outcome
    private static final java.util.concurrent.atomic.AtomicBoolean cancelDownload = new java.util.concurrent.atomic.AtomicBoolean();
    private static Thread downloading;
    private static long downloaded, downloadSize;
    private static File readyApk;
    private TextView progressText;
    private android.widget.ProgressBar progressBar;
    private static final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());

    private static boolean autoOn(android.content.Context c) { return !Mods.load(appState(c)).getProperty("update_check", "1").equals("0"); }

    /** At start: a quiet check in the background (a few seconds at most); a dialog only when a newer version exists. */
    private void autoCheck() {
        if (checkedThisRun) return;
        checkedThisRun = true;
        android.content.Context ctx = getApplicationContext();
        boolean on = autoOn(this) && !OnlineStart.edition(this);
        new Thread(() -> {
            Updater.cleanup(ctx);
            if (!on) return;
            Updater.Result r = Updater.check(ctx);
            File kept = r.newer && r.latest != null ? Updater.kept(ctx, r.latest) : null;
            ui.post(() -> {
                if (downloading == null) readyApk = kept;
                Launcher l = front();
                if (l == null) return;
                if (r.newer && r.latest != null && downloading == null) l.offer(r.latest);
                else if (l.current.equals("play") || l.current.equals("settings")) l.build(); // shows "check unavailable" if it failed
            });
        }, "update-check").start();
    }

    private void offer(Updater.Release rel) {
        AlertDialog dialog = new Popup(this).setTitle(L.t("تحديث متاح: ", "Update available: ") + L.ltr(rel.versionName + " (" + rel.channelName() + ")"))
            .setMessage(L.t("المثبت الآن: ", "Installed: ") + L.ltr(Updater.installedName(this)) + "\n" + L.t("المتاح: ", "Available: ") + L.ltr(rel.versionName
                + (rel.apkSize > 0 ? " · " + Saves.human(rel.apkSize) : "")) + "\n\n" + firstLines(Updater.plainNotes(rel.notes), 8))
            .setPositiveButton(L.t("تحديث الآن", "Update Now"), (d, w) -> { current = "settings"; build(); if (readyApk != null) installNow(readyApk); else startDownload(rel); })
            .setNegativeButton(L.t("لاحقًا", "Later"), null)
            .setNeutralButton(L.t("ملاحظات الإصدار", "Release Notes"), (d, w) -> notes(rel)).create();
        dialog.setCanceledOnTouchOutside(false); // a stray touch beside it is not an answer; Later and Back are
        dialog.show();
        Popup.direct(dialog);
    }
    private static String firstLines(String s, int n) {
        String[] l = s.split("\n");
        StringBuilder b = new StringBuilder();
        for (int i = 0, k = 0; i < l.length && k < n; ++i) if (!l[i].trim().isEmpty() && !l[i].trim().equals("---")) { b.append(l[i].trim()).append('\n'); ++k; }
        return b.toString().trim();
    }
    private void notes(Updater.Release rel) {
        TextView t = new TextView(this);
        t.setText(Updater.plainNotes(rel.notes));
        t.setTextIsSelectable(true);
        t.setPadding(dp(20), dp(10), dp(20), dp(10));
        ScrollView s = new ScrollView(this);
        s.addView(t);
        new Popup(this).setTitle(rel.name).setView(s).setPositiveButton(L.t("إغلاق", "Close"), null)
            .setNeutralButton("GitHub", (d, w) -> startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(rel.url)))).show();
    }

    private void updates() {
        panel(() -> {
            head(L.t("التحديثات", "Updates"));
            String mine = Updater.installedName(this);
            status(L.t("الإصدار المثبت", "Installed Version"), L.ltr(mine + " (" + Updater.installedCode(this) + ")") + " · " + Updater.channelName(mine.contains("-")), good);
            Updater.Result r = Updater.last;
            if (checking) status(L.t("أحدث إصدار", "Latest Version"), L.t("جارٍ التحقق…", "Checking…"), grey);
            else if (r == null) status(L.t("أحدث إصدار", "Latest Version"), L.t("لم يُتحقق بعد", "Not checked yet"), grey);
            else if (r.latest != null) {
                status(L.t("أحدث إصدار", "Latest Version"), L.ltr(r.latest.versionName) + " · " + r.latest.channelName(), r.newer ? warn : good);
                status(L.t("حالة التحديث", "Update Status"), r.newer ? L.t("تحديث متاح", "Update Available") : L.t("التطبيق محدّث", "Up to date"), r.newer ? warn : good);
            } else status(L.t("حالة التحديث", "Update Status"), L.t("التحقق غير متاح الآن: ", "Check unavailable now: ") + r.error, bad);
            Button b = button(L.t("التحقق من التحديثات", "Check for Updates"), v -> manualCheck());
            b.setEnabled(!checking && downloading == null);
            if (r != null && r.newer && r.latest != null) {
                final Updater.Release rel = r.latest;
                Button d = button(readyApk != null ? L.t("تثبيت الملف المنزَّل", "Install the downloaded file")
                    : L.t("تنزيل وتثبيت ", "Download and install ") + L.ltr(rel.versionName + (rel.apkSize > 0 ? " (" + Saves.human(rel.apkSize) + ")" : "")),
                    v -> { if (readyApk != null) installNow(readyApk); else startDownload(rel); });
                d.setEnabled(downloading == null && !installing);
                button(L.t("ملاحظات الإصدار", "Release Notes"), v -> notes(rel));
            }
            if (downloading != null) {
                progressBar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                progressBar.setMax(1000);
                page.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(18)));
                progressText = text(L.t("جارٍ التنزيل…", "Downloading…"), 13, white);
                showDownload();
                button(L.t("إلغاء التنزيل", "Cancel download"), v -> cancelDownload.set(true));
            }
            if (updateNote != null) text(updateNote, 13, updateNote.startsWith("✓") ? good : warn);
            if (updateNote != null && !updateNote.startsWith("✓") && r != null && r.latest != null)
                button(L.t("افتح صفحة التنزيل في المتصفح", "Open the download page in the browser"), v -> openPage(r.latest.url));
            Properties app = Mods.load(appState(this));
            Switch auto = new Switch(this);
            auto.setText(L.t("التحقق من التحديثات عند فتح التطبيق", "Check for updates when the app opens"));
            auto.setTextColor(white);
            auto.setChecked(autoOn(this));
            auto.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty("update_check", on ? "1" : "0"); Mods.store(appState(this), app); })));
            page.addView(auto);
            Switch betas = new Switch(this); // off for one who has a stable version, until turned on here
            betas.setText(L.t("عرض الإصدارات التجريبية أيضًا (للاختبار)", "Offer beta versions too (for testing)"));
            betas.setTextColor(white);
            betas.setChecked(Updater.betas(app, mine));
            betas.setEnabled(!checking && downloading == null && !installing);
            betas.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty(Updater.CHANNEL, on ? "beta" : "stable"); Mods.store(appState(this), app); manualCheck(); })));
            page.addView(betas);
            details("updates", () -> text(L.t("يسأل GitHub عن أحدث إصدار في ", "Asks GitHub for the newest release of ") + L.ltr(Updater.REPO) + L.t(" فقط (طلب صغير واحد). لا يُنزَّل شيء ولا يُثبَّت دون موافقتك، "
                + "ولا يمنع فشل التحقق تشغيل اللعبة. التحديث لا يحذف الإعدادات ولا الحفظ ولا المودات ولا التعريفات.",
                " only (one small request). Nothing is downloaded or installed "
                + "without your yes, and a failed check never stops the game. Updating keeps settings, saves, mods and drivers."), 12, grey));
        });
    }

    private void manualCheck() {
        checking = true;
        updateNote = null;
        build();
        android.content.Context ctx = getApplicationContext();
        new Thread(() -> {
            Updater.Result r = Updater.check(ctx);
            File kept = r.newer && r.latest != null ? Updater.kept(ctx, r.latest) : null;
            ui.post(() -> { checking = false; if (downloading == null) readyApk = kept; build(); });
        }, "update-check").start();
    }

    private void startDownload(Updater.Release rel) {
        if (downloading != null) return;
        cancelDownload.set(false);
        updateNote = null;
        readyApk = null;
        downloaded = downloadSize = 0;
        android.content.Context ctx = getApplicationContext();
        downloading = new Thread(() -> {
            String note;
            File got = null;
            try {
                got = Updater.download(ctx, rel, (done, total) -> ui.post(() -> {
                    downloaded = done; downloadSize = total;
                    Launcher l = front();
                    if (l != null) l.showDownload();
                }), cancelDownload);
                note = "✓ " + L.t("نُزّل وتُحقق منه: الحجم، وبصمة SHA-256", "Downloaded and checked: size, SHA-256")
                    + (Updater.checkedSha == null ? L.t(" (لم تُنشر بصمة لهذا الإصدار)", " (none published for this release)") : "")
                    + L.t("، والتوقيع، ورقم الإصدار.", ", signature and version number.");
            } catch (Exception e) { note = e.getMessage(); }
            final String n = note;
            final File apk = got;
            ui.post(() -> {
                downloading = null;
                updateNote = n;
                readyApk = apk;
                build();
                Launcher l = front();
                if (apk != null && l != null) l.installNow(apk);
            });
        }, "update-download");
        downloading.start();
        build();
    }

    private void showDownload() {
        if (downloaded <= 0) return;
        if (progressBar != null && downloadSize > 0) progressBar.setProgress((int) (downloaded * 1000 / downloadSize));
        if (progressText != null) progressText.setText(L.ltr(Saves.human(downloaded) + (downloadSize > 0 ? " / " + Saves.human(downloadSize) + " (" + downloaded * 100 / downloadSize + "%)" : "")));
    }

    /** Hands the file to Android's installer, on a thread (it is copied first). */
    private void installNow(File apk) {
        if (installing) return;
        installing = true;
        updateNote = null;
        build();
        android.content.Context ctx = getApplicationContext();
        new Thread(() -> {
            boolean asked = false;
            String why = null;
            try { asked = Updater.install(ctx, apk); }
            catch (Exception e) { why = L.t("تعذر بدء التثبيت: ", "Could not start the install: ") + e.getMessage(); }
            final boolean allowed = asked || why != null;
            final String problem = why;
            ui.post(() -> {
                installing = false;
                if (problem != null) { updateNote = problem; if (!apk.isFile()) readyApk = null; }
                build();
                Launcher l = front();
                if (!allowed && l != null) l.askToAllow();
            });
        }, "update-install").start();
    }
    private void askToAllow() {
                new Popup(this).setTitle(L.t("السماح بتثبيت التحديث", "Allow installing the update"))
                    .setMessage(L.t("يطلب Android أن تسمح لهذا التطبيق بتثبيت التطبيقات مرة واحدة. فعّل «السماح من هذا المصدر» في الصفحة التالية، ثم ارجع واضغط «تثبيت الملف المنزَّل».",
                        "Android asks you to allow this app to install apps, once. Turn on \"Allow from this source\" on the next screen, then come back and tap \"Install the downloaded file\"."))
                    .setPositiveButton(L.t("فتح الإعدادات", "Open settings"), (d, w) -> startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton(L.t("لاحقًا", "Later"), null).show();
    }

    /** Android's installer reports here: it asks the user first; on success this app is replaced and restarted by them. */
    private final android.content.BroadcastReceiver installStatus = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, Intent i) {
            int s = i.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999);
            if (s == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
                @SuppressWarnings("deprecation") Intent confirm = (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT); // the newer form is not on Android 11 and 12
                if (confirm != null) startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
            if (s == android.content.pm.PackageInstaller.STATUS_SUCCESS) updateNote = "✓ " + L.t("ثُبّت التحديث.", "The update is installed.");
            else if (s == android.content.pm.PackageInstaller.STATUS_FAILURE_ABORTED) updateNote = L.t("أُلغي التثبيت. الملف المنزَّل باقٍ: يمكنك تثبيته لاحقًا.", "The install was cancelled. The downloaded file is kept: you can install it later.");
            else if (s == android.content.pm.PackageInstaller.STATUS_FAILURE_STORAGE) updateNote = L.t("فشل التثبيت: المساحة غير كافية.", "Install failed: not enough storage.");
            else if (s == android.content.pm.PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) updateNote = L.t("فشل التثبيت: الحزمة غير متوافقة مع هذا الهاتف.", "Install failed: the package is not compatible with this phone.");
            else if (s == android.content.pm.PackageInstaller.STATUS_FAILURE_CONFLICT) updateNote = L.t("فشل التثبيت: تعارض مع النسخة المثبتة (توقيع أو إصدار).", "Install failed: it conflicts with the installed app (signature or version).");
            else updateNote = L.t("فشل التثبيت: ", "Install failed: ") + i.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE);
            if (!isDestroyed()) build();
        }
    };

    @Override protected void onDestroy() {
        super.onDestroy();
        try { unregisterReceiver(installStatus); } catch (Exception ignored) { }
    }

    // ================================ Play ================================
    /** The main menu: PLAY, the five other pages, and under them what the next start will be like. What needs a look (a refused mod, a
     *  driver that failed, a first suggestion) stands above the pages. */
    private void mainMenu(GameInfo g) {
        List<Mods.Mod> mods = Mods.list(this);
        int on = 0, broken = 0;
        for (Mods.Mod m : mods) if (m.enabled) { if (m.problem == null) ++on; else ++broken; }
        String active = Drivers.active(this);
        Properties gr = Mods.load(Mods.graphicsState(this));
        boolean look = broken > 0 || !g.ready() || !Drivers.fine(this, active) && !active.equals(Drivers.BUNDLED) || testProgress != null;
        playButton(g);
        if (look) playStatus(g);
        adviseDriver(true);
        adviseGraphics();
        int pads = Gamepad.connected().size();
        String[] says = {null, L.name(brief(Drivers.title(this, active))), Mods.presetName(gr) + " · " + Mods.resolution(gr) + "p",
            pads > 0 ? L.t("يد التحكم", "Gamepad") : L.t("أزرار اللمس", "Touch controls"), on + L.t(" مفعّل", " on"), L.current().nativeName};
        boolean wide = wide();
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        String race = OnlineStart.pageName(this); // first: a screen of its own, not a page
        View wifi = tile("wifi", race, race, L.t("تجريبي", "Beta"), wide);
        wifi.setOnClickListener(v -> { if (steady()) startActivity(new Intent(this, WifiActivity.class)); });
        LinearLayout.LayoutParams first = new LinearLayout.LayoutParams(-1, -2);
        first.setMarginEnd(dp(3 * (PAGES.length - 1)));
        all.addView(wifi, first);
        for (int i = 1; i < PAGES.length; ++i) { // each a little further in than the one above, along the panel's leaning edge
            LinearLayout.LayoutParams one = new LinearLayout.LayoutParams(-1, -2);
            one.setMarginStart(dp(3 * i));
            one.setMarginEnd(dp(3 * (PAGES.length - 1 - i)));
            all.addView(tile(PAGES[i], navNames()[i], pageNames()[i], says[i], wide), one);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(wide ? 2 : 8);
        page.addView(all, lp);
        if (!look) playStatus(g);
        playerName();
        playDetails(g);
    }
    /** One of the pages on the main menu: its icon, its name and what is chosen there now. */
    private View tile(String to, String name, String full, String says, boolean low) {
        LinearLayout t = new LinearLayout(this);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(24), dp(low ? 0 : 2), dp(20), dp(low ? 0 : 3));
        t.setMinimumHeight(dp(low ? 35 : 60));
        android.widget.ImageView sign = icon(to, low ? 24 : 32, Look.SKY);
        t.addView(sign);
        LinearLayout words = new LinearLayout(this); // on a low screen what is chosen stands beside the name, else under it
        words.setOrientation(low ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        words.setGravity(Gravity.CENTER_VERTICAL);
        for (int k = 0; k < 2; ++k) {
            TextView w = new Words(this);
            w.setText(k == 0 ? name.toUpperCase(L.locale()) : says);
            w.setTextSize(k == 0 ? (low ? 15 : 18) + (Look.LATIN.equals(Look.font(name)) ? low ? 2 : 3 : 0) : low ? 11 : 12); // Bangers is narrow
            if (k == 0) { Look.title(w); w.setShadowLayer(0, 0, 0, 0); w.setText(Look.lively(w.getText(), w.length())); }
            w.setMaxLines(low || k == 1 ? 1 : 2);
            w.setEllipsize(android.text.TextUtils.TruncateAt.END);
            w.setTextAlignment(low && k == 1 ? View.TEXT_ALIGNMENT_VIEW_END : View.TEXT_ALIGNMENT_VIEW_START);
            LinearLayout.LayoutParams wp = !low ? new LinearLayout.LayoutParams(-1, -2) : k == 0 ? new LinearLayout.LayoutParams(-2, -2) : new LinearLayout.LayoutParams(0, -2, 1);
            if (low && k == 1) wp.setMarginStart(dp(10));
            words.addView(w, wp);
        }
        java.util.function.Consumer<Boolean> chosen = on -> { // white with dark blue letters while a controller is on it
            t.setBackground(on ? Look.slant(this, Look.ICE_TOP, Look.ICE, Look.WHITE, false) : Look.slant(this, Look.TILE_TOP, Look.TILE, 0xff6fa8e6, false));
            sign.setImageDrawable(new RaceIcon(to, dp(low ? 24 : 32), on ? Look.INK : Look.SKY));
            for (int k = 0; k < 2; ++k) ((TextView) words.getChildAt(k)).setTextColor(on ? Look.INK : Look.SKY);
        };
        chosen.accept(false);
        t.setOnFocusChangeListener((v, on) -> chosen.accept(on && !v.isInTouchMode()));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMarginStart(dp(low ? 12 : 16));
        t.addView(words, lp);
        t.setContentDescription(full + ". " + says);
        t.setTag(to);
        t.setOnClickListener(v -> turnTo(to));
        return t;
    }
    /** A driver's name without its maker in brackets and what follows: the driver manager tells all of it. */
    private static String brief(String driver) { return driver.replaceFirst("\\s*\\(@.*", ""); }
    /** The thin line at the bottom of the main menu: the app's version, the GPU with its driver, and the search for an update. */
    private View stateBar() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setBackgroundColor(rail);
        l.setPadding(dp(18), 0, dp(10), 0);
        Drivers.Phone phone = Drivers.phone(this);
        TextView t = new TextView(this);
        t.setText(L.ltr((pictured() ? appName() + "  " : "") + "v" + versionName() + (phone != null && phone.gpu.known() ? "  ·  " + phone.gpu.name.replace(" (TM)", "") : "") + "  ·  " + L.name(brief(Drivers.title(this, Drivers.active(this))))));
        t.setTextColor(grey);
        t.setTextSize(11);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        l.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Updater.Result r = Updater.last;
        boolean news = r != null && r.newer && r.latest != null;
        TextView u = new TextView(this);
        u.setText(news ? "⬆ " + L.ltr(r.latest.versionName) : "⟳");
        u.setTextColor(news ? warn : white);
        u.setTextSize(news ? 13 : 19);
        u.setPadding(dp(10), 0, dp(10), 0);
        finger(u);
        u.setContentDescription(news ? L.t("تحديث متاح: ", "Update available: ") + r.latest.versionName : L.t("التحقق من التحديثات", "Check for Updates"));
        u.setOnClickListener(v -> { if (!steady()) return; turnTo("settings"); if (!news && !checking && downloading == null) manualCheck(); });
        l.addView(u);
        return l;
    }
    /** What a player asks before PLAY: which game, are its boot files there, which graphics. Anything that needs attention
     *  (a driver that failed, a refused mod, a test start) is shown here too; all the rest is under Details. */
    private void playStatus(GameInfo g) {
        Properties app = Mods.load(appState(this));
        Properties gr = Mods.load(Mods.graphicsState(this));
        panel(() -> {
            TextView t = text("Crash Team Racing Nitro-Fueled", 18, white);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setTextDirection(View.TEXT_DIRECTION_LTR);
            t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); // at the panel's side, also right to left
            boolean fine = g.sfo && "01.21".equals(g.version) && !g.source.equals("conflict") && !g.source.equals("manual");
            status(L.t("نسخة اللعبة", "Game edition"), g.sfo ? GameInfo.regionArabic(g.region) + " " + L.ltr(g.version + " (" + g.title + ")") : g.regionLine(), fine && GameFolder.known(g.title) ? good : warn);
            if (!g.ready()) status(L.t("ملفات اللعبة", "Game files"), g.problem, bad);
            int bootOk = 0;
            for (boolean b : g.boot.values()) if (b) ++bootOk;
            status(L.t("ملفات الإقلاع", "Boot files"), bootOk + L.t(" من ", " of ") + g.boot.size(), g.bootReady() ? good : bad);
            String res = Mods.resolution(gr), why = Mods.resolutionProblem(this, res);
            status(L.t("الرسوم", "Graphics"), Mods.presetName(gr) + " · " + (why == null ? res : "1080") + "p" + (Mods.motionBlur(gr) ? "" : L.t(" · دون ضبابية", " · no motion blur")) + (Mods.limit(gr) > 30 && Mods.limitProblem(Mods.limit(gr), GameInfo.read(this).usa(), why) == null ? " · " + Mods.limit(gr) + " FPS" : ""),
                   why == null ? good : warn);
            String active = Drivers.active(this);
            if (!active.equals(Drivers.BUNDLED) || !Drivers.fine(this, active)) status(L.t("تعريف الرسوم", "GPU driver"), driverShown(active), Drivers.fine(this, active) ? good : warn);
            int on = 0, broken = 0;
            for (Mods.Mod m : Mods.list(this)) { if (m.enabled && m.problem == null) ++on; if (m.enabled && m.problem != null) ++broken; }
            if (broken > 0) status(L.t("المودات", "Mods"), on + L.t(" مفعّل", " on") + (broken > 0 ? L.t("، ", ", ") + broken + L.t(" مرفوض", " refused") : ""), broken > 0 ? warn : good);
            if (testProgress != null) status(L.t("مجلد الحفظ", "Save folder"), L.t("اختبار: ", "Test: ") + L.ltr(testProgress), warn);
            LinearLayout links = new LinearLayout(this), outer = page; // side by side where they fit, else one under the other
            page = links;
            TextView setup = text(L.t("إعداد اللعبة…", "Game setup…"), 14, accent), change = text(L.t("تغيير المنطقة…", "Change region…"), 14, accent);
            page = outer;
            setup.setPadding(0, dp(10), dp(12), dp(8));
            change.setPadding(dp(12), dp(10), 0, dp(8));
            for (TextView x : new TextView[] {setup, change}) x.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            setup.setOnClickListener(v -> { if (!steady()) return; setupOpen = true; build(); });
            change.setOnClickListener(v -> { if (steady()) chooseRegion(g); });
            page.addView(links, new LinearLayout.LayoutParams(-1, -2));
        });
    }
    /** The name the game shows for the player (PlayerName); a touch anywhere on the card changes it. */
    private void playerName() {
        String name = PlayerName.of(Mods.load(appState(this)));
        LinearLayout p = panel(() -> {
            LinearLayout row = new LinearLayout(this), outer = page;
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout who = new LinearLayout(this);
            who.setOrientation(LinearLayout.VERTICAL);
            row.addView(who, new LinearLayout.LayoutParams(0, -2, 1));
            page = who;
            text("👤 " + L.t("اسم اللاعب", "Player name"), 12, grey).setPadding(0, 0, 0, 0);
            TextView n = text(L.ltr(name), 15, white);
            n.setTypeface(Typeface.DEFAULT_BOLD);
            n.setPadding(0, 0, 0, 0);
            page = row;
            pad(text(L.t("تغيير…", "Change…"), 14, accent), dp(12), dp(5), 0, dp(5));
            page = outer;
            page.addView(row);
        });
        p.setContentDescription(L.t("اسم اللاعب", "Player name") + ": " + name + ". " + L.t("تغيير…", "Change…"));
        p.setOnClickListener(v -> { if (steady()) askPlayerName(); });
    }
    private void askPlayerName() {
        Properties now = Mods.load(appState(this));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), 0);
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setTextDirection(View.TEXT_DIRECTION_LTR);
        field.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(100)}); // more than a name: what is too long is said, not cut
        field.setText(PlayerName.of(now));
        field.setSelectAllOnFocus(true);
        box.addView(field);
        TextView wrong = new TextView(this), note = new TextView(this);
        wrong.setTextColor(bad);
        wrong.setVisibility(View.GONE);
        box.addView(wrong);
        note.setText(L.t("حتى 16 حرفًا: حروف إنجليزية وأرقام ومسافات و _ و -.", "Up to 16 characters: English letters, digits, spaces, _ and -.") + "\n"
            + L.t("تعرضه اللعبة بدءًا من تشغيلها التالي. لا يتغير الحفظ.", "The game shows it from its next start. Saves are not changed."));
        note.setTextSize(13);
        box.addView(note);
        android.app.AlertDialog.Builder b = new Popup(this).setTitle(L.t("اسم اللاعب", "Player name")).setView(box)
            .setPositiveButton(L.t("حفظ", "Save"), null).setNegativeButton(L.t("إلغاء", "Cancel"), null);
        if (!PlayerName.of(now).equals(PlayerName.DEFAULT)) b.setNeutralButton(L.t("إعادة ", "Back to ") + L.ltr(PlayerName.DEFAULT), (d, w) -> act(io(() -> storePlayerName(PlayerName.DEFAULT))));
        android.app.AlertDialog d = b.show();
        d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> { // set here, so that a name that cannot be used keeps the dialog open
            String name = PlayerName.clean(field.getText().toString());
            int problem = PlayerName.problem(name);
            if (problem != PlayerName.FINE) {
                wrong.setText(problem == PlayerName.EMPTY ? L.t("اكتب اسمًا أولًا.", "Type a name first.")
                    : problem == PlayerName.LONG ? L.t("الاسم طويل: 16 حرفًا على الأكثر.", "The name is too long: 16 characters at most.")
                    : L.t("لا يمكن استعمال هذا الحرف في الاسم: ", "This character cannot be used in the name: ") + PlayerName.unknown(name));
                wrong.setVisibility(View.VISIBLE);
                return;
            }
            d.dismiss();
            act(io(() -> storePlayerName(name)));
        });
    }
    private void storePlayerName(String name) throws Exception {
        Properties app = Mods.load(appState(this));
        PlayerName.set(app, name);
        Mods.store(appState(this), app);
        build();
    }
    private static final String DRIVER_KEPT = "driver_kept"; // the driver the player chose to keep when the tested one was named
    /** Another driver than the one tested on this GPU is in use: the tested one is named, with one tap to take it. On the main menu
     *  the player can keep the other one, and is then not told again until the driver changes; the driver page always says it. */
    private void adviseDriver(boolean menu) {
        if (!Drivers.betterBundled(this)) return;
        String active = Drivers.active(this);
        if (menu && active.equals(Mods.load(appState(this)).getProperty(DRIVER_KEPT))) return;
        DriverMatch.Verdict v = Drivers.judge(this, active);
        panel(() -> {
            text(L.t("التعريف المفضل لهاتفك: ", "Preferred driver for your phone: ") + Drivers.title(this, Drivers.BUNDLED), 16, white).setTypeface(Typeface.DEFAULT_BOLD);
            text(L.t("اختُبرت به اللعبة في سباقات على معالج رسوم مثل معالجك. وأنت تستعمل الآن: ", "The game was tested with it in races on a GPU like yours. You are using: ") + L.name(brief(Drivers.title(this, active))), 13, grey);
            text(v.why, 13, warn);
            button(L.t("استعمل المفضل", "Use the preferred one"), v2 -> chooseDriver(Drivers.BUNDLED));
            if (menu) button(L.t("أبقِ الحالي", "Keep the current one"), v2 -> act(io(() -> {
                Properties app = Mods.load(appState(this));
                app.setProperty(DRIVER_KEPT, active);
                Mods.store(appState(this), app);
                build(); })));
        });
    }
    /** First use on an Adreno 7xx: Performance (720p) suggested, one tap to take it (GpuAdvice). */
    private void adviseGraphics() {
        File state = Mods.graphicsState(this);
        Properties app = Mods.load(appState(this));
        if (state.exists() || app.getProperty(GpuAdvice.ANSWERED) != null) return;
        String gpu = GpuAdvice.renderer(() -> runOnUiThread(() -> { if (!isDestroyed() && current.equals("play") && !setupOpen) build(); }));
        if (!GpuAdvice.suggest(gpu, false, null, Mods.resolutionProblem(this, "720"))) return;
        panel(() -> {
            text(L.t("مقترح لهاتفك: 720p", "Suggested for your phone: 720p"), 16, white).setTypeface(Typeface.DEFAULT_BOLD);
            text(L.t("دقة 720p أبرد وأثبت من 1080p في اللعبة. قيست على Adreno 750، ومعالج الرسوم في هاتفك: ", "720p runs cooler and steadier than the game's own 1080p. Measured on an Adreno 750; your phone's GPU: ") + L.ltr("Adreno " + GpuAdvice.adreno(gpu))
                 + L.t(". يمكنك تغييرها في أي وقت من صفحة الرسوم.", ". You can change it at any time on the Graphics page."), 13, grey);
            button(L.t("استعمل 720p", "Use 720p"), v -> act(io(() -> {
                Properties g = Mods.load(state);
                Mods.setPreset(g, "performance");
                Mods.store(state, g);
                build(); })));
            button(L.t("أبقِ 1080p", "Keep 1080p"), v -> act(io(() -> { app.setProperty(GpuAdvice.ANSWERED, "kept"); Mods.store(appState(this), app); build(); })));
        });
    }
    /** Everything the app knows about the next start, one line each. */
    private void playDetails(GameInfo g) {
        Properties app = Mods.load(appState(this));
        fold("play", L.t("التفاصيل", "Details"), null, grey, () -> {
            text(L.t("تشغيل نسختك من اللعبة (PS4) على Android عبر OCTR وFEX وshadPS4", "Runs your own copy of the game (PS4) on Android through OCTR, FEX and shadPS4"), 12, grey);
            status(L.t("الحالة العامة", "Overall"), overallText(g.overall()), overallColor(g.overall()));
            status(L.t("ملفات اللعبة", "Game files"), g.ready() ? L.t("جاهزة", "Ready") : g.problem, g.ready() ? good : bad);
            status(L.t("المنطقة", "Region"), g.regionLine(),
                   g.source.equals("conflict") || g.source.equals("manual") ? warn : GameFolder.known(g.title) ? good : bad);
            if (GameFolder.known(g.title)) status(L.t("لغة اللعبة", "Game language"), GameLanguage.get(app, g.title).nativeName, good);
            String active = Drivers.active(this);
            status(L.t("تعريف الرسوم", "GPU driver"), driverShown(active), Drivers.fine(this, active) ? good : warn);
            status(L.t("العرض", "Display"), Display.shown(Mods.load(Display.state(this))), good);
            int on = 0, broken = 0;
            for (Mods.Mod m : Mods.list(this)) { if (m.enabled && m.problem == null) ++on; if (m.enabled && m.problem != null) ++broken; }
            status(L.t("المودات", "Mods"), on + L.t(" مفعّل", " on") + (broken > 0 ? L.t("، ", ", ") + broken + L.t(" مرفوض", " refused") : ""), broken > 0 ? warn : good);
            int pads = Gamepad.connected().size();
            status(L.t("التحكم", "Controls"), L.t("لمس: ", "Touch: ") + Controls.layoutName(java.util.Arrays.asList(Controls.EDITED).indexOf(Controls.inUse(this, app))) + (pads > 0 ? L.t(" · يد تحكم: ", " · Gamepad: ") + pads : ""), good);
            status(L.t("انتظام الإطارات", "Frame pacing"), app.getProperty("pacing", "1").equals("0") ? L.t("متوقف", "Off") : L.t("يعمل", "On"), good);
            if (GameInfo.EUROPE.equals(g.title))
                text(L.t("النسخة الأوروبية مدعومة ومختبرة مثل الأمريكية، وفيها كل ما في الأمريكية. موداتها في المجلد \u2066mods-CUSA14876\u2069، والملفات المصنوعة للنسخة الأمريكية لا تُطبَّق عليها أبدًا.", "The European edition is supported and tested like the USA one, and has all it has. Its mods are in the folder mods-CUSA14876; files made for the USA edition are never applied to it."), 13, grey);
        });
    }
    /** Auto (from the files), USA or Europe. The files win when they name a known edition: the save folder and the
     *  patches follow the executable, so another choice there is shown as a conflict and not applied. */
    private void chooseRegion(GameInfo g) {
        String[] keys = {"auto", "usa", "eu"};
        String[] names = {L.t("تلقائي من ملفات اللعبة (مستحسن)", "Automatic from the game files (recommended)"), L.t("الأمريكية (CUSA13795)", "USA (CUSA13795)"), L.t("الأوروبية (CUSA14876)", "Europe (CUSA14876)")};
        int at = java.util.Arrays.asList(keys).indexOf(g.choice);
        TextView note = new TextView(this);
        note.setText(L.t("الاكتشاف الحالي: ", "Detected now: ") + g.regionLine() + L.t("\n\nالاختيار اليدوي يُستعمل فقط عندما لا تحدد الملفات نسختها. حفظ كل نسخة في مجلدها، ولا تُطبق رقع نسخة على الأخرى.",
            "\n\nA manual choice is used only when the files do not say which edition they are. Each edition's saves stay in its own folder, and one edition's patches are never applied to the other."));
        note.setPadding(dp(22), dp(8), dp(22), 0);
        new Popup(this).setTitle(L.t("منطقة اللعبة", "Game region")).setView(note)
            .setSingleChoiceItems(names, Math.max(0, at), (d, w) -> {
                d.dismiss();
                act(io(() -> { Properties app = Mods.load(appState(this)); app.setProperty("region", keys[w]); Mods.store(appState(this), app); build(); }));
            }).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }

    private long playedAt = -1000;
    /** Upright: how much of the track stays free above PLAY; less of it where the whole menu would not fit under it. */
    private float upright() {
        float h = getResources().getConfiguration().screenHeightDp;
        return Math.max(h * .18f, Math.min(h * .29f, h - 612));
    }
    private void playButton(GameInfo g) {
        Properties app = Mods.load(appState(this));
        Button p = new Button(this);
        p.setAllCaps(false);
        if (g.ready()) { // the word, and under it which game it starts
            String word = L.t("العب", "PLAY"), game = GameInfo.regionArabic(g.region) + " " + L.ltr(g.version);
            android.text.SpannableString both = new android.text.SpannableString(word + (wide() ? "   " : "\n") + game); // in one line where the screen is low
            both.setSpan(new android.text.style.RelativeSizeSpan(wide() ? .55f : .4f), word.length() + 1, both.length(), 0);
            p.setText(both);
            p.setTextSize((wide() ? 20 : 32) + (Look.LATIN.equals(Look.font(word)) ? 6 : 0));
            Look.title(p);
            p.setText(Look.lively(both, word.length()));
            p.setShadowLayer(0, 0, 0, 0);
            p.setCompoundDrawablesRelative(new RaceIcon("play", dp(wide() ? 32 : 44), Look.INK), null, new android.graphics.drawable.InsetDrawable(new android.graphics.drawable.ColorDrawable(0), dp(22)), null); // the empty one keeps the word in the middle
            for (android.graphics.drawable.Drawable d : p.getCompoundDrawablesRelative()) if (d != null) d.setBounds(0, 0, dp(wide() ? 32 : 44), dp(wide() ? 32 : 44));
            p.setPadding(dp(30), 0, dp(30), dp(2));
        } else {
            p.setText(L.t("العب", "PLAY") + " — " + g.problem);
            p.setPadding(dp(18), dp(4), dp(18), dp(4));
            p.setMaxLines(3); // the reason may be long: smaller letters, not half a line
            p.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            p.setTypeface(Typeface.DEFAULT_BOLD);
        }
        p.setTextColor(g.ready() ? Look.INK : grey);
        p.setBackground(g.ready() ? Look.slant(this, Look.ICE_TOP, Look.ICE, Look.GOLD, true) : Look.slant(this, 0xf0303a5c, 0xf0202844, Look.STEEL, false));
        p.setEnabled(g.ready());
        p.setFocusedByDefault(true); // what a controller is on first
        p.setOnClickListener(v -> {
            if (!steady()) return; // a tap that landed while the page moved does not start the game
            if (android.os.SystemClock.uptimeMillis() - playedAt < 1000) return; // nor does a second press right after the first
            playedAt = android.os.SystemClock.uptimeMillis();
            if (SaveBackup.busy.get()) { android.widget.Toast.makeText(this, L.t("عملية حفظ أخرى جارية", "Another save operation is running"), android.widget.Toast.LENGTH_SHORT).show(); return; }
            settle();
            StringBuilder mode = new StringBuilder("game");
            if (app.getProperty("pacing", "1").equals("0")) mode.append(" BB_PRESENT_PACING=0");
            boolean measure = app.getProperty(MEASURE, "0").equals("1"); // one start, for the comparison in the driver manager
            if (app.getProperty("perf", "0").equals("1") || measure) mode.append(" BB_PERF=1");
            if (app.getProperty("perf", "0").equals("1") && !measure) { // each on top of the panel, off unless chosen
                if (app.getProperty("flash", "0").equals("1")) mode.append(" BB_FLASH=1");
                if (app.getProperty("gpu_time", "0").equals("1")) mode.append(" BB_GPU_TIME=1");
            }
            if (measure) { mode.append(" BB_PERF_NAME=drivers"); app.remove(MEASURE); act(io(() -> Mods.store(appState(this), app))); }
            if (testProgress != null) mode.append(" BB_PROGRESS_DIR=").append(testProgress);
            if (g.inPlace() || Mods.waiting(this)) { prepareFolder(mode.toString(), g.inPlace()); return; }
            Intent i = new Intent(this, MainActivity.class);
            i.putExtra("mode", mode.toString());
            startActivity(i);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(g.ready() ? wide() ? 52 : 96 : 60));
        lp.topMargin = dp(wide() ? 0 : upright()); // upright the track is above it
        page.addView(p, lp);
        if (!g.ready()) button(g.unsupported() ? L.t("لماذا؟ (إعداد اللعبة)", "Why? (Game setup)") : L.t("إصلاح: إعداد اللعبة", "Fix it: Game setup"), v -> { setupOpen = true; build(); });
        Updater.Result ur = Updater.last;
        if (ur != null && ur.error != null) text(L.t("التحقق من التحديثات غير متاح الآن (", "Update check unavailable now (") + ur.error + ")", 12, white).setShadowLayer(dp(3), 0, 0, 0xff000820);
    }
    private static volatile boolean preparing;
    /** Before a start from the player's folder: the folder is still there and readable, the executable is the one the
     *  boot files were made for (its fingerprint, computed again only if it changed), and the folder is listed for the
     *  loader (GameFolder.index). On a thread; the game starts when all is right, else Game setup says why. */
    private void prepareFolder(String mode, boolean inPlace) {
        if (preparing) return;
        preparing = true;
        setupNote = inPlace ? L.t("جارٍ التحقق من مجلد اللعبة…", "Checking the game folder…") : L.t("جارٍ تجهيز المود من ملفات لعبتك…", "Preparing the mod from your game's files…");
        android.widget.Toast.makeText(this, setupNote, android.widget.Toast.LENGTH_SHORT).show();
        android.content.Context ctx = getApplicationContext();
        new Thread(() -> {
            String why = null;
            if (inPlace) try {
                GameFolder.forget();
                GameFolder.Reg r = GameFolder.get(ctx);
                why = r == null ? L.t("لم تُضَف لعبة", "No game added") : GameFolder.problem(ctx, r);
                if (why.isEmpty()) {
                    String changed = GameFolder.refreshIdentity(ctx, r); // the files decide the edition, every time
                    if (changed != null) Game.folderIdentityChange = changed;
                    GameFolder.sha(ctx, r);
                    GameInfo g = GameInfo.read(ctx);
                    if (!g.ready()) why = g.problem;
                    else {
                        long t0 = android.os.SystemClock.elapsedRealtime();
                        int n = GameFolder.index(ctx, r).size();
                        Game.folderIndexMs = android.os.SystemClock.elapsedRealtime() - t0;
                        Game.folderIndexEntries = n;
                        why = null;
                    }
                }
            } catch (Exception e) { why = L.t("تعذرت قراءة مجلد اللعبة: ", "The game folder could not be read: ") + e.getMessage(); }
            if (why == null) try { Mods.prepareAll(ctx); } // added mods whose options or game changed since they were made
            catch (Exception | OutOfMemoryError e) { why = e.getMessage() + ". " + L.t("أوقف المود لتلعب دونه.", "Turn the mod off to play without it."); }
            final String w = why;
            runOnUiThread(() -> {
                preparing = false;
                if (w != null) { setupNote = L.t("لم يتم: ", "Not done: ") + w; setupOpen = true; build(); return; }
                setupNote = null;
                Launcher l = front();
                if (l == null) return; // left meanwhile: the game does not start behind the player's back
                Intent i = new Intent(l, MainActivity.class);
                i.putExtra("mode", mode);
                l.startActivity(i);
            });
        }, "prepare-folder").start();
    }

    private String tail(File f, int lines) {
        try {
            List<String> all = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            return String.join("\n", all.subList(Math.max(0, all.size() - lines), all.size()));
        } catch (Exception e) { return L.t("لا يوجد سجل بعد (", "No log yet (") + f.getName() + ")"; }
    }
    private void copy(String label, String s) {
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(label, s));
        text(L.t("نُسخ إلى الحافظة.", "Copied to the clipboard."), 13, good);
    }

    // ================================ Game setup: adding the game, its boot files, readiness ================================
    // Shown by itself while no game is found (first start), and from Play ("Game setup") at any time. Every step is
    // worked out again from the files each time the page is built, so a step already done is shown as done and
    // never repeated; a copy that stopped goes on from where it was.
    private static final int PICK_GAME = 2, PICK_BOOT = 3, EXPORT_SAVES = 4, PICK_GAME_US = 5, PICK_GAME_EU = 6, EXPORT_EDITION = 7, RESTORE_EDITION = 8, EXPORT_CACHE = 9, IMPORT_CACHE = 10, PICK_MOD = 11;
    private boolean setupOpen;
    private Runnable copyTick;
    private static Importer.Inspection inspected; // the last folder picked for a game
    private static String setupNote;              // the outcome of the last setup action
    private static volatile boolean hashing;       // the executable's fingerprint is being computed
    private static String gb(long n) { return n >= (1L << 30) ? String.format(java.util.Locale.ROOT, "%.1f GB", n / 1073741824.0) : Saves.human(n); }

    private String overallText(String o) {
        return o.equals("ready") ? L.t("جاهزة للعب", "Ready") : o.equals("unsupported") ? L.t("غير مدعومة", "Unsupported") : L.t("تحتاج إعدادًا", "Needs setup");
    }
    private int overallColor(String o) { return o.equals("ready") ? good : o.equals("unsupported") ? bad : warn; }

    private void pickTree(int code) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(i, code); }
        catch (android.content.ActivityNotFoundException e) { setupNote = L.t("لا يوجد منتقي مجلدات في هذا الجهاز", "This device has no folder picker"); build(); }
    }

    /** A folder picked for the game or for boot files: read only, on a thread (a large folder takes a few seconds). */
    private void picked(int code, android.net.Uri tree) {
        try { getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (SecurityException ignored) { }
        setupNote = L.t("جارٍ فحص المجلد…", "Looking through the folder…");
        setupOpen = true;
        current = "play";
        build();
        android.content.Context ctx = getApplicationContext();
        new Thread(() -> {
            String note;
            Importer.Inspection in = null;
            try {
                in = Importer.inspect(ctx, tree);
                if (code == PICK_GAME && in.games.isEmpty()) {
                    GameFolder.releaseUnused(ctx, Mods.load(appState(ctx)), tree.toString()); // nothing in it to read or copy later
                    note = in.noSystem ? L.t("اختر المجلد الذي فوق هذا: الذي فيه Image0 وSc0 معًا.", "Choose the folder above this one: the one that holds both Image0 and Sc0.")
                         : in.packages > 0 ? L.t("في هذا المجلد ملف PKG، لا ملفات اللعبة نفسها. التطبيق لا يفتح ملفات PKG: استخرج اللعبة وتحديثها 1.21 من نسختك على كمبيوتر، ثم اختر المجلد الذي يضمهما.",
                                                 "This folder holds a PKG file, not the game's own files. The app does not open PKG files: extract the game and its update 1.21 from your own copy on a computer, then choose the folder that holds them.")
                         : L.t("لم يوجد في المجلد المختار مجلد فيه eboot.bin وsce_sys/param.sfo", "No folder with eboot.bin and sce_sys/param.sfo was found in the chosen folder")
                         + (in.truncated ? L.t(" (المجلد كبير جدًا: اختر مجلدًا أقرب إلى اللعبة)", " (the folder is very large: choose one closer to the game)") : "");
                } else if (code == PICK_GAME) {
                    Properties a = Mods.load(appState(ctx));
                    a.setProperty("import_uri", tree.toString());
                    Mods.store(appState(ctx), a);
                    note = null;
                    Importer.Found only = null;
                    int usable = 0;
                    for (Importer.Found f : in.games) if (playable(f)) { ++usable; only = f; }
                    if (usable == 1) { // one supported game: played from where it is, nothing copied
                        GameFolder.register(ctx, tree, only);
                        GameFolder.forget();
                        note = L.t("أُضيفت اللعبة: ", "Game added: ") + only.title + " " + only.version + L.t(" · تعمل من مجلدها الأصلي دون نسخ", " · runs from its original folder, nothing copied");
                    } else if (usable > 1) note = keepEditions(ctx, tree, in); // e.g. game/CTR-Port with US and EU inside
                } else if (code == PICK_GAME_US || code == PICK_GAME_EU) {
                    note = pickedEdition(ctx, tree, in, code == PICK_GAME_EU ? GameInfo.EUROPE : GameInfo.USA);
                } else {
                    GameInfo g = GameInfo.read(ctx);
                    if (g.title.isEmpty()) throw new IllegalStateException(L.t("أضف اللعبة أولًا", "Add the game first"));
                    note = Importer.importBoot(ctx, in, g.title, Mods.gameSha(ctx));
                    GameFolder.releaseUnused(ctx, Mods.load(appState(ctx)), tree.toString()); // only needed for the import, unless a game folder is in it
                }
            } catch (Exception e) { note = L.t("لم يتم: ", "Not done: ") + e.getMessage(); }
            final String n = note;
            final Importer.Inspection got = in;
            runOnUiThread(() -> { if (code == PICK_GAME) inspected = got; setupNote = n; build(); });
        }, "setup-pick").start();
    }

    private static String editionName(String title) { return GameInfo.EUROPE.equals(title) ? L.t("الأوروبية", "European") : L.t("الأمريكية", "USA"); }

    /** A folder picked for one edition ("Choose the European folder…"): kept as that edition's folder only if it
     *  holds exactly one copy of that edition, at 01.21, whose executable agrees (when its fingerprint is known).
     *  Nothing is changed otherwise; the edition's earlier folder stays until a new one passes these checks. */
    private static String pickedEdition(android.content.Context ctx, android.net.Uri tree, Importer.Inspection in, String want) throws Exception {
        Importer.Found match = null;
        int copies = 0;
        StringBuilder other = new StringBuilder();
        for (Importer.Found f : in.games) {
            if (want.equals(f.title) && f.problem == null) { ++copies; match = f; }
            else other.append(other.length() == 0 ? "" : ", ").append(f.title.isEmpty() ? "?" : f.title).append(' ').append(f.version);
        }
        String why = null;
        if (copies == 0) why = L.t("لا توجد النسخة ", "The ") + editionName(want) + L.t(" (", " edition (") + want + L.t(") في المجلد المختار", ") is not in the chosen folder")
                               + (other.length() > 0 ? L.t(" — وُجد: ", " — found: ") + other : "");
        else if (copies > 1) why = L.t("في المجلد أكثر من نسخة ", "The folder holds more than one copy of the ") + editionName(want) + L.t(": اختر مجلد نسخة واحدة", " edition: choose the folder of one copy");
        else why = GameFolder.editionProblem(match.title, match.version, GameFolder.sha(ctx, tree, match.eboot.id));
        Properties a = Mods.load(appState(ctx));
        if (why != null) {
            GameFolder.releaseUnused(ctx, a, tree.toString());
            return L.t("لم يتم: ", "Not done: ") + why + L.t(". لم يتغير شيء.", ". Nothing was changed.");
        }
        GameFolder.migrate(a);
        String replaced = GameFolder.remember(a, want, tree.toString(), match.id, GameFolder.describe(tree, match.path), match.version, match.name);
        // Played from now on only when this edition was already the one played from a folder, or nothing is set up yet.
        boolean activate = (GameFolder.SOURCE.equals(a.getProperty("game_source", "")) && want.equals(a.getProperty("folder_title", "")))
                           || (!GameFolder.registered(a) && GameInfo.locate(ctx).game == null);
        if (activate) GameFolder.activate(a, GameFolder.slot(a, want));
        Mods.store(appState(ctx), a);
        GameFolder.releaseUnused(ctx, a, replaced);
        GameFolder.forget();
        return L.t("حُفظ مجلد النسخة ", "Kept as the ") + editionName(want) + L.t(": ", " folder: ") + GameFolder.describe(tree, match.path)
               + (activate ? L.t(" · مستعمل الآن", " · in use now") : L.t(" · للعب بها: «اللعب بهذه النسخة»", " · to play it: \"Play this edition\""));
    }

    /** A picked folder with both editions in it (such as game/CTR-Port): each edition found once, at 01.21 and with
     *  agreeing files, is kept as its edition's folder. The game played does not change. */
    private static String keepEditions(android.content.Context ctx, android.net.Uri tree, Importer.Inspection in) throws Exception {
        Properties a = Mods.load(appState(ctx));
        GameFolder.migrate(a);
        StringBuilder kept = new StringBuilder(), refused = new StringBuilder();
        List<String> replaced = new ArrayList<>();
        for (String want : GameFolder.EDITIONS) {
            Importer.Found match = null;
            int copies = 0;
            for (Importer.Found f : in.games) if (playable(f) && want.equals(f.title)) { ++copies; match = f; }
            if (copies != 1) { if (copies > 1) refused.append(editionName(want)).append(L.t(": أكثر من نسخة. ", ": more than one copy. ")); continue; }
            String why = GameFolder.editionProblem(match.title, match.version, GameFolder.sha(ctx, tree, match.eboot.id));
            if (why != null) { refused.append(editionName(want)).append(": ").append(why).append(". "); continue; }
            replaced.add(GameFolder.remember(a, want, tree.toString(), match.id, GameFolder.describe(tree, match.path), match.version, match.name));
            kept.append(kept.length() == 0 ? "" : L.t("، ", ", ")).append(editionName(want)).append(" (").append(GameFolder.describe(tree, match.path)).append(')');
        }
        Mods.store(appState(ctx), a);
        for (String r : replaced) GameFolder.releaseUnused(ctx, a, r);
        return (kept.length() > 0 ? L.t("حُفظت مجلدات النسخ: ", "Edition folders kept: ") + kept + L.t(". اختر ما تلعب به في «مجلدات النسخ». ", ". Choose what to play in \"Edition folders\". ") : "")
               + (refused.length() > 0 ? L.t("لم تُحفظ: ", "Not kept: ") + refused : "");
    }

    /** Edition folders: the recommended layout, each edition's folder (kept from a pick, or from before this page),
     *  which one is played, and a button to choose each. Nothing is moved or created: the player arranges the
     *  folders with a file manager (the app's permission is read only). */
    private void editionFolders(GameInfo g) {
        Properties a = Mods.load(appState(this));
        boolean migrated = GameFolder.migrate(a);
        if (migrated) try { Mods.store(appState(this), a); } catch (Exception ignored) { }
        panel(() -> {
            text(L.t("مجلدات النسخ", "Edition folders"), 16, white);
            text(L.t("الترتيب المستحسن (في التخزين الداخلي، بمدير الملفات):", "Recommended layout (in internal storage, with a file manager):"), 13, grey);
            TextView tree = mono("game/\n└── CTR-Port/\n    ├── EU/   " + L.t("ملفات النسخة الأوروبية (CUSA14876)", "European files (CUSA14876)")
                                 + "\n    └── US/   " + L.t("ملفات النسخة الأمريكية (CUSA13795)", "USA files (CUSA13795)"));
            tree.setTextDirection(View.TEXT_DIRECTION_LTR);
            text(L.t("اختر مجلد CTR-Port مرة واحدة لتُحفظ النسختان معًا، أو اختر كل نسخة وحدها. أي مجلد آخر يعمل أيضًا: الملفات (param.sfo وبصمة ملف التشغيل) تحدد النسخة لا اسم المجلد. لا ينقل التطبيق ملفاتك ولا ينشئ مجلدات ولا يعدّلها.",
                     "Choose the CTR-Port folder once to keep both editions, or choose each edition by itself. Any other folder works too: the files (param.sfo and the executable's fingerprint) decide the edition, not the folder's name. The app never moves, creates or changes your folders."), 12, grey);
            if (migrated) text(L.t("حُفظ مجلدك السابق كمجلد نسخته. يمكنك الاستمرار به، أو اختيار المجلدات بالترتيب الجديد: يبقى السابق حتى يُتحقق من الجديد.",
                                   "Your earlier folder was kept as its edition's folder. You can go on using it, or choose folders in the new layout: the earlier one stays until a new one is checked."), 12, good);
            String activeTitle = GameFolder.SOURCE.equals(a.getProperty("game_source", "")) ? a.getProperty("folder_title", "") : "";
            for (String e : GameFolder.EDITIONS) {
                GameFolder.Slot s = GameFolder.slot(a, e);
                boolean on = e.equals(activeTitle) && s != null && s.doc.equals(a.getProperty("folder_doc", ""));
                status(editionName(e) + " (" + e + ")", s == null ? L.t("لم يُختر", "Not chosen") + "  ·  " + L.t("المستحسن: ", "recommended: ") + GameFolder.recommended(e)
                                                     : (on ? "● " : "") + s.where + "  ·  " + s.version, s == null ? grey : on ? good : white);
                if (s != null && !on) button(L.t("اللعب بهذه النسخة: ", "Play this edition: ") + editionName(e), v -> act(io(() -> {
                    GameFolder.useEdition(this, e); GameFolder.forget(); setupNote = null; build(); })));
                boolean eu = GameInfo.EUROPE.equals(e);
                String what = s == null ? (eu ? L.t("اختيار مجلد النسخة الأوروبية…", "Choose the European folder…") : L.t("اختيار مجلد النسخة الأمريكية…", "Choose the USA folder…"))
                                        : (eu ? L.t("تغيير مجلد النسخة الأوروبية…", "Change the European folder…") : L.t("تغيير مجلد النسخة الأمريكية…", "Change the USA folder…"));
                Button pick = button(what, v -> pickTree(eu ? PICK_GAME_EU : PICK_GAME_US));
                pick.setTextSize(12);
            }
        });
    }

    /** A known edition at version 01.21 with its files. */
    private static boolean playable(Importer.Found f) {
        return f.problem == null && (GameInfo.USA.equals(f.title) || GameInfo.EUROPE.equals(f.title)) && "01.21".equals(f.version);
    }

    private void setupPage(GameInfo g) {
        GameLocator.Result w = g.where;
        String overall = g.overall();
        panel(() -> {
            TextView t = text(L.t("إعداد اللعبة", "Game setup"), 18, white);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            text(L.t("يعمل التطبيق بنسختك أنت من اللعبة (PS4) التي حصلت عليها بطريقة قانونية. لا يحتوي التطبيق على ملفات اللعبة ولا يُنزّلها، ولا يعدّل ملفاتك الأصلية ولا يحذفها.",
                     "The app runs your own copy of the game (PS4), obtained legally. It contains no game files and downloads none, and it never changes or deletes your original files."), 13, grey);
            status(L.t("الحالة العامة", "Overall"), overallText(overall), overallColor(overall));
            if (!g.ready()) text(g.problem, 13, overall.equals("unsupported") ? bad : warn);
            if (setupNote != null) text(setupNote, 13, setupNote.startsWith(L.t("لم يتم", "Not done")) ? bad : white);
            if (g.ready()) button(L.t("▶ إلى صفحة التشغيل", "▶ Go to Play"), v -> { setupOpen = false; setupNote = filesNote = null; build(); });
        });
        setupGame(g, w);
        editionFolders(g);
        setupFingerprint(g, w);
        setupBoot(g, w);
        setupExtras(g);
    }

    /** Step 1: the game folder. */
    private void setupGame(GameInfo g, GameLocator.Result w) {
        panel(() -> {
            text(L.t("١. ملفات اللعبة", "1. Game files"), 16, white);
            if (g.inPlace()) {
                status(L.t("يعمل من", "Runs from"), L.t("مجلده الأصلي: ", "its original folder: ") + g.reg.where, g.folderProblem.isEmpty() ? good : bad);
                text(L.t("يُقرأ المجلد في مكانه ولا يُنسخ ولا يُعدَّل (إذن قراءة فقط).", "The folder is read where it is, never copied or changed (read-only permission)."), 12, grey);
                if (!g.folderProblem.isEmpty()) {
                    text(g.folderProblem, 13, bad);
                    button(L.t("إصلاح: اختيار المجلد من جديد…", "Fix it: pick the folder again…"), v -> pickTree(PICK_GAME));
                }
            } else if (w.game != null) status(L.t("يعمل من", "Runs from"), L.t("نسخة داخل التطبيق: files/", "a copy inside the app: files/") + w.game.rel, good);
            if (w.game != null) {
                boolean known = g.usa() || GameInfo.EUROPE.equals(g.title);
                status(L.t("النسخة", "Edition"), (g.title.isEmpty() ? "?" : g.title) + " · " + GameInfo.regionArabic(g.title),
                       known ? good : bad);
                status(L.t("الإصدار", "Version"), g.version.isEmpty() ? "?" : g.version, "01.21".equals(g.version) ? good : bad);
                if (!"01.21".equals(g.version) && g.sfo)
                    text(L.t("يلزم الإصدار 01.21: ضع مجلد التحديث 1.21 بجانب اللعبة، ثم اختر المجلد الذي يضمهما.", "Version 01.21 is needed: put the folder of update 1.21 beside the game, then choose the folder that holds both."), 12, bad);
            } else if ("choose".equals(w.state)) {
                text(L.t("في مجلد التطبيق أكثر من نسخة. اختر النسخة التي تلعب بها (لكل نسخة حفظها):", "The app's folder holds more than one copy. Choose the one to play (each edition keeps its own saves):"), 13, warn);
            } else {
                text(L.t("لم يجد التطبيق لعبة بعد. اختر مجلد اللعبة (الذي فيه eboot.bin ومجلد sce_sys) أو أي مجلد فوقه: يبحث التطبيق داخله، واسم المجلد لا يهم.",
                         "No game found yet. Choose the game folder (the one with eboot.bin and the sce_sys folder) or any folder above it: the app looks inside, and the folder's name does not matter."), 13, grey);
            }
            Properties st = Mods.load(appState(this));
            List<GameLocator.Candidate> copies = g.inPlace() ? GameLocator.scan(getExternalFilesDir(null)) : w.found;
            if (copies.size() > 1 || (!copies.isEmpty() && GameFolder.registered(st))) {
                text(L.t("اختر ما تلعب به (لكل نسخة حفظها):", "Choose what to play (each edition keeps its own saves):"), 13, grey);
                if (GameFolder.registered(st) && !g.inPlace())
                    button("○ " + L.t("المجلد الأصلي: ", "Original folder: ") + st.getProperty("folder_where", "") + "  ·  " + st.getProperty("folder_title", "") + " " + st.getProperty("folder_version", ""),
                           v -> act(io(() -> { GameFolder.useFolder(this); setupNote = null; build(); })));
                if (g.inPlace()) text("● " + L.t("المجلد الأصلي: ", "Original folder: ") + g.reg.where, 13, good);
                for (GameLocator.Candidate c : copies) {
                    boolean on = !g.inPlace() && w.game != null && w.game.rel.equals(c.rel);
                    button((on ? "● " : "○ ") + L.t("نسخة داخل التطبيق: files/", "Copy inside the app: files/") + c.rel + "  ·  " + (c.title.isEmpty() ? "?" : c.title) + " " + c.version,
                           v -> act(io(() -> { GameFolder.useInternal(this, c.rel); setupNote = null; build(); })));
                }
            }
            boolean busy = Importer.running != null && !Importer.running.finished;
            Button pick = button(w.game == null ? L.t("إضافة اللعبة: اختيار مجلدها…", "Add Game: choose its folder…") : L.t("اختيار مجلد لعبة آخر…", "Choose another game folder…"), v -> pickTree(PICK_GAME));
            pick.setEnabled(!busy);
            if (w.game == null)
                text(L.t("تعمل اللعبة من المجلد الذي تختاره دون نسخها، ويبقى المجلد كما هو. لا يمكن اختيار Android/data بمنتقي النظام: ضع اللعبة في مجلد عادي مثل Download أو Games.",
                         "The game runs from the folder you choose without copying it, and the folder stays as it is. Android's picker cannot choose Android/data: keep the game in an ordinary folder such as Download or Games."), 12, grey);
            importState(w);
        });
    }

    /** The copy in progress, the last picked folder's games, or a copy that stopped earlier. */
    private void importState(GameLocator.Result w) {
        Importer.Progress p = Importer.running;
        if (p != null && !p.finished) {
            TextView line = text("", 13, white), file = text("", 11, grey);
            file.setTextDirection(View.TEXT_DIRECTION_LTR);
            android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(1000);
            page.addView(bar);
            button(L.t("إيقاف (يمكن المتابعة لاحقًا)", "Stop (can continue later)"), v -> p.cancel.set(true));
            if (copyTick != null) ui.removeCallbacks(copyTick); // one timer, for the page on screen
            Runnable tick = new Runnable() { public void run() {
                if (p.finished) { build(); return; }
                int per = p.total > 0 ? (int) (p.done * 1000 / p.total) : 0;
                line.setText(L.t("جارٍ النسخ: ", "Copying: ") + (per / 10) + "% · " + gb(p.done) + " / " + gb(p.total) + " · " + p.files + "/" + p.filesTotal);
                file.setText(p.file);
                bar.setProgress(per);
                ui.postDelayed(this, 500);
            } };
            copyTick = tick;
            tick.run();
            return;
        }
        if (p != null && p.error != null) text(L.t("لم يكتمل النسخ: ", "The copy did not finish: ") + p.error, 13, bad);
        else if (p != null && p.result != null) text(p.result, 13, good);
        Properties a = Mods.load(appState(this));
        String destName = a.getProperty("import_dest", "");
        File dest = destName.isEmpty() ? null : new File(getExternalFilesDir(null), destName);
        Importer.Inspection in = inspected;
        if (dest != null && new File(dest, ".ctrnf-importing").exists() && in == null) { // stopped earlier, perhaps before the app closed
            text(L.t("نسخ سابق لم يكتمل في files/", "An earlier copy did not finish in files/") + destName + ".", 13, warn);
            button(L.t("متابعة النسخ", "Continue the copy"), v -> {
                Importer.Found f = new Importer.Found();
                f.id = a.getProperty("import_game_id", "");
                f.title = a.getProperty("import_title", "");
                f.version = a.getProperty("import_version", "");
                startCopy(android.net.Uri.parse(a.getProperty("import_uri", "")), f, dest);
            });
            text(L.t("إذا لم يعد المجلد الأصلي متاحًا، اختر مجلد اللعبة من جديد: يُكمَل النسخ ولا يُعاد ما نُسخ.", "If the original folder is no longer there, choose the game folder again: the copy goes on without copying again what is done."), 12, grey);
        }
        if (in == null) return;
        for (Importer.Found f : in.games) {
            boolean known = GameInfo.USA.equals(f.title) || GameInfo.EUROPE.equals(f.title), v121 = "01.21".equals(f.version);
            String where = f.path.isEmpty() ? L.t("المجلد المختار نفسه", "the chosen folder itself") : f.path;
            status(L.t("وُجد", "Found"), where + " · " + (f.title.isEmpty() ? "?" : f.title) + " " + f.version + " · " + GameInfo.regionArabic(f.title),
                   f.problem != null || !known || !v121 ? bad : good);
            if (f.problem != null) { text(L.t("ناقص: ", "Missing: ") + f.problem, 12, bad); continue; }
            if (!known) { text(L.t("ليست CTR Nitro-Fueled بنسختيها المعروفتين (CUSA13795 الأمريكية، CUSA14876 الأوروبية).", "Not one of the known CTR Nitro-Fueled editions (CUSA13795 USA, CUSA14876 Europe)."), 12, bad); continue; }
            if (!v121) { text(L.t("الإصدار ", "Version ") + f.version + L.t(" غير مدعوم: يلزم 01.21. ضع مجلد التحديث 1.21 بجانبه، ثم اختر المجلد الذي يضمهما.", " is not supported: 01.21 is needed. Put the folder of update 1.21 beside it, then choose the folder that holds both."), 12, bad); continue; }
            if (f.joined) text(L.t("اللعبة الأساسية وتحديثها 1.21، يقرؤهما التطبيق معًا من مجلديهما.", "The base game and its update 1.21, read together from their two folders."), 12, grey);
            if (GameLayers.small(f)) text(L.t("حجم هذا المجلد: ", "Size of this folder: ") + gb(f.size) + L.t(". اللعبة كاملة نحو 22 GB: إن كان هذا هو التحديث وحده، فضع مجلد اللعبة الأساسية بجانبه واختر المجلد الذي يضمهما.", ". The whole game is about 22 GB: if this is the update alone, put the base game's folder beside it and choose the folder that holds both."), 12, warn);
            GameLocator.Candidate same = null;
            for (GameLocator.Candidate c : w.found) if (c.title.equals(f.title) && !c.rel.equals(GameFolder.SOURCE)) same = c; // not the played folder itself (GameInfo.locate lists it as "folder")
            File target = new File(getExternalFilesDir(null), "game-" + f.title);
            GameFolder.Reg cur = GameFolder.get(this);
            boolean inUse = cur != null && cur.tree.equals(in.tree) && cur.doc.equals(f.id);
            if (inUse) text(L.t("هذه هي اللعبة المستعملة، من مجلدها الأصلي.", "This is the game in use, from its original folder."), 12, good);
            else button(L.t("استعمال هذه اللعبة من مجلدها (دون نسخ)", "Use this game from its folder (no copy)"), v -> act(io(() -> {
                GameFolder.register(this, in.tree, f); GameFolder.forget(); setupNote = null; build(); })));
            if (same != null && !new File(target, ".ctrnf-importing").exists()) {
                text(L.t("وفي التطبيق نسخة داخلية منها أيضًا: files/", "The app also holds an internal copy of it: files/") + same.rel, 12, grey);
                continue;
            }
            long free = getExternalFilesDir(null).getUsableSpace();
            Button cp = button(L.t("اختياري: نسخها إلى داخل التطبيق…", "Optional: copy it into the app…"), v -> confirm(L.t("نسخ اللعبة (اختياري)", "Copy the game (optional)"),
                L.t("لا حاجة إلى النسخ عادة: اللعبة تعمل من مجلدها. النسخة الداخلية تشغل نحو 23 GB إضافية في files/", "A copy is not normally needed: the game runs from its folder. An internal copy takes about 23 GB more, in files/") + target.getName()
                + L.t("، وتفيد فقط إذا كان المجلد الأصلي على بطاقة بطيئة أو ستحذفه. المجلد الأصلي يُقرأ فقط ولا يتغير. المساحة المتاحة: ", "; it only helps if the original folder is on a slow card or you will delete it. The original folder is only read and does not change. Free space: ") + gb(free)
                + L.t(". قد يستغرق 10 إلى 30 دقيقة؛ يمكن إيقافه ومتابعته حتى بعد إغلاق التطبيق.", ". It may take 10 to 30 minutes; it can be stopped and continued, even after the app is closed."),
                () -> startCopy(in.tree, f, target)));
            cp.setTextSize(12);
        }
    }

    private void startCopy(android.net.Uri tree, Importer.Found f, File dest) {
        if (Game.current != null && Game.current.running()) { setupNote = L.t("لم يتم: أغلق اللعبة أولًا", "Not done: close the game first"); build(); return; }
        Properties a = Mods.load(appState(this));
        a.setProperty("import_uri", tree.toString());
        a.setProperty("import_game_id", f.id);
        a.setProperty("import_title", f.title);
        a.setProperty("import_version", f.version);
        a.setProperty("import_dest", dest.getName());
        try { Mods.store(appState(this), a); } catch (Exception e) { setupNote = e.getMessage(); }
        Importer.Progress p = new Importer.Progress();
        Importer.running = p;
        setupNote = null;
        android.content.Context ctx = getApplicationContext();
        new Thread(() -> {
            Importer.copy(ctx, tree, f, dest, p);
            if (p.error == null && new File(dest, ".ctrnf-import").isFile()) try { // the new copy is the one in use
                GameFolder.useInternal(ctx, dest.getName());
            } catch (Exception ignored) { }
            runOnUiThread(() -> { inspected = null; build(); });
        }, "import").start();
        build();
    }

    /** Reading the game folder in place, measured on this phone, and the internal copy of the same edition (when
     *  there is one) with the same files, the same offsets and the same order: listing, opening small files, files
     *  open at once, random 4 KB reads (latency) and a sequential read of the largest file. The two places are
     *  different files, so one never warms the other's cache, and each run reads new random offsets (the same for
     *  both). Android gives apps no way to empty the file cache: the first run after a restart reads storage only;
     *  later runs may be helped by memory (the report says which run it is). Read only; nothing is written. */
    private void speedTest() {
        setupNote = L.t("جارٍ القياس… (دقيقة أو دقيقتان)", "Measuring… (one or two minutes)");
        build();
        android.content.Context ctx = getApplicationContext();
        new Thread(() -> {
            StringBuilder out = new StringBuilder();
            try {
                GameFolder.Reg r = GameFolder.get(ctx);
                out.append(android.os.Build.MODEL).append(", Android ").append(android.os.Build.VERSION.RELEASE).append(", ")
                   .append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(new java.util.Date())).append('\n');
                long t0 = android.os.SystemClock.elapsedRealtime();
                List<GameFolder.Item> items = GameFolder.index(ctx, r);
                long listMs = android.os.SystemClock.elapsedRealtime() - t0;
                List<GameFolder.Item> small = new ArrayList<>();
                GameFolder.Item big = null;
                for (GameFolder.Item i : items) if (!i.dir) { if (i.size > 0 && i.size < (1 << 20) && small.size() < 200) small.add(i); if (big == null || i.size > big.size) big = i; }
                android.content.ContentResolver res = ctx.getContentResolver();
                File internal = null;
                for (GameLocator.Candidate c : GameLocator.scan(getExternalFilesDir(null))) if (c.title.equals(r.title)) internal = c.dir;
                long seed = System.nanoTime();
                int run = ++speedRuns;
                out.append(run == 1 && android.os.SystemClock.elapsedRealtime() < 15 * 60000L
                    ? L.t("أول قياس بعد تشغيل الهاتف: أرقام التخزين نفسه\n", "First run since the phone started: figures of the storage itself\n")
                    : L.t("ليس أول قياس بعد تشغيل الهاتف: قد تساعد الذاكرة المؤقتة (للأرقام الباردة: أعد تشغيل الهاتف ثم قِس قبل اللعب)\n",
                          "Not the first run since the phone started: the memory cache may help (for cold figures: restart the phone, then measure before playing)\n"));
                SpeedResult own = null;
                if (internal != null) { // first, so the folder is not favoured by anything left in memory
                    final File base = internal;
                    t0 = android.os.SystemClock.elapsedRealtime();
                    long n;
                    try (java.util.stream.Stream<java.nio.file.Path> w = Files.walk(base.toPath())) { n = w.count() - 1; }
                    own = measure(seed, small, big, i -> android.os.ParcelFileDescriptor.open(new File(base, i.rel), android.os.ParcelFileDescriptor.MODE_READ_ONLY));
                    own.listMs = android.os.SystemClock.elapsedRealtime() - t0 - own.totalMs; own.entries = n;
                }
                SpeedResult saf = measure(seed, small, big, i -> res.openFileDescriptor(android.provider.DocumentsContract.buildDocumentUriUsingTree(r.tree, i.doc), "r"));
                saf.listMs = listMs; saf.entries = items.size();
                out.append(L.t("المجلد الأصلي (عبر التطبيق): ", "Original folder (through the app): ")).append(saf.text()).append('\n');
                if (own != null) out.append(L.t("النسخة الداخلية: ", "Internal copy: ")).append(own.text()).append('\n');
                else out.append(L.t("(لا نسخة داخلية من هذه النسخة للمقارنة)", "(no internal copy of this edition to compare with)")).append('\n');
                File d = new File(Mods.settingsDir(ctx).getParentFile(), "diagnostics");
                d.mkdirs();
                Files.write(new File(d, "storage-speed.txt").toPath(), out.toString().getBytes(StandardCharsets.UTF_8),
                            java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            } catch (Exception e) { out.append(L.t("لم يتم: ", "Not done: ")).append(e); }
            final String n = out.toString().trim();
            runOnUiThread(() -> { setupNote = n; build(); });
        }, "speed-test").start();
    }
    interface Opener { android.os.ParcelFileDescriptor open(GameFolder.Item i) throws Exception; }
    static final class SpeedResult {
        long entries, listMs, totalMs; int opened, atOnce; double openMean, openP50, openMax, randMean, randP50, randP99, seqMbS; long seqBytes;
        String text() {
            return String.format(java.util.Locale.ROOT,
                L.t("سرد %d عنصر في %d ms · فتح %d ملف: المتوسط %.2f، الوسيط %.2f، الأبطأ %.2f ms · %d مفتوحة معًا · قراءات عشوائية 4 KB: المتوسط %.2f، الوسيط %.2f، 99%% %.2f ms · متتابعة %.0f MB: %.0f MB/s",
                    "listing %d entries %d ms · open %d files: mean %.2f, median %.2f, slowest %.2f ms · %d open at once · random 4 KB reads: mean %.2f, median %.2f, 99%% %.2f ms · sequential %.0f MB: %.0f MB/s"),
                entries, listMs, opened, openMean, openP50, openMax, atOnce, randMean, randP50, randP99, seqBytes / 1048576.0, seqMbS);
        }
    }
    private static double pct(long[] ns, int n, double p) {
        if (n == 0) return 0;
        long[] c = java.util.Arrays.copyOf(ns, n);
        java.util.Arrays.sort(c);
        return c[Math.min(n - 1, (int) Math.floor(p * (n - 1)))] / 1e6;
    }
    private static int speedRuns;
    private static SpeedResult measure(long seed, List<GameFolder.Item> small, GameFolder.Item big, Opener o) throws Exception {
        SpeedResult r = new SpeedResult();
        long start = System.nanoTime();
        long[] t = new long[Math.max(1, small.size())];
        long sum = 0;
        for (GameFolder.Item i : small) {
            long t0 = System.nanoTime();
            try (android.os.ParcelFileDescriptor p = o.open(i)) { t[r.opened] = System.nanoTime() - t0; sum += t[r.opened]; ++r.opened; }
        }
        r.openMean = r.opened > 0 ? sum / 1e6 / r.opened : 0; r.openP50 = pct(t, r.opened, 0.5); r.openMax = pct(t, r.opened, 1);
        List<android.os.ParcelFileDescriptor> held = new ArrayList<>(); // files open at the same time, as the game keeps its archives
        try { for (GameFolder.Item i : small) { if (held.size() >= 64) break; held.add(o.open(i)); } }
        finally { r.atOnce = held.size(); for (android.os.ParcelFileDescriptor p : held) try { p.close(); } catch (Exception ignored) { } }
        if (big != null) try (android.os.ParcelFileDescriptor p = o.open(big); java.io.FileInputStream in = new java.io.FileInputStream(p.getFileDescriptor())) {
            java.nio.channels.FileChannel ch = in.getChannel();
            java.nio.ByteBuffer b4 = java.nio.ByteBuffer.allocateDirect(4096), b1 = java.nio.ByteBuffer.allocateDirect(1 << 20);
            java.util.Random rnd = new java.util.Random(seed); // the same offsets for both places
            long[] rt = new long[2000];
            for (int k = 0; k < rt.length; ++k) {
                long at = ((rnd.nextLong() & Long.MAX_VALUE) % Math.max(1, big.size - 4096)) & ~4095L;
                long t0 = System.nanoTime(); b4.clear(); ch.read(b4, at); rt[k] = System.nanoTime() - t0;
            }
            long rs = 0; for (long v : rt) rs += v;
            r.randMean = rs / 1e6 / rt.length; r.randP50 = pct(rt, rt.length, 0.5); r.randP99 = pct(rt, rt.length, 0.99);
            r.seqBytes = Math.min(big.size, 512L << 20);
            long t0 = System.nanoTime();
            for (long at = 0; at < r.seqBytes; at += 1 << 20) { b1.clear(); if (ch.read(b1, at) <= 0) break; }
            r.seqMbS = r.seqBytes / 1048576.0 / ((System.nanoTime() - t0) / 1e9);
        }
        r.totalMs = (System.nanoTime() - start) / 1000000;
        return r;
    }

    /** Step 2: the executable's fingerprint, worked out once (about a second) and kept with its size and time. */
    private void setupFingerprint(GameInfo g, GameLocator.Result w) {
        panel(() -> {
            text(L.t("٢. بصمة ملف التشغيل", "2. Executable fingerprint"), 16, white);
            if (w.game == null) { text(L.t("بعد إضافة اللعبة.", "After the game is added."), 12, grey); return; }
            String sha = g.inPlace() ? g.reg.sha : GameInfo.cachedSha(this, new File(w.game.dir, "eboot.bin"));
            if (g.inPlace() && !g.folderProblem.isEmpty()) { text(L.t("بعد إصلاح الوصول إلى المجلد.", "After access to the folder is fixed."), 12, grey); return; }
            if (sha.isEmpty()) {
                status(L.t("البصمة", "Fingerprint"), L.t("جارٍ الحساب…", "Computing…"), grey);
                if (!hashing) {
                    hashing = true;
                    android.content.Context ctx = getApplicationContext();
                    new Thread(() -> {
                        try { Mods.gameSha(ctx); } catch (Exception ignored) { }
                        hashing = false;
                        runOnUiThread(this::build);
                    }, "eboot-sha").start();
                }
                return;
            }
            boolean us = sha.equals(GameInfo.USA_121_SHA), eu = sha.equals(GameInfo.EU_121_SHA);
            status(L.t("البصمة", "Fingerprint"), us ? L.t("الأمريكية 1.21 (مختبرة)", "USA 1.21 (tested)") : eu ? L.t("الأوروبية 1.21 (مختبرة)", "Europe 1.21 (tested)")
                   : L.t("غير معروفة: ليست من ملفات 1.21 المختبرة", "Unknown: not a tested 1.21 executable"), us || eu ? good : warn);
            mono(sha);
        });
    }

    /** Step 3: the boot files, and the button that makes them with the files of step 4. */
    private void setupBoot(GameInfo g, GameLocator.Result w) {
        panel(() -> {
            text(L.t("٣. ملفات الإقلاع", "3. Boot files"), 16, white);
            if (w.game == null) { text(L.t("بعد إضافة اللعبة.", "After the game is added."), 12, grey); return; }
            for (Map.Entry<String, Boolean> b : g.boot.entrySet()) status(b.getKey(), b.getValue() ? L.t("موجود", "Present") : L.t("ناقص", "Missing"), b.getValue() ? good : bad);
            String s = w.bootState;
            status(L.t("التحقق", "Check"), s.equals("ok") ? L.t("صُنعت من ملف تشغيل هذه اللعبة", "Made from this game's executable")
                   : s.equals("unchecked") ? L.t("يُتحقق منها بعد حساب البصمة", "Checked once the fingerprint is computed")
                   : s.equals("unverified") ? L.t("لا سجل معها (نُسخت يدويًا): تُستعمل كما هي", "No record with them (copied by hand): used as they are")
                   : s.equals("other") ? L.t("صُنعت لنسخة أخرى: لا تُستعمل", "Made for another copy: not used") : L.t("غير موجودة", "Not there"),
                   s.equals("ok") ? good : s.equals("other") || s.equals("missing") ? bad : warn);
            if (w.boot != null) status(L.t("المجلد", "Folder"), "files/" + w.boot.getName(), grey);
            String sha = g.inPlace() ? g.reg.sha : GameInfo.cachedSha(this, new File(w.game.dir, "eboot.bin"));
            if (g.unsupported() || !g.folderProblem.isEmpty()) return; // steps 1 and 2 say what is wrong
            if (filesNote != null && g.title.equals(filesNoteFor)) // the outcome, where the button is
                text(filesNote, 14, filesNote.startsWith(L.t("لم يتم", "Not done")) ? bad : good);
            if (!GamePrep.needed(Mods.root(this), g.title, sha, s)) {
                details("prepare", () -> {
                    text(L.t("كل ملفات اللعبة جاهزة. يمكنك صنعها من جديد إن شككت في تلفها: إن جاءت مطابقة لم يتغير شيء، وإلا حُفظت القديمة جانبًا.",
                             "All the game files are ready. You can make them again if you think they are damaged: if they come out identical nothing changes, otherwise the old ones are kept aside."), 12, grey);
                    prepareButton(g, L.t("اصنع الملفات من جديد", "Make the files again"), true);
                });
                return;
            }
            text(L.t("يصنع التطبيق على الهاتف ما ينقص من ملفات الإقلاع وملفات الدقة ومود «فتح كل شيء» (يبقى متوقفًا). يقرأ نسختك فقط ولا يغيّرها، ولا يحتاج إنترنت ولا حاسبًا.",
                     "The app makes what is missing on the phone: the boot files, the resolution files and the Unlock Everything mod (left off). It only reads your copy and never changes it, and needs no internet or computer."), 13, white);
            prepareButton(g, L.t("جهّز ملفات اللعبة", "Prepare game files"), false);
            if (g.bootReady() && !s.equals("other")) return;
            text(L.t("أو استورد ملفات إقلاع صنعها OCTR Nitro-Fueled على الحاسب من نفس نسختك.", "Or import boot files OCTR Nitro-Fueled made on a computer from this same copy."), 12, grey);
            button(L.t("استيراد ملفات الإقلاع من مجلد…", "Import boot files from a folder…"), v -> pickTree(PICK_BOOT));
        });
    }

    private static volatile boolean makingFiles;
    private static String filesNote, filesNoteFor; // how "Prepare game files" ended, and for which edition
    /** The one button that makes the game's files on the phone (GamePrep): on a thread, a few seconds. */
    private void prepareButton(GameInfo g, String label, boolean again) {
        if (makingFiles) { text(L.t("جارٍ تجهيز ملفات اللعبة…", "Preparing the game files…"), 14, warn); return; }
        button(label, v -> {
            if (makingFiles) return;
            filesNoteFor = g.title;
            if (Game.current != null && Game.current.running()) { filesNote = L.t("لم يتم: أغلق اللعبة أولًا", "Not done: close the game first"); build(); return; }
            makingFiles = true;
            filesNote = null;
            build();
            android.content.Context ctx = getApplicationContext();
            String by = "CTR port " + versionName() + " for Android (after OCTR Nitro-Fueled's tools)";
            new Thread(() -> {
                String note;
                try { note = GamePrep.message(GamePrep.run(ctx, g.title, by, again)); }
                catch (Exception | OutOfMemoryError e) { note = L.t("لم يتم: ", "Not done: ") + GamePrep.message(e); }
                final String n = note;
                runOnUiThread(() -> { makingFiles = false; GameFolder.forget(); filesNote = n; build(); });
            }, "prepare-files").start();
        });
    }

    /** Steps 4 to 6: optional graphics files, the GPU driver, the shader cache. */
    private void setupExtras(GameInfo g) {
        panel(() -> {
            text(L.t("٤. ملفات الدقة والمودات (اختيارية)", "4. Resolution and mod files (optional)"), 16, white);
            boolean known = g.usa() || GameInfo.EUROPE.equals(g.title);
            String why = Mods.resolutionProblem(this, "720");
            status(L.t("الحالة", "State"), why == null ? L.t("جاهزة (180p إلى 2160p)", "Ready (180p to 2160p)") : why, why == null ? good : grey);
            if (why != null && known) text(L.t("من دونها تعمل اللعبة بدقة 1080p. يصنعها زر «جهّز ملفات اللعبة» في الخطوة ٣.", "Without them the game runs at 1080p. \"Prepare game files\" in step 3 makes them."), 12, grey);
            text(L.t("٥. تعريف الرسوم", "5. GPU driver"), 16, white);
            String active = Drivers.active(this);
            status(L.t("المستعمل", "In use"), driverShown(active), Drivers.fine(this, active) ? good : warn);
            text(L.t("٦. ذاكرة الـ Shaders", "6. Shader cache"), 16, white);
            File user = new File(getFilesDir(), "user");
            long mine = g.title.isEmpty() ? 0 : Saves.size(new File(user, "cache/" + g.title));
            status(L.t("لهذه النسخة", "For this edition"), mine > 0 ? gb(mine) : L.t("لم تُبنَ بعد", "Not built yet"), mine > 0 ? good : grey);
            text(L.t("هذه ذاكرة Vulkan للـ Shaders وتُصنع على الهاتف تلقائيًا. تختلف عن ملفات الإقلاع (الخطوة ٣) وعن ذاكرة FEX JIT على القرص (متوقفة افتراضيًا ولا تحتاج شيئًا).",
                     "This is the Vulkan shader cache, made on the phone by itself. It is not the boot files (step 3), nor FEX's JIT disk cache (off by default, nothing to do)."), 12, grey);
            text(L.t("تُبنى أثناء اللعب وتُحفظ لكل نسخة: في أول السباقات قد تتوقف الصورة لحظة عند أول ظهور مؤثر جديد، ثم يقل ذلك. يُعاد بناؤها تلقائيًا إذا تغيّر تنسيقها في تحديث للتطبيق. احذفها (الإعدادات) فقط إذا ظهرت رسوم خاطئة بعد تغيير التعريف.",
                     "It is built while you play and kept per edition: in the first races the picture may pause briefly when a new effect first appears, then less. It is rebuilt by itself if an app update changes its format. Delete it (Settings) only if graphics look wrong after a driver change."), 12, grey);
        });
    }

    // ================================ Settings ================================
    /** Whether a picture is behind the main menu: the player's own, or the bundled one (MenuPicture.load). */
    private String appName() { return OnlineStart.edition(this) ? "CTR port RyuNET" : "CTR port"; }
    private boolean pictured() { return MenuPicture.hasCustom(this) || getResources().getIdentifier("menu_default_bg", "drawable", getPackageName()) != 0; }
    /** The menu picture (bundled default, or the player's own override). */
    private void menuPicture() {
        boolean own = MenuPicture.hasCustom(this);
        panel(() -> {
            head(L.t("صورة القائمة", "Menu picture"));
            text(L.t("اختر صورة من هاتفك خلفيةً للقائمة الرئيسية. تبقى على هاتفك فقط.", "Pick a picture of your own for the main menu. It stays on your phone."), 13, grey);
            button("🖼 " + L.t("اختيار صورة…", "Choose a picture…"), v -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
                act(() -> startActivityForResult(i, PICK_PICTURE));
            });
            if (!own) return;
            text(L.t("الجزء الظاهر من الصورة", "Part of the picture that is shown"), 13, grey);
            Properties a = Mods.load(appState(this));
            SeekBar at = new SeekBar(this);
            at.setMax(20); // steps of 5 %, so that a controller can move it too
            at.setProgress(MenuPicture.at(a.getProperty(MenuPicture.AT)) / 5);
            at.setContentDescription(L.t("الجزء الظاهر من الصورة", "Part of the picture that is shown"));
            at.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); // left is the picture's left
            at.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                    if (user) io(() -> { Properties p = Mods.load(appState(Launcher.this)); p.setProperty(MenuPicture.AT, String.valueOf(v * 5)); Mods.store(appState(Launcher.this), p); }).run();
                }
                @Override public void onStartTrackingTouch(SeekBar s) { }
                @Override public void onStopTrackingTouch(SeekBar s) { }
            });
            page.addView(at, new LinearLayout.LayoutParams(-1, dp(44)));
            if (own) button(L.t("العودة إلى صورة التطبيق", "Back to the app's picture"), v -> { MenuPicture.file(this).delete(); TrackView.forget(); build(); });
        });
    }
    private void pictureChosen(android.net.Uri from) {
        new Thread(() -> {
            String wrong = null;
            try { MenuPicture.set(this, from); } catch (Exception | OutOfMemoryError e) { wrong = String.valueOf(e.getMessage()); }
            String m = wrong == null ? L.t("تم. تظهر الصورة في القائمة الرئيسية.", "Done. The picture is on the main menu.") : L.t("تعذّر استعمال الصورة: ", "The picture could not be used: ") + wrong;
            runOnUiThread(() -> { TrackView.forget(); android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_LONG).show(); build(); });
        }, "picture").start();
    }
    private void settings(GameInfo g) {
        panel(() -> {
            head(L.t("اللغة", "Language"));
            button("🌐 " + L.t("اللغة: ", "Language: ") + L.current().nativeName, v -> chooseLanguage());
            gameLanguage(g);
        });
        panel(() -> {
            toggleRow("🔊 " + L.t("أصوات القائمة", "Menu sounds"), sound.on, true, to -> io(() -> {
                Properties a = Mods.load(appState(this));
                a.setProperty(MenuSound.KEY, to ? "1" : "0");
                Mods.store(appState(this), a);
                sound.on = to;
                sound.play(MenuSound.CHOOSE);
            }).run());
            button("💾 " + L.t("الحفظ", "Saves"), v -> { savesTab = "saves"; turnTo("saves"); });
        });
        menuPicture();
        updates();
        File crash = new File(getExternalFilesDir(null), "crash.txt");
        fold("logs", L.t("سجل التشغيل والتشخيص", "Run log and diagnostics"), crash.isFile() ? "game.log · crash.txt" : "game.log", crash.isFile() ? warn : grey, () -> {
            head(L.t("سجل التشغيل (game.log)", "Run log (game.log)"));
            mono(tail(new File(getExternalFilesDir(null), "game.log"), 60));
            File log = new File(getExternalFilesDir(null), "game.log"), old = new File(getExternalFilesDir(null), "game.log.old");
            status("game.log", log.isFile() ? Saves.human(log.length()) : L.t("لا يوجد", "None"), grey);
            status("game.log.old", old.isFile() ? Saves.human(old.length()) : L.t("لا يوجد", "None"), grey);
            button(L.t("نسخ آخر تشغيل (game.log)", "Copy last run (game.log)"), v -> copy("game.log", tail(log, 600)));
            button(L.t("نسخ التشغيل السابق (game.log.old)", "Copy previous run (game.log.old)"), v -> copy("game.log.old", tail(old, 600)));
            status("crash.txt", crash.isFile() ? Saves.human(crash.length()) + L.t(" (أعطال التطبيق)", " (app crashes)") : L.t("لا أعطال مسجلة", "No crashes recorded"), crash.isFile() ? warn : good);
            if (crash.isFile()) button(L.t("نسخ سجل الأعطال (crash.txt)", "Copy crash log (crash.txt)"), v -> copy("crash.txt", tail(crash, 300)));
            head(L.t("التشخيص", "Diagnostics"));
            mono(diagnostics(g, false));
            button(L.t("تصدير تقرير التشخيص", "Export diagnostics report"), v -> act(io(() -> {
                String report = diagnostics(g, true);
                File dir = new File(getExternalFilesDir(null), "diagnostics");
                dir.mkdirs();
                File out = new File(dir, "report-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".txt");
                Files.write(out.toPath(), report.getBytes(StandardCharsets.UTF_8));
                copy("diagnostics", report);
                text(L.t("حُفظ في Android/data/", "Saved to Android/data/") + getPackageName() + "/files/diagnostics/" + out.getName() + L.t(" ونُسخ إلى الحافظة.", " and copied to the clipboard."), 13, good);
            })));
            text(L.t("التقرير: الجهاز، والتعريف، والإعدادات، وحالة الملفات، وآخر 150 سطرًا من السجل. لا يحتوي اسمك ولا ملفات اللعبة ولا الحفظ.", "The report: device, driver, settings, file status and the last 150 log lines. It contains no name, no game files and no saves."), 12, grey);
        });
        fold("files", L.t("الملفات وذاكرة الـ Shaders", "Files and shader cache"), null, grey, () -> {
            head(L.t("التحقق من الملفات", "File check"));
            if (g.inPlace()) status(L.t("مجلد اللعبة", "Game folder"), g.folderProblem.isEmpty() ? L.t("يُقرأ في مكانه: ", "Read in place: ") + g.reg.where : g.folderProblem, g.folderProblem.isEmpty() ? good : bad);
            else status("game/eboot.bin", g.eboot ? Saves.human(g.ebootSize) : L.t("غير موجود", "Missing"), g.eboot ? good : bad);
            if (g.inPlace() && g.folderProblem.isEmpty()) {
                button(L.t("قياس سرعة القراءة من المجلد", "Measure reading speed from the folder"), v -> speedTest());
                if (setupNote != null && setupNote.contains("MB/s")) mono(setupNote);
            }
            status("param.sfo", g.sfo ? g.title + " " + g.version : L.t("غير موجود", "Missing"), g.sfo ? good : bad);
            for (Map.Entry<String, Boolean> b : g.boot.entrySet()) status("boot/" + b.getKey(), b.getValue() ? magic(new File(GameInfo.bootDir(this), b.getKey())) : L.t("ناقص", "Incomplete"), b.getValue() ? good : bad);
            Button sha = button(L.t("حساب بصمة eboot.bin (SHA-256) ومطابقتها مع المودات", "Compute eboot.bin's fingerprint (SHA-256) and match it against the mods"), null);
            sha.setOnClickListener(v -> {
                sha.setText(L.t("جارٍ الحساب…", "Computing…"));
                sha.setEnabled(false);
                new Thread(() -> {
                    String m;
                    try {
                        String s = Mods.gameSha(this);
                        String want = "";
                        try { want = new org.json.JSONObject(new String(Files.readAllBytes(new File(new File(getExternalFilesDir(null), Mods.graphicsFolder(GameInfo.read(this).title)), "graphics.json").toPath()), StandardCharsets.UTF_8)).optString("eboot_sha256"); }
                        catch (Exception ignored) { }
                        m = "SHA-256: " + s + "\n" + (want.isEmpty() ? L.t("لا توجد ملفات دقة لمقارنتها", "No resolution files to compare with") : want.equalsIgnoreCase(s) ? L.t("يطابق ملفات الدقة والمودات", "Matches the resolution files and mods") : L.t("لا يطابق ملفات الدقة (صُنعت لملف آخر)", "Does not match the resolution files (made for another file)"));
                    } catch (Exception e) { m = L.t("تعذر: ", "Failed: ") + e.getMessage(); }
                    final String msg = m;
                    runOnUiThread(() -> { sha.setText(msg); sha.setTextSize(12); });
                }).start();
            });
            head(L.t("ذاكرة الـ Shaders المؤقتة", "Shader cache"));
            File user = new File(getFilesDir(), "user");
            long size = Saves.size(new File(user, "shader")) + Saves.size(new File(user, "cache"));
            status(L.t("الحجم", "Size"), Saves.human(size), grey);
            text(L.t("تسرّع التحميل والسباقات بعد أول مرة. احذفها فقط إذا ظهرت رسوم خاطئة بعد تحديث تعريف؛ أول تشغيل بعدها أبطأ.", "Speeds up loading and races after the first time. Delete it only if wrong graphics appear after a driver update; the first start after that is slower."), 12, grey);
            boolean running = Game.current != null && Game.current.running();
            Button clear = button(L.t("حذف ذاكرة الـ Shaders", "Delete shader cache"), v -> confirm(L.t("حذف ذاكرة الـ Shaders", "Delete shader cache"), L.t("حذف ", "Delete ") + Saves.human(size) + L.t("؟ لا يمس الحفظ.", "? Saves are not touched."), () -> {
                Saves.deleteTree(new File(user, "shader"));
                Saves.deleteTree(new File(user, "cache"));
                build();
            }));
            clear.setEnabled(size > 0 && !running);
        });
        fold("defaults", L.t("استعادة الافتراضي", "Restore Defaults"), null, grey, this::defaults);
        panel(() -> {
            head("CTR Nitro-Fueled Android");
            text(L.t("مشروع مفتوح المصدر يشغّل نسختك من اللعبة على Android. لا يحتوي التطبيق أي ملف من اللعبة.", "An open-source project that runs your own copy of the game on Android. The app contains no game file."), 13, grey);
            text(L.t("الروابط", "Links"), 15, white);
            text(L.ltr(Updater.PAGE), 12, grey).setTextIsSelectable(true);
            text(L.ltr("https://github.com/" + Updater.REPO + "/issues") + "  " + L.t("(الملاحظات والأخطاء)", "(feedback and bugs)"), 12, grey).setTextIsSelectable(true);
        });
        fold("licences", L.t("التراخيص والمصدر", "Licences and source"), "GPL-2.0-or-later", grey, () -> {
            text(L.t("التطبيق ومكتباته مرخّصة بـ GPL-2.0 أو أحدث، مع مكونات MIT وBSD وApache مذكورة في الإشعارات. الشيفرة المصدرية الكاملة ", "The app and its libraries are licensed under GPL-2.0 or later, with MIT, BSD and Apache components listed in the notices. The complete corresponding ")
                 + L.t("المطابقة لكل إصدار مرفقة بإصداره في GitHub (ملف ‎-source.tar.xz). لا يحتوي التطبيق أي ملف من اللعبة.", "source of each version is attached to its GitHub release (the -source.tar.xz file). The app contains no game file."), 12, grey);
            button(L.t("إشعارات المكونات (THIRD_PARTY_NOTICES)", "Component notices (THIRD_PARTY_NOTICES)"), v -> showAsset("THIRD_PARTY_NOTICES.md"));
            button(L.t("نص رخصة GPL-2.0", "GPL-2.0 licence text"), v -> showAsset("GPL-2.0.txt"));
            button(L.t("المصدر والبناء", "Source and build (SOURCE)"), v -> showAsset("SOURCE.md"));
            button(L.t("نصوص تراخيص المكتبات المضمّنة", "Licence texts of bundled libraries"), v -> {
                StringBuilder all = new StringBuilder();
                try {
                    for (String n : getAssets().list("licenses/third-party")) {
                        all.append("==== ").append(n).append(" ====\n");
                        all.append(new String(readAll(getAssets().open("licenses/third-party/" + n)), StandardCharsets.UTF_8)).append("\n\n");
                    }
                } catch (Exception e) { all.append(e.getMessage()); }
                showText(L.t("نصوص تراخيص المكتبات المضمّنة", "Licence texts of bundled libraries"), all.toString());
            });
        });
    }

    // ================================ Controls: touch and gamepad ================================
    private void controlsPage() {
        int pads = Gamepad.connected().size();
        chips(new String[] {"touch", "gamepad"}, new String[] {"👆 " + L.t("أزرار اللمس", "Touch controls"), "🎮 " + L.t("يد التحكم", "Gamepad") + (pads > 0 ? " (" + pads + ")" : "")}, controlsTab, k -> controlsTab = k);
        if (onGamepad()) gamepadPage(); else { panel(this::tilt); panel(this::driving); panel(this::controls); }
    }
    private void gamepadPage() {
        List<InputDevice> pads = Gamepad.connected();
        panel(() -> {
            head(L.t("أذرع التحكم المتصلة", "Connected gamepads"));
            if (pads.isEmpty()) text(L.t("لا توجد يد تحكم متصلة. صِل يد تحكم Bluetooth أو USB (OTG) وستظهر هنا تلقائيًا.", "No gamepad connected. Connect a Bluetooth or USB (OTG) gamepad and it shows up here."), 14, grey);
            for (InputDevice d : pads) status(L.t("متصلة", "Connected"), Gamepad.describe(d), good);
            text(L.t("اللعبة تقرأ يد تحكم واحدة: أي يد متصلة تتحكم باللاعب الأول. أزرار اللمس تختفي عند استعمال اليد وتعود عند لمس الشاشة. ", "The game reads one gamepad: any connected gamepad controls player 1. Touch controls hide while the gamepad is used and come back when you touch the screen. ")
                 + L.t("زر Home/Mode في اليد يفتح قائمة الإيقاف.", "The gamepad's Home/Mode button opens the pause menu."), 13, grey);
            text(L.t("في التطبيق: الأسهم أو العصا اليسرى للتنقل، و✕ أو A للاختيار، و○ أو B للرجوع إلى اللعب، وL1 وR1 لتبديل الصفحات.",
                     "In the app: the D-pad or left stick moves, ✕ or A selects, ○ or B goes back to Play, L1 and R1 turn the pages."), 13, grey);
        });
        panel(() -> {
            head(L.t("اختبار الأزرار", "Button test"));
            text(L.t("اضغط أي زر أو حرّك العصا في يد التحكم:", "Press any button or move a stick on the gamepad:"), 13, grey);
            padView = mono("—");
            padView.setTextIsSelectable(false); // a controller would move a cursor in it
            padView.setFocusable(false);
        });
        Map<Integer, String> map = Gamepad.mapping(this);
        panel(() -> {
            head(L.t("تخصيص الأزرار", "Remap buttons"));
            text(remapping == null ? L.t("المس زرًا من أزرار PS4 أدناه، ثم اضغط زر يد التحكم الذي تريده له.", "Touch a PS4 button below, then press the gamepad button you want for it.") :
                 L.t("اضغط الآن زر يد التحكم لـ ", "Now press the gamepad button for ") + Gamepad.LABELS[java.util.Arrays.asList(Gamepad.BUTTONS).indexOf(remapping)] + L.t(" (أو المسه مرة أخرى للإلغاء)", " (or touch it again to cancel)"), 13,
                 remapping == null ? grey : accent);
            for (int i = 0; i < Gamepad.BUTTONS.length; ++i) {
                final String b = Gamepad.BUTTONS[i];
                StringBuilder keys = new StringBuilder();
                for (Map.Entry<Integer, String> e : map.entrySet())
                    if (e.getValue().equals(b)) keys.append(keys.length() == 0 ? "" : L.t("، ", ", ")).append(KeyEvent.keyCodeToString(e.getKey()).replace("KEYCODE_", ""));
                Button x = button(L.ltr(Gamepad.LABELS[i] + "   ←   " + (keys.length() == 0 ? L.t("(لا شيء)", "(none)") : keys)), v -> { remapping = b.equals(remapping) ? null : b; build(); });
                if (b.equals(remapping)) x.setBackground(round(accent, dp(10)));
            }
            text(L.t("العصوان والزنادان التناظريان يبقيان على محاورهما. الأسهم تعمل من الأزرار ومن الـ HAT.", "The analog sticks and triggers stay on their axes. The D-pad works from buttons and from the HAT."), 12, grey);
            button(L.t("استعادة الأزرار الافتراضية", "Restore default buttons"), v -> { Gamepad.reset(this); remapping = null; build(); });
        });
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (padTest != null && Gamepad.fromPad(e.getSource()) && e.getKeyCode() != KeyEvent.KEYCODE_BACK) {
            if (remapping != null && e.getAction() == KeyEvent.ACTION_UP) {
                final String b = remapping;
                remapping = null;
                act(io(() -> Gamepad.assign(this, e.getKeyCode(), b)));
                build();
                return true;
            }
            if (remapping == null) padTest.key(e, null);
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                String to = Gamepad.mapping(this).get(e.getKeyCode());
                lastKey = KeyEvent.keyCodeToString(e.getKeyCode()).replace("KEYCODE_", "") + " → " + (to == null ? L.t("(غير مخصص)", "(not mapped)") : to);
            }
            showPad(e.getDevice());
            // Opened by touch, the page only shows what is pressed. Reached by controller, the D-pad and ✕ also move and
            // press, or there would be no way out.
            int k = e.getKeyCode();
            if (remapping != null || !byPad || k != KeyEvent.KEYCODE_BUTTON_A && (k < KeyEvent.KEYCODE_DPAD_UP || k > KeyEvent.KEYCODE_DPAD_CENTER)) return true;
            return super.dispatchKeyEvent(PadFocus.translate(e));
        }
        if (!Gamepad.fromPad(e.getSource())) return super.dispatchKeyEvent(e);
        byPad = true;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_BUTTON_R1:
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                    turned = true;
                    turnTo(PAGES[PadFocus.page(index(current), PAGES.length, e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_R1, !wide() && L.direction() == View.LAYOUT_DIRECTION_RTL)]);
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_BACK: case KeyEvent.KEYCODE_BUTTON_MODE: // back to Play; never closes the app
                if (e.getAction() == KeyEvent.ACTION_UP) back(e.getKeyCode());
                return true;
            case KeyEvent.KEYCODE_BUTTON_A:
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) sound.play(MenuSound.CHOOSE);
                break;
        }
        return super.dispatchKeyEvent(PadFocus.translate(e));
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (padTest != null && padTest.motion(e)) { showPad(e.getDevice()); if (!byPad || remapping != null) return true; }
        return super.dispatchGenericMotionEvent(e);
    }
    private void showPad(InputDevice d) {
        if (padView == null) return;
        String w = padTest.words();
        padView.setText((d == null ? "" : d.getName() + "\n") + (w.isEmpty() ? L.t("(لا شيء مضغوط)", "(nothing pressed)") : w) + (lastKey == null ? "" : L.t("\nآخر زر: ", "\nLast button: ") + lastKey));
    }

    // ================================ Saves & Mods ================================
    private void savesAndMods(GameInfo g) {
        if (browsing()) { modBrowse(); return; }
        chips(new String[] {"saves", "mods", "dlc", "achievements"},
            new String[] {L.t("الحفظ", "Saves"), L.t("المودات", "Mods"), L.t("المحتوى الإضافي", "DLC"), L.t("الإنجازات", "Achievements")}, savesTab, k -> savesTab = k);
        switch (savesTab) {
            case "mods": modsPage(g); break;
            case "dlc": dlc(g); break;
            case "achievements": achievements(g); break;
            default: savesPage();
        }
    }
    private void modsPage(GameInfo g) {
        panel(() -> {
            status(L.t("لعبتك", "Your game"), GameInfo.regionArabic(g.title) + " " + g.version + " (" + (g.title.isEmpty() ? "?" : g.title) + ")", g.usa() ? good : warn);
            details("mods", () -> text(L.t("كل مود مربوط بنسخة اللعبة (الأمريكية أو الأوروبية) وإصدارها وبصمة SHA-256 لملف تشغيلك. مودات نسختك في المجلد ", "Each mod is tied to the game's edition (USA or European), its version and your executable's SHA-256. Your edition's mods are in the folder ")
                 + L.ltr(Mods.modsFolder(g.title)) + L.t("، ولكل نسخة اختياراتها. ", ", and each edition keeps its own choices. ")
                 + L.t("ويرفض التطبيق أي مود لا يطابق لعبتك ويذكر السبب. لا يغيّر أي مود ملفات اللعبة، والمود الذي يغيّر التقدم يستعمل حفظًا منفصلًا.", "The app refuses any mod that does not match your game and says why. No mod changes the game files, and a mod that changes progress uses a separate save."), 13, grey));
        });
        panel(this::mods);
    }

    // ================================ Saves ================================
    private void savesPage() {
        if (saveMessage != null) text(saveMessage, 14, saveMessage.startsWith(L.t("خطأ", "Error")) ? bad : good);
        boolean running = Game.current != null && Game.current.running();
        if (running) text(L.t("اللعبة تعمل الآن: الاستعادة متوقفة حتى تخرج منها.", "The game is running: restore is off until you leave it (Exit Game)."), 14, warn);
        for (Saves.Profile p : Saves.profiles(this, testProgress)) {
            List<Saves.Slot> slots = Saves.slots(p);
            panel(() -> {
                text(p.label, 17, white);
                if (slots.isEmpty()) text(L.t("لا يوجد حفظ بعد.", "No save yet."), 13, grey);
                SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
                for (Saves.Slot s : slots) {
                    status(GameInfo.regionArabic(s.title), s.title + " / " + s.name + " · " + Saves.human(s.size()) + " · " + f.format(new Date(s.time())), GameInfo.USA.equals(s.title) ? good : warn);
                    button(L.t("نسخة احتياطية الآن", "Back up now"), v -> saveWork(L.t("جارٍ النسخ الاحتياطي…", "Backing up…"), () -> L.t("حُفظت النسخة: ", "Backup saved: ") + Saves.backup(this, p, s).getName())).setEnabled(!backupWorking && !exporting);
                    List<Saves.Backup> bs = Saves.backups(this, p, s);
                    if (bs.isEmpty()) text(L.t("لا توجد نسخ احتياطية.", "No backups."), 12, grey);
                    for (int i = 0; i < Math.min(bs.size(), 6); ++i) {
                        Saves.Backup b = bs.get(i);
                        Button r = button(L.t("استعادة: ", "Restore: ") + L.ltr(Saves.when(b.name.substring(s.name.length() + 1))) + " (" + b.kind + ")", v -> confirm(L.t("استعادة الحفظ", "Restore save"),
                            L.t("وضع النسخة ", "Put backup ") + b.name + L.t(" مكان حفظ ", " in place of save ") + s.title + "/" + s.name + L.t("؟ يُحفظ الحالي أولًا نسخةً يدوية.", "? The current one is backed up first."),
                            () -> saveWork(L.t("جارٍ الاستعادة…", "Restoring…"), () -> {
                                if (Game.current != null && Game.current.running()) throw new java.io.IOException(L.t("اللعبة تعمل الآن: الاستعادة متوقفة حتى تخرج منها.", "The game is running: restore is off until you leave it (Exit Game)."));
                                return L.t("استُعيدت النسخة. الحفظ السابق في: ", "Restored. The previous save is in: ") + Saves.restore(this, p, s, b).getName();
                            })));
                        r.setEnabled(!running && !backupWorking && !exporting);
                    }
                    if (bs.size() > 6) text(L.t("و", "and ") + (bs.size() - 6) + L.t(" نسخ أقدم.", " older backups."), 12, grey);
                }
            });
        }
        editionBackups(running);
        fold("out", L.t("نسخة خارج الهاتف", "A copy off the phone"), null, grey, () -> {
            text(L.t("الحفظ ونسخه داخل مجلدات لا يقرؤها الكمبيوتر مباشرة. «تصدير الحفظ» ينسخ الحفظ الأساسي ونسخه التلقائية واليدوية وحفظ المودات إلى مجلد تختاره، ", "Saves and their backups are in folders a computer cannot read directly. \"Export saves\" copies the main save, its automatic and manual backups and the mods' saves to a folder you choose, ")
                 + L.t("داخل مجلد جديد CTRNF-saves-<التاريخ> مع SHA256SUMS.txt. لا يُغيَّر الحفظ ولا يُستبدل أي ملف. في المنتقي أنشئ مجلدًا جديدًا (مثل Download/CTRNF-saves) واختره: Android لا يسمح باختيار Download نفسه.", "inside a new folder CTRNF-saves-<date> with SHA256SUMS.txt. The saves are not changed and no file is replaced. In the picker, create a new folder (such as Download/CTRNF-saves) and choose it: Android does not allow choosing Download itself."), 13, grey);
            Button ex = button(L.t("تصدير الحفظ إلى مجلد…", "Export saves to a folder…"), v -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                try { startActivityForResult(i, EXPORT_SAVES); }
                catch (android.content.ActivityNotFoundException e) { saveMessage = L.t("خطأ: لا يوجد منتقي مجلدات في هذا الجهاز", "Error: this device has no folder picker"); build(); }
            });
            ex.setEnabled(!running && !exporting && !backupWorking);
        });
        panel(() -> details("saves", () -> {
            text(L.t("كل حفظ داخل مجلد رقم نسخته (CUSA13795 أمريكية، CUSA14876 أوروبية)، فلا يختلط حفظ النسختين، ولا تنسخ الاستعادة إلا داخل نفس النسخة ونفس الخانة. ", "Each save is in its edition's folder (CUSA13795 USA, CUSA14876 Europe), so the two editions' saves never mix, and restore copies only within the same edition and slot. ")
                 + L.t("قبل كل استعادة تُؤخذ نسخة يدوية مما هو موجود.", "Before each restore, a manual backup of what is there is made."), 13, grey);
        }));
    }

    // ---- Export Save / Import / Restore Save: one edition, any folder the user picks (SaveBackup, SaveExport) ----
    private static String backupTitle;                // the edition the last picker was opened for
    private static volatile boolean backupWorking;     // an export, check or restore is running
    private static int backupDone, backupTotal;        // progress of the running one

    /** The save these buttons act on: the main save, or the test folder in a test start (never both). */
    private Saves.Profile backupProfile() { return Saves.profiles(this, testProgress).get(0); }

    private void editionBackups(boolean running) {
        Saves.Profile p = backupProfile();
        panel(() -> {
            head(L.t("تصدير الحفظ واستعادته", "Export and restore a save"));
            if (testProgress != null) text(L.t("وضع الاختبار: الأزرار تعمل على مجلد الاختبار فقط.", "Test mode: these buttons act on the test folder only."), 12, warn);
            if (backupWorking) {
                android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                bar.setMax(Math.max(1, backupTotal));
                bar.setProgress(backupDone);
                page.addView(bar);
            }
            List<Saves.Slot> slots = Saves.slots(p);
            for (String t : GameFolder.EDITIONS) {
                boolean has = false;
                for (Saves.Slot s : slots) if (s.title.equals(t)) has = true;
                status(editionName(t) + " (" + t + ")", has ? L.t("يوجد حفظ", "has a save") : L.t("لا يوجد حفظ", "no save"), has ? good : grey);
                Button ex = button(L.t("تصدير الحفظ (", "Export Save (") + editionName(t) + ")…", v -> { backupTitle = t; pickBackupFolder(EXPORT_EDITION); });
                ex.setEnabled(has && !running && !backupWorking && !exporting);
                Button im = button(L.t("استيراد / استعادة الحفظ (", "Import / Restore Save (") + editionName(t) + ")…", v -> { backupTitle = t; pickBackupFolder(RESTORE_EDITION); });
                im.setEnabled(!running && !backupWorking && !exporting);
            }
            if (running) text(L.t("اللعبة تعمل: التصدير والاستعادة متوقفان حتى تخرج منها.", "The game is running: export and restore are off until you leave it (Exit Game)."), 12, warn);
            details("export", () -> text(L.t("يبقى حفظك داخل التطبيق ويُستعمل كالمعتاد. «تصدير الحفظ» ينسخ حفظ نسخة واحدة ونسخه الاحتياطية إلى مجلد تختاره في الهاتف، داخل مجلد جديد CTR-port-Save-Backup-<التاريخ> مع قائمة بصمات SHA-256. ",
                     "Your save stays inside the app and is used as usual. \"Export Save\" copies one edition's save and its backups to a folder you choose on the phone, inside a new folder CTR-port-Save-Backup-<date> with a list of SHA-256 fingerprints. ")
                 + L.t("«استيراد / استعادة الحفظ» يقرأ مجلد نسخة كهذا ويتحقق منه كاملًا، ويعرض تفاصيله ويطلب تأكيدك، ويحفظ حفظك الحالي نسخةً احتياطية قبل وضعه مكانه. نسخة الأمريكية لا تُستعاد في الأوروبية ولا العكس.",
                       "\"Import / Restore Save\" reads such a backup folder and checks all of it, shows its details and asks you, and backs up your current save before putting it in its place. A USA backup is never restored into the European edition, or the other way round."), 12, grey));
        });
    }

    /** A backup or a restore inside the app, on a thread; what it says at the end is shown at the top of the page. */
    private void saveWork(String now, java.util.concurrent.Callable<String> work) {
        if (backupWorking || exporting) return;
        backupWorking = true; backupDone = 0; backupTotal = 1;
        saveMessage = now;
        build();
        new Thread(() -> {
            String m;
            try { m = work.call(); } catch (Exception e) { m = L.t("خطأ: ", "Error: ") + e.getMessage(); }
            final String msg = m;
            ui.post(() -> { backupWorking = false; saveMessage = msg; build(); });
        }, "save-work").start();
    }

    private void pickBackupFolder(int code) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | (code == EXPORT_EDITION ? Intent.FLAG_GRANT_WRITE_URI_PERMISSION : 0));
        try { startActivityForResult(i, code); }
        catch (android.content.ActivityNotFoundException e) { saveMessage = L.t("خطأ: لا يوجد منتقي مجلدات في هذا الجهاز", "Error: this device has no folder picker"); build(); }
    }

    private void exportEdition(android.net.Uri tree) {
        String t = backupTitle;
        if (t == null || backupWorking) return;
        backupWorking = true; backupDone = 0; backupTotal = 1;
        saveMessage = L.t("جارٍ التصدير…", "Exporting…");
        build();
        Saves.Profile p = backupProfile();
        String version = versionName();
        new Thread(() -> {
            String m;
            try {
                Object[] r = SaveExport.exportEdition(this, tree, p, t, version, (done, total, name) -> runOnUiThread(() -> {
                    backupDone = done; backupTotal = total;
                    saveMessage = L.t("جارٍ التصدير ", "Exporting ") + done + " / " + total + ": " + name;
                    if (current.equals("saves")) build();
                }));
                SaveBackup.Manifest man = (SaveBackup.Manifest) r[1];
                long bytes = 0;
                for (SaveBackup.Item i : man.items) bytes += i.size;
                m = L.t("تم تصدير حفظ النسخة ", "Exported the ") + editionName(t) + L.t(": ", " save: ") + man.items.size() + L.t(" ملف (", " files (") + Saves.human(bytes)
                  + L.t(") إلى المجلد الجديد ", ") to the new folder ") + r[0] + L.t(". طابقت كل نسخة أصلها (SHA-256)، ولم يُغيَّر الحفظ.", ". Every copy matched its original (SHA-256); the save was not changed.");
            } catch (Exception e) {
                m = L.t("خطأ: توقف التصدير: ", "Error: the export stopped: ") + e.getMessage()
                  + L.t(". لم يُغيَّر الحفظ. المجلد الناقص (إن وُجد) بلا CTR-port-backup.txt فلن يُستعاد، ويمكن حذفه.", ". The save was not changed. A partial folder (if any) has no CTR-port-backup.txt, so it can never be restored; it can be deleted.");
            }
            final String msg = m;
            runOnUiThread(() -> { backupWorking = false; saveMessage = msg; build(); });
        }, "save-export").start();
    }

    private void restorePicked(android.net.Uri tree) {
        String t = backupTitle;
        if (t == null || backupWorking) return;
        backupWorking = true; backupDone = 0; backupTotal = 1;
        saveMessage = L.t("جارٍ فحص النسخة…", "Checking the backup…");
        build();
        new Thread(() -> {
            SaveBackup.Check k = SaveExport.checkBackup(this, tree, t);
            runOnUiThread(() -> {
                backupWorking = false; saveMessage = null;
                build();
                Launcher l = front(); // a window cannot open on a screen that is gone
                if (l != null) l.showBackup(t, k); else new Thread(() -> SaveBackup.deleteTree(SaveExport.staging(getApplicationContext()))).start();
            });
        }, "save-check").start();
    }

    /** The checked backup: refused with its reasons, or its details and a last question before anything changes. */
    private void showBackup(String t, SaveBackup.Check k) {
        SaveBackup.Manifest m = k.manifest;
        StringBuilder s = new StringBuilder();
        if (m != null) {
            s.append(L.t("التاريخ: ", "Date: ")).append(L.ltr(m.exported)).append('\n')
             .append(L.t("النسخة: ", "Edition: ")).append(GameInfo.regionArabic(m.title)).append(" (").append(m.title).append(")\n")
             .append(L.t("إصدار التطبيق: ", "App version: ")).append(m.appVersion.isEmpty() ? "?" : L.ltr(m.appVersion)).append('\n')
             .append(L.t("الملفات: ", "Files: ")).append(m.items.size()).append(L.t(" (منها للحفظ نفسه ", " (for the save itself: ")).append(m.saveFiles()).append(")\n");
        }
        if (!k.ok()) {
            s.append(L.t("الحالة: مرفوضة", "Status: refused")).append('\n');
            for (int i = 0; i < Math.min(8, k.problems.size()); ++i) s.append("• ").append(k.problems.get(i)).append('\n');
            if (k.problems.size() > 8) s.append("… ").append(k.problems.size() - 8).append('\n');
            s.append(L.t("لم يتغير شيء.", "Nothing was changed."));
            saveMessage = L.t("خطأ: النسخة مرفوضة: ", "Error: the backup was refused: ") + k.problems.get(0);
            new Popup(this).setTitle(L.t("لا يمكن استعادة هذه النسخة", "This backup cannot be restored")).setMessage(s.toString())
                .setPositiveButton(L.t("حسنًا", "OK"), null).show();
            build();
            return;
        }
        s.append(L.t("الحالة: سليمة (تطابقت كل البصمات)", "Status: valid (every fingerprint matched)")).append("\n\n")
         .append(L.t("سيحلّ هذا الحفظ محل حفظ النسخة ", "This save will replace the current ")).append(editionName(t))
         .append(L.t(" الحالي. يُحفظ الحالي أولًا نسخةً احتياطية يدوية تظهر في هذه الصفحة.", " save. The current one is first backed up as a manual backup, shown on this page."));
        new Popup(this).setTitle(L.t("استعادة الحفظ؟", "Restore this save?")).setMessage(s.toString())
            .setNegativeButton(L.t("إلغاء", "Cancel"), (d, w) -> SaveBackup.deleteTree(SaveExport.staging(this)))
            .setPositiveButton(L.t("استعادة", "Restore"), (d, w) -> restoreNow(t, m)).show();
    }

    private void restoreNow(String t, SaveBackup.Manifest m) {
        if (backupWorking) return;
        backupWorking = true;
        saveMessage = L.t("جارٍ الاستعادة…", "Restoring…");
        build();
        Saves.Profile p = backupProfile();
        new Thread(() -> {
            String msg;
            try {
                SaveBackup.Restored r = SaveExport.restoreChecked(this, p, t, m);
                StringBuilder names = new StringBuilder();
                for (File f : r.safety) names.append(names.length() == 0 ? "" : ", ").append(f.getName());
                msg = L.t("استُعيد حفظ النسخة ", "Restored the ") + editionName(t) + L.t(" وتُحقّق منه (", " save and checked it (") + r.files + L.t(" ملف). ", " files). ")
                    + (names.length() == 0 ? L.t("لم يكن هناك حفظ سابق.", "There was no previous save.") : L.t("الحفظ السابق في النسخة اليدوية: ", "The previous save is in the manual backup: ") + names);
            } catch (Exception e) {
                msg = L.t("خطأ: لم تتم الاستعادة: ", "Error: the restore did not happen: ") + e.getMessage() + L.t(". حفظك السابق باقٍ.", ". Your previous save is unchanged.");
            }
            final String fm = msg;
            runOnUiThread(() -> { backupWorking = false; saveMessage = fm; build(); });
        }, "save-restore").start();
    }

    // ================================ DLC ================================
    private void dlc(GameInfo g) {
        File f = new File(GameInfo.bootDir(this), "content.bin");
        panel(() -> {
            head(L.t("المحتوى الإضافي (DLC)", "Additional content (DLC)"));
            try {
                byte[] b = Files.readAllBytes(f.toPath());
                ByteBuffer x = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
                if (b.length < 32 || !new String(b, 0, 8, StandardCharsets.US_ASCII).equals("BBCONT02")) throw new Exception(L.t("صيغة غير معروفة", "Unknown format"));
                int sku = x.getInt(8), n = x.getInt(28);
                status(L.t("نسخة اللعبة", "Game edition"), sku == 3 ? L.t("كاملة", "Full") : sku == 1 ? L.t("تجريبية", "Trial") : String.valueOf(sku), good);
                status(L.t("الإضافات المثبتة", "Installed add-ons"), String.valueOf(n), n > 0 ? good : grey);
                for (int i = 0; i < n && 32 + i * 20 + 20 <= b.length; ++i) {
                    String label = new String(b, 32 + i * 20, 20, StandardCharsets.US_ASCII).replace("\0", "");
                    status(L.t("إضافة", "Add-on"), label, good);
                }
            } catch (Exception e) {
                status("content.bin", L.t("غير موجود أو لا يُقرأ (", "Missing or unreadable (") + e.getMessage() + ")", bad);
            }
            text(L.t("هذه القائمة من content.bin، أحد ملفات الإقلاع. لإضافة DLC تملكه: ضع حزمه (\u2066.pkg\u2069) في مجلد DLC ", "This list comes from content.bin, one of the boot files. To add DLC you own: put its packages (.pkg) in the DLC folder ")
                 + L.t("في OCTR للكمبيوتر، شغّله مرة، ثم انسخ content.bin الجديد إلى \u2066boot/\u2069 في الهاتف. محتوى CTR الإضافي رخصة فقط ", "of OCTR on the PC, run it once, then copy the new content.bin to boot/ on the phone. CTR's DLC is only a licence ")
                 + L.t("(المحتوى نفسه داخل اللعبة)، ولا يحتاج ملفات أخرى.", "(the content itself is inside the game) and needs no other files."), 13, grey);
        });
    }

    // ================================ Achievements ================================
    private void achievements(GameInfo g) {
        String title = g.title.isEmpty() ? GameInfo.USA : g.title;
        for (Saves.Profile p : Saves.profiles(this, testProgress)) {
            Map<Integer, Long> got = new HashMap<>();
            try {
                for (String line : Files.readAllLines(new File(p.root, "trophies/" + title + "/unlocked.txt").toPath())) {
                    String[] w = line.trim().split("\\s+");
                    if (w.length >= 2) got.put(Integer.parseInt(w[0]), Long.parseLong(w[1]));
                }
            } catch (Exception ignored) { }
            if (got.isEmpty() && !p.id.equals("main") && !p.id.equals("test")) continue;
            panel(() -> {
                int points = 0, all = 0;
                for (String[] t : Trophies.LIST) {
                    int v = t[1].equals("P") ? 180 : t[1].equals("G") ? 90 : t[1].equals("S") ? 30 : 15;
                    all += v;
                    if (got.containsKey(Integer.parseInt(t[0]))) points += v;
                }
                text(p.label + " — " + got.size() + L.t(" من ", " of ") + Trophies.LIST.length, 17, white);
                text(L.t("النقاط ", "Points ") + points + L.t(" من ", " of ") + all + L.t(" · من \u2066trophies/", " · from trophies/") + title + L.t("/unlocked.txt\u2069 الذي تكتبه اللعبة أثناء اللعب", "/unlocked.txt, which the game writes as you play"), 12, grey);
                SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
                List<String[]> order = new ArrayList<>(); // unlocked first, then the rest in the game's order
                for (String[] t : Trophies.LIST) if (got.containsKey(Integer.parseInt(t[0]))) order.add(t);
                for (String[] t : Trophies.LIST) if (!got.containsKey(Integer.parseInt(t[0]))) order.add(t);
                for (String[] t : order) {
                    Long at = got.get(Integer.parseInt(t[0]));
                    String grade = t[1].equals("P") ? "🏆" : t[1].equals("G") ? "🥇" : t[1].equals("S") ? "🥈" : "🥉";
                    TextView x = text(grade + "  " + L.ltr(t[2]) + (at != null ? "   ✓ " + f.format(new Date(at * 1000)) : "") + "\n" + L.t(t[4], t[3]), 13, at != null ? white : Color.rgb(110, 116, 128));
                    android.text.SpannableString lines = new android.text.SpannableString(x.getText()); // what to do, all its lines under the name
                    lines.setSpan(new android.text.style.LeadingMarginSpan.Standard(Math.round(x.getPaint().measureText(grade + "  "))), lines.toString().indexOf('\n') + 1, lines.length(), 0);
                    x.setText(lines);
                    x.setTextDirection(L.ar() ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
                }
            });
        }
    }

    private static byte[] readAll(java.io.InputStream in) throws java.io.IOException {
        try (java.io.InputStream i = in) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        }
    }
    private void showAsset(String name) {
        try { showText(name, new String(readAll(getAssets().open("licenses/" + name)), StandardCharsets.UTF_8)); }
        catch (Exception e) { showText(name, L.t("غير موجود: ", "Missing: ") + e.getMessage()); }
    }
    private void showText(String title, String body) {
        TextView t = new TextView(this);
        t.setText(body);
        t.setTextSize(11);
        t.setTypeface(Typeface.MONOSPACE);
        t.setTextDirection(View.TEXT_DIRECTION_LTR);
        t.setTextIsSelectable(true);
        t.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView s = new ScrollView(this);
        s.addView(t);
        new Popup(this).setTitle(title).setView(s).setPositiveButton(L.t("إغلاق", "Close"), null).show();
    }
    private static String magic(File f) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[8];
            int n = in.read(b);
            String m = new String(b, 0, Math.max(0, n), StandardCharsets.US_ASCII);
            return Saves.human(f.length()) + (m.startsWith("BBPROBE") || m.startsWith("BBCONT") ? " · " + m : "");
        } catch (Exception e) { return L.t("لا يُقرأ", "Unreadable"); }
    }
    /** The device, the driver, the settings and the files; with `full`, the end of the log too. For others to read: without the
     *  player's name or where the game's folders are (SettingsLog.forReport), and nothing from the game or the saves. */
    private String diagnostics(GameInfo g, boolean full) {
        StringBuilder s = new StringBuilder();
        s.append("CTR NF Android ").append(versionName()).append('\n');
        s.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(", ").append(Drivers.device()).append('\n');
        String active = Drivers.active(this);
        s.append("driver: ").append(Drivers.plain(this, active)).append(", state ").append(Drivers.choice(this).facts(active)).append('\n');
        Drivers.Phone phone = Drivers.phone(this);
        if (phone == null) s.append("gpu: not asked yet\n");
        else s.append("gpu: ").append(phone.gpu.maker()).append(' ').append(phone.gpu.name).append(String.format(java.util.Locale.ROOT, ", vendor 0x%04x, device 0x%08x", phone.gpu.vendor, phone.gpu.id))
            .append(", Vulkan ").append(phone.gpu.api).append(", phone's driver ").append(phone.gpu.version).append(' ').append(phone.gpu.driver)
            .append("; bundled driver: ").append(phone.bundledProblem == null ? "fits" : phone.bundledProblem).append('\n');
        for (Drivers.Driver d : Drivers.list(this)) s.append("added driver: ").append(d.name).append(' ').append(d.version).append(", ").append(d.status).append(d.error.isEmpty() ? "" : " (" + d.error + ")")
            .append(", ").append(d.source).append(", sha256 ").append(d.sha).append('\n');
        s.append("game: ").append(g.title).append(' ').append(g.version).append(" (").append(GameInfo.regionName(g.title)).append("), ")
         .append(g.ready() ? "ready" : "problem: " + g.problem).append('\n');
        s.append("edition known by: ").append(g.source.isEmpty() ? "nothing" : g.source).append(", game language ").append(GameLanguage.get(Mods.load(appState(this)), g.title).code)
         .append(", app language ").append(L.code()).append('\n');
        s.append("graphics: ").append(Mods.load(Mods.graphicsState(this))).append('\n');
        s.append("display: ").append(Display.describe(Mods.load(Display.state(this)))).append('\n');
        Properties app = Mods.load(appState(this));
        s.append("app: ").append(SettingsLog.forReport(app)).append('\n');
        StringBuilder mods = new StringBuilder();
        for (Mods.Mod m : Mods.list(this)) mods.append(m.id).append(m.enabled ? "+" : "-").append(m.problem == null ? "" : "(" + m.problem + ")").append(' ');
        s.append("mods: ").append(mods.length() == 0 ? "none" : mods.toString().trim()).append('\n');
        for (Mods.Mod m : Mods.list(this)) {
            ModCheck.Result r = m.made == null ? null : ModCheck.kept(m.made);
            if (r != null && (!r.missing.isEmpty() || r.unreadable > 0)) s.append("mod ").append(m.id).append(": missing ").append(r.missing).append(", protected or unreadable files ").append(r.unreadable).append('\n');
        }
        s.append("controls: touch ").append(Controls.active(this)).append(", gamepads ").append(Gamepad.connected().size()).append('\n');
        File crash = new File(getExternalFilesDir(null), "crash.txt");
        if (full && crash.isFile()) s.append("\n--- crash.txt (end) ---\n").append(tail(crash, 60)).append('\n');
        if (full) s.append("\n--- game.log (end) ---\n").append(tail(new File(getExternalFilesDir(null), "game.log"), 150)).append('\n');
        return s.toString();
    }

    // ================================ Graphics & Performance ================================
    /** In order of what matters most to the player: the resolution, then smoothness, the picture on the screen, the
     *  measurements, and last the driver. The stored keys are those of every earlier version (Mods.java, Display.java). */
    private void graphics(GameInfo game) {
        Properties g = Mods.load(Mods.graphicsState(this));
        panel(() -> resolution(g));
        panel(() -> smoothness(game, g));
        fold("display", L.t("العرض", "Display"), Display.shown(Mods.load(Display.state(this))), good, this::display);
        Properties app = Mods.load(appState(this));
        boolean shown = !app.getProperty("stats", "1").equals("0");
        fold("overlay", L.t("القراءات فوق اللعبة (Overlay)", "Readings over the game (overlay)"),
            shown ? L.t("تعمل", "On") + ": " + L.ltr(Readings.chosen(app).size() + "/" + Readings.count()) : L.t("متوقفة", "off"), shown ? good : grey, () -> overlay(app, shown));
        panel(() -> measurement(Mods.load(appState(this))));
        Button reset = button(L.t("استعادة إعدادات الرسوم الافتراضية", "Restore default graphics settings"), v -> act(() -> saveGraphics(new Properties())));
        ((LinearLayout.LayoutParams) reset.getLayoutParams()).topMargin = dp(14);
    }

    // ---- Resolution, frame limit and motion blur (game patches, Mods.java) ----
    private void resolution(Properties g) {
        head(L.t("دقة التصيير", "Rendering resolution"));
        String now = Mods.resolution(g);
        resolutionButtons(g, Mods.MAIN, now);
        String why = Mods.resolutionProblem(this, now);
        text(why == null ? resolutionWhat(now) : L.t("غير متاح: ", "Not available: ") + why, 13, why == null ? grey : warn).setPadding(0, dp(8), 0, dp(2));
        if (Mods.limit(g) > 30) text(L.t("60 و45 إطارًا مع 180p و360p و480p. اختيار دقة أعلى يعيد حد 30.", "60 and 45 FPS go with 180p, 360p and 480p. A higher resolution goes back to 30."), 13, warn);
        boolean rare = java.util.Arrays.asList(Mods.MORE).contains(now), on = rare || open.contains("more-res");
        TextView more = text((on ? "▾  " : L.ar() ? "◂  " : "▸  ") + L.t("دقات أخرى", "More resolutions"), 13, accent);
        more.setPadding(0, dp(8), 0, dp(8));
        if (!rare) more.setOnClickListener(v -> toggle("more-res"));
        if (on) resolutionButtons(g, Mods.MORE, now);
        details("graphics", () -> {
            text(L.t("الحالي: تصيير ", "Now: rendering ") + Mods.resolution(g) + L.t("p، ضبابية الحركة ", "p, motion blur ") + (Mods.motionBlur(g) ? L.t("تعمل", "on") : L.t("متوقفة", "off"))
                 + (Mods.fps60(g) ? L.t("، حد الإطارات 60 (يرتفع الحِمل والحرارة؛ عُد إلى الأداء للعب الطويل)", ", frame limit 60 (more load and heat; go back to Performance for long play)")
                    : Mods.limit(g) == 45 ? L.t("، حد الإطارات 45 (حمل وحرارة أكثر من 30)", ", frame limit 45 (more load and heat than 30)") : "")
                 + L.t(".\nالإخراج: 1920×1080 حتى 1080p، و3840×2160 فوقها. طريقة وضعه على الشاشة في قسم العرض.\n", ".\nOutput: 1920×1080 up to 1080p, 3840×2160 above. How it is placed on the screen is under Display.\n")
                 + L.t("غير متاح في هذه النسخة: جودة الخامات، الظلال، تنعيم الحواف، الترشيح، وجودة المؤثرات (الأسباب في التقرير).", "Not available in this version: texture quality, shadows, anti-aliasing, filtering and effects quality (reasons in the report)."), 13, grey);
        });
    }
    /** One line on what a resolution is for. */
    private static String resolutionWhat(String res) {
        switch (res) {
            case "180": return L.t("الأخف: صورة ضبابية جدًا، لأعلى سرعة وأقل حرارة", "Lightest: a very blurred picture, for the highest speed and the least heat");
            case "360": return L.t("خفيفة: صورة ناعمة، ومناسبة لـ 60 إطارًا", "Light: a soft picture, good for 60 FPS");
            case "480": return L.t("متوسطة: أوضح من 360p، وعند 60 إطارًا يعمل معالج الرسوم قرب حدّه", "Medium: clearer than 360p; at 60 FPS the GPU works near its limit");
            case "720": return Mods.presetWhat("performance");
            case "900": return Mods.presetWhat("efficient");
            case "1440": return Mods.presetWhat("quality");
            case "2160": return Mods.presetWhat("ultra");
            default: return Mods.presetWhat("balanced");
        }
    }
    /** The resolutions as a row of race buttons, the chosen one golden. Always from the lowest at the left, as the numbers read. */
    private void resolutionButtons(Properties g, String[] all, String now) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = dp(8);
        page.addView(row, rp);
        // As large as fits between the leaning sides, five in a row on a phone held upright too.
        TextView probe = new TextView(this);
        probe.setText("1080p");
        probe.setTextSize(18);
        Look.title(probe);
        float wide = probe.getPaint().measureText("1080p"), one = (dp(getResources().getConfiguration().screenWidthDp - (wide() ? navOpen ? 180 : 56 : 0) - 68) - dp(2) * (all.length - 1f)) / all.length;
        float size = probe.getTextSize() * Math.min(1, (one - Look.Slant.lean(dp(48), dp(1)) - dp(12)) / wide);
        for (String res : all) {
            boolean on = res.equals(now), can = Mods.resolutionProblem(this, res) == null;
            TextView b = new TextView(this);
            b.setText(res + "p");
            b.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            Look.title(b);
            b.setSingleLine();
            b.setGravity(Gravity.CENTER);
            b.setMinHeight(dp(48));
            b.setPadding(dp(2), 0, dp(2), 0);
            b.setTextColor(on ? Look.NIGHT : can ? white : grey);
            if (on) b.setShadowLayer(0, 0, 0, 0);
            b.setBackground(on ? Look.slant(this, 0xffffe45c, Look.GOLD, 0xfffff6c8, false) : Look.slant(this, can ? 0xff2f62d8 : Look.BUTTON_TOP, can ? 0xff16348f : Look.BUTTON, can ? 0xff7fa6ff : Look.STEEL, false));
            b.setAlpha(on || can ? 1 : .55f);
            b.setEnabled(can);
            b.setSelected(on);
            b.setContentDescription(res + "p" + (on ? " ✓" : ""));
            b.setOnClickListener(v -> { if (steady() && !on) act(() -> { Mods.setResolution(g, res); saveGraphics(g); }); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (row.getChildCount() > 0) lp.setMarginStart(dp(2));
            row.addView(b, lp);
        }
    }
    /** A choice with its name in bold and, under it in grey, what it does or why it cannot be chosen. */
    private void choice(RadioGroup g, int id, String name, String what, String why, boolean on) {
        android.text.SpannableString t = new android.text.SpannableString(name + (why != null ? L.t("\n  غير متاح: ", "\n  Not available: ") + why : what.isEmpty() ? "" : "\n" + what));
        t.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, name.length(), 0);
        if (t.length() > name.length()) {
            t.setSpan(new android.text.style.RelativeSizeSpan(.85f), name.length(), t.length(), 0);
            t.setSpan(new android.text.style.ForegroundColorSpan(grey), name.length(), t.length(), 0);
        }
        RadioButton r = radio(g, id, "", on);
        r.setText(t);
        r.setEnabled(why == null);
    }
    private void smoothness(GameInfo game, Properties g) {
        head(L.t("السلاسة", "Smoothness"));
        int limit = Mods.limit(g);
        String low = Mods.resolutionProblem(this, "480");
        text(L.t("حد الإطارات", "Frame limit"), 15, white);
        RadioGroup limits = new RadioGroup(this);
        for (int fps : Mods.LIMITS)
            choice(limits, 400 + fps, L.ltr(fps + " FPS"), fps == 30 ? L.t("حد اللعبة الأصلي، بأي دقة (الافتراضي)", "The game's own limit, at any resolution (default)") : Mods.presetWhat("fps" + fps),
                Mods.limitProblem(fps, game.usa(), low), fps == limit);
        limits.setOnCheckedChangeListener((grp, id) -> act(() -> { Mods.setLimit(g, id - 400); saveGraphics(g); }));
        page.addView(limits);
        if (limit == 45) text(L.t("لا تنتظم الحركة إلا والشاشة تعمل بتردد 90 هرتز. تطلبه اللعبة، لكن بعض الهواتف تبقى على 60: عندها اختر 90 هرتز من إعدادات الشاشة في الهاتف.", "Motion is even only when the screen runs at 90 Hz. The game asks for it, but some phones stay at 60: then choose 90 Hz in the phone's display settings."), 12, warn);
        toggleRow(L.t("ضبابية الحركة", "Motion blur"), Mods.motionBlur(g), limit == 30, to -> { Mods.setMotionBlur(g, to); saveGraphics(g); });
        if (limit > 30) text(L.t("ضبابية الحركة متوقفة دائمًا مع 45 و60 إطارًا.", "Motion blur is always off with 45 and 60 FPS."), 12, grey);
        Properties app = Mods.load(appState(this));
        toggleRow(L.t("انتظام الإطارات", "Frame pacing"), !app.getProperty("pacing", "1").equals("0"), true, to -> saveApp(app, "pacing", to));
        details("pacing", () -> text(L.t("يعمل: كل إطار 33.3 ms على الشاشة (95.9% مقابل 90% دونه، وتقطع أقل بنحو 3 أضعاف)، مقابل نحو 15 ms تأخير عرض. متوقف: أقل تأخير، وتقطع أكثر.", "On: every frame stays 33.3 ms on screen (95.9% vs 90% without it, about 3 times less stutter), for about 15 ms of display delay. Off: least delay, more stutter."), 12, grey));
    }
    private void saveApp(Properties app, String key, boolean on) { io(() -> { app.setProperty(key, on ? "1" : "0"); Mods.store(appState(this), app); }).run(); build(); }
    private void saveGraphics(Properties g) { io(() -> Mods.store(Mods.graphicsState(this), g)).run(); build(); }

    /** The whole overlay, and each reading by itself (Readings.java). */
    private void overlay(Properties app, boolean shown) {
        toggleRow(L.t("إظهار القراءات فوق اللعبة", "Show readings over the game"), shown, true, to -> saveApp(app, "stats", to));
        text(L.t("اختر ما تريد رؤيته. القائمة نفسها متاحة أثناء اللعب من القائمة السريعة.", "Choose what you want to see. The same list is in the quick settings while playing."), 12, grey);
        for (int g = 0; g < Readings.GROUPS.length; ++g) {
            text(Readings.title(g), 15, white);
            for (String key : Readings.GROUPS[g]) toggleRow(Readings.name(key), Readings.on(app, key), shown, to -> saveApp(app, Readings.setting(key), to));
        }
    }

    // ---- The measurements shown over the game ----
    private void measurement(Properties app) {
        head(L.t("القياس أثناء اللعب", "Measurements while playing"));
        toggleRow(L.t("لوحة القياس التفصيلية (FPS، المعالج، الرسوم، الحرارة)", "Detailed measurement panel (FPS, CPU, GPU, temperature)"), app.getProperty("perf", "0").equals("1"), true, to -> saveApp(app, "perf", to));
        if (app.getProperty("perf", "0").equals("1")) {
            toggleRow(L.t("كشف الومضات في الصورة (تجريبي)", "Detect visual flashes (experimental)"), app.getProperty("flash", "0").equals("1"), true, to -> saveApp(app, "flash", to));
            toggleRow(L.t("قياس زمن GPU الحقيقي (تجريبي)", "Measure real GPU time (experimental)"), app.getProperty("gpu_time", "0").equals("1"), true, to -> saveApp(app, "gpu_time", to));
        }
        details("measurement", () -> {
            text(L.t("أعلى الشاشة: أخضر مريح، أبيض طبيعي، برتقالي يقترب من الحد، أحمر عند الحد. قراءات حقيقية فقط (N/A إن لم يتوفر الحساس)، والحدود من نقاط التقييد الحراري لهذا الجهاز. المس المؤشرات أثناء اللعب لعرض الحدود.",
                "At the top of the screen: green comfortable, white normal, orange nearing a limit, red at a limit. Real readings only (N/A when there is no sensor), limits from this device's thermal trip points. Tap the indicators while playing to see the limits."), 12, grey);
            text(L.t("يبدأ تفعيل اللوحة أو إيقافها هنا مع تشغيل اللعبة التالي. تختار اللوحة مكانًا لا يغطي أزرار اللمس ولا المؤشرات ولا عدّادات السباق، وتصغر إن لم يتسع لها المكان. المسها للتبديل بين سطر واحد والعرض المختصر والتفصيلي، واسحبها إلى مكان آخر، والمسها مرتين لتصغيرها إلى شارة، واضغط مطولًا لتغيير حجم النص.",
                "Turning the panel on or off here takes effect the next time the game starts. The panel looks for a place that covers no touch control, no indicator and nothing of the race display, and gets smaller when there is little room. Tap it to switch between one line, compact and detailed, drag it to another place, double-tap to shrink it to a tag, hold it to change the text size."), 12, grey);
            text(L.t("الرسم يعرض آخر 8 ثوانٍ بخطين على محور زمني واحد: زمن كل إطار بالمللي ثانية ومقياسه على اليسار (الأعلى أبطأ)، وبالأزرق عدد الإطارات في الثانية من الزمن نفسه ومقياسه على اليمين. البرتقالي إطار بطيء، والأحمر هبوط شديد (3 أضعاف الزمن المستهدف أو أكثر)، والفراغ توقف مؤقت أو قراءة ناقصة، والرمادي يعني أن لا إطارات جديدة تصل.",
                "The graph shows the last 8 seconds as two lines over the same time: each frame's time in ms, its scale at the left (higher is slower), and in blue the frames per second from that same time, its scale at the right. Orange is a slow frame, red a severe drop (3 times the target time or more), a gap is a pause or a missing reading, grey means no new frames are arriving."), 12, grey);
            text(L.t("كشف الومضات يفحص نسخًا صغيرة من الصور التي عرضتها اللعبة فعلًا، أثناء السباق فقط. «ومضات»: عدّادات السباق اختفت أو تشوّهت لصورة إلى 6 صور ثم عادت كما كانت. «مشتبه بها»: تغيّر أصغر قد يكون من حركة اللعبة. تباطؤ الإطارات وحده لا يُحسب ومضة. زمن GPU يأتي من طوابع وقت الرسوم نفسها، ويظهر N/A عند إيقافه. كلاهما يضيف عملًا قليلًا على الجهاز، فأبقهما متوقفين في اللعب العادي.",
                "Flash detection looks at small copies of the pictures the game really showed, only during races. Flashes: the race display was gone or damaged for 1 to 6 pictures and then back as it was. Suspected: a smaller change, which may be movement in the game. A slow frame alone is never counted as a flash. GPU time comes from the GPU's own timestamps and shows N/A when it is off. Both add a little work for the device, so leave them off for normal play."), 12, grey);
            text(L.t("القائمة السريعة أثناء اللعب: اسحب من الحافة اليمنى إلى الداخل، بعيدًا عن الأزرار. تغيّر فورًا مستوى الصوت وأزرار اللمس ومؤشرات الجهاز وعرض لوحة القياس. أما الدقة وضبابية الحركة وحد الإطارات والمودات ووضع العرض وتعريف الرسوم فتحتاج إعادة تشغيل اللعبة، وانتظام الإطارات يحتاج إغلاق التطبيق كاملًا ثم فتحه.",
                "Quick settings while playing: swipe inward from the right edge, away from the buttons. Volume, touch controls, device indicators and the measurement panel's view change at once. Resolution, motion blur, frame limit, mods, display mode and GPU driver need a game restart; frame pacing needs the app closed completely and opened again."), 12, grey);
            text(L.t("تكتب أيضًا جلسة قياس في ", "Also writes a measurement session to ") + new File(Mods.root(this), "perf") + ".", 12, grey);
        });
    }

    // ---- Display: where the picture goes on the screen (Display.java, the presenter's geometry) ----
    private void display() {
        text(L.t("لا يغيّر دقة التصيير ولا يكلّف شيئًا من الأداء: يغيّر مكان الصورة وحجمها فقط. يُطبَّق عند فتح شاشة اللعب التالية.", "It changes neither the rendering resolution nor performance: only the picture's place and size. It applies the next time the game screen opens."), 13, grey);
        Properties d = Mods.load(Display.state(this));
        Display.Preview preview = new Display.Preview(this);
        String[] labels = Display.modeLabels();
        RadioGroup modes = new RadioGroup(this);
        String mode = Display.mode(d);
        for (int i = 0; i < Display.MODES.length; ++i) radio(modes, 300 + i, labels[i], Display.MODES[i].equals(mode));
        modes.setOnCheckedChangeListener((g, id) -> act(() -> { d.setProperty("mode", Display.MODES[id - 300]); saveDisplay(d); }));
        page.addView(modes);
        if (mode.equals("aspect")) {
            int[] a = Display.aspect(d);
            RadioGroup aspects = new RadioGroup(this);
            aspects.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < Display.ASPECTS.length; ++i) radio(aspects, 400 + i, Display.ASPECTS[i], Display.ASPECTS[i].equals(a[0] + ":" + a[1]));
            aspects.setOnCheckedChangeListener((g, id) -> act(() -> { d.setProperty("aspect", Display.ASPECTS[id - 400]); saveDisplay(d); }));
            page.addView(aspects);
            LinearLayout row = new LinearLayout(this);
            EditText custom = new EditText(this);
            custom.setText(a[0] + ":" + a[1]);
            custom.setTextColor(white);
            custom.setMinEms(5);
            row.addView(custom);
            Button set = new Button(this);
            set.setText(L.t("نسبة مخصصة W:H", "Custom ratio W:H"));
            set.setAllCaps(false);
            set.setOnClickListener(v -> act(() -> {
                Properties t = new Properties();
                t.setProperty("aspect", custom.getText().toString().trim());
                int[] n = Display.aspect(t);
                if (!(n[0] + ":" + n[1]).equals(custom.getText().toString().trim())) throw new RuntimeException(L.t("اكتب نسبة مثل 19:9 (من 1 إلى 100)", "Type a ratio like 19:9 (1 to 100)"));
                d.setProperty("aspect", n[0] + ":" + n[1]);
                saveDisplay(d);
            }));
            row.addView(set);
            page.addView(row);
            text(L.t("نسبة غير 16:9 تغيّر شكل الصورة (تمدد أو انضغاط)، لأن اللعبة ترسم 16:9 دائمًا.", "A ratio other than 16:9 changes the picture's shape (stretched or squeezed), because the game always draws 16:9."), 12, warn);
        }
        TextView zl = text(L.t("حجم الصورة: ", "Picture size (Zoom): ") + Display.zoom(d) + L.t("% — يصغّر الصورة لتبتعد عن حواف الشاشة المستديرة", "% — makes the picture smaller to keep it off the screen's rounded edges"), 14, white);
        SeekBar zoom = new SeekBar(this);
        zoom.setMin(50);
        zoom.setMax(100);
        zoom.setProgress(Display.zoom(d));
        zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (!user) return;
                d.setProperty("zoom", String.valueOf(v));
                zl.setText(L.t("حجم الصورة: ", "Picture size (Zoom): ") + v + "%");
                preview.show(d);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { io(() -> Mods.store(Display.state(Launcher.this), d)).run(); }
        });
        page.addView(zoom);
        text(L.t("معاينة على شكل شاشة هذا الهاتف (الدائرة تكشف أي تمدد، والإطار الأبيض حواف الصورة):", "Preview in this phone's screen shape (the circle shows any stretch; the white frame is the picture's edge):"), 13, grey);
        preview.show(d);
        page.addView(preview);
        text(L.t("ملء الشاشة يعمل دائمًا: أشرطة النظام مخفية ومنطقة الكاميرا مستخدمة. الدقة المخصصة هي دقة التصيير في قسم الرسوم.", "Fullscreen is always on: system bars hidden and the camera area used. Custom resolution is the rendering resolution under Graphics."), 12, grey);
        button(L.t("استعادة العرض الافتراضي", "Restore default display"), v -> act(() -> saveDisplay(new Properties())));
    }
    private void saveDisplay(Properties d) { io(() -> Mods.store(Display.state(this), d)).run(); build(); }

    // ---- GPU Driver Manager: which GPU, which drivers, download, comparison (Drivers.java and the Driver* classes) ----
    private static final String MEASURE = "measure_next";
    private static volatile boolean driversLearned, driversWorking; // asked about the GPU in this run of the app; loading, checking or installing
    private static final java.util.concurrent.atomic.AtomicBoolean driverCancel = new java.util.concurrent.atomic.AtomicBoolean();
    private static List<DriverSources.Offer> offers; // null: not looked for yet
    private static long offersAge;
    private static String driverMessage;
    private static int driverColor;
    private final List<TextView> driverProgress = new ArrayList<>(); // on screen: what shows how far a download is
    private static String driverAt; // the package (SHA-256) that driverMessage is about; null: about none
    private static Map<String, String> sourceErrors = new HashMap<>(); // by source id
    private static final String FETCH = "driver.fetch", TRUST = "drivers_trust";
    /** The drivers on the phone, and those to download, as two tabs. */
    private void drivers(GameInfo game) {
        chips(new String[] {"", FETCH}, new String[] {L.t("مثبّت", "Installed"), "⬇  " + L.t("تنزيل", "Download")}, fetching() ? FETCH : "", k -> {
            if (k.isEmpty()) { open.remove(FETCH); return; }
            open.add(FETCH);
            scrollAt.remove("drivers/" + FETCH);
            if (offers == null && Drivers.deviceProblem(this) == null) ui.post(() -> { if (!isDestroyed()) findDrivers(false); });
        });
        if (fetching()) { driverFetch(); return; }
        adviseDriver(false);
        panel(this::driver);
        panel(() -> shaderCache(game));
    }
    /** The page of drivers to download is open (inside Drivers). */
    private boolean fetching() { return current.equals("drivers") && open.contains(FETCH); }
    private void leaveFetch() { open.remove(FETCH); open.remove(BROWSE); build(); }
    @Override public void onBackPressed() { back(0); }
    private final PadFocus.Back backs = new PadFocus.Back();
    private android.widget.Toast leaving;
    /** Back: a controller's key, or 0 for the phone's own. */
    private void back(int key) {
        switch (backs.pressed(key, atStart(), android.os.SystemClock.uptimeMillis())) {
            case PadFocus.Back.STEP: goBack(); break;
            case PadFocus.Back.ASK:
                leaving = android.widget.Toast.makeText(this, L.t("اضغط رجوع مرة أخرى للخروج", "Press Back again to leave"), android.widget.Toast.LENGTH_SHORT);
                leaving.show();
                break;
            case PadFocus.Back.LEAVE:
                if (leaving != null) leaving.cancel();
                super.onBackPressed();
                break;
            default: break;
        }
    }

    /** Asks about the GPU on a thread, once in a run of the app, if this phone, system and app version were not asked before. */
    private void learnDrivers() {
        if (driversLearned) return;
        driversLearned = true;
        new Thread(() -> {
            if (Drivers.phone(getApplicationContext()) != null) return;
            Drivers.learn(getApplicationContext());
            ui.post(() -> { if (!isDestroyed() && page != null && (current.equals("drivers") || current.equals("play"))) build(); });
        }, "gpu").start();
    }
    private String driverShown(String id) {
        String state = Drivers.state(this, id);
        return L.name(Drivers.title(this, id)) + (state.isEmpty() ? "" : " (" + state + ")");
    }
    private int color(DriverMatch.Level l) { return l == DriverMatch.Level.RECOMMENDED ? good : l == DriverMatch.Level.UNSUPPORTED ? bad : l == DriverMatch.Level.COMPATIBLE ? white : warn; }
    private void driverSays(String m, int color) { driverMessage = m; driverColor = color; if (!isDestroyed() && page != null) build(); }
    /** Work for the driver manager on a thread, one at a time. */
    private void driverWork(String doing, Job work) { driverWork(null, doing, work); }
    private void driverWork(String at, String doing, Job work) {
        if (driversWorking) return;
        driverAt = at;
        driversWorking = true;
        driverCancel.set(false);
        driverSays(doing, grey);
        new Thread(() -> {
            String error = null;
            try { work.run(); } catch (Exception | OutOfMemoryError e) { error = e.getMessage() == null ? String.valueOf(e) : e.getMessage(); }
            final String bad = error;
            ui.post(() -> { driversWorking = false; if (bad != null) driverSays(L.t("لم يتم: ", "Not done: ") + bad, warn); else if (!isDestroyed()) build(); });
        }, "drivers").start();
    }

    /** The driver to begin with, for this game: the bundled one wherever it knows the GPU; else the suggested download; else the best of the lists. */
    private String startWith(DriverMatch.Verdict bundled) {
        if (bundled.level != DriverMatch.Level.UNSUPPORTED) return Drivers.title(this, Drivers.BUNDLED);
        DriverSources.Offer pick = Drivers.pick(this);
        if (pick != null) return shortName(pick.file);
        List<DriverMatch.Verdict> vs = new ArrayList<>();
        List<DriverSources.Offer> found = offers;
        if (found != null) for (DriverSources.Offer o : found) vs.add(Drivers.judge(this, o));
        int at = DriverMatch.recommend(bundled, vs);
        return at >= 0 ? shortName(found.get(at).file) : Drivers.title(this, Drivers.SYSTEM);
    }
    private void driverGpu(Drivers.Phone phone, DriverMatch.Verdict bundled) {
        status(L.t("معالج الرسوم", "GPU"), phone == null ? L.t("جارٍ الفحص…", "Checking…") : phone.gpu.known() ? L.ltr(phone.gpu.name) : L.t("غير معروف", "Unknown"), phone != null && phone.gpu.known() ? good : grey);
        if (phone == null) return;
        boolean proven = bundled.level == DriverMatch.Level.RECOMMENDED; // tried in races on this very GPU; nothing else is called recommended
        status(proven ? L.t("موصى به للعبة", "Recommended for the game") : L.t("ابدأ بهذا", "Start with"), L.name(startWith(bundled)), proven ? good : grey);
    }
    /** What the driver manager is doing or did last; about one package it stands in that package's row instead. */
    private void driverSaid() {
        if (driverMessage == null || driverAt != null && fetching()) return;
        TextView t = text(driverMessage, 13, driverColor);
        if (driversWorking) { driverProgress.add(t); button(L.t("إلغاء", "Cancel"), v -> driverCancel.set(true)); }
    }

    private void driver() {
        driverProgress.clear();
        Drivers.Phone phone = Drivers.phone(this);
        String active = Drivers.active(this), problem = Drivers.deviceProblem(this);
        List<Drivers.Driver> ds = Drivers.list(this);
        DriverMatch.Verdict bundled = Drivers.judge(this, Drivers.BUNDLED, null, null), system = Drivers.judge(this, Drivers.SYSTEM, null, null);
        driverGpu(phone, bundled);
        driverSaid();

        String mesa = Drivers.bundledVersion(this);
        for (int i = -2; i < ds.size(); ++i) {
            Drivers.Driver x = i < 0 ? null : ds.get(i);
            String id = i == -2 ? Drivers.BUNDLED : i == -1 ? Drivers.SYSTEM : x.id, state = Drivers.state(this, id);
            DriverMatch.Verdict v = i == -2 ? bundled : i == -1 ? system : Drivers.judge(this, x);
            boolean untried = state.equals(L.t("لم يُجرَّب بعد", "Not tried yet")); // not said of a driver that does not work on this GPU anyway
            driverCard(x, id, id.equals(active), driverLines(L.name(x == null ? Drivers.title(this, id) : x.name), white, x == null ? "" : L.ltr(x.version), grey,
                phone == null ? "" : v.label(), color(v.level), phone == null ? "" : v.why, grey, v.level == DriverMatch.Level.UNSUPPORTED && untried ? "" : state, Drivers.fine(this, id) ? good : untried ? grey : warn,
                x != null && Drivers.older(x.mesa, mesa) ? L.t("أقدم من التعريف المدمج، ولا يُتوقع منه تحسّن", "Older than the bundled driver: no gain expected") : "", warn));
        }
        LinearLayout two = new LinearLayout(this);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = dp(12);
        page.addView(two, tp);
        half(two, "＋  " + L.t("إضافة من ملف", "Add from a file"), v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, PICK_DRIVER);
        }).setEnabled(problem == null);
        if (problem != null) text(problem, 13, warn);
        if (!active.equals(Drivers.BUNDLED) && bundled.level != DriverMatch.Level.UNSUPPORTED && !Drivers.betterBundled(this)) // else adviseDriver has the button
            button(L.t("العودة إلى التعريف المدمج", "Go back to the bundled driver"), v -> chooseDriver(Drivers.BUNDLED));
        text(L.t("يُطبَّق من التشغيل التالي. قد تتقطع أولى السباقات مع تعريف جديد حتى تُبنى ذاكرة Shaders الخاصة به، وتبقى ذاكرة التعريف السابق محفوظة.",
            "Used from the next start. The first races with a new driver may stutter until its own shader cache is built; the previous driver's cache is kept."), 12, grey);

        more("driver.compare", L.t("قارن بين تعريفين", "Compare two drivers"), () -> compareDrivers(active, ds));
        more("driver.more", L.t("متقدم", "Advanced"), () -> {
            if (!active.equals(Drivers.SYSTEM)) button(L.t("استعادة تعريف النظام", "Restore System Driver"), v -> chooseDriver(Drivers.SYSTEM));
            button(L.t("استيراد كل ما في مجلد التعريفات", "Import everything in the drivers folder"), v -> driverWork(L.t("جارٍ الفحص…", "Checking…"), () -> {
                List<String> r = Drivers.importFolder(this);
                ui.post(() -> driverSays(String.join("\n", r), white));
            })).setEnabled(problem == null);
            if (phone != null) {
                text("Vulkan: " + L.ltr(phone.gpu.api + " · " + phone.gpu.maker() + String.format(java.util.Locale.ROOT, " 0x%04x · 0x%08x", phone.gpu.vendor, phone.gpu.id)), 12, grey);
                text(L.t("تعريف الهاتف الأصلي", "The phone's own driver") + ": " + L.ltr((phone.gpu.driver + " " + phone.gpu.version).trim()), 12, grey);
            }
            text(L.t("الجهاز: ", "Device: ") + L.ltr(Drivers.device()), 12, grey);
            text(L.t("المجلد: ", "Folder: ") + L.ltr(Drivers.dropFolder(this).toString()), 12, grey);
            text(L.t("يُقبل التعريف إذا كان مكتبة ARM64 تصدّر مدخل تعريف Vulkan (ICD أو حزمة adrenotools). لا يُستبدل أي ملف في النظام ولا يلزم Root. ", "A driver is accepted if it is an ARM64 library that exports a Vulkan driver entry (ICD or adrenotools package). No system file is replaced and no root is needed. ").trim(), 12, grey);
            text(L.t("إذا لم تظهر صورة خلال 60 ثانية، أو توقف معالج الرسوم مرتين متتاليتين، يترك التطبيق التعريف ويعود من نفسه إلى المدمج، أو إلى تعريف الهاتف حيث لا يعمل المدمج.",
                "If no picture appears within 60 seconds, or the GPU stops twice in a row, the app leaves the driver and goes back by itself to the bundled one, or to the phone's own where the bundled one cannot work."), 12, grey);
        });
    }
    /** A part of a panel with an edge of its own: one driver, or one release. */
    private void box(Runnable inside) {
        LinearLayout p = panel(inside);
        p.setBackground(Look.inner(dp(1)));
        p.setPadding(dp(12), dp(6), dp(12), dp(8));
    }
    /** One of the drivers on the phone, with its buttons: the next start uses the active one. x: an added one, which can also be looked at and deleted. */
    private void driverCard(Drivers.Driver x, String id, boolean on, CharSequence says) {
        box(() -> {
            TextView t = new TextView(this);
            t.setText(says);
            t.setTextColor(white);
            t.setTextSize(14);
            t.setPadding(0, dp(4), 0, dp(4));
            page.addView(t);
            LinearLayout row = new LinearLayout(this);
            Button use = half(row, on ? "✓ " + L.t("المستعمل", "In use") : L.t("تفعيل", "Activate"), v -> { if (steady()) chooseDriver(id); });
            use.setContentDescription(use.getText() + ": " + (x == null ? Drivers.title(this, id) : x.name));
            if (on) { use.setBackground(Look.chosen(dp(1), 10)); use.setTextColor(Look.NIGHT); }
            if (x != null) {
                half(row, L.t("حذف", "Delete"), v -> { if (steady()) deleteDriver(x); }).setContentDescription(L.t("حذف", "Delete") + ": " + x.name);
                small(row, "ⓘ", L.t("معلومات", "Information") + ": " + x.name, v -> driverInfo(x));
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.topMargin = dp(4);
            page.addView(row, rp);
        });
    }
    private void small(LinearLayout row, String sign, String says, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(sign);
        t.setTextSize(19);
        t.setTextColor(white);
        t.setPadding(dp(11), dp(10), dp(11), dp(10));
        finger(t);
        t.setContentDescription(says);
        t.setOnClickListener(l);
        row.addView(t, new LinearLayout.LayoutParams(-2, -2));
    }
    /** One of two buttons side by side. */
    private Button half(LinearLayout row, String s, View.OnClickListener l) {
        LinearLayout outer = page;
        page = row;
        Button b;
        try { b = button(s, l); } finally { page = outer; }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
        if (row.getChildCount() > 1) p.setMarginStart(dp(8));
        b.setLayoutParams(p);
        return b;
    }
    /** A part of a panel under its own title, shown on request. */
    private void more(String key, String title, Runnable inside) {
        boolean on = open.contains(key);
        TextView t = text((on ? "▾  " : L.ar() ? "◂  " : "▸  ") + title, 15, accent);
        t.setPadding(0, dp(12), 0, dp(8));
        t.setOnClickListener(v -> toggle(key));
        if (on) inside.run();
    }
    private void chooseDriver(String id) {
        if (id.equals(Drivers.active(this))) return;
        Runnable set = io(() -> { Drivers.setActive(this, id); build(); });
        DriverMatch.Verdict v = Drivers.judge(this, id);
        boolean own = id.equals(Drivers.SYSTEM);
        if (own ? v.level == DriverMatch.Level.RECOMMENDED : v.level != DriverMatch.Level.SLOWER) { act(set); return; }
        new Popup(this).setTitle(own ? L.t("استعادة تعريف النظام", "Restore System Driver") : L.name(brief(Drivers.title(this, id)))).setMessage(v.why + ".\n\n" + L.t("هل تستعمله مع ذلك؟ يمكنك العودة في أي وقت.", "Use it anyway? You can go back at any time."))
            .setNegativeButton(L.t("إلغاء", "Cancel"), (d, w) -> build()).setOnCancelListener(d -> build()).setPositiveButton(L.t("استعمله", "Use it"), (d, w) -> act(set)).show();
    }
    private void openPage(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))); } catch (android.content.ActivityNotFoundException e) { driverSays(L.ltr(url), white); }
    }
    private void showLong(Popup p, String title, String body) {
        TextView t = new TextView(this);
        t.setText(body);
        t.setTextSize(13);
        t.setTextIsSelectable(true);
        t.setPadding(dp(20), dp(8), dp(20), dp(8));
        ScrollView s = new ScrollView(this);
        s.addView(t);
        localize(t);
        p.setTitle(title).setView(s).show();
    }
    private String driverText(DriverMatch.Verdict v, String version, String author, String repository, String date, String notes) {
        StringBuilder b = new StringBuilder(v.label() + "\n" + v.why + "\n\n");
        if (!version.isEmpty()) b.append(L.t("الإصدار: ", "Version: ")).append(L.ltr(version)).append('\n');
        if (!author.isEmpty()) b.append(L.t("المطوّر: ", "Made by: ")).append(L.ltr(author)).append('\n');
        if (!repository.isEmpty()) b.append(L.t("المصدر: ", "Source: ")).append(L.ltr(repository)).append('\n');
        if (!date.isEmpty()) b.append(L.t("التاريخ: ", "Date: ")).append(L.ltr(date)).append('\n');
        if (!notes.isEmpty()) b.append('\n').append(L.t("ملاحظات المطوّر:", "The developer's notes:")).append('\n').append(Updater.plainNotes(notes)).append('\n');
        return b.toString();
    }
    private void deleteDriver(Drivers.Driver x) {
        confirm(L.t("حذف التعريف: ", "Delete the driver: ").trim(), // a title shows two lines only: the name goes below it
            L.ltr(x.name) + "\n\n" + L.t("تُحذف نسخة التطبيق فقط، لا الملف الذي أضفته منه.", "Only the app's copy is deleted, not the file you added it from."), io(() -> {
                if (Game.current != null && Game.current.running()) throw new java.io.IOException(L.t("اللعبة تعمل", "The game is running"));
                driverWork(L.t("جارٍ الحذف…", "Deleting…"), () -> { Drivers.remove(this, x.id); driverMessage = null; });
            }));
    }
    private void driverInfo(Drivers.Driver x) {
        Popup p = new Popup(this);
        p.setPositiveButton(L.t("إغلاق", "Close"), null).setNegativeButton(L.t("حذف", "Delete"), (d, w) -> deleteDriver(x));
        if (!x.page.isEmpty()) p.setNeutralButton("GitHub", (d, w) -> openPage(x.page));
        showLong(p, x.name, driverText(Drivers.judge(this, x), x.version + (x.mesa.isEmpty() ? "" : " · Mesa " + x.mesa), x.author, x.page.isEmpty() ? x.source : x.page, x.date, x.notes.isEmpty() ? x.description : x.notes) + "\nSHA-256: " + L.ltr(x.sha));
    }

    // ---- the lists on GitHub ----
    /** Asks every repository, side by side: one that cannot be reached holds up no other and says so in its own place. */
    private void findDrivers(boolean again) {
        driverWork(L.t("جارٍ البحث…", "Looking…"), () -> {
            if (!Updater.online(this)) throw new Exception(L.t("لا اتصال بالإنترنت.", "No internet connection."));
            Drivers.learn(this);
            List<DriverMatch.Source> sources = Drivers.sources(this);
            Map<String, List<DriverSources.Offer>> got = new java.util.concurrent.ConcurrentHashMap<>();
            Map<String, String> errors = new java.util.concurrent.ConcurrentHashMap<>();
            java.util.concurrent.atomic.AtomicLong oldest = new java.util.concurrent.atomic.AtomicLong();
            List<Thread> ts = new ArrayList<>();
            for (DriverMatch.Source s : sources) {
                Thread t = new Thread(() -> {
                    try {
                        long[] age = {0};
                        got.put(s.id, DriverSources.list(s, new File(getCacheDir(), "driver-lists"), again, DriverSources.GITHUB, System.currentTimeMillis(), age));
                        oldest.accumulateAndGet(age[0], Math::max);
                    } catch (Exception | OutOfMemoryError e) { errors.put(s.id, e.getMessage() == null ? String.valueOf(e) : e.getMessage()); }
                }, "driver-list");
                t.start();
                ts.add(t);
            }
            for (Thread t : ts) while (t.isAlive()) { if (driverCancel.get()) { ui.post(() -> driverSays(null, grey)); return; } t.join(200); }
            List<DriverSources.Offer> all = new ArrayList<>();
            for (DriverMatch.Source s : sources) if (got.containsKey(s.id)) all.addAll(got.get(s.id));
            ui.post(() -> { offers = all; offersAge = oldest.get(); sourceErrors = errors; driverSays(null, grey); });
        });
    }
    /** The page of drivers to download: the one suggested for this GPU, then each developer's releases, newest first. */
    private void driverFetch() {
        driverProgress.clear();
        Drivers.Phone phone = Drivers.phone(this);
        String problem = Drivers.deviceProblem(this);
        List<Drivers.Driver> have = Drivers.list(this);
        panel(() -> {
            driverGpu(phone, Drivers.judge(this, Drivers.BUNDLED, null, null));
            text(L.t("تعريفات Turnip من مطورين مستقلين على GitHub، لا من هذا المشروع. الأحدث ليس الأفضل بالضرورة، ولم نقس معظمها.",
                "Turnip drivers by independent developers on GitHub, not by this project. Newer is not always better, and we have not measured most of them."), 12, grey);
            if (problem != null) text(problem, 13, warn);
            driverSaid();
        });
        if (problem != null) return;
        DriverSources.Offer pick = Drivers.pick(this);
        if (pick != null) panel(() -> {
            head(L.t("مقترح للتنزيل على Adreno ", "Suggested download for Adreno ") + phone.gpu.adreno());
            text(L.t("التعريف الذي يقترحه محاكي Eden لهذا المعالج. لم نجرّب هذه اللعبة معه.", "The driver the Eden emulator suggests for this GPU. We have not tried this game with it."), 12, grey);
            offerRow(pick, have);
        });
        List<DriverSources.Offer> found = offers;
        if (found == null) {
            if (!driversWorking) button(L.t("ابحث عن تعريفات", "Look for drivers"), v -> findDrivers(false));
            return;
        }
        List<DriverMatch.Source> sources;
        try { sources = Drivers.sources(this); } catch (Exception e) { text(String.valueOf(e.getMessage()), 13, bad); return; }
        if (offersAge > DriverSources.FRESH_MS) text(L.t("تعذر التحديث، وهذه قائمة محفوظة من قبل.", "It could not be refreshed: this is the list kept from before."), 12, warn);
        for (DriverMatch.Source s : sources) {
            Map<String, List<DriverSources.Offer>> releases = new java.util.LinkedHashMap<>();
            for (DriverSources.Offer o : found) if (o.source.id.equals(s.id)) releases.computeIfAbsent(o.tag, k -> new ArrayList<>()).add(o);
            String error = sourceErrors.get(s.id), key = "driver.source." + s.id;
            fold(key, L.ltr(s.author), error != null ? error : L.ltr("github.com/" + s.repo), error != null ? warn : grey, () -> {
                if (error == null && releases.isEmpty()) text(L.t("لا توجد تعريفات مناسبة", "No suitable drivers"), 13, grey);
                int n = 0;
                boolean all = open.contains(key + ".all");
                for (List<DriverSources.Offer> r : releases.values()) if (all || n++ < 5) release(r, have);
                if (releases.size() > 5) more(key + ".all", L.t("كل الإصدارات", "All releases") + " (" + releases.size() + ")", () -> { });
            });
        }
        button(L.t("حدّث القائمة", "Refresh the list"), v -> findDrivers(true)).setEnabled(!driversWorking);
    }
    /** A package's file name without its ending; a long one may break after "_". */
    private static String shortName(String file) { return file.replaceFirst("(?i)(\\.adpkg)?\\.(zip|rar)$", "").replace("_", "_\u200B"); }
    private void release(List<DriverSources.Offer> files, List<Drivers.Driver> have) {
        DriverSources.Offer o = files.get(0);
        box(() -> {
            if (files.size() > 1) text(L.ltr(o.title.isEmpty() ? o.tag : o.title), 14, white).setTypeface(Typeface.DEFAULT_BOLD);
            else offerRow(o, have);
            String notes = firstLines(Updater.plainNotes(o.notes), 2);
            if (!notes.isEmpty()) { TextView t = text(notes, 12, grey); t.setMaxLines(3); t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG); }
            if (files.size() > 1) for (DriverSources.Offer f : files) offerRow(f, have);
        });
    }
    /** A file with its button: install, how far it is (touched again: cancel), or that it is there. The name opens what is known about it. */
    private void offerRow(DriverSources.Offer o, List<Drivers.Driver> have) {
        boolean there = false;
        for (Drivers.Driver d : have) there |= d.packageSha.equals(o.sha);
        final boolean installed = there, mine = o.sha.equals(driverAt), going = mine && driversWorking;
        DriverMatch.Facts f = Drivers.facts(this, o);
        DriverMatch.Verdict v = Drivers.judge(this, o);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        TextView name = new TextView(this);
        name.setText(driverLines(L.ltr(shortName(o.file)), white, L.ltr((f == null || f.mesa.isEmpty() ? "" : "Mesa " + f.mesa + " · ") + o.date + " · " + Saves.human(o.size)), grey, v.label(), color(v.level)));
        name.setTextSize(14);
        name.setPadding(0, dp(6), dp(8), dp(6));
        name.setOnClickListener(w -> offer(o, installed));
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        Button b = half(row, installed ? "✓ " + L.t("مثبّت", "Installed") : L.t("تثبيت", "Install"), w -> { if (going) driverCancel.set(true); else getDriver(o); });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
        bp.setMarginStart(dp(8));
        b.setLayoutParams(bp);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setEnabled(going || !installed && !driversWorking && v.level != DriverMatch.Level.UNSUPPORTED);
        if (b.isEnabled() && !going) { b.setBackground(Look.chosen(dp(1), 18)); b.setTextColor(Look.NIGHT); }
        if (going) b.setText(L.t("إلغاء", "Cancel"));
        page.addView(row, new LinearLayout.LayoutParams(-1, -2));
        if (mine && driverMessage != null) { TextView t = text(driverMessage, 13, driverColor); if (going) driverProgress.add(t); }
    }
    private void offer(DriverSources.Offer o, boolean installed) {
        if (!steady()) return;
        DriverMatch.Facts f = Drivers.facts(this, o);
        DriverMatch.Verdict v = Drivers.judge(this, o);
        Popup p = new Popup(this);
        p.setNegativeButton(L.t("إغلاق", "Close"), null).setNeutralButton("GitHub", (d, w) -> openPage(o.page()));
        if (!installed && v.level != DriverMatch.Level.UNSUPPORTED) p.setPositiveButton(L.t("نزّل وثبّت", "Download and install"), (d, w) -> getDriver(o));
        showLong(p, o.file, strangers() + "\n\n"
            + driverText(v, f == null || f.mesa.isEmpty() ? DriverMatch.versionIn(o.file + " " + o.title) : "Mesa " + f.mesa, o.source.author, o.source.repo, o.date, o.notes)
            + "\n" + L.t("الحجم: ", "Size: ") + L.ltr(Saves.human(o.size)) + "\nSHA-256: " + L.ltr(o.sha));
    }
    private String strangers() {
        return L.t("هذا برنامج من طرف آخر يعمل داخل التطبيق ويستطيع قراءة ملفاته، ومنها الحفظ. ثبّته فقط إن كنت تثق بمطوّره.",
            "This is another party's program. It runs inside the app and can read the app's files, saves included. Install it only if you trust its developer.");
    }
    /** Said once, before the first download; afterwards a touch on Install is enough. */
    private void getDriver(DriverSources.Offer o) {
        if (!steady() || driversWorking) return;
        Properties app = Mods.load(appState(this));
        if (app.getProperty(TRUST, "0").equals("1")) { fetchDriver(o); return; }
        new Popup(this).setTitle(L.ltr(o.file)).setMessage(strangers() + "\n\n" + L.t("المطوّر: ", "Made by: ") + L.ltr(o.source.author))
            .setNegativeButton(L.t("إلغاء", "Cancel"), null)
            .setPositiveButton(L.t("تثبيت", "Install"), (d, w) -> { act(io(() -> { app.setProperty(TRUST, "1"); Mods.store(appState(this), app); })); fetchDriver(o); }).show();
    }
    private void fetchDriver(DriverSources.Offer o) {
        String doing = L.t("جارٍ التنزيل: ", "Downloading: ") + L.ltr(o.file);
        long[] shown = {0};
        driverWork(o.sha, doing, () -> {
            Drivers.Driver d = Drivers.add(this, o, (done, total) -> {
                if (done < total && android.os.SystemClock.uptimeMillis() - shown[0] < 250) return;
                shown[0] = android.os.SystemClock.uptimeMillis();
                String line = done < total ? doing + " " + L.ltr(done * 100 / total + "%") : L.t("جارٍ الفحص…", "Checking…");
                ui.post(() -> { if (driversWorking) { driverMessage = line; for (TextView t : driverProgress) t.setText(line); } });
            }, driverCancel);
            ui.post(() -> added(d));
        });
    }
    /** Installed and not chosen: whether to use it is asked. */
    private void added(Drivers.Driver d) {
        driverSays(L.t("ثُبّت: ", "Installed: ") + L.ltr(d.name + " " + d.version), good);
        if (isDestroyed() || isFinishing()) return;
        new Popup(this).setTitle(L.t("هل تستعمله من التشغيل التالي؟", "Use it from the next start?"))
            .setMessage(L.ltr(d.name) + "\n\n" + L.t("إن لم يعمل يعود التطبيق من نفسه إلى التعريف السابق الآمن.", "If it does not work, the app goes back to a safe driver by itself."))
            .setNegativeButton(L.t("لاحقًا", "Later"), null).setPositiveButton(L.t("استعمله", "Use it"), (x, w) -> chooseDriver(d.id)).show();
    }

    // ---- comparing (DriverRuns.java) ----
    private void compareDrivers(String active, List<Drivers.Driver> ds) {
        text(L.t("العب السباق نفسه 3 مرات بكل تعريف: النسخة نفسها، والدقة وحد الإطارات ووضع أداء الهاتف نفسها، دون شحن، ومن حرارة متقاربة. لا يعرف التطبيق أي حلبة لعبت، فذلك عليك.",
            "Play the same race 3 times with each driver: same edition, resolution, frame limit and phone performance mode, not charging, starting from a similar temperature. The app cannot see which track you play: that part is yours."), 13, grey);
        Properties app = Mods.load(appState(this));
        toggleRow(L.t("قِس التشغيل التالي", "Measure the next start"), app.getProperty(MEASURE, "0").equals("1"), true, on -> io(() -> {
            if (on) app.setProperty(MEASURE, "1"); else app.remove(MEASURE);
            Mods.store(appState(this), app);
        }).run());
        List<Properties> runs = DriverRuns.list(new File(Mods.root(this), "perf")), ours = DriverRuns.of(runs, Drivers.BUNDLED);
        List<String> ids = new ArrayList<>();
        ids.add(Drivers.SYSTEM);
        for (Drivers.Driver d : ds) ids.add(d.id);
        boolean any = false;
        for (String id : ids) {
            List<Properties> theirs = DriverRuns.of(runs, id);
            if (theirs.isEmpty()) continue;
            any = true;
            text("1: " + L.name(Drivers.title(this, Drivers.BUNDLED)) + "\n2: " + L.name(Drivers.title(this, id)), 13, white);
            DriverRuns.Table t = DriverRuns.compare(ours, theirs);
            if (t == null) { text(L.t("لا سباقين بالظروف نفسها بعد.", "No two races under the same conditions yet."), 13, warn); continue; }
            status(L.t("سباقات متشابهة", "Similar races"), L.ltr("1: " + t.a.size() + "   2: " + t.b.size()), t.enough ? good : warn);
            for (String[] r : t.rows) status(r[0], L.ltr("1: " + r[1] + "   2: " + r[2]), grey);
            text(t.result, 13, t.enough ? white : warn);
        }
        if (!any) text(L.t("لا سباقات مقيسة بتعريف آخر بعد.", "No measured races with another driver yet."), 13, grey);
    }
    // ---- the shader cache as a file (ShaderCache.java); deleting it is under Settings ----
    private static volatile boolean cacheWorking;
    private static String cacheMessage;
    private static int cacheColor;
    private void shaderCache(GameInfo game) {
        head(L.t("ذاكرة الـ Shaders المؤقتة", "Shader cache"));
        boolean known = game.usa() || GameInfo.EUROPE.equals(game.title), running = Game.current != null && Game.current.running();
        long size = known ? Saves.size(ShaderCache.folder(new File(getFilesDir(), "user"), game.title)) : 0;
        status(L.t("لهذه النسخة", "For this edition"), size > 0 ? Saves.human(size) : L.t("لم تُبنَ بعد", "Not built yet"), size > 0 ? good : grey);
        if (cacheMessage != null) text(cacheMessage, 13, cacheColor);
        button(L.t("تصدير ذاكرة الـ Shaders…", "Export shader cache…"), v -> pickCache(EXPORT_CACHE, new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .setType("application/zip").putExtra(Intent.EXTRA_TITLE, ShaderCache.fileName(game.title, new Date())))).setEnabled(size > 0 && !running); // not greyed while working: the focus would leave it
        button(L.t("استيراد ذاكرة الـ Shaders…", "Import shader cache…"), v -> pickCache(IMPORT_CACHE, new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .setType("*/*"))).setEnabled(known && !running);
        if (running) text(L.t("اللعبة تعمل: التصدير والاستعادة متوقفان حتى تخرج منها.", "The game is running: export and restore are off until you leave it (Exit Game)."), 12, warn);
        details("cache.more", () -> text(L.t("ما جهّزته اللعبة من الرسوم لهذا الهاتف، في ملف zip واحد تعيده بعد حذفها أو بعد إعادة تثبيت التطبيق. تناسب النسخة نفسها من اللعبة ومعالج الرسوم نفسه فقط، ويُفحص كل ملف قبل الاستبدال. ",
                "What the game has prepared to draw on this phone, as one zip file to put back after deleting it or reinstalling the app. It fits only the same edition and the same GPU, and every file is checked before anything is replaced. ")
            + L.t("صُنعت من Shaders لعبتك أنت: احتفظ بها لنفسك ولا تنشرها.", "It is made from your own game's shaders: keep it for yourself, do not publish it."), 12, grey));
    }
    private void pickCache(int code, Intent i) {
        if (cacheWorking) return;
        try { startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE), code); }
        catch (android.content.ActivityNotFoundException e) { cacheSays(L.t("خطأ: لا يوجد منتقي مجلدات في هذا الجهاز", "Error: this device has no folder picker"), warn); }
    }
    private void cacheSays(String m, int color) { cacheMessage = m; cacheColor = color; build(); }
    /** The picked file, on a thread: the cache written to it and read back, or it checked and then asked about. */
    private void cacheFile(android.net.Uri uri, boolean export) {
        String title = GameInfo.read(this).title;
        if (cacheWorking || title.isEmpty()) return;
        cacheWorking = true;
        String doing = export ? L.t("جارٍ التصدير…", "Exporting…") : L.t("جارٍ فحص الملف…", "Checking the file…"), app = versionName();
        cacheSays(doing, grey);
        File live = ShaderCache.folder(new File(getFilesDir(), "user"), title);
        long[] shown = {0};
        ShaderCache.Progress progress = n -> {
            if (android.os.SystemClock.uptimeMillis() - shown[0] < 700) return;
            shown[0] = android.os.SystemClock.uptimeMillis();
            runOnUiThread(() -> { if (cacheWorking && current.equals("drivers")) cacheSays(doing + " " + n, grey); });
        };
        new Thread(() -> {
            ShaderCache.Info info = null;
            String error = null;
            try {
                if (export) {
                    java.io.OutputStream out = getContentResolver().openOutputStream(uri, "wt");
                    if (out == null) throw new java.io.IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + uri.getLastPathSegment());
                    ShaderCache.export(live, title, app, new Date(), out, progress);
                }
                java.io.InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) throw new java.io.IOException(L.t("لا يمكن القراءة", "Cannot read"));
                info = export ? ShaderCache.read(in, title, null, null, progress) : ShaderCache.stage(in, title, live, progress);
            } catch (Exception e) { error = e.getMessage() == null ? e.toString() : e.getMessage(); }
            final ShaderCache.Info m = info;
            final String bad = error;
            runOnUiThread(() -> {
                cacheWorking = false;
                if (bad != null) cacheSays((export ? L.t("خطأ: لم يكتمل التصدير: ", "Error: the export did not finish: ") : L.t("خطأ: لم يتم الاستيراد: ", "Error: not imported: ")) + bad
                    + (export ? "" : ". " + L.t("لم يتغير شيء.", "Nothing was changed.")), warn);
                else if (export) cacheSays(L.t("تم التصدير وفُحص الملف: ", "Exported, and the file was checked: ") + m.files + L.t(" ملف (", " files (") + L.ltr(Saves.human(m.bytes)) + ")", good);
                else askCache(live, m);
            });
        }, "shader-cache").start();
    }
    private void askCache(File live, ShaderCache.Info m) {
        cacheSays(null, grey);
        if (isFinishing() || isDestroyed()) { ShaderCache.recover(live); return; }
        long now = Saves.size(live);
        new Popup(this).setTitle(L.t("استيراد ذاكرة الـ Shaders؟", "Import this shader cache?"))
            .setMessage(L.t("التاريخ: ", "Date: ") + L.ltr(m.exported) + "\n" + L.t("إصدار التطبيق: ", "App version: ") + L.ltr(m.app) + "\n"
                + L.t("الملفات: ", "Files: ") + m.files + " (" + L.ltr(Saves.human(m.bytes)) + ")\n\n"
                + L.t("تحل محل الذاكرة الحالية لهذه النسخة", "It replaces this edition's present cache") + (now > 0 ? " (" + L.ltr(Saves.human(now)) + "). " : ". ")
                + L.t("لا يمس الحفظ. استورد فقط ملفًا صدّرته أنت أو تثق بصاحبه.", "Saves are not touched. Import only a file you exported yourself or whose maker you trust."))
            .setNegativeButton(L.t("إلغاء", "Cancel"), (d, w) -> ShaderCache.recover(live))
            .setOnCancelListener(d -> ShaderCache.recover(live))
            .setPositiveButton(L.t("استيراد", "Import"), (d, w) -> {
                try {
                    if (Game.current != null && Game.current.running()) throw new java.io.IOException(L.t("اللعبة تعمل: التصدير والاستعادة متوقفان حتى تخرج منها.", "The game is running: export and restore are off until you leave it (Exit Game)."));
                    ShaderCache.put(live);
                    cacheSays(L.t("تم الاستيراد. تستعملها اللعبة من التشغيل القادم.", "Imported. The game uses it from its next start."), good);
                } catch (java.io.IOException e) {
                    ShaderCache.recover(live);
                    cacheSays(L.t("خطأ: لم يتم الاستيراد: ", "Error: not imported: ") + e.getMessage(), warn);
                }
            }).show();
    }
    /** A driver's name, and under it smaller lines (text, colour, text, colour…); the empty ones are left out. */
    private CharSequence driverLines(String name, int color, Object... more) {
        android.text.SpannableStringBuilder s = new android.text.SpannableStringBuilder(name);
        s.setSpan(new android.text.style.ForegroundColorSpan(color), 0, s.length(), 0);
        for (int i = 0; i < more.length; i += 2) {
            if (((String) more[i]).isEmpty()) continue;
            int from = s.append("\n").length();
            s.append((String) more[i]);
            s.setSpan(new android.text.style.ForegroundColorSpan((Integer) more[i + 1]), from, s.length(), 0);
        }
        if (s.length() > name.length() + 1) s.setSpan(new android.text.style.RelativeSizeSpan(0.86f), name.length() + 1, s.length(), 0); // line ends too: even spacing
        return s;
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if ((request == PICK_GAME || request == PICK_BOOT || request == PICK_GAME_US || request == PICK_GAME_EU) && result == RESULT_OK && data != null && data.getData() != null) { picked(request, data.getData()); return; }
        if (request == EXPORT_SAVES) { if (result == RESULT_OK && data != null && data.getData() != null) exportSaves(data.getData()); return; }
        if (request == EXPORT_EDITION) { if (result == RESULT_OK && data != null && data.getData() != null) exportEdition(data.getData()); return; }
        if (request == RESTORE_EDITION) { if (result == RESULT_OK && data != null && data.getData() != null) restorePicked(data.getData()); return; }
        if (request == EXPORT_CACHE || request == IMPORT_CACHE) { if (result == RESULT_OK && data != null && data.getData() != null) cacheFile(data.getData(), request == EXPORT_CACHE); return; }
        if (request == PICK_PICTURE) { if (result == RESULT_OK && data != null && data.getData() != null) pictureChosen(data.getData()); return; }
        if (request == PICK_MOD) { if (result == RESULT_OK && data != null && data.getData() != null) addMod(data.getData()); return; }
        if (request != PICK_DRIVER || result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri picked = data.getData();
        driverWork(L.t("جارٍ الفحص…", "Checking…"), () -> { Drivers.Driver d = Drivers.add(this, picked); ui.post(() -> added(d)); });
    }

    /** Saves -> a picked folder (SaveExport), on a thread, with progress in the Saves page. */
    private static volatile boolean exporting;
    private void exportSaves(android.net.Uri tree) {
        if (exporting || backupWorking) return;
        exporting = true;
        saveMessage = L.t("جارٍ التصدير…", "Exporting…");
        build();
        new Thread(() -> {
            String m;
            try {
                SaveExport.Result r = SaveExport.export(this, tree, (done, total, name) -> runOnUiThread(() -> {
                    saveMessage = L.t("جارٍ التصدير ", "Exporting ") + done + " / " + total + ": " + name;
                    if (current.equals("saves")) build();
                }));
                m = L.t("تم التصدير: ", "Exported: ") + r.files + L.t(" ملف (", " files (") + Saves.human(r.bytes) + L.t(") إلى المجلد الجديد ", ") to the new folder ") + r.folder
                  + L.t(". طابقت كل نسخة أصلها (SHA-256)، والقائمة في SHA256SUMS.txt. لم يُغيَّر أي حفظ.", ". Every copy matched its original (SHA-256); the list is in SHA256SUMS.txt. No save was changed.");
            } catch (Exception e) {
                m = L.t("خطأ: توقف التصدير: ", "Error: the export stopped: ") + e.getMessage() + L.t(". لم يُغيَّر أي حفظ؛ المجلد الجزئي يمكن حذفه.", ". No save was changed; the partial folder can be deleted.");
            }
            final String msg = m;
            runOnUiThread(() -> { exporting = false; saveMessage = msg; build(); });
        }).start();
    }

    // ---- Touch Controls: the layouts (Controls.java) and their editor ----
    private void controls() {
        head(L.t("أزرار اللمس", "Touch controls"));
        String active = Controls.active(this);
        RadioGroup g = new RadioGroup(this);
        for (int i = 0; i < Controls.LAYOUTS.length; ++i)
            radio(g, 600 + i, Controls.layoutName(i) + (Controls.changed(this, Controls.LAYOUTS[i]) ? L.t(" (معدّل)", " (changed)") : ""), Controls.LAYOUTS[i].equals(active));
        g.setOnCheckedChangeListener((grp, id) -> act(io(() -> { Controls.setActive(this, Controls.LAYOUTS[id - 600]); build(); })));
        page.addView(g);
        text(L.t("هذا التخطيط لكل الأزرار. أما عرض القيادة فله أزراره، والمحرر يفتح ما تستعمله في السباق.", "This layout is for all the buttons. The driving view has its own, and the editor opens what you use in a race."), 12, grey);
        button(L.t("فتح محرر أزرار اللمس", "Open the touch controls editor"), v -> startActivity(new Intent(this, ControlsEditor.class)));
        button(L.t("اختيار أزرار التثبيت باللمس", "Choose the Sticky Hold buttons"), v -> startActivity(new Intent(this, ControlsEditor.class).putExtra(ControlsEditor.TAB, "sticky")));
        button(L.t("استعادة التخطيط المختار إلى شكله الأصلي", "Restore the chosen layout to its original form"), v ->
            confirm(L.t("استعادة التخطيط؟", "Reset the layout?"), Controls.layoutName(java.util.Arrays.asList(Controls.LAYOUTS).indexOf(active)) + "\n" + L.t("يعود كل زر إلى مكانه وحجمه الأصليين.", "Every button returns to its original place and size.")
                + "\n" + L.t("ويعود التثبيت باللمس إلى الزر ✕ وحده.", "Sticky Hold goes back to ✕ alone."),
                () -> { Controls.reset(this, active); build(); }));
        text(L.t("في المحرر: المس زرًا لاختياره واسحبه، وغيّر حجمه وشفافيته وإظهاره. ", "In the editor: touch a button to choose it and drag it; change its size, opacity and visibility. ")
             + L.t("يُحفظ كل تعديل تلقائيًا، والأزرار المتداخلة تظهر بالأحمر. زر ☰ يفتح قائمة الإيقاف (ومنها المحرر و«الخروج من اللعبة») ولا يُخفى.", "Every change is saved by itself; overlapping buttons turn red. The ☰ button opens the pause menu (with the editor and Exit Game) and cannot be hidden."), 12, grey);
    }

    // ---- steering by tilting the phone (Tilt.java) ----
    private void tilt() {
        head(L.t("التوجيه بميلان الهاتف", "Steer by tilting the phone"));
        if (!Tilt.possible(this)) { text(L.t("لا يوجد في هذا الهاتف حساس حركة.", "This phone has no motion sensor."), 14, grey); return; }
        Properties app = Mods.load(appState(this));
        boolean on = Tilt.on(app);
        toggleRow(L.t("أمِل الهاتف يمينًا أو يسارًا لتلف", "Tilt the phone right or left to turn"), on, true, to -> set(Tilt.ON, to ? "1" : "0"));
        if (on) {
            text(L.t("حساسية الميلان: ", "Tilt sensitivity: ").trim(), 14, white);
            RadioGroup g = new RadioGroup(this);
            for (int i = 0; i < Tilt.FULL.length; ++i) radio(g, 640 + i, Tilt.feelName(i), i == Tilt.feel(app));
            g.setOnCheckedChangeListener((grp, id) -> set(Tilt.FEEL, "" + (id - 640)));
            page.addView(g);
            if (Tilt.centre(app) != 0) button(L.t("أعد الاتجاه المستقيم إلى الوضع الأفقي", "Make level straight ahead again"), v -> set(Tilt.CENTRE, "0"));
        }
        text(L.t("يعمل أثناء السباق فقط. كلما زاد الميل زادت حدة اللفة. الإصبع على العصا اليسرى ويد التحكم لهما الأولوية. أثناء السباق اسحب من الحافة اليمنى لتغييره أو لضبط الاتجاه المستقيم.",
                 "Works during races only. The more you tilt, the sharper the turn. A finger on the left stick and a controller come first. In a race, swipe in from the right edge to change it or to set what is straight ahead."), 13, grey);
        if (on) text(L.t("زر «القيادة الآلية» يحل محل ON/OFF أثناء السباق: لمسة تُبقي ✕ مضغوطًا، ثم يختفي الزر بعد ثانيتين. لإيقافها المس مكانه ليعود، ثم المسه مرة أخرى. والفرامل توقف التسارع ما دمت تضغطها.",
                         "The Auto-drive button takes the place of ON/OFF during a race: one touch keeps ✕ pressed, and the button goes away after two seconds. To stop it, touch its place to bring it back, then touch it again. The brake stops the gas for as long as you press it."), 13, grey);
    }
    /** What is on the screen during a race, and how it looks (Controls.java, PadArt.java). */
    private void driving() {
        head(L.t("الأزرار أثناء السباق", "Buttons during a race"));
        Properties app = Mods.load(appState(this));
        RadioGroup g = new RadioGroup(this);
        for (int v : new int[] {Controls.DRIVE, Controls.ALL, Controls.NOTHING}) radio(g, 650 + v, Controls.viewName(v), v == Controls.view(app));
        g.setOnCheckedChangeListener((grp, id) -> set(Controls.VIEW, "" + (id - 650)));
        page.addView(g);
        toggleRow(L.t("تسارع تلقائي", "Auto-accelerate"), Controls.auto(app), true, to -> set(Controls.AUTO, to ? "1" : "0"));
        toggleRow(L.t("أزرار بأيقونات السباق", "Racing icons on the buttons"), PadArt.racing(app), true, to -> set(PadArt.LOOK, to ? "racing" : "plain"));
        toggleRow(L.t("شاشة أنظف: الأزرار المستعملة فقط", "Clean screen: only the buttons in use"), Controls.few(app), true, to -> set(Controls.MENUS, to ? "few" : "all"));
        text(L.t("عرض القيادة: القفز في الزاويتين، والأسلحة والفرامل والكاميرا وزر التوقف، والبقية مخفية. التسارع التلقائي يضغط ✕ عنك في عرض القيادة، ومن دون أزرار إن كان التوجيه بالميلان مفعّلًا، والفرامل توقفه ما دمت تضغطها. لتبديل العرض أثناء اللعب اسحب من الحافة اليمنى، أو المس الزر الصغير أعلى الشاشة.",
                 "Driving view: a jump in each corner, the weapon, the brake, the camera and the pause button, and nothing else. Auto-accelerate presses ✕ for you in the driving view, and with no buttons while steering by tilt is on; the brake stops it for as long as you press it. To change the view while you play, swipe in from the right edge or touch the small button at the top."), 13, grey);
    }
    private void set(String key, String value) {
        act(io(() -> { Properties a = Mods.load(appState(this)); a.setProperty(key, value); Mods.store(appState(this), a); build(); }));
    }

    // ---- Mods (Mods.java) ----
    private static volatile boolean modsWorking; // of the app, not of one start screen: the phone may be turned meanwhile
    private static String modMessage;
    private static int modColor;
    private void modSays(String m, int color) { modMessage = m; modColor = color; Launcher l = front(); if (l != null && l.page != null) l.build(); }
    /** Work on an added mod on a thread, one at a time. What it ends with is said on the page. */
    private void modWork(String doing, Job work) {
        if (modsWorking) return;
        modsWorking = true;
        modSays(doing, grey);
        new Thread(() -> {
            String error = null;
            try { work.run(); } catch (Exception | OutOfMemoryError e) { error = e.getMessage() == null ? String.valueOf(e) : e.getMessage(); }
            final String bad = error;
            ui.post(() -> { modsWorking = false; if (bad != null) modSays(L.t("لم يتم: ", "Not done: ") + bad, warn); else modSays(modMessage != null && modMessage.equals(doing) ? null : modMessage, modColor); if (modMessage != null) { Launcher l = front(); if (l != null && !l.browsing() && l.scroll != null) l.scroll.post(() -> l.scroll.scrollTo(0, 0)); } }); // what it ended with stands at the top
        }, "mods").start();
    }
    private void addMod(android.net.Uri zip) {
        android.content.Context ctx = getApplicationContext();
        modWork(L.t("جارٍ فحص المود…", "Checking the mod…"), () -> added(ctx, Mods.unpack(ctx, zip)));
    }
    /** Puts an unpacked mod in its place, or asks where a mod of its name is there. On modWork's thread. */
    private void added(android.content.Context ctx, ModPackage.Added a) throws Exception {
        File place = Mods.place(Mods.root(ctx), a, GameInfo.read(ctx).title);
        String there;
        try { there = Mods.installed(place); } catch (Exception e) { Saves.deleteTree(a.dir); throw e; }
        if (there == null) { placeMod(ctx, a, place); return; }
        ui.post(() -> {
            Launcher l = front();
            modMessage = null;
            if (l == null) { Saves.deleteTree(a.dir); return; }
            l.askReplace(a, place, there);
        });
    }
    private void placeMod(android.content.Context ctx, ModPackage.Added a, File place) throws Exception {
        Mods.add(Mods.root(ctx), a, place);
        String not = null; // a mod of the other edition is kept for it, and cannot be turned on with this game
        for (Mods.Mod m : Mods.list(ctx)) if (place.equals(m.dir) && m.problem != null) not = m.problem;
        final String why = not;
        ui.post(() -> { modMessage = L.t("أُضيف المود، وهو متوقف حتى تشغّله: ", "The mod was added; it is off until you turn it on: ") + L.ltr(a.pack.plain ? a.pack.name : a.pack.name + " " + a.pack.version); modColor = good; if (why != null) { modMessage = L.ltr(a.pack.name) + "\n" + L.t("غير متاح — ", "Not available — ") + why; modColor = warn; } Launcher l = front(); if (l != null) l.open.remove(BROWSE); });
    }
    private void askReplace(ModPackage.Added a, File place, String there) {
        android.content.Context ctx = getApplicationContext();
        AlertDialog ask = new Popup(this).setTitle(L.t("هذا المود مضاف من قبل. هل تستبدله؟", "This mod is already added. Replace it?"))
            .setMessage(L.ltr(a.pack.name) + (a.pack.plain ? "" : "\n" + L.ltr(there + "  →  " + a.pack.version)))
            .setPositiveButton(L.t("استبدال", "Replace"), (d, w) -> modWork(L.t("جارٍ فحص المود…", "Checking the mod…"), () -> placeMod(ctx, a, place)))
            .setNegativeButton(L.t("إلغاء", "Cancel"), (d, w) -> Saves.deleteTree(a.dir)).create();
        ask.setOnCancelListener(d -> Saves.deleteTree(a.dir));
        ask.show();
        Popup.direct(ask);
    }
    /** The options of an added mod, as its author named them. They are used from the next PLAY, which makes the mod's files again. */
    private void modOptions(Mods.Mod m) {
        String row = "";
        int id = 500;
        for (ModPackage.Option o : m.pack.options.values()) {
            String at = m.values.get(o.key);
            if (o.toggle) {
                if (!o.row.isEmpty() && !o.row.equals(row)) text(L.ltr(o.row), 15, white).setTypeface(Typeface.DEFAULT_BOLD);
                row = o.row;
                toggleRow(L.ltr(o.column.isEmpty() ? o.label : o.column), at.equals("true"), !modsWorking, to -> setModOption(m, o, to ? "true" : "false"));
            } else {
                row = "";
                text(L.ltr(o.label), 15, white).setTypeface(Typeface.DEFAULT_BOLD);
                if (!o.description.isEmpty()) text(L.ltr(o.description), 12, grey);
                List<String> values = new java.util.ArrayList<>(o.choices.keySet());
                RadioGroup g = new RadioGroup(this);
                final int from = id;
                for (String v : values) radio(g, id++, L.ltr(o.choices.get(v)), v.equals(at)).setEnabled(!modsWorking);
                g.setOnCheckedChangeListener((grp, picked) -> act(() -> setModOption(m, o, values.get(picked - from))));
                page.addView(g);
                continue;
            }
            if (!o.description.isEmpty()) text(L.ltr(o.description), 12, grey);
        }
    }
    private void setModOption(Mods.Mod m, ModPackage.Option o, String value) {
        if (!steady()) { build(); return; }
        io(() -> Mods.setOption(this, m, o.key, value)).run();
        build();
    }

    private void mods() {
        if (modMessage != null) text(modMessage, 13, modColor);
        button("⬇  " + L.t("تصفّح مودات GameBanana", "Browse mods on GameBanana"), v -> {
            if (!steady()) return;
            open.add(BROWSE);
            scrollAt.remove("saves/mods/" + BROWSE);
            if (!modsWorking) modMessage = null;
            build();
            if (modOffers == null) findMods();
        });
        button("＋  " + L.t("إضافة مود من ملف ZIP أو RAR", "Add a mod from a ZIP or RAR file"), v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"); // many file apps do not call a ZIP or RAR file one
            act(() -> startActivityForResult(i, PICK_MOD));
        }).setEnabled(!modsWorking);
        text(L.t("المدعوم: شخصيات ومضامير وأصوات وصور وتعديلات للواجهة وكود اللعبة، بصيغة OCTR Mod Package 2 أو كملفات ⁦.pak⁩ وحدها، لنسخة لعبتك.",
            "Supported: characters, tracks, sounds, pictures, and changes to the interface or the game's code, in the OCTR Mod Package 2 format or as .pak files alone, for your game's edition."), 12, grey);
        List<Mods.Mod> mods = Mods.list(this);
        if (mods.isEmpty()) text(L.t("لا توجد مودات في ", "No mods in ") + Mods.root(this) + "/" + Mods.modsFolder(GameInfo.read(this).title), 14, grey);
        for (Mods.Mod m : mods) {
            Switch s = new Switch(this);
            s.setText((Mods.arabicText(Mods.name(m)) ? Mods.name(m) : L.ltr(Mods.name(m))) + (m.version.isEmpty() ? "" : "  " + L.ltr("v" + m.version)));
            s.setTextColor(white);
            s.setTextSize(17);
            s.setChecked(m.enabled && m.problem == null);
            s.setEnabled(m.problem == null && !modsWorking);
            s.setOnCheckedChangeListener((v, on) -> {
                if (!steady()) { build(); return; }                                  // moved under the finger: put the switch back
                if (!on) { act(io(() -> { Mods.setEnabled(this, m.id, false); build(); })); return; } // turning off needs no question
                AlertDialog ask = new Popup(this).setTitle(L.t("تفعيل «", "Turn on “") + Mods.name(m) + L.t("»؟", "”?"))
                    .setMessage(L.t("يغيّر هذا المود اللعبة أثناء التشغيل، ويبقى مفعّلًا حتى توقفه.", "This mod changes the game while it runs, and stays on until you turn it off.")
                        + (m.pack != null ? "\n" + L.t("هذا المود من خارج المشروع، وقد يضع كودًا برمجيًا في اللعبة. شغّله فقط إن كنت تثق بمصدره.", "This mod is not from this project and may put program code into the game. Turn it on only if you trust where it came from.") : "")
                        + (m.save.equals("separate") ? L.t("\nيستعمل ملف حفظ منفصلًا ولا يمس حفظك.", "\nIt uses a separate save file and does not touch your save.") : ""))
                    .setPositiveButton(L.t("تفعيل", "Turn on"), (d, w) -> {
                        android.content.Context ctx = getApplicationContext();
                        if (m.pack != null) modWork(L.t("جارٍ تجهيز المود من ملفات لعبتك…", "Preparing the mod from your game's files…"), () -> Mods.turnOn(ctx, m));
                        else act(io(() -> { Mods.setEnabled(this, m.id, true); build(); }));
                    })
                    .setNegativeButton(L.t("إلغاء", "Cancel"), (d, w) -> build()).create();
                ask.setOnCancelListener(d -> build());
                ask.setCanceledOnTouchOutside(false);
                ask.show();
                Popup.direct(ask);
            });
            s.setPadding(0, dp(14), 0, 0); // space above each mod, so a mod's status line never reads as the next mod's
            page.addView(s);
            // The description in the interface's language (description_ar for Arabic, description for the rest), laid
            // out in its own direction: an Arabic text keeps right to left even in an English page (older packages).
            String about = Mods.about(m);
            if (!about.isEmpty()) {
                TextView a = text(about, 13, grey);
                boolean rtl = Mods.arabicText(about);
                a.setTextDirection(rtl ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
                a.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
                a.setLayoutDirection(rtl ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
                a.setPadding(0, dp(2), 0, 0);
            }
            StringBuilder d = new StringBuilder();
            if (!m.author.isEmpty()) d.append(L.t("المؤلف: ", "Author: ")).append(m.author).append('\n');
            if (m.save.equals("separate")) d.append(L.t("يستعمل ملف حفظ منفصلًا (\u2066saves/mods-…\u2069)، ولا يمس حفظك الأصلي. أول مرة تظهر اتفاقية الترخيص فيه.", "Uses a separate save file (saves/mods-…) and does not touch your own save. The licence agreement shows in it the first time.")).append('\n');
            d.append(L.t("الحالة: ", "Status: ")).append(m.problem != null ? L.t("غير متاح — ", "Not available — ") + m.problem : m.enabled ? L.t("مفعّل", "On") : L.t("متوقف", "Off"));
            TextView st = text(d.toString(), 13, m.problem != null ? warn : grey);
            st.setPadding(0, dp(2), 0, dp(8));
            if (m.pack == null) continue;
            ModCheck.Result lacks = m.problem != null || m.made == null ? null : ModCheck.kept(m.made);
            if (lacks != null && !lacks.missing.isEmpty()) {
                StringBuilder what = new StringBuilder();
                int n = 0;
                for (String f : lacks.missing.keySet()) if (n++ < 3) what.append('\n').append(L.ltr(ModCheck.shown(f)));
                text(L.t("المود ناقص: يحتاج ملفات ليست فيه ولا في لعبتك، وقد لا ينتهي تحميل مضماره أبدًا:", "This mod is incomplete: it needs files that neither it nor your game has, and its track may never finish loading:") + what + (n > 3 ? "\n+" + (n - 3) : ""), 12, warn);
            }
            if (lacks != null && !lacks.replaced.isEmpty()) text(L.t("ينقص المود رمزٌ لقائمة المضامير، فيظهر رمز من رموز اللعبة بدله.", "The mod lacks a track-select icon; one of the game's own is shown instead."), 12, grey);
            if (m.anyEdition && m.problem == null) text(L.t("لا يذكر هذا المود نسخة اللعبة التي صُنع لها.", "This mod does not say which edition of the game it was made for."), 12, grey);
            if (!m.pack.options.isEmpty() && m.problem == null) more("mod." + m.id, L.t("خيارات المود", "Mod options"), () -> {
                modOptions(m);
                text(L.t("تُطبَّق الخيارات عند اللعب التالي.", "The options are used from the next PLAY."), 12, grey);
            });
            button(L.t("حذف المود", "Delete the mod"), v -> confirm(L.t("حذف المود؟", "Delete the mod?"), L.ltr(m.name) + "\n" + L.t("تُحذف ملفات المود وخياراته. يبقى حفظه المنفصل.", "The mod's files and options are deleted. Its separate save stays."),
                () -> { modMessage = null; io(() -> Mods.remove(this, m)).run(); build(); })).setEnabled(!modsWorking);
        }
        button(L.t("إيقاف كل المودات", "Turn off all mods"), v -> act(io(() -> { Mods.disableAll(this); build(); })));
    }

    // ---- mods on GameBanana (ModSource.java) ----
    private static final String BROWSE = "mod.browse";
    private static final int SHOWN = 12;
    private static List<ModSource.Offer> modOffers; // null: not looked for yet
    private static String modKind = "", modAt = "";
    private static int modsShown = SHOWN;
    private static final java.util.concurrent.atomic.AtomicBoolean modCancel = new java.util.concurrent.atomic.AtomicBoolean();
    private final List<TextView> modProgress = new ArrayList<>(); // on screen: what shows how far a download is
    private boolean browsing() { return current.equals("saves") && savesTab.equals("mods") && open.contains(BROWSE); }

    private void findMods() {
        if (modsWorking) return;
        android.content.Context ctx = getApplicationContext();
        modAt = "";
        modCancel.set(false);
        modWork(L.t("جارٍ البحث…", "Looking…"), () -> {
            if (!Updater.online(ctx)) throw new Exception(L.t("لا اتصال بالإنترنت.", "No internet connection."));
            List<ModSource.Offer> all = ModSource.list(ModSource.SITE, modCancel);
            ui.post(() -> { modOffers = all; modsShown = SHOWN; });
        });
    }
    private void modBrowse() {
        modProgress.clear();
        panel(() -> {
            text(L.t("مودات من صنع لاعبين مستقلين، لا من هذا المشروع، ولم نجرّبها. نزّل ما تثق به فقط: قد يضع المود كودًا برمجيًا في اللعبة.",
                "Mods by independent players, not by this project, and not tried by us. Download only what you trust: a mod may put program code into the game."), 13, grey);
            text(L.t("يفحص التطبيق كل ملف بعد تنزيله، ويضيفه متوقفًا. معظمها للنسخة الأمريكية.", "The app checks each file after the download and adds it turned off. Most are for the USA edition."), 13, grey);
            if (modMessage != null && modAt.isEmpty()) text(modMessage, 14, modColor);
        });
        List<ModSource.Offer> all = modOffers;
        if (all == null) {
            if (!modsWorking) button(L.t("ابحث عن مودات", "Look for mods"), v -> findMods());
            return;
        }
        View gap = new View(this);
        page.addView(gap, new LinearLayout.LayoutParams(-1, dp(10)));
        chips(new String[] {"", "Characters", "Tracks", "Display & Interface", "+"},
            new String[] {L.t("الكل", "All"), L.t("شخصيات", "Characters"), L.t("مضامير", "Tracks"), L.t("واجهة", "Interface"), L.t("أخرى", "Other")}, modKind, k -> { modKind = k; modsShown = SHOWN; });
        List<ModSource.Offer> some = new ArrayList<>();
        for (ModSource.Offer o : all) if (modKind.isEmpty() || modKind.equals("+") ? modKind.isEmpty() || !o.kind.equals("Characters") && !o.kind.equals("Tracks") && !o.kind.equals("Display & Interface") : o.kind.equals(modKind)) some.add(o);
        for (ModSource.Offer o : some.subList(0, Math.min(modsShown, some.size()))) box(() -> {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new TextView(this);
            ModSource.Upload newest = o.files.isEmpty() ? null : o.files.get(0);
            name.setText(driverLines(L.ltr(o.name), white, L.ltr(o.author + " · " + day(o.date) + (newest == null ? "" : " · " + Saves.human(newest.size))), grey,
                o.sensitive ? L.t("محتوى حساس حسب الموقع", "Sensitive content, says the site") : "", warn));
            name.setTextSize(14);
            name.setPadding(0, dp(6), dp(8), dp(6));
            name.setOnClickListener(v -> { if (steady()) openPage(o.page()); });
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            if (o.files.size() == 1) modButton(row, newest);
            page.addView(row, new LinearLayout.LayoutParams(-1, -2));
            if (o.files.isEmpty()) text(L.t("لا ملف يمكن تنزيله من هنا.", "No file that can be downloaded here."), 12, grey);
            if (o.files.size() == 1) modSaid(newest);
            else for (ModSource.Upload f : o.files) {
                LinearLayout line = new LinearLayout(this);
                line.setGravity(Gravity.CENTER_VERTICAL);
                TextView t = new TextView(this);
                t.setText(L.ltr(shortName(f.name) + " · " + day(f.date) + " · " + Saves.human(f.size)));
                t.setTextSize(12);
                t.setTextColor(grey);
                t.setPadding(0, dp(4), dp(8), dp(4));
                line.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
                modButton(line, f);
                page.addView(line, new LinearLayout.LayoutParams(-1, -2));
                modSaid(f);
            }
        });
        if (some.size() > modsShown) button(L.t("أظهر المزيد", "Show more") + " (" + (some.size() - modsShown) + ")", v -> { if (!steady()) return; modsShown += SHOWN; build(); });
        text(L.t("المس اسم المود لفتح صفحته في GameBanana.", "Touch a mod's name to open its page on GameBanana."), 12, grey);
        button(L.t("حدّث القائمة", "Refresh the list"), v -> findMods()).setEnabled(!modsWorking);
    }
    private static String day(long seconds) { return new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(new java.util.Date(seconds * 1000)); }
    private void modButton(LinearLayout row, ModSource.Upload f) {
        boolean going = modsWorking && modAt.equals(f.md5);
        Button b = half(row, going ? L.t("إلغاء", "Cancel") : f.opens() ? L.t("أضف", "Add") : f.type(), v -> { if (going) modCancel.set(true); else if (steady()) fetchMod(f); });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginStart(dp(8));
        b.setLayoutParams(p);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setEnabled(going || !modsWorking && f.opens());
        if (b.isEnabled() && !going) { b.setBackground(Look.chosen(dp(1), 18)); b.setTextColor(Look.NIGHT); }
    }
    private void modSaid(ModSource.Upload f) { if (modMessage != null && modAt.equals(f.md5)) { TextView t = text(modMessage, 13, modColor); if (modsWorking) modProgress.add(t); } }
    private void fetchMod(ModSource.Upload f) {
        if (modsWorking) return;
        android.content.Context ctx = getApplicationContext();
        String doing = L.t("جارٍ التنزيل: ", "Downloading: ") + L.ltr(f.name);
        long[] shown = {0};
        modAt = f.md5;
        modCancel.set(false);
        modWork(doing, () -> {
            if (!Updater.online(ctx)) throw new Exception(L.t("لا اتصال بالإنترنت.", "No internet connection."));
            File to = new File(ctx.getCacheDir(), "mod.zip");
            if (Math.min(ctx.getCacheDir().getUsableSpace(), Mods.root(ctx).getUsableSpace()) < f.room())
                throw new Exception(L.t("المساحة الفارغة لا تكفي. المطلوب: ", "Not enough free space. Needed: ") + L.ltr(Saves.human(f.room())));
            ModSource.download(f, to, ModSource.SITE, (done, total) -> {
                if (done < total && android.os.SystemClock.uptimeMillis() - shown[0] < 250) return;
                shown[0] = android.os.SystemClock.uptimeMillis();
                String line = done < total ? doing + " " + L.ltr(done * 100 / total + "%") : L.t("جارٍ فحص المود…", "Checking the mod…");
                ui.post(() -> { if (!modsWorking) return; modMessage = line; Launcher l = front(); if (l != null) for (TextView t : l.modProgress) t.setText(line); });
            }, modCancel);
            added(ctx, Mods.unpack(ctx, to, f.name));
        });
    }

    // ---- Restore Defaults ----
    private void defaults() {
        text(L.t("يعيد الرسوم والعرض وأزرار اللمس (كل التخطيطات) وأزرار يد التحكم والتعريف المدمج والأداء، ويوقف المودات. لا يحذف ملفات الحفظ ولا التعريفات المضافة ولا المودات.", "Restores graphics, display, touch controls (all layouts), gamepad buttons, the bundled driver and performance, and turns mods off. Saves, added drivers and mods are not deleted."), 12, grey);
        button(L.t("استعادة كل الإعدادات الافتراضية", "Restore all default settings"), v -> new Popup(this).setTitle(L.t("استعادة الافتراضي", "Restore Defaults"))
            .setMessage(L.t("إعادة كل الإعدادات إلى الافتراضي؟", "Restore all settings to their defaults?")).setNegativeButton(L.t("لا", "No"), null)
            .setPositiveButton(L.t("نعم", "Yes"), (dlg, w) -> act(io(() -> {
                Mods.store(Mods.graphicsState(this), new Properties());
                Mods.store(Display.state(this), new Properties());
                Properties kept = new Properties(); // the interface language and the player's name are choices, not settings to reset
                kept.setProperty("lang", L.code());
                PlayerName.set(kept, PlayerName.of(Mods.load(appState(this))));
                GameLanguage.copy(Mods.load(appState(this)), kept);
                Mods.store(appState(this), kept);
                Mods.disableAllEditions(this);
                for (String id : Controls.EDITED) Controls.reset(this, id);
                Controls.setActive(this, "default");
                Gamepad.reset(this);
                Drivers.setActive(this, Drivers.BUNDLED);
                driverSays(null, grey);
                build();
            }))).show());
    }
}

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
import android.widget.CheckBox;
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

/** The app's start screen, organised like OCTR's PC launcher for a phone or tablet: a side navigation (a rail on wide
 *  screens, a drawer on narrow ones) with Play (the game's state and the PLAY button), Settings, Online, Gamepad,
 *  Mods, Saves, DLC, Achievements and Tools. Every option is tied to what the game or the app really does; what the
 *  Android port cannot do is said so, never offered. Every choice is stored under settings/ (beside the saves, never
 *  in them). Tests by adb still start MainActivity directly with their own words, or this screen with the extra
 *  "progress" (a test save folder: then Play, Saves and Achievements use only that folder). */
public final class Launcher extends Activity implements InputManager.InputDeviceListener {
    private static final int PICK_DRIVER = 1;
    private static final String[] PAGES = {"play", "settings", "online", "gamepad", "mods", "saves", "dlc", "achievements", "tools", "about"};
    private static final String[] PAGE_ICONS = {"▶", "⚙", "🌐", "🎮", "🧩", "💾", "📦", "🏆", "🛠", "ℹ"};
    private static final String[] PAGE_NAMES = {"Play", "Settings", "Online", "Gamepad", "Mods", "Saves", "DLC", "Achievements", "Tools", "About"};
    private static String[] pageNames() { return new String[] {L.t("اللعب", "Play"), L.t("الإعدادات", "Settings"), L.t("اللعب عبر الإنترنت", "Online"), L.t("يد التحكم", "Gamepad"), L.t("المودات", "Mods"), L.t("الحفظ", "Saves"), L.t("المحتوى الإضافي", "DLC"), L.t("الإنجازات", "Achievements"), L.t("الأدوات", "Tools"), L.t("حول", "About")}; }
    private static final String[] TABS = {"graphics", "display", "driver", "touch", "performance", "defaults"};
    private static String[] tabNames() { return new String[] {L.t("الرسوم", "Graphics"), L.t("العرض", "Display"), L.t("تعريف الرسوم", "GPU driver"), L.t("أزرار اللمس", "Touch controls"), L.t("الأداء", "Performance"), L.t("الافتراضي", "Defaults")}; }

    private final int white = Color.WHITE, grey = Color.rgb(170, 178, 190), warn = Color.rgb(255, 190, 90), good = Color.rgb(140, 220, 150),
        bad = Color.rgb(255, 120, 120), bg = Color.rgb(16, 20, 28), card = Color.rgb(28, 34, 46), rail = Color.rgb(22, 27, 37),
        accent = Color.rgb(255, 138, 31);
    private LinearLayout page;
    private ScrollView scroll;
    private String current = "play", tab = "graphics", driverMessage, saveMessage, testProgress;
    private boolean navOpen, logOpen;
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
        keepCrashes(this);
        L.init(this);
        testProgress = getIntent().getStringExtra("progress");
        // For screenshots by adb in both shapes without touching the phone's settings: "orientation" portrait|landscape.
        String o = getIntent().getStringExtra("orientation");
        if ("portrait".equals(o)) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        if ("landscape".equals(o)) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        if (state != null) {
            current = state.getString("page", current);
            tab = state.getString("tab", tab);
            if (state.containsKey("nav")) navChoice = state.getBoolean("nav");
        }
        registerReceiver(installStatus, new android.content.IntentFilter(Updater.STATUS_ACTION), RECEIVER_NOT_EXPORTED);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("page", current);
        out.putString("tab", tab);
        if (navChoice != null) out.putBoolean("nav", navChoice);
    }
    @Override protected void onResume() {
        super.onResume();
        ((InputManager) getSystemService(INPUT_SERVICE)).registerInputDeviceListener(this, null);
        build();
        autoCheck();
    }
    @Override protected void onPause() {
        super.onPause();
        ((InputManager) getSystemService(INPUT_SERVICE)).unregisterInputDeviceListener(this);
    }
    @Override public void onInputDeviceAdded(int id) { if (current.equals("gamepad")) build(); }
    @Override public void onInputDeviceRemoved(int id) { if (current.equals("gamepad")) build(); }
    @Override public void onInputDeviceChanged(int id) { }

    private int dp(float v) { return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics())); }
    /** A rail beside the page on screens 600 dp wide or more (landscape phones, tablets); a drawer otherwise. */
    private boolean wide() { return getResources().getConfiguration().screenWidthDp >= 600; }
    private static GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    // ---- the shell: navigation, top bar, page ----
    private void build() {
        if (scroll != null && shown != null) scrollAt.put(shown, scroll.getScrollY()); // the page that was on screen
        shown = current + "/" + tab;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        root.setLayoutDirection(L.direction());
        root.setTextDirection(L.en() ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_RTL); // paragraphs follow the language, not their first letter
        root.setOnApplyWindowInsetsListener((v, in) -> { // Android 15 draws apps edge to edge: keep clear of the bars and the camera
            android.graphics.Insets i = in.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return android.view.WindowInsets.CONSUMED;
        });
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(row, new FrameLayout.LayoutParams(-1, -1));
        boolean wide = wide();
        navOpen = navChoice != null ? navChoice : wide;
        if (wide) row.addView(nav(navOpen), new LinearLayout.LayoutParams(navOpen ? dp(180) : dp(56), -1));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        row.addView(column, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(16), dp(6));
        TextView menu = new TextView(this);
        menu.setText("☰");
        menu.setTextSize(20);
        menu.setTextColor(white);
        menu.setPadding(dp(12), dp(4), dp(12), dp(4));
        menu.setContentDescription(L.t("القائمة", "Menu"));
        menu.setOnClickListener(v -> { navChoice = !navOpen; build(); });
        bar.addView(menu);
        int at = index(current);
        TextView title = new TextView(this);
        title.setText(pageNames()[at]);
        title.setTextSize(17);
        title.setTextColor(white);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        GameInfo g = GameInfo.read(this);
        TextView chip = new TextView(this);
        chip.setText(g.sfo ? GameInfo.regionName(g.title) + " " + g.version : L.t("لا لعبة", "No game"));
        chip.setTextColor(g.ready() ? good : warn);
        chip.setTextSize(12);
        chip.setPadding(dp(10), dp(4), dp(10), dp(4));
        chip.setBackground(round(card, dp(12)));
        bar.addView(chip);
        TextView lang = new TextView(this); // the other language, one tap: kept in settings/app.properties
        lang.setText(L.en() ? "عربي" : "EN");
        lang.setTextColor(white);
        lang.setTextSize(13);
        lang.setTypeface(Typeface.DEFAULT_BOLD);
        lang.setPadding(dp(12), dp(4), dp(12), dp(4));
        lang.setBackground(round(Color.rgb(52, 60, 76), dp(12)));
        lang.setContentDescription(L.t("Switch to English", "التبديل إلى العربية"));
        lang.setOnClickListener(v -> act(io(() -> { L.set(this, !L.en()); build(); })));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, -2);
        llp.setMarginStart(dp(8));
        bar.addView(lang, llp);
        column.addView(bar);

        scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(4), dp(18), dp(40));
        scroll.addView(page);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        switch (current) {
            case "play": play(g); break;
            case "settings": settings(); break;
            case "online": online(); break;
            case "gamepad": gamepadPage(); break;
            case "mods": modsPage(g); break;
            case "saves": savesPage(); break;
            case "dlc": dlc(g); break;
            case "achievements": achievements(g); break;
            case "tools": tools(g); break;
            case "about": about(); break;
        }
        if (!wide && navOpen) { // the drawer over the page
            View scrim = new View(this);
            scrim.setBackgroundColor(0x99000000);
            scrim.setOnClickListener(v -> { navChoice = false; build(); });
            root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(250), -1, Gravity.START);
            root.addView(nav(true), lp);
        }
        setContentView(root);
        Integer y = scrollAt.get(shown);
        if (y != null) scroll.post(() -> { scroll.scrollTo(0, y); settle(); });
        scroll.setOnScrollChangeListener((v, x1, y1, x0, y0) -> settle());
        settle();
        padTest = current.equals("gamepad") ? new Gamepad(this) : null;
    }
    /** Taps that come while the page is being rebuilt or scrolled are not acted on: what is under the finger then is
     *  not what the person saw when they aimed (a list that moved, a page that replaced another). */
    private static final long SETTLE_MS = 450;
    private long quietUntil;
    private int navY; // scroll position of the menu, kept across rebuilds
    private void settle() { quietUntil = android.os.SystemClock.uptimeMillis() + SETTLE_MS; }
    private boolean steady() { return android.os.SystemClock.uptimeMillis() >= quietUntil; }

    private static int index(String p) { for (int i = 0; i < PAGES.length; ++i) if (PAGES[i].equals(p)) return i; return 0; }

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
        head.setText(labels ? "CTR Nitro-Fueled\nAndroid" : "CTR");
        head.setTextColor(accent);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setTextSize(labels ? 15 : 12);
        head.setGravity(Gravity.CENTER);
        head.setPadding(0, dp(4), 0, dp(14));
        l.addView(head);
        for (int i = 0; i < PAGES.length; ++i) {
            final String p = PAGES[i];
            TextView t = new TextView(this);
            t.setText(labels ? PAGE_ICONS[i] + "   " + pageNames()[i] : PAGE_ICONS[i]);
            t.setTextSize(labels ? 14 : 18);
            t.setTextColor(p.equals(current) ? Color.BLACK : white);
            t.setGravity(labels ? Gravity.CENTER_VERTICAL | Gravity.START : Gravity.CENTER);
            t.setPadding(dp(10), dp(8), dp(10), dp(8));
            t.setBackground(p.equals(current) ? round(accent, dp(10)) : null);
            t.setContentDescription(PAGE_NAMES[i]);
            t.setOnClickListener(v -> { if (!steady()) return; current = p; if (!wide()) navChoice = false; build(); });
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
    private void section(String title) {
        TextView t = text(title, 16, white);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(18), 0, dp(4));
    }
    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(white);
        b.setTextSize(14);
        b.setBackground(round(Color.rgb(52, 60, 76), dp(10)));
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
        p.setBackground(round(card, dp(14)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        outer.addView(p, lp);
        page = p;
        try { inside.run(); } finally { page = outer; }
        return p;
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
        TextView l = new TextView(this);
        l.setText("  " + label);
        l.setTextColor(grey);
        l.setTextSize(13);
        r.addView(l, new LinearLayout.LayoutParams(dp(L.en() ? 140 : 118), -2));
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(white);
        v.setTextSize(13);
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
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
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton(L.t("لا", "No"), null)
            .setPositiveButton(L.t("نعم", "Yes"), (d, w) -> act(yes)).show();
    }

    /** Performance settings: frame pacing in the presenter, the performance panel (BB_PERF). */
    static File appState(android.content.Context c) { return new File(Mods.settingsDir(c), "app.properties"); }

    // ================================ About and updates ================================
    private static boolean checkedThisRun; // the automatic check runs once per start of the app
    private boolean checking;
    private String updateNote; // About: the last action's outcome
    private final java.util.concurrent.atomic.AtomicBoolean cancelDownload = new java.util.concurrent.atomic.AtomicBoolean();
    private Thread downloading;
    private TextView progressText;
    private android.widget.ProgressBar progressBar;
    private File readyApk;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());

    private static boolean autoOn(android.content.Context c) { return !Mods.load(appState(c)).getProperty("update_check", "1").equals("0"); }

    /** At start: a quiet check in the background (a few seconds at most); a dialog only when a newer version exists. */
    private void autoCheck() {
        if (checkedThisRun) return;
        checkedThisRun = true;
        new Thread(() -> Updater.cleanup(getApplicationContext()), "update-cleanup").start();
        if (!autoOn(this)) return;
        new Thread(() -> {
            Updater.Result r = Updater.check(getApplicationContext());
            ui.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (r.newer && r.latest != null) offer(r.latest);
                else if (current.equals("play") || current.equals("about")) build(); // shows "check unavailable" if it failed
            });
        }, "update-check").start();
    }

    private void offer(Updater.Release rel) {
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(L.t("تحديث متاح: ", "Update available: ") + L.ltr(rel.versionName + " (" + rel.channel() + ")"))
            .setMessage(L.t("المثبت الآن: ", "Installed: ") + L.ltr(Updater.installedName(this)) + "\n" + L.t("المتاح: ", "Available: ") + L.ltr(rel.versionName
                + (rel.apkSize > 0 ? " · " + Saves.human(rel.apkSize) : "")) + "\n\n" + firstLines(Updater.plainNotes(rel.notes), 8))
            .setPositiveButton(L.t("تحديث الآن", "Update Now"), (d, w) -> { current = "about"; build(); startDownload(rel); })
            .setNegativeButton(L.t("لاحقًا", "Later"), null)
            .setNeutralButton(L.t("ملاحظات الإصدار", "Release Notes"), (d, w) -> notes(rel)).create();
        dialog.setCanceledOnTouchOutside(false); // a stray touch beside it is not an answer; Later and Back are
        dialog.show();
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
        new AlertDialog.Builder(this).setTitle(rel.name).setView(s).setPositiveButton(L.t("إغلاق", "Close"), null)
            .setNeutralButton("GitHub", (d, w) -> startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(rel.url)))).show();
    }

    private void about() {
        panel(() -> {
            TextView t = text("CTR Nitro-Fueled Android", 18, white);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            text(L.t("مشروع مفتوح المصدر يشغّل نسختك من اللعبة على Android. لا يحتوي التطبيق أي ملف من اللعبة.", "An open-source project that runs your own copy of the game on Android. The app contains no game file."), 13, grey);
            String mine = Updater.installedName(this);
            status(L.t("الإصدار المثبت", "Installed Version"), L.ltr(mine + " (" + Updater.installedCode(this) + ")") + " · " + (mine.contains("-") ? "Beta" : "Stable"), good);
            Updater.Result r = Updater.last;
            if (checking) status(L.t("أحدث إصدار", "Latest Version"), L.t("جارٍ التحقق…", "Checking…"), grey);
            else if (r == null) status(L.t("أحدث إصدار", "Latest Version"), L.t("لم يُتحقق بعد", "Not checked yet"), grey);
            else if (r.latest != null) {
                status(L.t("أحدث إصدار", "Latest Version"), L.ltr(r.latest.versionName) + " · " + r.latest.channel(), r.newer ? warn : good);
                status(L.t("حالة التحديث", "Update Status"), r.newer ? L.t("تحديث متاح", "Update Available") : L.t("التطبيق محدّث", "Up to date"), r.newer ? warn : good);
            } else status(L.t("حالة التحديث", "Update Status"), L.t("التحقق غير متاح الآن: ", "Check unavailable now: ") + r.error, bad);
            Button b = button(L.t("التحقق من التحديثات (Check for Updates)", "Check for Updates"), v -> manualCheck());
            b.setEnabled(!checking && downloading == null);
            if (r != null && r.newer && r.latest != null) {
                final Updater.Release rel = r.latest;
                Button d = button(readyApk != null ? L.t("تثبيت الملف المنزَّل", "Install the downloaded file")
                    : L.t("تنزيل وتثبيت ", "Download and install ") + L.ltr(rel.versionName + (rel.apkSize > 0 ? " (" + Saves.human(rel.apkSize) + ")" : "")),
                    v -> { if (readyApk != null) installNow(readyApk); else startDownload(rel); });
                d.setEnabled(downloading == null);
                button(L.t("ملاحظات الإصدار", "Release Notes"), v -> notes(rel));
            }
            if (downloading != null) {
                progressBar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                progressBar.setMax(1000);
                page.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(18)));
                progressText = text(L.t("جارٍ التنزيل…", "Downloading…"), 13, white);
                button(L.t("إلغاء التنزيل", "Cancel download"), v -> cancelDownload.set(true));
            }
            if (updateNote != null) text(updateNote, 13, updateNote.startsWith("✓") ? good : warn);
        });
        panel(() -> {
            Properties app = Mods.load(appState(this));
            Switch auto = new Switch(this);
            auto.setText(L.t("التحقق من التحديثات عند فتح التطبيق", "Check for updates when the app opens"));
            auto.setTextColor(white);
            auto.setChecked(autoOn(this));
            auto.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty("update_check", on ? "1" : "0"); Mods.store(appState(this), app); })));
            page.addView(auto);
            text(L.t("يسأل GitHub عن أحدث إصدار في " + Updater.REPO + " فقط (طلب صغير واحد). لا يُنزَّل شيء ولا يُثبَّت دون موافقتك، "
                + "ولا يمنع فشل التحقق تشغيل اللعبة. التحديث لا يحذف الإعدادات ولا الحفظ ولا المودات ولا التعريفات.",
                "Asks GitHub for the newest release of " + Updater.REPO + " only (one small request). Nothing is downloaded or installed "
                + "without your yes, and a failed check never stops the game. Updating keeps settings, saves, mods and drivers."), 12, grey);
        });
        panel(() -> {
            text(L.t("الروابط", "Links"), 15, white);
            text(L.ltr(Updater.PAGE), 12, grey).setTextIsSelectable(true);
            text(L.ltr("https://github.com/" + Updater.REPO + "/issues") + "  " + L.t("(الملاحظات والأخطاء)", "(feedback and bugs)"), 12, grey).setTextIsSelectable(true);
            text(L.t("التراخيص والمصدر: الأدوات ← التراخيص والمصدر.", "Licences and source: Tools → Licences and source."), 12, grey);
        });
    }

    private void manualCheck() {
        checking = true;
        updateNote = null;
        build();
        new Thread(() -> {
            Updater.check(getApplicationContext());
            ui.post(() -> { checking = false; if (!isDestroyed()) build(); });
        }, "update-check").start();
    }

    private void startDownload(Updater.Release rel) {
        if (downloading != null) return;
        cancelDownload.set(false);
        updateNote = null;
        readyApk = null;
        downloading = new Thread(() -> {
            String note;
            File got = null;
            try {
                got = Updater.download(getApplicationContext(), rel, (done, total) -> ui.post(() -> {
                    if (progressBar != null && total > 0) progressBar.setProgress((int) (done * 1000 / total));
                    if (progressText != null) progressText.setText(L.ltr(Saves.human(done) + (total > 0 ? " / " + Saves.human(total) + " (" + done * 100 / total + "%)" : "")));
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
                if (!isDestroyed()) { build(); if (apk != null) installNow(apk); }
            });
        }, "update-download");
        downloading.start();
        build();
    }

    private void installNow(File apk) {
        try {
            if (!Updater.install(this, apk)) {
                new AlertDialog.Builder(this).setTitle(L.t("السماح بتثبيت التحديث", "Allow installing the update"))
                    .setMessage(L.t("يطلب Android أن تسمح لهذا التطبيق بتثبيت التطبيقات مرة واحدة. فعّل «السماح من هذا المصدر» في الصفحة التالية، ثم ارجع واضغط «تثبيت الملف المنزَّل».",
                        "Android asks you to allow this app to install apps, once. Turn on \"Allow from this source\" on the next screen, then come back and tap \"Install the downloaded file\"."))
                    .setPositiveButton(L.t("فتح الإعدادات", "Open settings"), (d, w) -> startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton(L.t("لاحقًا", "Later"), null).show();
            }
        } catch (Exception e) {
            updateNote = L.t("تعذر بدء التثبيت: ", "Could not start the install: ") + e.getMessage();
            build();
        }
    }

    /** Android's installer reports here: it asks the user first; on success this app is replaced and restarted by them. */
    private final android.content.BroadcastReceiver installStatus = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, Intent i) {
            int s = i.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -999);
            if (s == android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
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
    private void play(GameInfo g) {
        LinearLayout outer = page, left = null;
        if (wide()) { // status on one side, PLAY and the log on the other
            LinearLayout two = new LinearLayout(this);
            two.setOrientation(LinearLayout.HORIZONTAL);
            left = new LinearLayout(this); left.setOrientation(LinearLayout.VERTICAL);
            LinearLayout right = new LinearLayout(this); right.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 3); lp.setMarginEnd(dp(14));
            two.addView(left, lp);
            two.addView(right, new LinearLayout.LayoutParams(0, -2, 2));
            outer.addView(two);
            page = left;
            playStatus(g);
            page = right;
            playButton(g);
            page = outer;
            return;
        }
        playStatus(g);
        playButton(g);
    }
    private void playStatus(GameInfo g) {
        Properties app = Mods.load(appState(this));
        Properties gr = Mods.load(Mods.graphicsState(this));
        panel(() -> {
            TextView t = text("Crash Team Racing Nitro-Fueled", 18, white);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setTextDirection(View.TEXT_DIRECTION_LTR);
            text(L.t("تشغيل نسختك من اللعبة (PS4) على Android عبر OCTR وFEX وshadPS4", "Runs your own copy of the game (PS4) on Android through OCTR, FEX and shadPS4"), 12, grey);
            status(L.t("ملفات اللعبة", "Game files"), g.ready() ? L.t("جاهزة", "Ready") : g.problem, g.ready() ? good : bad);
            status(L.t("الإصدار", "Version"), g.sfo ? g.version + "  (" + g.title + ")" : L.t("غير معروف", "Unknown"), g.sfo && "01.21".equals(g.version) ? good : warn);
            status(L.t("المنطقة", "Region"), g.regionLine() + (GameInfo.EUROPE.equals(g.region) ? L.t(" — تجريبية، غير مختبرة", " — experimental, untested") : ""),
                   g.source.equals("conflict") || g.source.equals("manual") ? warn : g.usa() ? good : GameInfo.EUROPE.equals(g.region) ? warn : bad);
            TextView change = text(L.t("تغيير المنطقة…", "Change region…"), 13, accent);
            change.setPadding(dp(16), dp(2), 0, dp(6));
            change.setOnClickListener(v -> chooseRegion(g));
            int bootOk = 0;
            for (boolean b : g.boot.values()) if (b) ++bootOk;
            status(L.t("ملفات الإقلاع", "Boot files"), bootOk + L.t(" من ", " of ") + g.boot.size(), g.bootReady() ? good : bad);
            String active = Drivers.active(this);
            Drivers.Driver d = active.equals(Drivers.BUNDLED) ? null : Drivers.get(this, active);
            status(L.t("تعريف الرسوم", "GPU driver"), d == null ? L.t("Turnip المدمج (Mesa ", "Bundled Turnip (Mesa ") + Drivers.bundledVersion(this) + ")" : d.name + " " + d.version + " (" + d.status + ")",
                   d == null || d.status.equals("ok") ? good : warn);
            String res = Mods.resolution(gr), why = Mods.resolutionProblem(this, res);
            status(L.t("الرسوم", "Graphics"), gr.getProperty("preset", "balanced") + " · " + (why == null ? res : "1080") + "p" + (Mods.motionBlur(gr) ? "" : L.t(" · دون ضبابية", " · no motion blur")),
                   why == null ? good : warn);
            status(L.t("العرض", "Display"), Display.describe(Mods.load(Display.state(this))), good);
            int on = 0, broken = 0;
            for (Mods.Mod m : Mods.list(this)) { if (m.enabled && m.problem == null) ++on; if (m.enabled && m.problem != null) ++broken; }
            status(L.t("المودات", "Mods"), on + L.t(" مفعّل", " on") + (broken > 0 ? L.t("، ", ", ") + broken + L.t(" مرفوض", " refused") : ""), broken > 0 ? warn : good);
            int pads = Gamepad.connected().size();
            status(L.t("التحكم", "Controls"), L.t("لمس: ", "Touch: ") + Controls.active(this) + (pads > 0 ? L.t(" · يد تحكم: ", " · Gamepad: ") + pads : ""), good);
            status(L.t("انتظام الإطارات", "Frame pacing"), app.getProperty("pacing", "1").equals("0") ? L.t("متوقف", "Off") : L.t("يعمل", "On"), good);
            if (testProgress != null) status(L.t("مجلد الحفظ", "Save folder"), L.t("اختبار: ", "Test: ") + testProgress, warn);
        });
    }
    /** Auto (from the files), USA or Europe. The files win when they name a known edition: the save folder and the
     *  patches follow the executable, so another choice there is shown as a conflict and not applied. */
    private void chooseRegion(GameInfo g) {
        String[] keys = {"auto", "usa", "eu"};
        String[] names = {L.t("تلقائي من ملفات اللعبة (مستحسن)", "Automatic from the game files (recommended)"), L.t("الأمريكية (CUSA13795)", "USA (CUSA13795)"), L.t("الأوروبية (CUSA14876) — تجريبية", "Europe (CUSA14876) — experimental")};
        int at = java.util.Arrays.asList(keys).indexOf(g.choice);
        TextView note = new TextView(this);
        note.setText(L.t("الاكتشاف الحالي: ", "Detected now: ") + g.regionLine() + L.t("\n\nالاختيار اليدوي يُستعمل فقط عندما لا تحدد الملفات نسختها. حفظ كل نسخة في مجلدها، ولا تُطبق رقع نسخة على الأخرى.",
            "\n\nA manual choice is used only when the files do not say which edition they are. Each edition's saves stay in its own folder, and one edition's patches are never applied to the other."));
        note.setPadding(dp(22), dp(8), dp(22), 0);
        new AlertDialog.Builder(this).setTitle(L.t("منطقة اللعبة", "Game region")).setView(note)
            .setSingleChoiceItems(names, Math.max(0, at), (d, w) -> {
                d.dismiss();
                act(io(() -> { Properties app = Mods.load(appState(this)); app.setProperty("region", keys[w]); Mods.store(appState(this), app); build(); }));
            }).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }

    private void playButton(GameInfo g) {
        Properties app = Mods.load(appState(this));
        Button p = new Button(this);
        p.setText(g.ready() ? "▶  PLAY" : "PLAY — " + g.problem);
        p.setAllCaps(false);
        p.setTextSize(g.ready() ? 24 : 14);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextColor(g.ready() ? Color.BLACK : grey);
        p.setBackground(round(g.ready() ? accent : Color.rgb(60, 64, 72), dp(16)));
        p.setEnabled(g.ready());
        p.setOnClickListener(v -> {
            if (!steady()) return; // a tap that landed while the page moved does not start the game
            settle();               // nor does a second tap right after the first
            StringBuilder mode = new StringBuilder("game");
            if (app.getProperty("pacing", "1").equals("0")) mode.append(" BB_PRESENT_PACING=0");
            if (app.getProperty("perf", "0").equals("1")) mode.append(" BB_PERF=1");
            if (testProgress != null) mode.append(" BB_PROGRESS_DIR=").append(testProgress);
            Intent i = new Intent(this, MainActivity.class);
            i.putExtra("mode", mode.toString());
            startActivity(i);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(g.ready() ? 76 : 60));
        lp.topMargin = dp(14);
        page.addView(p, lp);
        Updater.Result ur = Updater.last;
        if (ur != null && ur.newer && ur.latest != null) {
            TextView u = text("⬆ " + L.t("تحديث متاح: ", "Update available: ") + L.ltr(ur.latest.versionName) + L.t(" — حول", " — About"), 13, warn);
            u.setOnClickListener(v -> { current = "about"; build(); });
        } else if (ur != null && ur.error != null)
            text(L.t("التحقق من التحديثات غير متاح الآن (", "Update check unavailable now (") + ur.error + ")", 12, grey);
        if (GameInfo.EUROPE.equals(g.title))
            text(L.t("النسخة الأوروبية مقبولة تجريبيًا: لم تُختبر على Android بعد، ورقع الدقة وضبابية الحركة والمودات (مكتوبة لعناوين النسخة الأمريكية) لا تُطبَّق عليها.", "The European edition is accepted as experimental: it is not tested on Android yet, and the resolution and motion-blur patches and mods (written for the USA edition's addresses) are not applied to it."), 13, warn);
        panel(() -> {
            TextView head = text((logOpen ? "▾" : "▸") + L.t("  سجل التشغيل (game.log)", "  Run log (game.log)"), 16, white);
            head.setOnClickListener(v -> { logOpen = !logOpen; build(); });
            if (logOpen) {
                mono(tail(new File(getExternalFilesDir(null), "game.log"), 60));
                button(L.t("نسخ السجل", "Copy log"), v -> copy("game.log", tail(new File(getExternalFilesDir(null), "game.log"), 400)));
            }
        });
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

    // ================================ Settings ================================
    private void settings() {
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chips);
        for (int i = 0; i < TABS.length; ++i) {
            final String t = TABS[i];
            TextView c = new TextView(this);
            c.setText(tabNames()[i]);
            c.setTextSize(14);
            c.setTextColor(t.equals(tab) ? Color.BLACK : white);
            c.setPadding(dp(14), dp(8), dp(14), dp(8));
            c.setBackground(round(t.equals(tab) ? accent : card, dp(18)));
            c.setOnClickListener(v -> { tab = t; build(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(dp(8));
            chips.addView(c, lp);
        }
        page.addView(hs);
        switch (tab) {
            case "graphics": graphics(); break;
            case "display": display(); break;
            case "driver": driver(); break;
            case "touch": controls(); break;
            case "performance": performance(Mods.load(appState(this))); break;
            case "defaults": defaults(); break;
        }
    }

    // ================================ Online ================================
    private void online() {
        panel(() -> {
            text(L.t("غير متاح في نسخة Android", "Not available in the Android version"), 18, warn);
            text(L.t("اللعب عبر الإنترنت في نسخة الكمبيوتر يمر بمكوّنات خاصة بها (خدمة Epic Online Services عبر جسر eosbridge، ", "Online play in the PC version goes through its own components (Epic Online Services through the eosbridge bridge, ")
                 + L.t("وخادم RyuNet للمطابقة، وتسجيل الدخول بـ Discord). هذه المكوّنات لم تُنقل إلى Android، والتطبيق يستعمل الإنترنت ", "the RyuNet matchmaking server and Discord sign-in). These components were not ported to Android; the app uses the internet ")
                 + L.t("فقط للتحقق من تحديثات التطبيق وتنزيلها. لذلك لا يوجد هنا أي خيار للعب عبر الإنترنت.", "only to check for and download app updates. So there is no online play option here."), 14, grey);
            text(L.t("المتاح: كل أنماط اللعب دون اتصال (المغامرة، السباق الفردي، الكؤوس، التحديات).", "Available: every offline mode (Adventure, single race, cups, challenges)."), 14, white);
        });
    }

    // ================================ Gamepad ================================
    private void gamepadPage() {
        List<InputDevice> pads = Gamepad.connected();
        panel(() -> {
            text(L.t("أذرع التحكم المتصلة", "Connected gamepads"), 17, white);
            if (pads.isEmpty()) text(L.t("لا توجد يد تحكم متصلة. صِل يد تحكم Bluetooth أو USB (OTG) وستظهر هنا تلقائيًا.", "No gamepad connected. Connect a Bluetooth or USB (OTG) gamepad and it shows up here."), 14, grey);
            for (InputDevice d : pads) status(L.t("متصلة", "Connected"), Gamepad.describe(d), good);
            text(L.t("اللعبة تقرأ يد تحكم واحدة: أي يد متصلة تتحكم باللاعب الأول. أزرار اللمس تختفي عند استعمال اليد وتعود عند لمس الشاشة. ", "The game reads one gamepad: any connected gamepad controls player 1. Touch controls hide while the gamepad is used and come back when you touch the screen. ")
                 + L.t("زر Home/Mode في اليد يفتح قائمة الإيقاف.", "The gamepad's Home/Mode button opens the pause menu."), 13, grey);
        });
        panel(() -> {
            text(L.t("اختبار الأزرار", "Button test"), 17, white);
            text(L.t("اضغط أي زر أو حرّك العصا في يد التحكم:", "Press any button or move a stick on the gamepad:"), 13, grey);
            padView = mono("—");
        });
        Map<Integer, String> map = Gamepad.mapping(this);
        panel(() -> {
            text(L.t("تخصيص الأزرار", "Remap buttons"), 17, white);
            text(remapping == null ? L.t("المس زرًا من أزرار PS4 أدناه، ثم اضغط زر يد التحكم الذي تريده له.", "Touch a PS4 button below, then press the gamepad button you want for it.") :
                 L.t("اضغط الآن زر يد التحكم لـ ", "Now press the gamepad button for ") + Gamepad.LABELS[java.util.Arrays.asList(Gamepad.BUTTONS).indexOf(remapping)] + L.t(" (أو المسه مرة أخرى للإلغاء)", " (or touch it again to cancel)"), 13,
                 remapping == null ? grey : accent);
            for (int i = 0; i < Gamepad.BUTTONS.length; ++i) {
                final String b = Gamepad.BUTTONS[i];
                StringBuilder keys = new StringBuilder();
                for (Map.Entry<Integer, String> e : map.entrySet())
                    if (e.getValue().equals(b)) keys.append(keys.length() == 0 ? "" : L.t("، ", ", ")).append(KeyEvent.keyCodeToString(e.getKey()).replace("KEYCODE_", ""));
                Button x = button(Gamepad.LABELS[i] + "   ←   " + (keys.length() == 0 ? L.t("(لا شيء)", "(none)") : keys), v -> { remapping = b.equals(remapping) ? null : b; build(); });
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
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (padTest != null && padTest.motion(e)) { showPad(e.getDevice()); return true; }
        return super.dispatchGenericMotionEvent(e);
    }
    private void showPad(InputDevice d) {
        if (padView == null) return;
        String w = padTest.words();
        padView.setText((d == null ? "" : d.getName() + "\n") + (w.isEmpty() ? L.t("(لا شيء مضغوط)", "(nothing pressed)") : w) + (lastKey == null ? "" : L.t("\nآخر زر: ", "\nLast button: ") + lastKey));
    }

    // ================================ Mods ================================
    private void modsPage(GameInfo g) {
        panel(() -> {
            status(L.t("لعبتك", "Your game"), GameInfo.regionName(g.title) + " " + g.version + " (" + (g.title.isEmpty() ? "?" : g.title) + ")", g.usa() ? good : warn);
            text(L.t("كل مود مربوط بإصدار اللعبة ومنطقتها وبصمة SHA-256 لملف تشغيلك. المودات الحالية للنسخة الأمريكية 1.21، ", "Each mod is tied to the game's version and region and your executable's SHA-256. The current mods are for the USA edition 1.21, ")
                 + L.t("ويرفض التطبيق أي مود لا يطابق لعبتك ويذكر السبب. لا يغيّر أي مود ملفات اللعبة، والمود الذي يغيّر التقدم يستعمل حفظًا منفصلًا.", "and the app refuses any mod that does not match your game and says why. No mod changes the game files, and a mod that changes progress uses a separate save."), 13, grey);
        });
        mods();
    }

    // ================================ Saves ================================
    private void savesPage() {
        if (saveMessage != null) text(saveMessage, 14, saveMessage.startsWith(L.t("خطأ", "Error")) ? bad : good);
        boolean running = Game.current != null && Game.current.running();
        if (running) text(L.t("اللعبة تعمل الآن: الاستعادة متوقفة حتى تخرج منها (Exit Game).", "The game is running: restore is off until you leave it (Exit Game)."), 14, warn);
        text(L.t("كل حفظ داخل مجلد رقم نسخته (CUSA13795 أمريكية، CUSA14876 أوروبية)، فلا يختلط حفظ النسختين، ولا تنسخ الاستعادة إلا داخل نفس النسخة ونفس الخانة. ", "Each save is in its edition's folder (CUSA13795 USA, CUSA14876 Europe), so the two editions' saves never mix, and restore copies only within the same edition and slot. ")
             + L.t("قبل كل استعادة تُؤخذ نسخة يدوية مما هو موجود. النسخ اليدوية في المجلد الخارجي save-backups ويمكن نقلها من الهاتف.", "Before each restore, a manual backup of what is there is made. Manual backups are in the external folder save-backups and can be copied off the phone."), 13, grey);
        for (Saves.Profile p : Saves.profiles(this, testProgress)) {
            List<Saves.Slot> slots = Saves.slots(p);
            panel(() -> {
                text(p.label, 17, white);
                if (slots.isEmpty()) text(L.t("لا يوجد حفظ بعد.", "No save yet."), 13, grey);
                SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
                for (Saves.Slot s : slots) {
                    status(GameInfo.regionName(s.title), s.title + " / " + s.name + " · " + Saves.human(s.size()) + " · " + f.format(new Date(s.time())), GameInfo.USA.equals(s.title) ? good : warn);
                    button(L.t("نسخة احتياطية الآن", "Back up now"), v -> act(io(() -> { File to = Saves.backup(this, p, s); saveMessage = L.t("حُفظت النسخة: ", "Backup saved: ") + to.getName(); build(); })));
                    List<Saves.Backup> bs = Saves.backups(this, p, s);
                    if (bs.isEmpty()) text(L.t("لا توجد نسخ احتياطية.", "No backups."), 12, grey);
                    for (int i = 0; i < Math.min(bs.size(), 6); ++i) {
                        Saves.Backup b = bs.get(i);
                        Button r = button(L.t("استعادة: ", "Restore: ") + b.name.substring(s.name.length() + 1) + " (" + b.kind + ")", v -> confirm(L.t("استعادة الحفظ", "Restore save"),
                            L.t("وضع النسخة ", "Put backup ") + b.name + L.t(" مكان حفظ ", " in place of save ") + s.title + "/" + s.name + L.t("؟ يُحفظ الحالي أولًا نسخةً يدوية.", "? The current one is backed up first."),
                            io(() -> {
                                try { File safety = Saves.restore(this, p, s, b); saveMessage = L.t("استُعيدت النسخة. الحفظ السابق في: ", "Restored. The previous save is in: ") + safety.getName(); }
                                catch (Exception e) { saveMessage = L.t("خطأ: ", "Error: ") + e.getMessage(); }
                                build();
                            })));
                        r.setEnabled(!running);
                    }
                    if (bs.size() > 6) text(L.t("و", "and ") + (bs.size() - 6) + L.t(" نسخ أقدم.", " older backups."), 12, grey);
                }
            });
        }
    }

    // ================================ DLC ================================
    private void dlc(GameInfo g) {
        File f = new File(GameInfo.bootDir(this), "content.bin");
        panel(() -> {
            text(L.t("المحتوى الإضافي (DLC)", "Additional content (DLC)"), 17, white);
            try {
                byte[] b = Files.readAllBytes(f.toPath());
                ByteBuffer x = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
                if (b.length < 32 || !new String(b, 0, 8, StandardCharsets.US_ASCII).equals("BBCONT02")) throw new Exception(L.t("صيغة غير معروفة", "Unknown format"));
                int sku = x.getInt(8), n = x.getInt(28);
                status(L.t("نسخة اللعبة", "Game edition"), sku == 3 ? L.t("كاملة (full)", "Full") : sku == 1 ? L.t("تجريبية (trial)", "Trial") : String.valueOf(sku), good);
                status(L.t("الإضافات المثبتة", "Installed add-ons"), String.valueOf(n), n > 0 ? good : grey);
                for (int i = 0; i < n && 32 + i * 20 + 20 <= b.length; ++i) {
                    String label = new String(b, 32 + i * 20, 20, StandardCharsets.US_ASCII).replace("\0", "");
                    status(L.t("إضافة", "Add-on"), label, good);
                }
            } catch (Exception e) {
                status("content.bin", L.t("غير موجود أو لا يُقرأ (", "Missing or unreadable (") + e.getMessage() + ")", bad);
            }
            text(L.t("هذه القائمة من boot/content.bin الذي يصنعه OCTR على الكمبيوتر. لإضافة DLC تملكه: ضع حزمه (.pkg) في مجلد DLC ", "This list comes from boot/content.bin, which OCTR makes on the PC. To add DLC you own: put its packages (.pkg) in the DLC folder ")
                 + L.t("في OCTR للكمبيوتر، شغّله مرة، ثم انسخ content.bin الجديد إلى boot/ في الهاتف. محتوى CTR الإضافي رخصة فقط ", "of OCTR on the PC, run it once, then copy the new content.bin to boot/ on the phone. CTR's DLC is only a licence ")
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
                text(L.t("النقاط ", "Points ") + points + L.t(" من ", " of ") + all + L.t(" · من trophies/", " · from trophies/") + title + L.t("/unlocked.txt الذي تكتبه اللعبة أثناء اللعب", "/unlocked.txt, which the game writes as you play"), 12, grey);
                SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
                List<String[]> order = new ArrayList<>(); // unlocked first, then the rest in the game's order
                for (String[] t : Trophies.LIST) if (got.containsKey(Integer.parseInt(t[0]))) order.add(t);
                for (String[] t : Trophies.LIST) if (!got.containsKey(Integer.parseInt(t[0]))) order.add(t);
                for (String[] t : order) {
                    Long at = got.get(Integer.parseInt(t[0]));
                    String grade = t[1].equals("P") ? "🏆" : t[1].equals("G") ? "🥇" : t[1].equals("S") ? "🥈" : "🥉";
                    TextView x = text(grade + "  " + t[2] + (at != null ? "   ✓ " + f.format(new Date(at * 1000)) : "") + "\n      " + t[3], 13, at != null ? white : Color.rgb(110, 116, 128));
                    x.setTextDirection(View.TEXT_DIRECTION_LTR);
                }
            });
        }
    }

    // ================================ Tools ================================
    private void tools(GameInfo g) {
        panel(() -> {
            text(L.t("التشخيص", "Diagnostics"), 17, white);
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
        panel(() -> {
            text(L.t("التحقق من الملفات", "File check"), 17, white);
            status("game/eboot.bin", g.eboot ? Saves.human(g.ebootSize) : L.t("غير موجود", "Missing"), g.eboot ? good : bad);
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
                        try { want = new org.json.JSONObject(new String(Files.readAllBytes(new File(getExternalFilesDir(null), "graphics/graphics.json").toPath()), StandardCharsets.UTF_8)).optString("eboot_sha256"); }
                        catch (Exception ignored) { }
                        m = "SHA-256: " + s + "\n" + (want.isEmpty() ? L.t("لا توجد ملفات دقة لمقارنتها", "No resolution files to compare with") : want.equalsIgnoreCase(s) ? L.t("يطابق ملفات الدقة والمودات", "Matches the resolution files and mods") : L.t("لا يطابق ملفات الدقة (صُنعت لملف آخر)", "Does not match the resolution files (made for another file)"));
                    } catch (Exception e) { m = L.t("تعذر: ", "Failed: ") + e.getMessage(); }
                    final String msg = m;
                    runOnUiThread(() -> { sha.setText(msg); sha.setTextSize(12); });
                }).start();
            });
        });
        panel(() -> {
            text(L.t("السجلات", "Logs"), 17, white);
            File log = new File(getExternalFilesDir(null), "game.log"), old = new File(getExternalFilesDir(null), "game.log.old");
            status("game.log", log.isFile() ? Saves.human(log.length()) : L.t("لا يوجد", "None"), grey);
            status("game.log.old", old.isFile() ? Saves.human(old.length()) : L.t("لا يوجد", "None"), grey);
            button(L.t("نسخ آخر تشغيل (game.log)", "Copy last run (game.log)"), v -> copy("game.log", tail(log, 600)));
            button(L.t("نسخ التشغيل السابق (game.log.old)", "Copy previous run (game.log.old)"), v -> copy("game.log.old", tail(old, 600)));
            File crash = new File(getExternalFilesDir(null), "crash.txt");
            status("crash.txt", crash.isFile() ? Saves.human(crash.length()) + L.t(" (أعطال التطبيق)", " (app crashes)") : L.t("لا أعطال مسجلة", "No crashes recorded"), crash.isFile() ? warn : good);
            if (crash.isFile()) button(L.t("نسخ سجل الأعطال (crash.txt)", "Copy crash log (crash.txt)"), v -> copy("crash.txt", tail(crash, 300)));
        });
        panel(() -> {
            text(L.t("تعريف الرسوم", "GPU driver"), 17, white);
            String active = Drivers.active(this);
            Drivers.Driver d = active.equals(Drivers.BUNDLED) ? null : Drivers.get(this, active);
            status(L.t("الجهاز", "Device"), Drivers.device(), grey);
            status(L.t("المستعمل", "In use"), d == null ? L.t("Turnip المدمج، Mesa ", "Bundled Turnip, Mesa ") + Drivers.bundledVersion(this) : d.name + " " + d.version, good);
            if (d != null) { status(L.t("الحالة", "Status"), d.status + (d.error.isEmpty() ? "" : ": " + d.error), d.status.equals("ok") ? good : warn); status("GPU", d.gpu, grey); }
            button(L.t("إدارة التعريفات (الإعدادات ← تعريف الرسوم)", "Manage drivers (Settings → GPU driver)"), v -> { current = "settings"; tab = "driver"; build(); });
        });
        panel(() -> {
            text(L.t("ذاكرة الـ Shaders المؤقتة", "Shader cache"), 17, white);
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
        panel(() -> {
            text(L.t("التراخيص والمصدر", "Licences and source"), 17, white);
            text(L.t("التطبيق ومكتباته مرخّصة بـ GPL-2.0 أو أحدث، مع مكونات MIT وBSD وApache مذكورة في الإشعارات. الشيفرة المصدرية الكاملة ", "The app and its libraries are licensed under GPL-2.0 or later, with MIT, BSD and Apache components listed in the notices. The complete corresponding ")
                 + L.t("المطابقة لكل إصدار مرفقة بإصداره في GitHub (ملف ‎-source.tar.xz). لا يحتوي التطبيق أي ملف من اللعبة.", "source of each version is attached to its GitHub release (the -source.tar.xz file). The app contains no game file."), 12, grey);
            button(L.t("إشعارات المكونات (THIRD_PARTY_NOTICES)", "Component notices (THIRD_PARTY_NOTICES)"), v -> showAsset("THIRD_PARTY_NOTICES.md"));
            button(L.t("نص رخصة GPL-2.0", "GPL-2.0 licence text"), v -> showAsset("GPL-2.0.txt"));
            button(L.t("المصدر والبناء (SOURCE)", "Source and build (SOURCE)"), v -> showAsset("SOURCE.md"));
            button(L.t("نصوص تراخيص المكتبات المضمّنة", "Licence texts of bundled libraries"), v -> {
                StringBuilder all = new StringBuilder();
                try {
                    for (String n : getAssets().list("licenses/third-party")) {
                        all.append("==== ").append(n).append(" ====\n");
                        all.append(new String(readAll(getAssets().open("licenses/third-party/" + n)), StandardCharsets.UTF_8)).append("\n\n");
                    }
                } catch (Exception e) { all.append(e.getMessage()); }
                showText("Third-party licences", all.toString());
            });
        });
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
        new AlertDialog.Builder(this).setTitle(title).setView(s).setPositiveButton(L.t("إغلاق", "Close"), null).show();
    }
    private static String magic(File f) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[8];
            int n = in.read(b);
            String m = new String(b, 0, Math.max(0, n), StandardCharsets.US_ASCII);
            return Saves.human(f.length()) + (m.startsWith("BBPROBE") || m.startsWith("BBCONT") ? " · " + m : "");
        } catch (Exception e) { return L.t("لا يُقرأ", "Unreadable"); }
    }
    /** The device, the driver, the settings and the files; with `full`, the end of the log too. Paths are the app's own
     *  (no user name on Android); nothing from the game or the saves. */
    private String diagnostics(GameInfo g, boolean full) {
        StringBuilder s = new StringBuilder();
        s.append("CTR NF Android ").append(versionName()).append('\n');
        s.append("device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(", ").append(Drivers.device()).append('\n');
        String active = Drivers.active(this);
        s.append("driver: ").append(active.equals(Drivers.BUNDLED) ? "bundled Turnip " + Drivers.bundledVersion(this) : active).append('\n');
        s.append("game: ").append(g.title).append(' ').append(g.version).append(" (").append(GameInfo.regionName(g.title)).append("), ")
         .append(g.ready() ? "ready" : "problem: " + g.problem).append('\n');
        s.append("graphics: ").append(Mods.load(Mods.graphicsState(this))).append('\n');
        s.append("display: ").append(Display.describe(Mods.load(Display.state(this)))).append('\n');
        s.append("app: ").append(Mods.load(appState(this))).append('\n');
        StringBuilder mods = new StringBuilder();
        for (Mods.Mod m : Mods.list(this)) mods.append(m.id).append(m.enabled ? "+" : "-").append(m.problem == null ? "" : "(" + m.problem + ")").append(' ');
        s.append("mods: ").append(mods.length() == 0 ? "none" : mods.toString().trim()).append('\n');
        s.append("controls: touch ").append(Controls.active(this)).append(", gamepads ").append(Gamepad.connected().size()).append('\n');
        File crash = new File(getExternalFilesDir(null), "crash.txt");
        if (full && crash.isFile()) s.append("\n--- crash.txt (end) ---\n").append(tail(crash, 60)).append('\n');
        if (full) s.append("\n--- game.log (end) ---\n").append(tail(new File(getExternalFilesDir(null), "game.log"), 150)).append('\n');
        return s.toString();
    }

    // ---- Graphics: the render resolution and motion blur (game patches, Mods.java) ----
    private void graphics() {
        section(L.t("الرسوم (Graphics) — دقة التصيير داخل اللعبة", "Graphics — rendering resolution in the game"));
        Properties g = Mods.load(Mods.graphicsState(this));
        String preset = g.getProperty("preset", "balanced");
        String[] labels = {L.t("الأداء — تصيير 720p، دون ضبابية الحركة (أبرد: سخونة أقل بنحو 70%)", "Performance — 720p rendering, no motion blur (coolest: about 70% less heat)"),
                           L.t("موفّر — تصيير 900p مكبَّرًا بـ FSR 1 إلى 1080p (سخونة أقل بنحو 35%، و1.9 واط أقل)", "Saver — 900p rendering upscaled with FSR 1 to 1080p (about 35% less heat, 1.9 W less)"),
                           L.t("متوازن — 1080p، إعداد اللعبة الأصلي (الافتراضي)", "Balanced — 1080p, the game's own setting (default)"),
                           L.t("جودة — 1440p (مسار PS4 Pro)", "Quality — 1440p (PS4 Pro path)"), L.t("فائق — 2160p (تجريبي، ثقيل جدًا)", "Ultra — 2160p (experimental, very heavy)"), L.t("مخصص", "Custom")};
        RadioGroup presets = new RadioGroup(this);
        for (int i = 0; i < Mods.PRESETS.length; ++i) {
            RadioButton r = radio(presets, 100 + i, labels[i], Mods.PRESETS[i].equals(preset));
            String res = i == 0 ? "720" : i == 1 ? "900" : i == 3 ? "1440" : i == 4 ? "2160" : null;
            String why = res == null ? null : Mods.resolutionProblem(this, res);
            if (why != null) { r.setEnabled(false); r.setText(labels[i] + L.t("\n  غير متاح: ", "\n  Not available: ") + why); }
        }
        presets.setOnCheckedChangeListener((grp, id) -> act(() -> { g.setProperty("preset", Mods.PRESETS[id - 100]); saveGraphics(g); }));
        page.addView(presets);
        if (preset.equals("custom")) {
            text(L.t("دقة التصيير الداخلية", "Internal rendering resolution"), 15, white);
            RadioGroup res = new RadioGroup(this);
            res.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < Mods.RESOLUTIONS.length; ++i)
                radio(res, 200 + i, Mods.RESOLUTIONS[i] + "p", Mods.RESOLUTIONS[i].equals(Mods.resolution(g)))
                    .setEnabled(Mods.resolutionProblem(this, Mods.RESOLUTIONS[i]) == null);
            res.setOnCheckedChangeListener((grp, id) -> act(() -> { g.setProperty("render_res", Mods.RESOLUTIONS[id - 200]); saveGraphics(g); }));
            page.addView(res);
            CheckBox blur = new CheckBox(this);
            blur.setText(L.t("ضبابية الحركة (Motion blur)", "Motion blur"));
            blur.setTextColor(white);
            blur.setChecked(Mods.motionBlur(g));
            blur.setOnCheckedChangeListener((v, on) -> act(() -> { g.setProperty("motion_blur", on ? "1" : "0"); saveGraphics(g); }));
            page.addView(blur);
        }
        text(L.t("الحالي: تصيير ", "Now: rendering ") + Mods.resolution(g) + L.t("p، ضبابية الحركة ", "p, motion blur ") + (Mods.motionBlur(g) ? L.t("تعمل", "on") : L.t("متوقفة", "off"))
             + L.t(".\nالإخراج: 1920×1080 حتى 1080p، و3840×2160 فوقها. طريقة وضعه على الشاشة في قسم العرض.\n", ".\nOutput: 1920×1080 up to 1080p, 3840×2160 above. How it is placed on the screen is under Display.\n")
             + L.t("غير متاح في هذه النسخة: جودة الخامات، الظلال، تنعيم الحواف، الترشيح، وجودة المؤثرات (الأسباب في التقرير).", "Not available in this version: texture quality, shadows, anti-aliasing, filtering and effects quality (reasons in the report)."), 13, grey);
        button(L.t("استعادة إعدادات الرسوم الافتراضية", "Restore default graphics settings"), v -> act(() -> saveGraphics(new Properties())));
    }
    private void saveGraphics(Properties g) { io(() -> Mods.store(Mods.graphicsState(this), g)).run(); build(); }

    // ---- Display: where the picture goes on the screen (Display.java, the presenter's geometry) ----
    private void display() {
        section(L.t("العرض (Display) — طريقة وضع الصورة على الشاشة", "Display — how the picture is placed on the screen"));
        text(L.t("لا يغيّر دقة التصيير ولا يكلّف شيئًا من الأداء: يغيّر مكان الصورة وحجمها فقط. يُطبَّق عند فتح شاشة اللعب التالية.", "It changes neither the rendering resolution nor performance: only the picture's place and size. It applies the next time the game screen opens."), 13, grey);
        Properties d = Mods.load(Display.state(this));
        Display.Preview preview = new Display.Preview(this);
        String[] labels = {
            L.t("Fit / Maintain Aspect Ratio (الافتراضي) — الصورة كاملة بنسبتها الأصلية 16:9، وأشرطة سوداء على الجانبين", "Fit / Maintain Aspect Ratio (default) — the whole picture in its own 16:9 shape, black bars at the sides"),
            L.t("Stretch — تملأ الشاشة كلها، وتتغير نسبة الصورة (تمدد أفقي)", "Stretch — fills the whole screen; the picture's shape changes (stretched sideways)"),
            L.t("Crop to Fill (Fill Screen) — تملأ الشاشة بنسبتها الأصلية، ويُقص الزائد من الأعلى والأسفل", "Crop to Fill (Fill Screen) — fills the screen in its own shape; the extra at the top and bottom is cut off"),
            L.t("Integer Scaling — مضاعف صحيح لبكسلات الصورة (على هذه الشاشة 1×)، دون أي تحجيم كسري", "Integer Scaling — a whole multiple of the picture's pixels (1× on this screen), no fractional scaling"),
            L.t("Custom Aspect Ratio — الصورة كاملة بالنسبة التي تختارها", "Custom Aspect Ratio — the whole picture in the shape you choose")};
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
        TextView zl = text(L.t("حجم الصورة (Zoom): ", "Picture size (Zoom): ") + Display.zoom(d) + L.t("% — يصغّر الصورة لتبتعد عن حواف الشاشة المستديرة", "% — makes the picture smaller to keep it off the screen's rounded edges"), 14, white);
        SeekBar zoom = new SeekBar(this);
        zoom.setMin(50);
        zoom.setMax(100);
        zoom.setProgress(Display.zoom(d));
        zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (!user) return;
                d.setProperty("zoom", String.valueOf(v));
                zl.setText(L.t("حجم الصورة (Zoom): ", "Picture size (Zoom): ") + v + "%");
                preview.show(d);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { io(() -> Mods.store(Display.state(Launcher.this), d)).run(); }
        });
        page.addView(zoom);
        text(L.t("معاينة على شكل شاشة هذا الهاتف (الدائرة تكشف أي تمدد، والإطار الأبيض حواف الصورة):", "Preview in this phone's screen shape (the circle shows any stretch; the white frame is the picture's edge):"), 13, grey);
        preview.show(d);
        page.addView(preview);
        text(L.t("ملء الشاشة (Fullscreen) يعمل دائمًا: أشرطة النظام مخفية ومنطقة الكاميرا مستخدمة. الدقة المخصصة (Custom Resolution) هي دقة التصيير في قسم الرسوم.", "Fullscreen is always on: system bars hidden and the camera area used. Custom resolution is the rendering resolution under Graphics."), 12, grey);
        button(L.t("استعادة العرض الافتراضي", "Restore default display"), v -> act(() -> saveDisplay(new Properties())));
    }
    private void saveDisplay(Properties d) { io(() -> Mods.store(Display.state(this), d)).run(); build(); }

    // ---- GPU Driver: the bundled Turnip or an added one (Drivers.java) ----
    private void driver() {
        section(L.t("تعريف الرسوم (GPU Driver)", "GPU driver"));
        text(L.t("الجهاز: ", "Device: ") + Drivers.device(), 13, grey);
        String problem = Drivers.deviceProblem();
        if (problem != null) text(problem, 13, warn);
        String active = Drivers.active(this);
        RadioGroup g = new RadioGroup(this);
        radio(g, 500, L.t("Turnip المدمج (Mesa ", "Bundled Turnip (Mesa ") + Drivers.bundledVersion(this) + L.t(") — الافتراضي، مختبر", ") — default, tested"), active.equals(Drivers.BUNDLED));
        List<Drivers.Driver> ds = Drivers.list(this);
        for (int i = 0; i < ds.size(); ++i) {
            Drivers.Driver x = ds.get(i);
            String st = x.status.equals("ok") ? L.t("يعمل", "On") + (x.gpu.isEmpty() ? "" : " (" + x.gpu + ")") : x.status.equals("failed") ? L.t("فشل: ", "Failed: ") + x.error : L.t("لم يُجرَّب بعد", "Not tried yet");
            RadioButton r = radio(g, 501 + i, x.name + " — " + x.version + "\n  " + st + L.t("\n  من: ", "\n  From: ") + x.source, x.id.equals(active));
            if (x.status.equals("failed")) r.setTextColor(warn);
        }
        g.setOnCheckedChangeListener((grp, id) -> act(() -> {
            io(() -> Drivers.setActive(this, id == 500 ? Drivers.BUNDLED : ds.get(id - 501).id)).run();
            build();
        }));
        page.addView(g);
        if (driverMessage != null) text(driverMessage, 13, driverMessage.contains("not") || driverMessage.contains("لم يُضف") ? warn : good);
        Button pick = button(L.t("إضافة تعريف من ملف (.zip أو .so)…", "Add a driver from a file (.zip or .so)…"), v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, PICK_DRIVER);
        });
        pick.setEnabled(problem == null);
        button(L.t("استيراد كل ما في مجلد التعريفات", "Import everything in the drivers folder"), v -> new Thread(() -> {
            List<String> r = Drivers.importFolder(this);
            runOnUiThread(() -> { driverMessage = String.join("\n", r); build(); });
        }).start()).setEnabled(problem == null);
        text(L.t("المجلد: ", "Folder: ") + Drivers.dropFolder(this), 12, grey);
        if (!ds.isEmpty()) {
            Drivers.Driver chosen = active.equals(Drivers.BUNDLED) ? null : Drivers.get(this, active);
            if (chosen != null) button(L.t("حذف التعريف المختار: ", "Delete the chosen driver: ") + chosen.name, v -> act(io(() -> { Drivers.remove(this, chosen.id); build(); })));
        }
        text(L.t("يُقبل التعريف إذا كان مكتبة ARM64 تصدّر مدخل تعريف Vulkan (ICD أو حزمة adrenotools). لا يُستبدل أي ملف في النظام ولا يلزم Root. ", "A driver is accepted if it is an ARM64 library that exports a Vulkan driver entry (ICD or adrenotools package). No system file is replaced and no root is needed. ")
             + L.t("إذا لم تظهر صورة خلال 60 ثانية أو انتهت اللعبة قبل أول صورة، يُعلَّم التعريف «فشل» ويعود التطبيق تلقائيًا إلى المدمج. ", "If no picture appears within 60 seconds or the game ends before the first picture, the driver is marked \"failed\" and the app goes back to the bundled one by itself. ")
             + L.t("تعريف Qualcomm الأصلي غير معروض: يفقد الجهاز (device lost) في هذه اللعبة.", "The stock Qualcomm driver is not listed: it loses the device (device lost) in this game."), 12, grey);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_DRIVER || result != RESULT_OK || data == null || data.getData() == null) return;
        driverMessage = L.t("جارٍ الفحص…", "Checking…");
        build();
        new Thread(() -> {
            String m;
            try { Drivers.Driver d = Drivers.add(this, data.getData()); m = L.t("أُضيف «", "added \"") + d.name + L.t("» ", "\" ") + d.version + " (" + d.entry + ")"; }
            catch (Exception e) { m = L.t("لم يُضف: ", "not added: ") + e.getMessage(); }
            final String msg = m;
            runOnUiThread(() -> { driverMessage = msg; build(); });
        }).start();
    }

    // ---- Touch Controls: the layouts (Controls.java) and their editor ----
    private void controls() {
        section(L.t("أزرار اللمس (Touch Controls)", "Touch controls"));
        String active = Controls.active(this);
        RadioGroup g = new RadioGroup(this);
        for (int i = 0; i < Controls.LAYOUTS.length; ++i)
            radio(g, 600 + i, Controls.LAYOUT_NAMES[i] + (Controls.changed(this, Controls.LAYOUTS[i]) ? L.t(" (معدّل)", " (changed)") : ""), Controls.LAYOUTS[i].equals(active));
        g.setOnCheckedChangeListener((grp, id) -> act(io(() -> { Controls.setActive(this, Controls.LAYOUTS[id - 600]); build(); })));
        page.addView(g);
        button(L.t("فتح محرر أزرار اللمس", "Open the touch controls editor"), v -> startActivity(new Intent(this, ControlsEditor.class)));
        button(L.t("استعادة التخطيط المختار إلى شكله الأصلي", "Restore the chosen layout to its original form"), v -> act(() -> { Controls.reset(this, active); build(); }));
        text(L.t("في المحرر: المس زرًا لاختياره واسحبه، وغيّر حجمه وشفافيته وإظهاره، و«Spacing» يباعد أزرار المجموعة (أزرار الوجه، الأسهم). ", "In the editor: touch a button to choose it and drag it; change its size, opacity and visibility; \"Spacing\" spreads a group (face buttons, D-pad). ")
             + L.t("الأزرار المتداخلة تظهر بالأحمر ولا يُحفظ التخطيط حتى تُفصل. زر ☰ يفتح قائمة الإيقاف (ومنها المحرر وExit Game) ولا يُخفى.", "Overlapping buttons turn red and the layout is not saved until they are apart. The ☰ button opens the pause menu (with the editor and Exit Game) and cannot be hidden."), 12, grey);
    }

    // ---- Mods (Mods.java) ----
    private void mods() {
        section(L.t("المودات (Mods)", "Mods"));
        List<Mods.Mod> mods = Mods.list(this);
        if (mods.isEmpty()) text(L.t("لا توجد مودات في ", "No mods in ") + Mods.root(this) + "/mods", 14, grey);
        for (Mods.Mod m : mods) {
            Switch s = new Switch(this);
            s.setText(m.name + (m.version.isEmpty() ? "" : "  v" + m.version));
            s.setTextColor(white);
            s.setTextSize(17);
            s.setChecked(m.enabled && m.problem == null);
            s.setEnabled(m.problem == null);
            s.setOnCheckedChangeListener((v, on) -> {
                if (!steady()) { build(); return; }                                  // moved under the finger: put the switch back
                if (!on) { act(io(() -> { Mods.setEnabled(this, m.id, false); build(); })); return; } // turning off needs no question
                AlertDialog ask = new AlertDialog.Builder(this).setTitle(L.t("تفعيل «", "Turn on \u201c") + m.name + L.t("»؟", "\u201d?"))
                    .setMessage(L.t("يغيّر هذا المود اللعبة أثناء التشغيل، ويبقى مفعّلًا حتى توقفه.", "This mod changes the game while it runs, and stays on until you turn it off.")
                        + (m.save.equals("separate") ? L.t("\nيستعمل ملف حفظ منفصلًا ولا يمس حفظك.", "\nIt uses a separate save file and does not touch your save.") : ""))
                    .setPositiveButton(L.t("تفعيل", "Turn on"), (d, w) -> act(io(() -> { Mods.setEnabled(this, m.id, true); build(); })))
                    .setNegativeButton(L.t("إلغاء", "Cancel"), (d, w) -> build()).create();
                ask.setOnCancelListener(d -> build());
                ask.setCanceledOnTouchOutside(false);
                ask.show();
            });
            page.addView(s);
            StringBuilder d = new StringBuilder(m.description);
            if (!m.author.isEmpty()) d.append(L.t("\nالمؤلف: ", "\nAuthor: ")).append(m.author);
            if (m.save.equals("separate")) d.append(L.t("\nيستعمل ملف حفظ منفصلًا (saves/mods-…)، ولا يمس حفظك الأصلي. أول مرة تظهر اتفاقية الترخيص فيه.", "\nUses a separate save file (saves/mods-…) and does not touch your own save. The licence agreement shows in it the first time."));
            d.append(L.t("\nالحالة: ", "\nStatus: ")).append(m.problem != null ? L.t("غير صالح — ", "Invalid — ") + m.problem : m.enabled ? L.t("مفعّل", "On") : L.t("متوقف", "Off"));
            text(d.toString(), 13, m.problem != null ? warn : grey);
        }
        button(L.t("إيقاف كل المودات", "Turn off all mods"), v -> act(io(() -> { Mods.disableAll(this); build(); })));
    }

    // ---- Performance ----
    private void performance(Properties app) {
        section(L.t("الأداء (Performance)", "Performance"));
        Switch pacing = new Switch(this);
        pacing.setText(L.t("انتظام الإطارات (Frame Pacing)", "Frame pacing"));
        pacing.setTextColor(white);
        pacing.setChecked(!app.getProperty("pacing", "1").equals("0"));
        pacing.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty("pacing", on ? "1" : "0"); Mods.store(appState(this), app); build(); })));
        page.addView(pacing);
        text(L.t("يعمل: كل إطار 33.3 ms على الشاشة (95.9% مقابل 90% دونه، وتقطع أقل بنحو 3 أضعاف)، مقابل نحو 15 ms تأخير عرض. متوقف: أقل تأخير، وتقطع أكثر.", "On: every frame stays 33.3 ms on screen (95.9% vs 90% without it, about 3 times less stutter), for about 15 ms of display delay. Off: least delay, more stutter."), 12, grey);
        Switch stats = new Switch(this);
        stats.setText(L.t("مؤشرات الجهاز أثناء اللعب (FPS، الحرارة، الذاكرة)", "Device indicators while playing (FPS, temperature, memory)"));
        stats.setTextColor(white);
        stats.setChecked(!app.getProperty("stats", "1").equals("0"));
        stats.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty("stats", on ? "1" : "0"); Mods.store(appState(this), app); build(); })));
        page.addView(stats);
        text(L.t("أعلى الشاشة: أخضر مريح، أبيض طبيعي، برتقالي يقترب من الحد، أحمر عند الحد. قراءات حقيقية فقط (N/A إن لم يتوفر الحساس)، والحدود من نقاط التقييد الحراري لهذا الجهاز. المس المؤشرات أثناء اللعب لعرض الحدود.",
            "At the top of the screen: green comfortable, white normal, orange nearing a limit, red at a limit. Real readings only (N/A when there is no sensor), limits from this device's thermal trip points. Tap the indicators while playing to see the limits."), 12, grey);
        Switch perf = new Switch(this);
        perf.setText(L.t("لوحة القياس التفصيلية (FPS، المعالج، الرسوم، الحرارة)", "Detailed measurement panel (FPS, CPU, GPU, temperature)"));
        perf.setTextColor(white);
        perf.setChecked(app.getProperty("perf", "0").equals("1"));
        perf.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty("perf", on ? "1" : "0"); Mods.store(appState(this), app); build(); })));
        page.addView(perf);
        text(L.t("تكتب أيضًا جلسة قياس في ", "Also writes a measurement session to ") + new File(Mods.root(this), "perf") + ".", 12, grey);
    }

    // ---- Restore Defaults ----
    private void defaults() {
        section(L.t("استعادة الافتراضي (Restore Defaults)", "Restore Defaults"));
        text(L.t("يعيد الرسوم والعرض وأزرار اللمس (كل التخطيطات) وأزرار يد التحكم والتعريف المدمج والأداء، ويوقف المودات. لا يحذف ملفات الحفظ ولا التعريفات المضافة ولا المودات.", "Restores graphics, display, touch controls (all layouts), gamepad buttons, the bundled driver and performance, and turns mods off. Saves, added drivers and mods are not deleted."), 12, grey);
        button(L.t("استعادة كل الإعدادات الافتراضية", "Restore all default settings"), v -> new AlertDialog.Builder(this).setTitle("Restore Defaults")
            .setMessage(L.t("إعادة كل الإعدادات إلى الافتراضي؟", "Restore all settings to their defaults?")).setNegativeButton(L.t("لا", "No"), null)
            .setPositiveButton(L.t("نعم", "Yes"), (dlg, w) -> act(io(() -> {
                Mods.store(Mods.graphicsState(this), new Properties());
                Mods.store(Display.state(this), new Properties());
                Properties kept = new Properties(); // the interface language is a choice, not a setting to reset
                kept.setProperty("lang", L.code());
                Mods.store(appState(this), kept);
                Mods.disableAll(this);
                for (String id : Controls.LAYOUTS) Controls.reset(this, id);
                Controls.setActive(this, "default");
                Gamepad.reset(this);
                Drivers.setActive(this, Drivers.BUNDLED);
                driverMessage = null;
                build();
            }))).show());
    }
}

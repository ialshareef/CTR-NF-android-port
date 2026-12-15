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
    private static final String[] PAGES = {"play", "settings", "online", "gamepad", "mods", "saves", "dlc", "achievements", "tools"};
    private static final String[] PAGE_ICONS = {"▶", "⚙", "🌐", "🎮", "🧩", "💾", "📦", "🏆", "🛠"};
    private static final String[] PAGE_NAMES = {"Play", "Settings", "Online", "Gamepad", "Mods", "Saves", "DLC", "Achievements", "Tools"};
    private static final String[] PAGE_AR = {"اللعب", "الإعدادات", "اللعب عبر الإنترنت", "يد التحكم", "المودات", "الحفظ", "المحتوى الإضافي", "الإنجازات", "الأدوات"};
    private static final String[] TABS = {"graphics", "display", "driver", "touch", "performance", "defaults"};
    private static final String[] TAB_NAMES = {"الرسوم", "العرض", "تعريف الرسوم", "أزرار اللمس", "الأداء", "الافتراضي"};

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
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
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
        menu.setContentDescription("القائمة");
        menu.setOnClickListener(v -> { navChoice = !navOpen; build(); });
        bar.addView(menu);
        int at = index(current);
        TextView title = new TextView(this);
        title.setText(PAGE_AR[at] + "  ·  " + PAGE_NAMES[at]);
        title.setTextSize(17);
        title.setTextColor(white);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        GameInfo g = GameInfo.read(this);
        TextView chip = new TextView(this);
        chip.setText(g.sfo ? GameInfo.regionName(g.title) + " " + g.version : "لا لعبة");
        chip.setTextColor(g.ready() ? good : warn);
        chip.setTextSize(12);
        chip.setPadding(dp(10), dp(4), dp(10), dp(4));
        chip.setBackground(round(card, dp(12)));
        bar.addView(chip);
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
        if (y != null) scroll.post(() -> scroll.scrollTo(0, y));
        padTest = current.equals("gamepad") ? new Gamepad(this) : null;
    }
    private static int index(String p) { for (int i = 0; i < PAGES.length; ++i) if (PAGES[i].equals(p)) return i; return 0; }

    private View nav(boolean labels) {
        ScrollView s = new ScrollView(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(8), dp(12), dp(8), dp(12));
        s.addView(l);
        s.setBackgroundColor(rail);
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
            t.setText(labels ? PAGE_ICONS[i] + "   " + PAGE_AR[i] : PAGE_ICONS[i]);
            t.setTextSize(labels ? 14 : 18);
            t.setTextColor(p.equals(current) ? Color.BLACK : white);
            t.setGravity(labels ? Gravity.CENTER_VERTICAL | Gravity.START : Gravity.CENTER);
            t.setPadding(dp(10), dp(8), dp(10), dp(8));
            t.setBackground(p.equals(current) ? round(accent, dp(10)) : null);
            t.setContentDescription(PAGE_NAMES[i]);
            t.setOnClickListener(v -> { current = p; if (!wide()) navChoice = false; build(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(4);
            l.addView(t, lp);
        }
        TextView ver = new TextView(this);
        ver.setText(labels ? "الإصدار " + versionName() : "");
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
        r.addView(l, new LinearLayout.LayoutParams(dp(118), -2));
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextColor(white);
        v.setTextSize(13);
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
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
        try { r.run(); } catch (RuntimeException e) { text("خطأ: " + e.getMessage(), 14, bad); }
    }
    private interface Job { void run() throws Exception; }
    private Runnable io(Job j) { return () -> { try { j.run(); } catch (Exception e) { throw new RuntimeException(e.getMessage(), e); } }; }
    private void confirm(String title, String message, Runnable yes) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("لا", null)
            .setPositiveButton("نعم", (d, w) -> act(yes)).show();
    }

    /** Performance settings: frame pacing in the presenter, the performance panel (BB_PERF). */
    static File appState(android.content.Context c) { return new File(Mods.settingsDir(c), "app.properties"); }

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
            text("تشغيل نسختك من اللعبة (PS4) على Android عبر OCTR وFEX وshadPS4", 12, grey);
            status("ملفات اللعبة", g.ready() ? "جاهزة" : g.problem, g.ready() ? good : bad);
            status("الإصدار", g.sfo ? g.version + "  (" + g.title + ")" : "غير معروف", g.sfo && "01.21".equals(g.version) ? good : warn);
            status("المنطقة", GameInfo.regionArabic(g.title) + (GameInfo.EUROPE.equals(g.title) ? " — تجريبية، غير مختبرة" : ""),
                   g.usa() ? good : GameInfo.EUROPE.equals(g.title) ? warn : bad);
            int bootOk = 0;
            for (boolean b : g.boot.values()) if (b) ++bootOk;
            status("ملفات الإقلاع", bootOk + " من " + g.boot.size(), g.bootReady() ? good : bad);
            String active = Drivers.active(this);
            Drivers.Driver d = active.equals(Drivers.BUNDLED) ? null : Drivers.get(this, active);
            status("تعريف الرسوم", d == null ? "Turnip المدمج (Mesa " + Drivers.bundledVersion(this) + ")" : d.name + " " + d.version + " (" + d.status + ")",
                   d == null || d.status.equals("ok") ? good : warn);
            String res = Mods.resolution(gr), why = Mods.resolutionProblem(this, res);
            status("الرسوم", gr.getProperty("preset", "balanced") + " · " + (why == null ? res : "1080") + "p" + (Mods.motionBlur(gr) ? "" : " · دون ضبابية"),
                   why == null ? good : warn);
            status("العرض", Display.describe(Mods.load(Display.state(this))), good);
            int on = 0, broken = 0;
            for (Mods.Mod m : Mods.list(this)) { if (m.enabled && m.problem == null) ++on; if (m.enabled && m.problem != null) ++broken; }
            status("المودات", on + " مفعّل" + (broken > 0 ? "، " + broken + " مرفوض" : ""), broken > 0 ? warn : good);
            int pads = Gamepad.connected().size();
            status("التحكم", "لمس: " + Controls.active(this) + (pads > 0 ? " · يد تحكم: " + pads : ""), good);
            status("انتظام الإطارات", app.getProperty("pacing", "1").equals("0") ? "متوقف" : "يعمل", good);
            if (testProgress != null) status("مجلد الحفظ", "اختبار: " + testProgress, warn);
        });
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
        if (GameInfo.EUROPE.equals(g.title))
            text("النسخة الأوروبية مقبولة تجريبيًا: لم تُختبر على Android بعد، ورقع الدقة وضبابية الحركة والمودات (مكتوبة لعناوين النسخة الأمريكية) لا تُطبَّق عليها.", 13, warn);
        panel(() -> {
            TextView head = text((logOpen ? "▾" : "▸") + "  سجل التشغيل (game.log)", 16, white);
            head.setOnClickListener(v -> { logOpen = !logOpen; build(); });
            if (logOpen) {
                mono(tail(new File(getExternalFilesDir(null), "game.log"), 60));
                button("نسخ السجل", v -> copy("game.log", tail(new File(getExternalFilesDir(null), "game.log"), 400)));
            }
        });
    }
    private String tail(File f, int lines) {
        try {
            List<String> all = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            return String.join("\n", all.subList(Math.max(0, all.size() - lines), all.size()));
        } catch (Exception e) { return "لا يوجد سجل بعد (" + f.getName() + ")"; }
    }
    private void copy(String label, String s) {
        ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(label, s));
        text("نُسخ إلى الحافظة.", 13, good);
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
            c.setText(TAB_NAMES[i]);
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
            text("غير متاح في نسخة Android", 18, warn);
            text("اللعب عبر الإنترنت في نسخة الكمبيوتر يمر بمكوّنات خاصة بها (خدمة Epic Online Services عبر جسر eosbridge، "
                 + "وخادم RyuNet للمطابقة، وتسجيل الدخول بـ Discord). هذه المكوّنات لم تُنقل إلى Android، والتطبيق لا يطلب "
                 + "صلاحية الإنترنت أصلًا. لذلك لا يوجد هنا أي خيار للعب عبر الإنترنت.", 14, grey);
            text("المتاح: كل أنماط اللعب دون اتصال (المغامرة، السباق الفردي، الكؤوس، التحديات).", 14, white);
        });
    }

    // ================================ Gamepad ================================
    private void gamepadPage() {
        List<InputDevice> pads = Gamepad.connected();
        panel(() -> {
            text("أذرع التحكم المتصلة", 17, white);
            if (pads.isEmpty()) text("لا توجد يد تحكم متصلة. صِل يد تحكم Bluetooth أو USB (OTG) وستظهر هنا تلقائيًا.", 14, grey);
            for (InputDevice d : pads) status("متصلة", Gamepad.describe(d), good);
            text("اللعبة تقرأ يد تحكم واحدة: أي يد متصلة تتحكم باللاعب الأول. أزرار اللمس تختفي عند استعمال اليد وتعود عند لمس الشاشة. "
                 + "زر Home/Mode في اليد يفتح قائمة الإيقاف.", 13, grey);
        });
        panel(() -> {
            text("اختبار الأزرار", 17, white);
            text("اضغط أي زر أو حرّك العصا في يد التحكم:", 13, grey);
            padView = mono("—");
        });
        Map<Integer, String> map = Gamepad.mapping(this);
        panel(() -> {
            text("تخصيص الأزرار", 17, white);
            text(remapping == null ? "المس زرًا من أزرار PS4 أدناه، ثم اضغط زر يد التحكم الذي تريده له." :
                 "اضغط الآن زر يد التحكم لـ " + Gamepad.LABELS[java.util.Arrays.asList(Gamepad.BUTTONS).indexOf(remapping)] + " (أو المسه مرة أخرى للإلغاء)", 13,
                 remapping == null ? grey : accent);
            for (int i = 0; i < Gamepad.BUTTONS.length; ++i) {
                final String b = Gamepad.BUTTONS[i];
                StringBuilder keys = new StringBuilder();
                for (Map.Entry<Integer, String> e : map.entrySet())
                    if (e.getValue().equals(b)) keys.append(keys.length() == 0 ? "" : "، ").append(KeyEvent.keyCodeToString(e.getKey()).replace("KEYCODE_", ""));
                Button x = button(Gamepad.LABELS[i] + "   ←   " + (keys.length() == 0 ? "(لا شيء)" : keys), v -> { remapping = b.equals(remapping) ? null : b; build(); });
                if (b.equals(remapping)) x.setBackground(round(accent, dp(10)));
            }
            text("العصوان والزنادان التناظريان يبقيان على محاورهما. الأسهم تعمل من الأزرار ومن الـ HAT.", 12, grey);
            button("استعادة الأزرار الافتراضية", v -> { Gamepad.reset(this); remapping = null; build(); });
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
                lastKey = KeyEvent.keyCodeToString(e.getKeyCode()).replace("KEYCODE_", "") + " → " + (to == null ? "(غير مخصص)" : to);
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
        padView.setText((d == null ? "" : d.getName() + "\n") + (w.isEmpty() ? "(لا شيء مضغوط)" : w) + (lastKey == null ? "" : "\nآخر زر: " + lastKey));
    }

    // ================================ Mods ================================
    private void modsPage(GameInfo g) {
        panel(() -> {
            status("لعبتك", GameInfo.regionName(g.title) + " " + g.version + " (" + (g.title.isEmpty() ? "?" : g.title) + ")", g.usa() ? good : warn);
            text("كل مود مربوط بإصدار اللعبة ومنطقتها وبصمة SHA-256 لملف تشغيلك. المودات الحالية للنسخة الأمريكية 1.21، "
                 + "ويرفض التطبيق أي مود لا يطابق لعبتك ويذكر السبب. لا يغيّر أي مود ملفات اللعبة، والمود الذي يغيّر التقدم يستعمل حفظًا منفصلًا.", 13, grey);
        });
        mods();
    }

    // ================================ Saves ================================
    private void savesPage() {
        if (saveMessage != null) text(saveMessage, 14, saveMessage.startsWith("خطأ") ? bad : good);
        boolean running = Game.current != null && Game.current.running();
        if (running) text("اللعبة تعمل الآن: الاستعادة متوقفة حتى تخرج منها (Exit Game).", 14, warn);
        text("كل حفظ داخل مجلد رقم نسخته (CUSA13795 أمريكية، CUSA14876 أوروبية)، فلا يختلط حفظ النسختين، ولا تنسخ الاستعادة إلا داخل نفس النسخة ونفس الخانة. "
             + "قبل كل استعادة تُؤخذ نسخة يدوية مما هو موجود. النسخ اليدوية في المجلد الخارجي save-backups ويمكن نقلها من الهاتف.", 13, grey);
        for (Saves.Profile p : Saves.profiles(this, testProgress)) {
            List<Saves.Slot> slots = Saves.slots(p);
            panel(() -> {
                text(p.label, 17, white);
                if (slots.isEmpty()) text("لا يوجد حفظ بعد.", 13, grey);
                SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT);
                for (Saves.Slot s : slots) {
                    status(GameInfo.regionName(s.title), s.title + " / " + s.name + " · " + Saves.human(s.size()) + " · " + f.format(new Date(s.time())), GameInfo.USA.equals(s.title) ? good : warn);
                    button("نسخة احتياطية الآن", v -> act(io(() -> { File to = Saves.backup(this, p, s); saveMessage = "حُفظت النسخة: " + to.getName(); build(); })));
                    List<Saves.Backup> bs = Saves.backups(this, p, s);
                    if (bs.isEmpty()) text("لا توجد نسخ احتياطية.", 12, grey);
                    for (int i = 0; i < Math.min(bs.size(), 6); ++i) {
                        Saves.Backup b = bs.get(i);
                        Button r = button("استعادة: " + b.name.substring(s.name.length() + 1) + " (" + b.kind + ")", v -> confirm("استعادة الحفظ",
                            "وضع النسخة " + b.name + " مكان حفظ " + s.title + "/" + s.name + "؟ يُحفظ الحالي أولًا نسخةً يدوية.",
                            io(() -> {
                                try { File safety = Saves.restore(this, p, s, b); saveMessage = "استُعيدت النسخة. الحفظ السابق في: " + safety.getName(); }
                                catch (Exception e) { saveMessage = "خطأ: " + e.getMessage(); }
                                build();
                            })));
                        r.setEnabled(!running);
                    }
                    if (bs.size() > 6) text("و" + (bs.size() - 6) + " نسخ أقدم.", 12, grey);
                }
            });
        }
    }

    // ================================ DLC ================================
    private void dlc(GameInfo g) {
        File f = new File(GameInfo.bootDir(this), "content.bin");
        panel(() -> {
            text("المحتوى الإضافي (DLC)", 17, white);
            try {
                byte[] b = Files.readAllBytes(f.toPath());
                ByteBuffer x = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
                if (b.length < 32 || !new String(b, 0, 8, StandardCharsets.US_ASCII).equals("BBCONT02")) throw new Exception("صيغة غير معروفة");
                int sku = x.getInt(8), n = x.getInt(28);
                status("نسخة اللعبة", sku == 3 ? "كاملة (full)" : sku == 1 ? "تجريبية (trial)" : String.valueOf(sku), good);
                status("الإضافات المثبتة", String.valueOf(n), n > 0 ? good : grey);
                for (int i = 0; i < n && 32 + i * 20 + 20 <= b.length; ++i) {
                    String label = new String(b, 32 + i * 20, 20, StandardCharsets.US_ASCII).replace("\0", "");
                    status("إضافة", label, good);
                }
            } catch (Exception e) {
                status("content.bin", "غير موجود أو لا يُقرأ (" + e.getMessage() + ")", bad);
            }
            text("هذه القائمة من boot/content.bin الذي يصنعه OCTR على الكمبيوتر. لإضافة DLC تملكه: ضع حزمه (.pkg) في مجلد DLC "
                 + "في OCTR للكمبيوتر، شغّله مرة، ثم انسخ content.bin الجديد إلى boot/ في الهاتف. محتوى CTR الإضافي رخصة فقط "
                 + "(المحتوى نفسه داخل اللعبة)، ولا يحتاج ملفات أخرى.", 13, grey);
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
                text(p.label + " — " + got.size() + " من " + Trophies.LIST.length, 17, white);
                text("النقاط " + points + " من " + all + " · من trophies/" + title + "/unlocked.txt الذي تكتبه اللعبة أثناء اللعب", 12, grey);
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
            text("التشخيص", 17, white);
            mono(diagnostics(g, false));
            button("تصدير تقرير التشخيص", v -> act(io(() -> {
                String report = diagnostics(g, true);
                File dir = new File(getExternalFilesDir(null), "diagnostics");
                dir.mkdirs();
                File out = new File(dir, "report-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".txt");
                Files.write(out.toPath(), report.getBytes(StandardCharsets.UTF_8));
                copy("diagnostics", report);
                text("حُفظ في Android/data/" + getPackageName() + "/files/diagnostics/" + out.getName() + " ونُسخ إلى الحافظة.", 13, good);
            })));
            text("التقرير: الجهاز، والتعريف، والإعدادات، وحالة الملفات، وآخر 150 سطرًا من السجل. لا يحتوي اسمك ولا ملفات اللعبة ولا الحفظ.", 12, grey);
        });
        panel(() -> {
            text("التحقق من الملفات", 17, white);
            status("game/eboot.bin", g.eboot ? Saves.human(g.ebootSize) : "غير موجود", g.eboot ? good : bad);
            status("param.sfo", g.sfo ? g.title + " " + g.version : "غير موجود", g.sfo ? good : bad);
            for (Map.Entry<String, Boolean> b : g.boot.entrySet()) status("boot/" + b.getKey(), b.getValue() ? magic(new File(GameInfo.bootDir(this), b.getKey())) : "ناقص", b.getValue() ? good : bad);
            Button sha = button("حساب بصمة eboot.bin (SHA-256) ومطابقتها مع المودات", null);
            sha.setOnClickListener(v -> {
                sha.setText("جارٍ الحساب…");
                sha.setEnabled(false);
                new Thread(() -> {
                    String m;
                    try {
                        String s = Mods.gameSha(this);
                        String want = "";
                        try { want = new org.json.JSONObject(new String(Files.readAllBytes(new File(getExternalFilesDir(null), "graphics/graphics.json").toPath()), StandardCharsets.UTF_8)).optString("eboot_sha256"); }
                        catch (Exception ignored) { }
                        m = "SHA-256: " + s + "\n" + (want.isEmpty() ? "لا توجد ملفات دقة لمقارنتها" : want.equalsIgnoreCase(s) ? "يطابق ملفات الدقة والمودات" : "لا يطابق ملفات الدقة (صُنعت لملف آخر)");
                    } catch (Exception e) { m = "تعذر: " + e.getMessage(); }
                    final String msg = m;
                    runOnUiThread(() -> { sha.setText(msg); sha.setTextSize(12); });
                }).start();
            });
        });
        panel(() -> {
            text("السجلات", 17, white);
            File log = new File(getExternalFilesDir(null), "game.log"), old = new File(getExternalFilesDir(null), "game.log.old");
            status("game.log", log.isFile() ? Saves.human(log.length()) : "لا يوجد", grey);
            status("game.log.old", old.isFile() ? Saves.human(old.length()) : "لا يوجد", grey);
            button("نسخ آخر تشغيل (game.log)", v -> copy("game.log", tail(log, 600)));
            button("نسخ التشغيل السابق (game.log.old)", v -> copy("game.log.old", tail(old, 600)));
            File crash = new File(getExternalFilesDir(null), "crash.txt");
            status("crash.txt", crash.isFile() ? Saves.human(crash.length()) + " (أعطال التطبيق)" : "لا أعطال مسجلة", crash.isFile() ? warn : good);
            if (crash.isFile()) button("نسخ سجل الأعطال (crash.txt)", v -> copy("crash.txt", tail(crash, 300)));
        });
        panel(() -> {
            text("تعريف الرسوم", 17, white);
            String active = Drivers.active(this);
            Drivers.Driver d = active.equals(Drivers.BUNDLED) ? null : Drivers.get(this, active);
            status("الجهاز", Drivers.device(), grey);
            status("المستعمل", d == null ? "Turnip المدمج، Mesa " + Drivers.bundledVersion(this) : d.name + " " + d.version, good);
            if (d != null) { status("الحالة", d.status + (d.error.isEmpty() ? "" : ": " + d.error), d.status.equals("ok") ? good : warn); status("GPU", d.gpu, grey); }
            button("إدارة التعريفات (الإعدادات ← تعريف الرسوم)", v -> { current = "settings"; tab = "driver"; build(); });
        });
        panel(() -> {
            text("ذاكرة الـ Shaders المؤقتة", 17, white);
            File user = new File(getFilesDir(), "user");
            long size = Saves.size(new File(user, "shader")) + Saves.size(new File(user, "cache"));
            status("الحجم", Saves.human(size), grey);
            text("تسرّع التحميل والسباقات بعد أول مرة. احذفها فقط إذا ظهرت رسوم خاطئة بعد تحديث تعريف؛ أول تشغيل بعدها أبطأ.", 12, grey);
            boolean running = Game.current != null && Game.current.running();
            Button clear = button("حذف ذاكرة الـ Shaders", v -> confirm("حذف ذاكرة الـ Shaders", "حذف " + Saves.human(size) + "؟ لا يمس الحفظ.", () -> {
                Saves.deleteTree(new File(user, "shader"));
                Saves.deleteTree(new File(user, "cache"));
                build();
            }));
            clear.setEnabled(size > 0 && !running);
        });
        panel(() -> {
            text("التراخيص والمصدر", 17, white);
            text("التطبيق ومكتباته مرخّصة بـ GPL-2.0 أو أحدث، مع مكونات MIT وBSD وApache مذكورة في الإشعارات. الشيفرة المصدرية الكاملة "
                 + "المطابقة لكل إصدار مرفقة بإصداره في GitHub (ملف ‎-source.tar.xz). لا يحتوي التطبيق أي ملف من اللعبة.", 12, grey);
            button("إشعارات المكونات (THIRD_PARTY_NOTICES)", v -> showAsset("THIRD_PARTY_NOTICES.md"));
            button("نص رخصة GPL-2.0", v -> showAsset("GPL-2.0.txt"));
            button("المصدر والبناء (SOURCE)", v -> showAsset("SOURCE.md"));
            button("نصوص تراخيص المكتبات المضمّنة", v -> {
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
        catch (Exception e) { showText(name, "غير موجود: " + e.getMessage()); }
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
        new AlertDialog.Builder(this).setTitle(title).setView(s).setPositiveButton("إغلاق", null).show();
    }
    private static String magic(File f) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[8];
            int n = in.read(b);
            String m = new String(b, 0, Math.max(0, n), StandardCharsets.US_ASCII);
            return Saves.human(f.length()) + (m.startsWith("BBPROBE") || m.startsWith("BBCONT") ? " · " + m : "");
        } catch (Exception e) { return "لا يُقرأ"; }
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
        section("الرسوم (Graphics) — دقة التصيير داخل اللعبة");
        Properties g = Mods.load(Mods.graphicsState(this));
        String preset = g.getProperty("preset", "balanced");
        String[] labels = {"الأداء — تصيير 720p، دون ضبابية الحركة (أبرد: سخونة أقل بنحو 70%)",
                           "موفّر — تصيير 900p مكبَّرًا بـ FSR 1 إلى 1080p (سخونة أقل بنحو 35%، و1.9 واط أقل)",
                           "متوازن — 1080p، إعداد اللعبة الأصلي (الافتراضي)",
                           "جودة — 1440p (مسار PS4 Pro)", "فائق — 2160p (تجريبي، ثقيل جدًا)", "مخصص"};
        RadioGroup presets = new RadioGroup(this);
        for (int i = 0; i < Mods.PRESETS.length; ++i) {
            RadioButton r = radio(presets, 100 + i, labels[i], Mods.PRESETS[i].equals(preset));
            String res = i == 0 ? "720" : i == 1 ? "900" : i == 3 ? "1440" : i == 4 ? "2160" : null;
            String why = res == null ? null : Mods.resolutionProblem(this, res);
            if (why != null) { r.setEnabled(false); r.setText(labels[i] + "\n  غير متاح: " + why); }
        }
        presets.setOnCheckedChangeListener((grp, id) -> act(() -> { g.setProperty("preset", Mods.PRESETS[id - 100]); saveGraphics(g); }));
        page.addView(presets);
        if (preset.equals("custom")) {
            text("دقة التصيير الداخلية", 15, white);
            RadioGroup res = new RadioGroup(this);
            res.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < Mods.RESOLUTIONS.length; ++i)
                radio(res, 200 + i, Mods.RESOLUTIONS[i] + "p", Mods.RESOLUTIONS[i].equals(Mods.resolution(g)))
                    .setEnabled(Mods.resolutionProblem(this, Mods.RESOLUTIONS[i]) == null);
            res.setOnCheckedChangeListener((grp, id) -> act(() -> { g.setProperty("render_res", Mods.RESOLUTIONS[id - 200]); saveGraphics(g); }));
            page.addView(res);
            CheckBox blur = new CheckBox(this);
            blur.setText("ضبابية الحركة (Motion blur)");
            blur.setTextColor(white);
            blur.setChecked(Mods.motionBlur(g));
            blur.setOnCheckedChangeListener((v, on) -> act(() -> { g.setProperty("motion_blur", on ? "1" : "0"); saveGraphics(g); }));
            page.addView(blur);
        }
        text("الحالي: تصيير " + Mods.resolution(g) + "p، ضبابية الحركة " + (Mods.motionBlur(g) ? "تعمل" : "متوقفة")
             + ".\nالإخراج: 1920×1080 حتى 1080p، و3840×2160 فوقها. طريقة وضعه على الشاشة في قسم العرض.\n"
             + "غير متاح في هذه النسخة: جودة الخامات، الظلال، تنعيم الحواف، الترشيح، وجودة المؤثرات (الأسباب في التقرير).", 13, grey);
        button("استعادة إعدادات الرسوم الافتراضية", v -> act(() -> saveGraphics(new Properties())));
    }
    private void saveGraphics(Properties g) { io(() -> Mods.store(Mods.graphicsState(this), g)).run(); build(); }

    // ---- Display: where the picture goes on the screen (Display.java, the presenter's geometry) ----
    private void display() {
        section("العرض (Display) — طريقة وضع الصورة على الشاشة");
        text("لا يغيّر دقة التصيير ولا يكلّف شيئًا من الأداء: يغيّر مكان الصورة وحجمها فقط. يُطبَّق عند فتح شاشة اللعب التالية.", 13, grey);
        Properties d = Mods.load(Display.state(this));
        Display.Preview preview = new Display.Preview(this);
        String[] labels = {
            "Fit / Maintain Aspect Ratio (الافتراضي) — الصورة كاملة بنسبتها الأصلية 16:9، وأشرطة سوداء على الجانبين",
            "Stretch — تملأ الشاشة كلها، وتتغير نسبة الصورة (تمدد أفقي)",
            "Crop to Fill (Fill Screen) — تملأ الشاشة بنسبتها الأصلية، ويُقص الزائد من الأعلى والأسفل",
            "Integer Scaling — مضاعف صحيح لبكسلات الصورة (على هذه الشاشة 1×)، دون أي تحجيم كسري",
            "Custom Aspect Ratio — الصورة كاملة بالنسبة التي تختارها"};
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
            set.setText("نسبة مخصصة W:H");
            set.setAllCaps(false);
            set.setOnClickListener(v -> act(() -> {
                Properties t = new Properties();
                t.setProperty("aspect", custom.getText().toString().trim());
                int[] n = Display.aspect(t);
                if (!(n[0] + ":" + n[1]).equals(custom.getText().toString().trim())) throw new RuntimeException("اكتب نسبة مثل 19:9 (من 1 إلى 100)");
                d.setProperty("aspect", n[0] + ":" + n[1]);
                saveDisplay(d);
            }));
            row.addView(set);
            page.addView(row);
            text("نسبة غير 16:9 تغيّر شكل الصورة (تمدد أو انضغاط)، لأن اللعبة ترسم 16:9 دائمًا.", 12, warn);
        }
        TextView zl = text("حجم الصورة (Zoom): " + Display.zoom(d) + "% — يصغّر الصورة لتبتعد عن حواف الشاشة المستديرة", 14, white);
        SeekBar zoom = new SeekBar(this);
        zoom.setMin(50);
        zoom.setMax(100);
        zoom.setProgress(Display.zoom(d));
        zoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (!user) return;
                d.setProperty("zoom", String.valueOf(v));
                zl.setText("حجم الصورة (Zoom): " + v + "%");
                preview.show(d);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { io(() -> Mods.store(Display.state(Launcher.this), d)).run(); }
        });
        page.addView(zoom);
        text("معاينة على شكل شاشة هذا الهاتف (الدائرة تكشف أي تمدد، والإطار الأبيض حواف الصورة):", 13, grey);
        preview.show(d);
        page.addView(preview);
        text("ملء الشاشة (Fullscreen) يعمل دائمًا: أشرطة النظام مخفية ومنطقة الكاميرا مستخدمة. الدقة المخصصة (Custom Resolution) هي دقة التصيير في قسم الرسوم.", 12, grey);
        button("استعادة العرض الافتراضي", v -> act(() -> saveDisplay(new Properties())));
    }
    private void saveDisplay(Properties d) { io(() -> Mods.store(Display.state(this), d)).run(); build(); }

    // ---- GPU Driver: the bundled Turnip or an added one (Drivers.java) ----
    private void driver() {
        section("تعريف الرسوم (GPU Driver)");
        text("الجهاز: " + Drivers.device(), 13, grey);
        String problem = Drivers.deviceProblem();
        if (problem != null) text(problem, 13, warn);
        String active = Drivers.active(this);
        RadioGroup g = new RadioGroup(this);
        radio(g, 500, "Turnip المدمج (Mesa " + Drivers.bundledVersion(this) + ") — الافتراضي، مختبر", active.equals(Drivers.BUNDLED));
        List<Drivers.Driver> ds = Drivers.list(this);
        for (int i = 0; i < ds.size(); ++i) {
            Drivers.Driver x = ds.get(i);
            String st = x.status.equals("ok") ? "يعمل" + (x.gpu.isEmpty() ? "" : " (" + x.gpu + ")") : x.status.equals("failed") ? "فشل: " + x.error : "لم يُجرَّب بعد";
            RadioButton r = radio(g, 501 + i, x.name + " — " + x.version + "\n  " + st + "\n  من: " + x.source, x.id.equals(active));
            if (x.status.equals("failed")) r.setTextColor(warn);
        }
        g.setOnCheckedChangeListener((grp, id) -> act(() -> {
            io(() -> Drivers.setActive(this, id == 500 ? Drivers.BUNDLED : ds.get(id - 501).id)).run();
            build();
        }));
        page.addView(g);
        if (driverMessage != null) text(driverMessage, 13, driverMessage.contains("not") ? warn : good);
        Button pick = button("إضافة تعريف من ملف (.zip أو .so)…", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, PICK_DRIVER);
        });
        pick.setEnabled(problem == null);
        button("استيراد كل ما في مجلد التعريفات", v -> new Thread(() -> {
            List<String> r = Drivers.importFolder(this);
            runOnUiThread(() -> { driverMessage = String.join("\n", r); build(); });
        }).start()).setEnabled(problem == null);
        text("المجلد: " + Drivers.dropFolder(this), 12, grey);
        if (!ds.isEmpty()) {
            Drivers.Driver chosen = active.equals(Drivers.BUNDLED) ? null : Drivers.get(this, active);
            if (chosen != null) button("حذف التعريف المختار: " + chosen.name, v -> act(io(() -> { Drivers.remove(this, chosen.id); build(); })));
        }
        text("يُقبل التعريف إذا كان مكتبة ARM64 تصدّر مدخل تعريف Vulkan (ICD أو حزمة adrenotools). لا يُستبدل أي ملف في النظام ولا يلزم Root. "
             + "إذا لم تظهر صورة خلال 60 ثانية أو انتهت اللعبة قبل أول صورة، يُعلَّم التعريف «فشل» ويعود التطبيق تلقائيًا إلى المدمج. "
             + "تعريف Qualcomm الأصلي غير معروض: يفقد الجهاز (device lost) في هذه اللعبة.", 12, grey);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_DRIVER || result != RESULT_OK || data == null || data.getData() == null) return;
        driverMessage = "جارٍ الفحص…";
        build();
        new Thread(() -> {
            String m;
            try { Drivers.Driver d = Drivers.add(this, data.getData()); m = "added \"" + d.name + "\" " + d.version + " (" + d.entry + ")"; }
            catch (Exception e) { m = "not added: " + e.getMessage(); }
            final String msg = m;
            runOnUiThread(() -> { driverMessage = msg; build(); });
        }).start();
    }

    // ---- Touch Controls: the layouts (Controls.java) and their editor ----
    private void controls() {
        section("أزرار اللمس (Touch Controls)");
        String active = Controls.active(this);
        RadioGroup g = new RadioGroup(this);
        for (int i = 0; i < Controls.LAYOUTS.length; ++i)
            radio(g, 600 + i, Controls.LAYOUT_NAMES[i] + (Controls.changed(this, Controls.LAYOUTS[i]) ? " (معدّل)" : ""), Controls.LAYOUTS[i].equals(active));
        g.setOnCheckedChangeListener((grp, id) -> act(io(() -> { Controls.setActive(this, Controls.LAYOUTS[id - 600]); build(); })));
        page.addView(g);
        button("Edit Touch Controls", v -> startActivity(new Intent(this, ControlsEditor.class)));
        button("استعادة التخطيط المختار إلى شكله الأصلي", v -> act(() -> { Controls.reset(this, active); build(); }));
        text("في المحرر: المس زرًا لاختياره واسحبه، وغيّر حجمه وشفافيته وإظهاره، و«Spacing» يباعد أزرار المجموعة (أزرار الوجه، الأسهم). "
             + "الأزرار المتداخلة تظهر بالأحمر ولا يُحفظ التخطيط حتى تُفصل. زر ☰ يفتح قائمة الإيقاف (ومنها المحرر وExit Game) ولا يُخفى.", 12, grey);
    }

    // ---- Mods (Mods.java) ----
    private void mods() {
        section("المودات (Mods)");
        List<Mods.Mod> mods = Mods.list(this);
        if (mods.isEmpty()) text("لا توجد مودات في " + Mods.root(this) + "/mods", 14, grey);
        for (Mods.Mod m : mods) {
            Switch s = new Switch(this);
            s.setText(m.name + (m.version.isEmpty() ? "" : "  v" + m.version));
            s.setTextColor(white);
            s.setTextSize(17);
            s.setChecked(m.enabled && m.problem == null);
            s.setEnabled(m.problem == null);
            s.setOnCheckedChangeListener((v, on) -> act(io(() -> { Mods.setEnabled(this, m.id, on); build(); })));
            page.addView(s);
            StringBuilder d = new StringBuilder(m.description);
            if (!m.author.isEmpty()) d.append("\nالمؤلف: ").append(m.author);
            if (m.save.equals("separate")) d.append("\nيستعمل ملف حفظ منفصلًا (saves/mods-…)، ولا يمس حفظك الأصلي. أول مرة تظهر اتفاقية الترخيص فيه.");
            d.append("\nالحالة: ").append(m.problem != null ? "غير صالح — " + m.problem : m.enabled ? "مفعّل" : "متوقف");
            text(d.toString(), 13, m.problem != null ? warn : grey);
        }
        button("إيقاف كل المودات", v -> act(io(() -> { Mods.disableAll(this); build(); })));
    }

    // ---- Performance ----
    private void performance(Properties app) {
        section("الأداء (Performance)");
        Switch pacing = new Switch(this);
        pacing.setText("انتظام الإطارات (Frame Pacing)");
        pacing.setTextColor(white);
        pacing.setChecked(!app.getProperty("pacing", "1").equals("0"));
        pacing.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty("pacing", on ? "1" : "0"); Mods.store(appState(this), app); build(); })));
        page.addView(pacing);
        text("يعمل: كل إطار 33.3 ms على الشاشة (95.9% مقابل 90% دونه، وتقطع أقل بنحو 3 أضعاف)، مقابل نحو 15 ms تأخير عرض. متوقف: أقل تأخير، وتقطع أكثر.", 12, grey);
        Switch perf = new Switch(this);
        perf.setText("لوحة الأداء (FPS، المعالج، الرسوم، الحرارة)");
        perf.setTextColor(white);
        perf.setChecked(app.getProperty("perf", "0").equals("1"));
        perf.setOnCheckedChangeListener((v, on) -> act(io(() -> { app.setProperty("perf", on ? "1" : "0"); Mods.store(appState(this), app); build(); })));
        page.addView(perf);
        text("تكتب أيضًا جلسة قياس في " + new File(Mods.root(this), "perf") + ".", 12, grey);
    }

    // ---- Restore Defaults ----
    private void defaults() {
        section("استعادة الافتراضي (Restore Defaults)");
        text("يعيد الرسوم والعرض وأزرار اللمس (كل التخطيطات) وأزرار يد التحكم والتعريف المدمج والأداء، ويوقف المودات. لا يحذف ملفات الحفظ ولا التعريفات المضافة ولا المودات.", 12, grey);
        button("استعادة كل الإعدادات الافتراضية", v -> new AlertDialog.Builder(this).setTitle("Restore Defaults")
            .setMessage("إعادة كل الإعدادات إلى الافتراضي؟").setNegativeButton("لا", null)
            .setPositiveButton("نعم", (dlg, w) -> act(io(() -> {
                Mods.store(Mods.graphicsState(this), new Properties());
                Mods.store(Display.state(this), new Properties());
                Mods.store(appState(this), new Properties());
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

package dev.ctrnf.testapp;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceView;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import ro.cobrabm.fexdroid.BbPresent;

/** The loader's picture with the touch pad over it. Away from the screen (home, screen off, a call) the program is
 *  stopped: it runs only while the app is resumed and its window has the focus (not behind the lock screen, the
 *  notification shade or a dialog). When it ends for any reason, its last lines are shown instead.
 *  For tests by adb: the extra "mode" is what the program reads, "command" is "kill", "measure", "press BUTTON BUTTON..." or "pad [ms=N] WORDS..." (held pad state, see Controls.hold). */
public final class MainActivity extends Activity {
    private Controls controls;
    private Gamepad gamepad;
    private Tilt tilt;
    private FrameLayout root;
    private View ending;
    private boolean visible, focused, menu;
    private SurfaceView surface;
    private PerfOverlay overlay;
    private QuickPanel quick;

    private void saveSetting(String key, String value) {
        java.util.Properties app = Mods.load(Launcher.appState(this));
        app.setProperty(key, value);
        try { Mods.store(Launcher.appState(this), app); } catch (Exception ignored) { }
    }

    /** What the quick panel (QuickPanel.java) reads and changes while the game runs. */
    private final class QuickHost implements QuickPanel.Host {
        @Override public boolean ready() { return !menu && !exiting && ending == null && Game.current != null && Game.current.running(); }
        @Override public void touchView(int view) { MainActivity.this.touchView(view); }
        @Override public void auto(boolean on) { saveSetting(Controls.AUTO, on ? "1" : "0"); controls.auto(on); }
        @Override public boolean indicators() { return indicators != null; }
        @Override public void indicators(boolean on) {
            saveSetting("stats", on ? "1" : "0");
            if (indicators != null) { indicators.stop(); indicators = null; bar = null; root.removeView(card); card = null; }
            root.removeView(top);
            addTop();
        }
        @Override public boolean reading(String key) { return Readings.on(Mods.load(Launcher.appState(MainActivity.this)), key); }
        @Override public void reading(String key, boolean on) {
            saveSetting(Readings.setting(key), on ? "1" : "0");
            if (indicators != null) { indicators.chosen = Readings.chosen(Mods.load(Launcher.appState(MainActivity.this))); readings(); }
        }
        @Override public Quality.Health room() { return Game.current != null && Game.current.wifi ? WifiSession.health() : null; }
        @Override public Friends friends() { return Game.current == null ? null : Game.current.friends; }
        @Override public boolean choice(String key) { return Mods.load(Launcher.appState(MainActivity.this)).getProperty(key, "0").equals("1"); }
        @Override public void choice(String key, boolean on) { saveSetting(key, on ? "1" : "0"); }
        @Override public PerfOverlay overlay() { return overlay; }
        @Override public java.util.Properties settings() { return Mods.load(Launcher.appState(MainActivity.this)); }
        @Override public boolean canTilt() { return Tilt.possible(MainActivity.this); }
        @Override public void tilt(String key, String value) { saveSetting(key, value); tilt.run(false); apply(); }
        @Override public float tiltNow() { return tilt.now(); }
        @Override public float volume() { return Game.current == null ? 1 : Game.current.volume(); }
        @Override public void volume(float v) { if (Game.current != null) Game.current.volume(v); }
    }

    /** The performance monitor's panel and screenshots, when the game runs with BB_PERF=1 (BB_PERF_OVERLAY=0: no panel). */
    private void attachMonitor() {
        if (overlay != null) { root.removeView(overlay); overlay = null; }
        Game game = Game.current;
        if (game == null || game.monitor == null) return;
        game.monitor.attach(surface);
        listen();
        String mode = getIntent().getStringExtra("mode");
        if (mode != null && mode.contains("BB_PERF_OVERLAY=0")) return;
        overlay = new PerfOverlay(this, game.monitor);
        overlay.under = controls::hits;
        overlay.taken = controls::forget;
        overlay.free = () -> top;
        overlay.obstacles = () -> {
            java.util.List<float[]> on = controls.circles();
            for (float[] a : Hud.AREAS) on.add(onScreen(a));
            if (card != null && card.getVisibility() == View.VISIBLE && card.getWidth() > 0) on.add(card.area());
            return on;
        };
        overlay.middle = () -> onScreen(Hud.MIDDLE);
        overlay.restore(Mods.load(Launcher.appState(this)));
        overlay.store = this::saveSetting;
        root.addView(overlay);
    }

    /** A part of the game's picture on this screen, by the display mode of this start. */
    private float[] onScreen(float[] part) {
        android.graphics.Rect src = new android.graphics.Rect(), dst = new android.graphics.Rect();
        if (shape == null) shape = Mods.load(Display.state(this));
        Display.rects(Display.mode(shape), Display.aspect(shape), Display.zoom(shape), root.getWidth(), root.getHeight(), 1280, 720, src, dst);
        return Hud.onScreen(part, 1280, 720, new float[] {src.left, src.top, src.right, src.bottom}, new float[] {dst.left, dst.top, dst.right, dst.bottom});
    }
    private java.util.Properties shape;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Launcher.keepCrashes(this);
        Mods.lookAtSettings(this);
        L.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        root = new FrameLayout(this);
        SurfaceView view = surface = new SurfaceView(this);
        controls = new Controls(this, Game.pad(this));
        gamepad = new Gamepad(this);
        tilt = new Tilt(this, () -> getDisplay() == null ? 1 : getDisplay().getRotation(), controls::tilt);
        controls.onMenu(this::showMenu);
        root.addView(view);
        root.addView(controls);
        addTop();
        quick = new QuickPanel(this, root, controls, new QuickHost());
        setContentView(root);
        // The presenter (present/bbpresent-pacing.patch) reads the app's environment: frame pacing (on unless the
        // mode words say BB_PRESENT_PACING=0; read once, when it first starts) and the display mode (Display.java;
        // read at every start). BB_PRESENT_* mode words win over the stored display choice (tests by adb).
        String words = getIntent().getStringExtra("mode");
        java.util.Map<String, String> present = Display.env(this);
        if (words != null) for (String w : words.trim().split("\\s+")) {
            int eq = w.indexOf('=');
            if (w.startsWith("BB_PRESENT_") && eq > 0) present.put(w.substring(0, eq), w.substring(eq + 1));
        }
        for (String k : new String[] {"BB_PRESENT_SCALE", "BB_PRESENT_ASPECT", "BB_PRESENT_ZOOM", "BB_PRESENT_PACING"}) {
            try {
                if (present.containsKey(k)) android.system.Os.setenv(k, present.get(k), true); else android.system.Os.unsetenv(k);
            } catch (Exception e) { }
        }
        String started = BbPresent.start(view.getHolder(), Game.socket(this).getPath());
        if (Game.current == null || !Game.current.running()) start(getIntent().getStringExtra("mode"));
        else { Game.current.whenEnded(this::showEnd); Game.current.whenRacing(controls::racing); Game.current.whenScreen(controls::screen); }
        if (Game.current != null) Game.current.line("A| " + started + "; frame pacing "
            + ("0".equals(present.get("BB_PRESENT_PACING")) ? "off (BB_PRESENT_PACING=0)" : "timeline".equals(present.get("BB_PRESENT_PACING")) ? "timeline (experimental, AChoreographer)" : "on")
            + "; display " + Display.describe(Mods.load(Display.state(this))) + (present.isEmpty() ? "" : " " + present));
        attachMonitor();
        evenRefresh();
        root.postDelayed(friendNotes, 1000);
        if (wifi()) {
            wifiNote = new TextView(this);
            wifiNote.setTextColor(0xffffffff);
            wifiNote.setBackgroundColor(0xc0803000);
            wifiNote.setPadding(dp(14), dp(6), dp(14), dp(6));
            root.addView(wifiNote, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
            room = WifiSession.current;
            if (room != null) room.watch(note);
            note.run();
        }
    }
    // ---- a game in a Wi-Fi room: it is never stopped ----
    private TextView wifiNote;
    private WifiSession room;
    private final Runnable note = () -> {
        String s = room == null ? null : room.banner();
        wifiNote.setVisibility(s == null || ending != null ? View.GONE : View.VISIBLE);
        if (s != null) wifiNote.setText(s);
        ask();
    };
    /** A computer asks to join, or comes back, while the host plays: the room's page is out of reach then, so the question
     *  is a bar over the game. It takes no keys and stops nothing; a controller answers in the pause menu. */
    private android.widget.LinearLayout askBar;
    private TextView askText;
    private String asking() { return room == null || !room.host() || ending != null ? null : room.room.waiting(); }
    private void ask() {
        String who = asking();
        if (who == null) { if (askBar != null) askBar.setVisibility(View.GONE); return; }
        if (askBar == null) {
            askBar = new android.widget.LinearLayout(this);
            askBar.setLayoutDirection(L.direction());
            askBar.setGravity(Gravity.CENTER_VERTICAL);
            askBar.setBackgroundColor(0xd0103860);
            askBar.setPadding(dp(14), dp(4), dp(6), dp(4));
            askText = new TextView(this);
            askText.setTextColor(0xffffffff);
            askBar.addView(askText);
            answer(L.t("اسمح", "Allow"), true);
            answer(L.t("ارفض", "Refuse"), false);
            FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            at.bottomMargin = dp(36); // above the room's own line
            root.addView(askBar, at);
        }
        askText.setText(L.t("حاسوب يطلب الانضمام", "A computer asks to join") + ": " + L.ltr(who));
        askBar.setVisibility(View.VISIBLE);
    }
    private void answer(String text, boolean yes) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextColor(yes ? 0xff10243c : 0xffffffff);
        b.setBackgroundColor(yes ? 0xffd8ecff : 0x40ffffff);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(dp(64));
        b.setMinHeight(dp(44));
        b.setPadding(dp(12), 0, dp(12), 0);
        b.setOnClickListener(v -> { String who = asking(); if (who != null && askText.getText().toString().endsWith(L.ltr(who))) room.room.answer(who, yes); });
        android.widget.LinearLayout.LayoutParams at = new android.widget.LinearLayout.LayoutParams(-2, -2);
        at.setMarginStart(dp(8));
        askBar.addView(b, at);
    }
    /** An online game tells what happens with the friends: a line for some seconds, and a touch on it opens their page. */
    private TextView friendNote;
    private long noteUntil;
    private final Runnable friendNotes = new Runnable() {
        @Override public void run() {
            if (isDestroyed()) return;
            Friends f = Game.current == null || !Game.current.running() ? null : Game.current.friends;
            if (f != null) {
                f.send();
                for (Friends.Note n : f.fresh(f.read())) {
                    String s = Friends.say(n);
                    if (s == null) continue;
                    if (friendNote == null) {
                        friendNote = new TextView(MainActivity.this);
                        friendNote.setTextColor(0xffffffff);
                        friendNote.setBackgroundColor(0xc0103860);
                        friendNote.setPadding(dp(14), dp(8), dp(14), dp(8));
                        friendNote.setOnClickListener(v -> { v.setVisibility(View.GONE); quick.friends(); });
                        root.addView(friendNote, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
                    }
                    friendNote.setText(s);
                    friendNote.setVisibility(View.VISIBLE);
                    noteUntil = android.os.SystemClock.uptimeMillis() + 7000;
                }
            }
            if (friendNote != null && (f == null || ending != null || android.os.SystemClock.uptimeMillis() > noteUntil)) friendNote.setVisibility(View.GONE);
            root.postDelayed(this, 1000);
        }
    };
    /** The other players of an online game do not wait either: only leaving the app stops it, not a menu or a question of the app. */
    private static boolean online() { return Game.current != null && Game.current.friends != null; }
    private static boolean wifi() { return Game.current != null && Game.current.wifi; }

    /** 45 frames a second only spread evenly over a refresh rate that is a multiple of 45. The window asks for one when the
     *  screen has it, as any app may; the phone decides, its settings stay as they are, and other limits ask for nothing. */
    private void evenRefresh() {
        android.view.Display d = getDisplay();
        if (d == null || Game.current == null) return;
        android.view.Display.Mode now = d.getMode();
        android.view.Display.Mode[] all = d.getSupportedModes();
        int[] w = new int[all.length], h = new int[all.length];
        float[] hz = new float[all.length];
        for (int i = 0; i < all.length; ++i) { w[i] = all[i].getPhysicalWidth(); h[i] = all[i].getPhysicalHeight(); hz[i] = all[i].getRefreshRate(); }
        int best = Display.evenMode(Game.current.fpsLimit, now.getPhysicalWidth(), now.getPhysicalHeight(), w, h, hz);
        android.view.WindowManager.LayoutParams a = getWindow().getAttributes();
        int id = best < 0 ? 0 : all[best].getModeId();
        if (a.preferredDisplayModeId == id) return;
        a.preferredDisplayModeId = id;
        getWindow().setAttributes(a);
        if (id != 0) Game.current.line("A| 45 FPS: asked the screen for " + Math.round(hz[best]) + " Hz (now " + Math.round(now.getRefreshRate()) + ")");
    }

    // ---- the top of the screen: the touch controls button and the device indicators ----
    private LinearLayout top;
    private TextView touchButton;
    private Indicators indicators;
    private Indicators.Bar bar;
    private Indicators.Card card;
    private void readings() { if (bar != null) { bar.refresh(); card.refresh(); } }
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    /** Centred at the top: a small button that hides or shows the touch controls (kept in settings), and under it the
     *  device indicators unless they are turned off (Settings → Performance). */
    private void addTop() {
        java.util.Properties app = Mods.load(Launcher.appState(this));
        top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.CENTER_HORIZONTAL);
        touchButton = new TextView(this);
        touchButton.setTextSize(11);
        touchButton.setTextColor(0xffffffff);
        touchButton.setTypeface(Typeface.DEFAULT_BOLD);
        touchButton.setPadding(dp(10), dp(3), dp(10), dp(4));
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setColor(0x73000000);
        pill.setStroke(Math.max(1, dp(1)), 0x66ffffff);
        pill.setCornerRadius(dp(14));
        touchButton.setBackground(pill);
        touchButton.setOnClickListener(v -> touchView(Controls.nextView(controls.view())));
        controls.view(Controls.view(app));
        controls.auto(Controls.auto(app));
        controls.art(PadArt.racing(app));
        controls.few(Controls.few(app));
        controls.whenQuiet(quiet -> touchButton.setVisibility(quiet ? View.INVISIBLE : View.VISIBLE)); // a scene of the game: nothing over it but the button that skips it
        showTouchButton();
        top.addView(touchButton, new LinearLayout.LayoutParams(-2, -2));
        if (!app.getProperty("stats", "1").equals("0")) {
            indicators = new Indicators(this, Readings.chosen(app));
            bar = new Indicators.Bar(this, indicators);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
            blp.topMargin = dp(4);
            top.addView(bar, blp);
            card = new Indicators.Card(this, indicators, app.getProperty("readings_at", ""), to -> saveSetting("readings_at", to));
            root.addView(card, root.indexOfChild(controls) + 1, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT));
            indicators.start(this::readings);
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = dp(4);
        root.addView(top, root.indexOfChild(controls) + 1, lp); // under the measurement panel, also when it is made again
    }
    private void touchView(int view) {
        controls.view(view);
        showTouchButton();
        saveSetting(Controls.VIEW, "" + view);
    }
    /** It says what a touch on it does: all the buttons, the driving view, none, and around again. */
    private void showTouchButton() {
        int next = Controls.nextView(controls.view());
        touchButton.setText(next == Controls.ALL ? L.t("👆 إظهار الأزرار", "👆 Show controls") : next == Controls.DRIVE ? L.t("🏁 عرض القيادة", "🏁 Driving view") : L.t("👆 إخفاء الأزرار", "👆 Hide controls"));
        touchButton.setAlpha(controls.view() == Controls.ALL ? .8f : .5f); // out of the way of the picture
        touchButton.setContentDescription(touchButton.getText());
    }

    private void start(String mode) {
        if (ending != null) { root.removeView(ending); ending = null; }
        controls.release();
        controls.setVisibility(View.VISIBLE);
        if (top != null) top.setVisibility(View.VISIBLE);
        if (card != null) card.off(false);
        if (OnlineStart.asked(mode) && !OnlineStart.ready()) { onlineFiles(mode); return; }
        try {
            float volume = Game.current == null ? 1 : Game.current.volume(); // "Restart" keeps the volume
            Game.current = new Game(this, mode == null ? "play" : mode);
            Game.current.volume(volume);
            evenRefresh(); // "Restart" may start with another frame limit
            Game.current.whenEnded(this::showEnd);
            Game.current.whenRacing(controls::racing);
            Game.current.whenScreen(controls::screen);
            Game.current.whenStuck(this::stuck);
            apply();
            attachMonitor();
        } catch (Exception e) {
            Game.current = null;
            showEnd(L.t("تعذّر تشغيل البرنامج", "Could not start the program"), String.valueOf(e));
        }
    }

    // ---- the files of an online start (tests by adb), made before the game starts ----
    private java.util.concurrent.atomic.AtomicBoolean making;
    private void onlineFiles(String mode) {
        if (making != null) return;
        java.util.concurrent.atomic.AtomicBoolean stop = making = new java.util.concurrent.atomic.AtomicBoolean();
        controls.setVisibility(View.GONE);
        if (top != null) top.setVisibility(View.GONE);
        if (card != null) card.off(true);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setBackgroundColor(0xff101418);
        TextView head = new TextView(this), note = new TextView(this);
        head.setTextSize(20); head.setTextColor(0xffffffff); head.setGravity(Gravity.CENTER);
        note.setTextSize(14); note.setTextColor(0xffb0b8c0); note.setGravity(Gravity.CENTER);
        note.setText(L.t("المرة الأولى تستغرق نحو دقيقتين، ثم ثوانٍ.", "The first time takes about two minutes, later a few seconds."));
        android.widget.ProgressBar bar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        java.util.function.IntConsumer show = n -> {
            bar.setProgress(n);
            head.setText(L.t("تجهيز ملفات الأونلاين: ", "Preparing the online files: ") + n + "%");
        };
        show.accept(0);
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(dp(360), -2);
        wide.setMargins(0, dp(14), 0, dp(14));
        panel.addView(head); panel.addView(bar, wide); panel.addView(note);
        Button cancel = button(L.t("إلغاء", "Cancel"), v -> finish());
        cancel.setFocusedByDefault(true);
        LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(-2, -2);
        small.topMargin = dp(14);
        panel.addView(cancel, small);
        ending = panel; // start() takes it away again
        root.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        java.util.List<String> said = new java.util.ArrayList<>();
        new Thread(() -> {
            Exception[] failed = {null};
            try { OnlineStart.make(this, mode, n -> runOnUiThread(() -> show.accept(n)), stop, said); } catch (Exception e) { failed[0] = e; }
            runOnUiThread(() -> {
                making = null;
                if (stop.get() || isFinishing() || isDestroyed()) return;
                if (failed[0] == null) { start(mode); return; }
                String log;
                synchronized (said) { log = String.join("\n", said); }
                showEnd(L.t("تعذّر تجهيز ملفات الأونلاين: ", "The online files could not be made: ") + failed[0].getMessage(), log);
            });
        }, "online-files").start();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        command(intent.getStringExtra("command"));
    }

    /** With BB_PERF in the mode words: the same commands by broadcast, which (unlike am start) does not pause and
     *  continue the activity, so the measurements see no stop per command:
     *  adb shell am broadcast -a dev.ctrnf.testapp.COMMAND --es command "press cross" */
    private android.content.BroadcastReceiver receiver;
    private void listen() {
        if (receiver != null || Game.current == null || Game.current.monitor == null) return;
        receiver = new android.content.BroadcastReceiver() {
            @Override public void onReceive(android.content.Context c, Intent i) { command(i.getStringExtra("command")); }
        };
        registerReceiver(receiver, new android.content.IntentFilter(getPackageName() + ".COMMAND"), RECEIVER_EXPORTED);
    }

    private void command(String command) {
        Game game = Game.current;
        if (game == null || command == null) return;
        if (command.equals("kill")) game.kill();
        else if (command.startsWith("press ")) controls.press(command.substring(6).split(" "));
        else if (command.equals("pad") || command.startsWith("pad ")) controls.hold(command.substring(3));
        else if (command.equals("measure")) new Thread(() -> game.measure(controls), "measure").start();
        else if (command.startsWith("overlay ") && overlay != null) overlay.command(command.substring(8).trim());
        else if (command.equals("shot") && game.monitor != null) game.monitor.shot("adb");
    }

    private void apply() {
        if (exiting) return; // the game runs on until it is ended
        final boolean away = !visible || !focused || menu;
        if (away) controls.release();
        controls.front(!away);
        if (tilt != null) { tilt.load(Mods.load(Launcher.appState(this))); tilt.run(!away); }
        if (wifi() && WifiSession.current != null) WifiSession.current.away(!visible);
        if (Game.current != null) Game.current.pause(away && !(online() && visible), menu ? "a menu of the app is open" : !visible ? "the game screen left the front" : !focused ? "another window took the focus" : "the game screen is in front");
        if (indicators != null) indicators.paused();
    }
    @Override protected void onResume() {
        super.onResume();
        visible = true;
        controls.reload(); // the editor may have changed the layout, and which one is in use
        if (editing && touchButton != null) { controls.view(Controls.view(Mods.load(Launcher.appState(this)))); showTouchButton(); }
        if (editing) { editing = false; menu = false; }
        apply();
    }
    @Override protected void onPause() { super.onPause(); visible = false; if (tilt != null) tilt.run(false); if (gamepad != null) gamepad.clear(); apply(); }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        focused = focus;
        apply();
        WindowInsetsController c = getWindow().getInsetsController();
        if (!focus || c == null) return;
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsets.Type.systemBars());
    }

    @Override public void onBackPressed() { if (quick.isOpen()) quick.close(); else showMenu(); }

    /** The measurement panel only looks on: every finger goes to the controls, also one that lands on the panel;
     *  only one that drags it presses nothing (Controls.forget). */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        SettingsLog.touched(this, e);
        if (overlay != null && !menu && !exiting && ending == null) overlay.watch(e);
        return super.dispatchTouchEvent(e);
    }

    /** A controller (Gamepad.java) plays as the pad while the game screen is in front and no dialog has the keys. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (ending != null) return super.dispatchKeyEvent(PadFocus.translate(e)); // its buttons, not the game
        if (Gamepad.fromPad(e.getSource()) && !exiting && gamepad.key(e, this::showMenu)) {
            if (e.getAction() != KeyEvent.ACTION_MULTIPLE) controls.gamepad(gamepad.words());
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (ending == null && !exiting && gamepad.motion(e)) { controls.gamepad(gamepad.words()); return true; }
        return super.dispatchGenericMotionEvent(e);
    }

    /** The pause menu (Back, or the ☰ control): the game is stopped while it is open. */
    private void showMenu() {
        if (Game.current == null || !Game.current.running()) { finish(); return; }
        if (menu || exiting) return;
        quick.close();
        if (!gamepad.words().isEmpty()) { gamepad.clear(); controls.gamepad(""); } // a button let go while the menu is open is not seen here
        menu = true;
        apply();
        String[] items = {L.t("متابعة", "Continue"), L.t("تعديل أزرار اللمس", "Edit Touch Controls"), L.t("الخروج من اللعبة", "Exit Game")};
        final int[] chosen = {0};
        String who = asking(); // the answer for a player with a controller: right under "Continue"
        if (who != null) items = new String[] {items[0], L.t("اسمح", "Allow") + ": " + L.ltr(who), items[1], items[2]};
        GameMenu.show(this, wifi() || online() ? L.t("اللعبة مستمرة: لا إيقاف في الغرفة", "The game goes on: no pause in a room") : L.t("إيقاف مؤقت", "Paused"), items, which -> chosen[0] = who == null || which == 0 ? which : which == 1 ? 3 : which - 1, () -> {
            // the game stays stopped on the way to the editor or the question
            if (chosen[0] == 1) { editing = true; startActivity(new Intent(this, ControlsEditor.class)); return; }
            if (chosen[0] == 2) { confirmExit(); return; }
            if (chosen[0] == 3) room.room.answer(who, true);
            menu = false;
            apply();
        });
    }
    private boolean editing;

    /** A level that can never finish loading (LoadWatch): what is missing, whose it is, and the player's choice. Nothing is
     *  ended without it. */
    private void stuck(LoadWatch.Failure f) {
        if (menu || exiting || ending != null || isFinishing()) return; // game.log has it
        quick.close();
        menu = true;
        apply();
        final boolean[] leave = {false};
        new Popup(this).setTitle(L.t("لن ينتهي هذا التحميل", "This will not finish loading"))
            .setMessage((f.mod.isEmpty() ? L.t("تعذر على اللعبة تحميل المضمار.", "The game could not load this track.")
                    : L.t("تعذر على اللعبة تحميل مضمار من المود: ", "The game could not load a track of the mod: ") + L.ltr(f.mod))
                + (f.file.isEmpty() ? "" : "\n" + L.t("ينقصه ملف: ", "A file it needs is missing: ") + L.ltr(ModCheck.shown(f.file)))
                + "\n\n" + L.t("ملفات لعبتك وحفظك لم تتغير. اخرج، ثم أوقف المود أو جرّب إصدارًا آخر منه.", "Your game files and your save are unchanged. Exit, then turn the mod off or try another version of it."))
            .setPositiveButton(L.t("الخروج من اللعبة", "Exit Game"), (d, w) -> leave[0] = true)
            .setNegativeButton(L.t("انتظر", "Wait"), null)
            .setOnDismissListener(d -> { if (leave[0]) { exitGame(); menu = false; return; } menu = false; apply(); }).show();
    }

    private void confirmExit() {
        menu = true;
        apply();
        new Popup(this).setTitle(L.t("الخروج من اللعبة", "Exit Game")).setMessage(L.t("هل تريد الخروج من اللعبة؟ يُنتظر انتهاء أي حفظ قبل الإغلاق.", "Are you sure you want to exit the game? Any save in progress is finished first."))
            .setPositiveButton(L.t("نعم", "Yes"), (d, w) -> exitGame()).setNegativeButton(L.t("لا", "No"), null)
            .setOnDismissListener(d -> { menu = false; if (!exiting) apply(); }).show();
    }

    /** Exit Game: the game runs on (a save it was writing when it was stopped is finished), then, once its save
     *  folder has had no change for 3 s (at most 20 s), it is ended and this screen closes: back to the start
     *  screen, nothing left running. The game itself has no exit of its own on the PS4; it saves as it goes. */
    private boolean exiting;
    /** Closes this screen onto the start screen: when the game was started some other way (adb), it is opened. */
    private void toLauncher() {
        if (isTaskRoot()) startActivity(new android.content.Intent(this, Launcher.class));
        finish();
    }
    private void exitGame() {
        final Game game = Game.current;
        if (game == null || !game.running()) { toLauncher(); return; }
        exiting = true;
        quick.close();
        controls.release();
        controls.setVisibility(View.GONE);
        if (top != null) top.setVisibility(View.GONE);
        if (card != null) card.off(true);
        game.pause(false, "Exit Game: a save may finish");
        TextView note = new TextView(this);
        note.setText(L.t("جارٍ الخروج… ينتظر انتهاء أي حفظ", "Exiting… waiting for any save to finish"));
        note.setTextSize(18);
        note.setGravity(Gravity.CENTER);
        note.setBackgroundColor(0xd0081230);
        note.setTextColor(Look.WHITE);
        Look.title(note);
        root.addView(note, new FrameLayout.LayoutParams(-1, -1));
        final long from = android.os.SystemClock.uptimeMillis();
        final Runnable[] check = new Runnable[1];
        check[0] = () -> {
            if (!game.running()) { toLauncher(); return; }
            long quiet = System.currentTimeMillis() - game.lastSaveWrite();
            long waited = android.os.SystemClock.uptimeMillis() - from;
            if ((quiet >= 3000 && waited >= 1000) || waited >= 20000) {
                game.line("A| Exit Game: save folder quiet for " + quiet / 1000 + " s, after " + waited / 1000 + " s; ending the game");
                game.whenEnded(this::toLauncher);
                game.kill();
                return;
            }
            root.postDelayed(check[0], 250);
        };
        root.post(check[0]);
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (making != null) making.set(true);
        if (receiver != null) { unregisterReceiver(receiver); receiver = null; }
        if (indicators != null) { indicators.stop(); indicators = null; }
        if (room != null) room.unwatch(note);
        Game game = Game.current;
        if (game != null) { game.whenEnded(null); game.whenRacing(null); game.whenScreen(null); game.whenStuck(null); }
        if (isFinishing() && game != null) { game.kill(); Game.current = null; }
    }

    private void showEnd() {
        Game g = Game.current;
        if (room != null && room.ended.equals("away")) { showEnd(L.t("أُغلقت اللعبة لأنك ابتعدت عنها 3 دقائق. حفظ الغرفة سليم.", "The game was closed: you were away for 3 minutes. The room's save was written first."), g.shownLog()); return; }
        showEnd((g.driverNote != null ? g.driverNote + "\n" : "") + g.meaning() + " (" + g.code + ")", g.shownLog());
    }
    private void showEnd(String title, String log) {
        quick.close();
        controls.setVisibility(View.GONE);
        if (top != null) top.setVisibility(View.GONE);
        if (card != null) card.off(true);
        if (ending != null) root.removeView(ending);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(0xff101418);
        int edge = (int) (24 * getResources().getDisplayMetrics().density);
        panel.setPadding(edge * 2, edge / 2, edge * 2, edge / 2);
        TextView head = new TextView(this); // above the buttons: beside them a long-worded language had no room for it
        head.setText(title);
        head.setTextSize(20);
        head.setTextDirection(L.ar() ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
        head.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        panel.setLayoutDirection(L.direction());
        panel.addView(head);
        LinearLayout bar = new LinearLayout(this);
        bar.addView(button(L.t("نسخ السجل", "Copy log"), v -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("game.log", log))));
        bar.addView(button(L.t("إعادة التشغيل", "Restart"), v -> start(getIntent().getStringExtra("mode")))); // the same start again (was the test program)
        Button close = button(L.t("إغلاق", "Close"), v -> finish());
        close.setFocusedByDefault(true);
        bar.addView(close);
        panel.addView(bar);
        TextView text = new TextView(this);
        text.setText(log);
        text.setTextSize(11);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextDirection(View.TEXT_DIRECTION_LTR);
        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); // the log is English in every language
        scroll.addView(text);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        root.addView(ending = panel);
        PadFocus.frame(panel, () -> { });
    }
    private Button button(String label, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(action);
        return b;
    }
}

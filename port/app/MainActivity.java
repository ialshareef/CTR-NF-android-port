package dev.ctrnf.testapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.SurfaceView;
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
    private FrameLayout root;
    private View ending;
    private boolean visible, focused, menu;
    private SurfaceView surface;
    private PerfOverlay overlay;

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
        root.addView(overlay);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        root = new FrameLayout(this);
        SurfaceView view = surface = new SurfaceView(this);
        controls = new Controls(this, Game.pad(this));
        root.addView(view);
        root.addView(controls);
        setContentView(root);
        String started = BbPresent.start(view.getHolder(), Game.socket(this).getPath());
        if (Game.current == null || !Game.current.running()) start(getIntent().getStringExtra("mode"));
        else Game.current.whenEnded(this::showEnd);
        if (Game.current != null) Game.current.line("A| " + started);
        attachMonitor();
    }

    private void start(String mode) {
        if (ending != null) { root.removeView(ending); ending = null; }
        controls.release();
        controls.setVisibility(View.VISIBLE);
        try {
            Game.current = new Game(this, mode == null ? "play" : mode);
            Game.current.whenEnded(this::showEnd);
            apply();
            attachMonitor();
        } catch (Exception e) {
            Game.current = null;
            showEnd("تعذّر تشغيل البرنامج", String.valueOf(e));
        }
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
        registerReceiver(receiver, new android.content.IntentFilter("dev.ctrnf.testapp.COMMAND"), RECEIVER_EXPORTED);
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
        final boolean away = !visible || !focused || menu;
        if (away) controls.release();
        if (Game.current != null) Game.current.pause(away);
    }
    @Override protected void onResume() { super.onResume(); visible = true; apply(); }
    @Override protected void onPause() { super.onPause(); visible = false; apply(); }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        focused = focus;
        apply();
        WindowInsetsController c = getWindow().getInsetsController();
        if (!focus || c == null) return;
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsets.Type.systemBars());
    }

    @Override public void onBackPressed() {
        if (Game.current == null || !Game.current.running()) { finish(); return; }
        menu = true;
        apply();
        new AlertDialog.Builder(this).setTitle("إيقاف مؤقت").setPositiveButton("متابعة", null)
            .setNegativeButton("إنهاء", (d, w) -> finish()).setOnDismissListener(d -> { menu = false; apply(); }).show();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (receiver != null) { unregisterReceiver(receiver); receiver = null; }
        Game game = Game.current;
        if (game != null) game.whenEnded(null);
        if (isFinishing() && game != null) { game.kill(); Game.current = null; }
    }

    private void showEnd() { showEnd(Game.current.meaning() + " (" + Game.current.code + ")", Game.current.shownLog()); }
    private void showEnd(String title, String log) {
        controls.setVisibility(View.GONE);
        if (ending != null) root.removeView(ending);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackgroundColor(0xff101418);
        int edge = (int) (24 * getResources().getDisplayMetrics().density);
        panel.setPadding(edge * 2, edge / 2, edge * 2, edge / 2);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView head = new TextView(this);
        head.setText(title);
        head.setTextSize(20);
        bar.addView(head, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(button("نسخ السجل", v -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("game.log", log))));
        bar.addView(button("إعادة التشغيل", v -> start(null)));
        bar.addView(button("إغلاق", v -> finish()));
        panel.addView(bar);
        TextView text = new TextView(this);
        text.setText(log);
        text.setTextSize(11);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextDirection(View.TEXT_DIRECTION_LTR);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        root.addView(ending = panel);
    }
    private Button button(String label, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(action);
        return b;
    }
}

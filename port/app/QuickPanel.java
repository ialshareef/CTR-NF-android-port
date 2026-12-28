package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.Collections;

/** The quick settings over the running game, opened by a swipe inward from the right edge. The game goes on.
 *  Android sends each finger to the view it landed on (split touches), so the edge and the panel are views of their
 *  own and take only their own finger: a stick or button held by another finger stays held. The edge leaves a finger
 *  that lands on a touch control to that control. */
final class QuickPanel {
    interface Host {
        boolean ready(); // the game runs and no menu is open
        void toggleTouch();
        boolean indicators();
        void indicators(boolean on);
        boolean reading(String key);
        void reading(String key, boolean on);
        Quality.Health room(); // the room and its players; null: no room
        PerfOverlay overlay(); // null: the game was started without the measurement panel
        float volume();
        void volume(float v);
    }

    /** Width of the strip that starts the swipe, and of the part of the edge where Android's own back swipe is off. */
    static final int EDGE = 16, NO_BACK = 48;
    private final Context context;
    private final FrameLayout root;
    private final Controls controls;
    private final Host host;
    private ScrollView panel;

    QuickPanel(Context c, FrameLayout root, Controls controls, Host host) {
        context = c;
        this.root = root;
        this.controls = controls;
        this.host = host;
        root.addView(new Edge(c), new FrameLayout.LayoutParams(dp(EDGE), -1, Gravity.RIGHT));
        // With gesture navigation the same swipe is Android's Back, which would open the pause menu. Back still works
        // from the left edge.
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
            root.setSystemGestureExclusionRects(Collections.singletonList(new Rect(r - l - dp(NO_BACK), 0, r - l, b - t))));
    }
    private int dp(float v) { return Math.round(v * context.getResources().getDisplayMetrics().density); }

    private final class Edge extends View {
        private final EdgeSwipe swipe = new EdgeSwipe(dp(45), dp(90));
        Edge(Context c) { super(c); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX() + getLeft(), y = e.getY() + getTop();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (panel != null || !host.ready() || controls.hits(x, y)) return false; // goes to the view below
                    swipe.down(x, y);
                    break;
                case MotionEvent.ACTION_MOVE: if (swipe.move(x, y)) open(); break;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: swipe.end(); break;
            }
            return true;
        }
    }

    boolean isOpen() { return panel != null; }
    void close() {
        if (panel == null) return;
        root.removeView(panel);
        panel = null;
    }

    private void label(LinearLayout box, String text, int size) {
        TextView t = new TextView(context);
        t.setText(text);
        t.setTextColor(0xffffffff);
        t.setTextSize(size);
        t.setPadding(dp(12), dp(10), dp(12), dp(6));
        box.addView(t);
    }
    private void button(LinearLayout box, String text, Runnable action) {
        Button b = new Button(context);
        b.setAllCaps(false);
        b.setText(text);
        b.setOnClickListener(v -> { close(); action.run(); });
        box.addView(b);
    }

    /** A switch for each reading; what is changed is seen at once. */
    private void readings() {
        LinearLayout box = begin();
        if (box == null) return;
        label(box, L.t("اختيار القراءات", "Choose the readings"), 16);
        button(box, L.t("إغلاق", "Close"), () -> {});
        for (int g = 0; g < Readings.GROUPS.length; ++g) {
            label(box, Readings.title(g), 14);
            for (String key : Readings.GROUPS[g]) {
                android.widget.Switch s = new android.widget.Switch(context);
                s.setText(Readings.name(key));
                s.setTextColor(0xffffffff);
                s.setPadding(dp(12), dp(8), dp(12), dp(8));
                s.setChecked(host.reading(key));
                s.setOnCheckedChangeListener((v, to) -> host.reading(key, to));
                box.addView(s, new LinearLayout.LayoutParams(-1, -2));
            }
        }
        show(box);
    }

    /** In a room: everyone else in it with the signal bars and the ping, best first, kept current while the panel is open. */
    private void players(LinearLayout box) {
        if (host.room() == null) return;
        label(box, L.t("اللاعبون والبنق", "Players and ping"), 14);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        box.addView(list);
        list(list);
        Runnable[] again = {null};
        again[0] = () -> { if (panel == null || box.getParent() != panel) return; list(list); list.postDelayed(again[0], 1000); };
        list.postDelayed(again[0], 1000);
    }
    private void list(LinearLayout list) {
        list.removeAllViews();
        Quality.Health h = host.room();
        if (h == null || h.lost()) { label(list, "⚠ " + L.t("لا يوجد اتصال", "No connection"), 13); return; }
        if (h.ways.isEmpty()) { label(list, L.t("بانتظار لاعب آخر.", "Waiting for another player."), 13); return; }
        for (Quality.Way w : h.sorted()) {
            LinearLayout row = new LinearLayout(context);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR); // names and numbers are Latin
            row.setPadding(dp(12), dp(5), dp(12), dp(5));
            TextView name = new TextView(context), ping = new TextView(context);
            name.setText(w.name);
            name.setTextColor(w.playing ? 0xffffffff : 0xff9aa7b5); // grey: in the room, not in the game yet
            name.setTextSize(14);
            name.setSingleLine(true);
            ping.setText(Indicators.way(h, w, dp(11)));
            ping.setTextSize(14);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(ping);
            list.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    void open() {
        LinearLayout box = begin();
        if (box == null) return;
        label(box, L.t("القائمة السريعة", "Quick settings"), 16);
        button(box, L.t("إغلاق", "Close"), () -> {});
        players(box);
        label(box, L.t("مستوى صوت اللعبة", "Game volume"), 14);
        SeekBar volume = new SeekBar(context);
        volume.setMax(100);
        volume.setProgress(Math.round(host.volume() * 100));
        volume.setContentDescription(L.t("مستوى صوت اللعبة", "Game volume"));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean user) { if (user) host.volume(value / 100f); }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        box.addView(volume);
        button(box, controls.touchHidden() ? L.t("إظهار أزرار اللمس", "Show touch controls") : L.t("إخفاء أزرار اللمس", "Hide touch controls"), host::toggleTouch);
        boolean on = host.indicators();
        button(box, on ? L.t("إخفاء القراءات", "Hide the readings") : L.t("إظهار القراءات", "Show the readings"), () -> host.indicators(!on));
        if (on) button(box, L.t("اختيار القراءات", "Choose the readings"), this::readings);
        PerfOverlay overlay = host.overlay();
        if (overlay != null) {
            button(box, L.t("لوحة القياس: سطر واحد", "Measurement panel: one line"), () -> overlay.choose(PanelLayout.LINE));
            button(box, L.t("لوحة القياس: عرض مختصر", "Measurement panel: compact"), () -> overlay.choose(PanelLayout.SHORT));
            button(box, L.t("لوحة القياس: عرض تفصيلي", "Measurement panel: detailed"), () -> overlay.choose(PanelLayout.DETAIL));
            if (overlay.getVisibility() == View.VISIBLE) {
                button(box, L.t("نقل لوحة القياس إلى الزاوية التالية", "Move measurement panel to the next corner"), overlay::nextCorner);
                button(box, L.t("إخفاء لوحة القياس", "Hide measurement panel"), () -> overlay.command("off"));
            }
        } else label(box, L.t("لوحة القياس ورسم زمن الإطار: فعّلها من صفحة «الرسوم والأداء»، ثم أعد تشغيل اللعبة.",
            "Measurement panel and frame-time graph: turn it on under Graphics & Performance, then restart the game."), 12);
        label(box, L.t("هذه تتغير فورًا. أما الدقة وضبابية الحركة وحد الإطارات والمودات ووضع العرض وتعريف الرسوم فتُغيَّر من التطبيق قبل تشغيل اللعبة.",
            "These change at once. Resolution, motion blur, frame limit, mods, display mode and GPU driver are changed in the app before starting the game."), 12);
        show(box);
    }

    /** An empty panel to fill, null: not now. */
    private LinearLayout begin() {
        if (panel != null || !host.ready()) return null;
        controls.holdOff(); // the game goes on under the panel, and nobody watches a held button there
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(L.direction());
        int right = dp(8);
        WindowInsets insets = root.getRootWindowInsets();
        if (insets != null) right += insets.getInsets(WindowInsets.Type.displayCutout()).right;
        box.setPadding(dp(8), dp(8), right, dp(8));
        return box;
    }
    private void show(LinearLayout box) {
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(0xee18212b);
        scroll.setClickable(true); // a finger on the panel presses nothing under it
        scroll.addView(box);
        panel = scroll;
        root.addView(scroll, new FrameLayout.LayoutParams(Math.min(dp(280), root.getWidth() / 2), -1, Gravity.RIGHT));
    }
}

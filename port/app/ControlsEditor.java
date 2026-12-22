package dev.ctrnf.testapp;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.List;

/** Edit Touch Controls: the pad as it is in the game, on the whole screen, in edit mode. Touch a control to choose
 *  it and drag it; the bar sets its size, opacity and whether it is shown, and the spacing of its group (face
 *  buttons, D-pad). Save keeps the layout (and makes it the one used), Reset goes back to the layout's built-in
 *  form, Cancel leaves without a change. Opened from the start screen or from the game's pause menu (the game is
 *  stopped meanwhile: MainActivity has lost the focus). */
public final class ControlsEditor extends Activity {
    private Controls pad;
    private String id;
    private TextView name;
    private SeekBar size, alpha, spacing;
    private Button hide;
    private LinearLayout bar;
    private FrameLayout.LayoutParams barPlace;
    private float[][] spaceBase; // the group's places when the spacing slider was taken

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) { SettingsLog.touched(this, e); return super.dispatchTouchEvent(e); }
    @Override protected void onCreate(Bundle state) {
        L.init(this);
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(40, 48, 60));
        pad = new Controls(this, null); // no pad file: nothing reaches the game from here
        pad.editing = true;
        pad.onSelect = this::selected;
        id = Controls.active(this);
        pad.layout = Controls.load(this, id);
        root.addView(pad);

        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(0xd0101418);
        bar.setPadding(16, 8, 16, 8);
        LinearLayout row1 = row(), row2 = row(), row3 = row();
        for (int i = 0; i < Controls.LAYOUTS.length; ++i) {
            final int k = i;
            Button b = small(Controls.LAYOUT_NAMES[i] + (Controls.LAYOUTS[i].equals(id) ? " ●" : ""), v -> switchTo(Controls.LAYOUTS[k]));
            row1.addView(b);
        }
        row1.addView(small(L.t("حفظ", "Save"), v -> save()));
        row1.addView(small(L.t("استعادة", "Reset"), v -> reset()));
        row1.addView(small(L.t("إلغاء", "Cancel"), v -> finish()));
        row1.addView(small("⇅", v -> flip()));
        name = new TextView(this);
        name.setTextColor(Color.WHITE);
        name.setMinWidth(220);
        row2.addView(name);
        size = slider(row2, L.t("الحجم", "Size"), 50, 200, v -> { pad.layout.size[pad.selected] = v / 100f; keepOnScreen(); });
        alpha = slider(row2, L.t("الشفافية", "Opacity"), 10, 100, v -> pad.layout.alpha[pad.selected] = v / 100f);
        spacing = slider(row2, L.t("التباعد", "Spacing"), 70, 150, this::space);
        hide = small(L.t("إخفاء", "Hide"), v -> {
            if (pad.selected < 0 || pad.selected == Controls.MENU || pad.selected == Controls.TOGGLE) return;
            pad.layout.hidden[pad.selected] = !pad.layout.hidden[pad.selected];
            selected();
        });
        row2.addView(hide);
        row2.addView(small(L.t("إظهار الكل", "Show all"), v -> { java.util.Arrays.fill(pad.layout.hidden, false); selected(); }));
        toggleRow(row3);
        bar.addView(scroll(row1));
        bar.addView(scroll(row2));
        bar.addView(scroll(row3));
        barPlace = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        root.addView(bar, barPlace);
        setContentView(root);
        selected();
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        WindowInsetsController c = getWindow().getInsetsController();
        if (!focus || c == null) return;
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsets.Type.systemBars());
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }
    private HorizontalScrollView scroll(View v) { HorizontalScrollView s = new HorizontalScrollView(this); s.addView(v); return s; }
    private Button small(String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setOnClickListener(l);
        return b;
    }
    private interface IntAction { void run(int v); }
    private SeekBar slider(LinearLayout row, String label, int min, int max, IntAction action) {
        TextView t = new TextView(this);
        t.setText("  " + label);
        t.setTextColor(Color.WHITE);
        row.addView(t);
        SeekBar s = new SeekBar(this);
        s.setMin(min);
        s.setMax(max);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) {
                if (!user || pad.selected < 0) return;
                action.run(v);
                pad.invalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar b) { spaceBase = null; }
            @Override public void onStopTrackingTouch(SeekBar b) { }
        });
        row.addView(s, new LinearLayout.LayoutParams(260, -2));
        return s;
    }

    private int[] group(int i) {
        for (int[] g : Controls.GROUPS) for (int k : g) if (k == i) return g;
        return null;
    }
    /** Moves the selected control's group apart (more than 100) or together around its middle. */
    private void space(int v) {
        int[] g = group(pad.selected);
        if (g == null) return;
        if (spaceBase == null) {
            spaceBase = new float[g.length][];
            for (int k = 0; k < g.length; ++k) spaceBase[k] = new float[] {pad.px(g[k]), pad.py(g[k])};
        }
        float cx = 0, cy = 0;
        for (float[] p : spaceBase) { cx += p[0] / g.length; cy += p[1] / g.length; }
        for (int k = 0; k < g.length; ++k)
            pad.place(g[k], cx + (spaceBase[k][0] - cx) * v / 100f, cy + (spaceBase[k][1] - cy) * v / 100f);
    }
    private void keepOnScreen() { pad.place(pad.selected, pad.px(pad.selected), pad.py(pad.selected)); }

    private void selected() {
        int i = pad.selected;
        boolean any = i >= 0;
        name.setText(any ? "  " + Controls.CONTROLS[i].name + (pad.layout.hidden[i] ? L.t(" (مخفي)", " (hidden)") : "") + "  " : L.t("  المس زرًا لاختياره  ", "  Touch a control  "));
        size.setEnabled(any); alpha.setEnabled(any);
        spacing.setEnabled(any && group(i) != null);
        hide.setEnabled(any && i != Controls.MENU && i != Controls.TOGGLE);
        if (any) {
            size.setProgress(Math.round(pad.layout.size[i] * 100));
            alpha.setProgress(Math.round(pad.layout.alpha[i] * 100));
            spacing.setProgress(100);
            hide.setText(pad.layout.hidden[i] ? L.t("إظهار", "Show") : L.t("إخفاء", "Hide"));
        }
        spaceBase = null;
        pad.invalidate();
    }

    // ---- Button Toggle (ButtonToggle): one button, two functions, chosen with the ⇄ switch ----
    private Button tOn, tMain, tSecond, tMode, tDefault;
    private void toggleRow(LinearLayout r) {
        TextView t = new TextView(this);
        t.setText(L.t("  زر بوظيفتين:", "  Button Toggle:"));
        t.setTextColor(Color.WHITE);
        r.addView(t);
        tOn = small("", v -> { ButtonToggle b = pad.layout.toggle; b.enabled = !b.enabled; b.reset(); toggleShown(); });
        tMain = small("", v -> chooseButton(true));
        tSecond = small("", v -> chooseButton(false));
        tMode = small("", v -> { ButtonToggle b = pad.layout.toggle; b.mode = ButtonToggle.TAP.equals(b.mode) ? ButtonToggle.HOLD : ButtonToggle.TAP; b.reset(); toggleShown(); });
        tDefault = small("", v -> { ButtonToggle b = pad.layout.toggle; b.startSecondary = !b.startSecondary; b.reset(); toggleShown(); });
        for (Button b : new Button[] {tOn, tMain, tSecond, tMode, tDefault}) r.addView(b);
        r.addView(small("?", v -> new Popup(this).setTitle(L.t("زر بوظيفتين", "Button Toggle"))
            .setMessage(L.t("زر واحد يرسل أحد زرين، مثل ✕ أثناء السباق و▼ للانعطاف الحاد. زر التبديل ⇄ يختار الوظيفة:\n\n"
                + "• اللمس للتبديل: لمسة تبدّل الوظيفة وتبقى حتى لمسة أخرى.\n• الضغط المستمر: الوظيفة الثانية ما دام إصبعك على ⇄.\n\n"
                + "الزر يعرض الوظيفة الحالية (بالكهرماني عندما تكون الثانية). الوظيفة تثبت عند لمس الزر حتى ترفع إصبعك، فلا يبقى زر مضغوطًا. "
                + "عند قائمة الإيقاف أو مغادرة التطبيق تعود الوظيفة الافتراضية. اسحب ⇄ لتضعه حيث تريد.",
                "One button sends either of two buttons, such as ✕ while racing and ▼ for a sharp turn. The ⇄ switch chooses which:\n\n"
                + "• Tap to toggle: a tap flips the function, and it stays until the next tap.\n• Hold to switch: the second function while a finger is on ⇄.\n\n"
                + "The button shows the function it sends now (amber while it is the second one). A touch keeps its function until the finger lifts, so no button stays down. "
                + "The pause menu or leaving the app goes back to the default function. Drag ⇄ to place it."))
            .setPositiveButton(L.t("حسنًا", "OK"), null).show()));
        toggleShown();
    }
    private static String label(int i) { return Controls.CONTROLS[i].label; }
    private void toggleShown() {
        ButtonToggle b = pad.layout.toggle;
        tOn.setText(b.enabled ? L.t("يعمل", "On") : L.t("متوقف", "Off"));
        tMain.setText(L.t("الزر: ", "Button: ") + label(b.primary));
        tSecond.setText(L.t("الوظيفة الثانية: ", "Second: ") + label(b.secondary));
        tMode.setText(ButtonToggle.TAP.equals(b.mode) ? L.t("اللمس للتبديل", "Tap to toggle") : L.t("الضغط المستمر", "Hold to switch"));
        tDefault.setText(L.t("الافتراضي: ", "Default: ") + label(b.startSecondary ? b.secondary : b.primary));
        for (Button x : new Button[] {tMain, tSecond, tMode, tDefault}) x.setEnabled(b.enabled);
        if (!b.enabled && pad.selected == Controls.TOGGLE) pad.selected = -1;
        selected();
    }
    /** The button that carries the two functions (main) or the second function: any pad button but the other one. */
    private void chooseButton(boolean main) {
        ButtonToggle b = pad.layout.toggle;
        String[] items = new String[ButtonToggle.BUTTONS];
        for (int i = 0; i < items.length; ++i) items[i] = label(i) + "  (" + Controls.CONTROLS[i].name + ")";
        new Popup(this).setTitle(main ? L.t("الزر الذي يحمل الوظيفتين", "The button with two functions") : L.t("الوظيفة الثانية", "The second function"))
            .setSingleChoiceItems(items, main ? b.primary : b.secondary, (d, w) -> {
                d.dismiss();
                if (main) { if (w == b.secondary) b.secondary = b.primary; b.primary = w; }
                else { if (w == b.primary) b.primary = b.secondary; b.secondary = w; }
                b.reset();
                toggleShown();
            }).setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }

    private void flip() {
        barPlace.gravity = (barPlace.gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.TOP
            ? Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL : Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        bar.setLayoutParams(barPlace);
    }

    private void switchTo(String other) {
        id = other;
        pad.layout = Controls.load(this, id);
        pad.selected = -1;
        recreateBar();
        toggleShown();
    }
    private void recreateBar() { // the layout buttons show which layout is being edited
        LinearLayout row1 = (LinearLayout) ((HorizontalScrollView) bar.getChildAt(0)).getChildAt(0);
        for (int i = 0; i < Controls.LAYOUTS.length; ++i)
            ((Button) row1.getChildAt(i)).setText(Controls.LAYOUT_NAMES[i] + (Controls.LAYOUTS[i].equals(id) ? " ●" : ""));
        selected();
    }

    private void save() {
        List<int[]> hits = pad.overlaps();
        if (!hits.isEmpty()) {
            StringBuilder s = new StringBuilder();
            for (int[] p : hits) s.append(Controls.CONTROLS[p[0]].name).append(" / ").append(Controls.CONTROLS[p[1]].name).append('\n');
            new Popup(this).setTitle(L.t("أزرار متداخلة (بالأحمر)", "Controls overlap (red)"))
                .setMessage(L.t("أبعدها عن بعض أو صغّرها قبل الحفظ:\n", "Move them apart or make them smaller before saving:\n") + s).setPositiveButton(L.t("حسنًا", "OK"), null).show();
            return;
        }
        try {
            Controls.save(this, id, pad.layout);
            Controls.setActive(this, id);
        } catch (Exception e) {
            new Popup(this).setTitle(L.t("لم يُحفظ", "Not saved")).setMessage(String.valueOf(e)).setPositiveButton(L.t("حسنًا", "OK"), null).show();
            return;
        }
        finish();
    }
    /** The layout's built-in form, on the screen only: Save keeps it, Cancel does not. */
    private void reset() {
        pad.layout = Controls.builtin(id);
        pad.selected = -1;
        toggleShown();
    }
}

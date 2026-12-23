package dev.ctrnf.testapp;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

/** Edit Touch Controls: a bar with Back and Save, the pad as it is in the game (a smaller picture of the whole screen,
 *  or the whole screen itself on request), and beside it one part of the settings at a time: the chosen button,
 *  Button Toggle, the layout. Touch a control to choose it, drag it to move it.
 *
 *  Nothing is lost without a question: Back, Android's back gesture and the Back button all lead to leave(), and
 *  unsaved work is kept in a draft (EditorDraft) until it is saved or thrown away. Opened from the start screen or
 *  from the game's pause menu (the game is stopped meanwhile: MainActivity has lost the focus). */
public final class ControlsEditor extends Activity {
    private static final int WHITE = Color.WHITE, GREY = Color.rgb(170, 178, 190), BG = Color.rgb(16, 20, 28), CARD = Color.rgb(28, 34, 46),
        FIELD = Color.rgb(52, 60, 76), ACCENT = Color.rgb(255, 138, 31), WARN = Color.rgb(255, 190, 90);
    private static final String BUTTON = "button", TOGGLE = "toggle", LAYOUT = "layout";
    private EditorDraft draft;
    private Controls pad;
    private String tab = BUTTON;
    private boolean full, advanced, left, tell; // tell: earlier work came back and the screen has not said so yet
    private LinearLayout panel, page; // the settings part; where the building blocks add to
    private ScrollView scroll;
    private TextView state, save;

    @Override public boolean dispatchTouchEvent(MotionEvent e) { SettingsLog.touched(this, e); return super.dispatchTouchEvent(e); }
    @Override protected void onCreate(Bundle saved) {
        L.init(this);
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        draft = new EditorDraft(Controls.layoutDir(this));
        pad = new Controls(this, null); // no pad file: nothing reaches the game from here
        pad.editing = true;
        pad.onSelect = this::selected;
        pad.onMoved = this::changed;
        // A drag that starts at the screen's edge (L2, the sticks) moves the control; it is not Android's back gesture.
        pad.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.setSystemGestureExclusionRects(java.util.Collections.singletonList(new Rect(0, 0, r - l, b - t))));
        if (saved != null) tab = saved.getString("tab", BUTTON);
        show();
        tell = draft.restored && saved == null;
    }
    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); out.putString("tab", tab); }
    @Override protected void onPause() { super.onPause(); if (!left) draft.keep(); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); build(); }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        WindowInsetsController c = getWindow().getInsetsController();
        if (!focus || c == null) return;
        c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsets.Type.systemBars());
        if (tell) { tell = false; found(); } // only now: a dialog opened before this keeps the bars on the screen
    }

    // ---- leaving and saving ----
    /** Android's Back, by button or by a swipe from the edge: never more than one step, and never past a question. */
    @Override public void onBackPressed() {
        if (full) { full = false; build(); } else leave();
    }
    private void leave() {
        if (!draft.dirty()) { close(); return; }
        unsaved(L.t("حفظ وخروج", "Save and Exit"), () -> { if (store()) close(); }, () -> { draft.discard(); close(); });
    }
    private void close() { left = true; draft.keep(); finish(); }
    /** The question before unsaved work could be lost. Closing it without a choice goes on editing. */
    private void unsaved(String saveLabel, Runnable save, Runnable discard) {
        new Popup(this).setTitle(L.t("تغييرات غير محفوظة", "Unsaved changes"))
            .setMessage(L.t("التخطيط: ", "Layout: ") + layoutName() + "\n" + L.t("عدّلت هذا التخطيط ولم تحفظه بعد.", "You changed this layout and have not saved it yet."))
            .setPositiveButton(saveLabel, (d, w) -> save.run())
            .setNegativeButton(L.t("تجاهل التغييرات", "Discard Changes"), (d, w) -> discard.run())
            .setNeutralButton(L.t("متابعة التعديل", "Continue Editing"), null).show();
    }
    /** Work from an earlier visit that was neither saved nor thrown away: already on the screen. */
    private void found() {
        new Popup(this).setTitle(L.t("استُعيدت تغييراتك غير المحفوظة", "Your unsaved changes are back"))
            .setMessage(L.t("التخطيط: ", "Layout: ") + layoutName() + "\n" + L.t("خرجت في المرة السابقة قبل الحفظ. لم يضع شيء.", "Last time you left before saving. Nothing was lost."))
            .setPositiveButton(L.t("متابعة التعديل", "Continue Editing"), null)
            .setNegativeButton(L.t("تجاهل التغييرات", "Discard Changes"), (d, w) -> { draft.discard(); show(); }).show();
    }
    /** Save, or Done when there is nothing to save. */
    private void done() {
        if (draft.dirty()) { if (!store()) return; Toast.makeText(this, L.t("حُفظ التخطيط", "Layout saved"), Toast.LENGTH_SHORT).show(); }
        close();
    }
    private boolean store() {
        List<int[]> hits = pad.overlaps(), before;
        // What the stored layout already had on this screen (PAD and OPT meet on a 2:1 one) is no reason to refuse.
        pad.layout = draft.stored();
        try { before = pad.overlaps(); } finally { pad.layout = draft.layout; }
        hits.removeIf(p -> { for (int[] q : before) if (p[0] == q[0] && p[1] == q[1]) return true; return false; });
        if (!hits.isEmpty()) {
            StringBuilder s = new StringBuilder();
            for (int[] p : hits) s.append(L.ltr(Controls.title(p[0]) + "  /  " + Controls.title(p[1]))).append('\n');
            new Popup(this).setTitle(L.t("أزرار متداخلة (بالأحمر)", "Controls overlap (red)"))
                .setMessage(L.t("أبعدها عن بعض أو صغّرها قبل الحفظ:\n", "Move them apart or make them smaller before saving:\n") + s).setPositiveButton(L.t("حسنًا", "OK"), null).show();
            return false;
        }
        try { draft.save(); }
        catch (Exception e) {
            new Popup(this).setTitle(L.t("لم يُحفظ", "Not saved")).setMessage(String.valueOf(e)).setPositiveButton(L.t("حسنًا", "OK"), null).show();
            return false;
        }
        return true;
    }
    private String layoutName() { return Controls.layoutName(java.util.Arrays.asList(Controls.LAYOUTS).indexOf(draft.id)); }

    // ---- what the parts of the screen tell each other ----
    /** The draft's layout on the pad, and everything drawn again. */
    private void show() { pad.layout = draft.layout; pad.selected = -1; build(); }
    /** After every change: the draft is kept at once, and the bar says that there is something to save. */
    private void changed() { draft.keep(); pad.invalidate(); bar(); }
    private void selected() {
        int i = pad.selected;
        if (i >= 0 && !(tab.equals(TOGGLE) && (i == Controls.TOGGLE || i == draft.layout.toggle.primary))) tab = BUTTON;
        if (!full) fill();
    }
    private void bar() {
        if (save == null) return;
        boolean dirty = draft.dirty();
        save.setText(dirty ? L.t("حفظ", "Save") : L.t("تم", "Done"));
        state.setText(dirty ? L.t("تغييرات غير محفوظة", "Unsaved changes") : L.t("كل شيء محفوظ", "Everything is saved"));
        state.setTextColor(dirty ? WARN : GREY);
    }

    // ---- the screen ----
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void build() {
        if (pad.getParent() != null) ((ViewGroup) pad.getParent()).removeView(pad);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setLayoutDirection(L.direction());
        root.setTextDirection(L.en() ? View.TEXT_DIRECTION_LTR : View.TEXT_DIRECTION_RTL);
        if (full) whole(root); else parts(root);
        Launcher.localize(root);
        setContentView(root);
        bar();
        pad.invalidate();
    }
    /** The pad at its real size, with one small button back to the settings. */
    private void whole(FrameLayout root) {
        state = save = null;
        root.addView(pad, new FrameLayout.LayoutParams(-1, -1));
        TextView back = word(L.t("العودة إلى الإعدادات", "Back to the settings"), 13, Color.BLACK);
        back.setGravity(Gravity.CENTER);
        back.setPadding(dp(16), dp(8), dp(16), dp(8));
        back.setBackground(Launcher.round(ACCENT, dp(20)));
        back.setOnClickListener(v -> onBackPressed());
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        p.topMargin = dp(8);
        root.addView(back, p);
    }
    /** The settings stand beside the picture on a wide screen, under it on a tall one (a tablet, a folding phone). */
    private boolean wide() { Configuration c = getResources().getConfiguration(); return c.screenWidthDp > c.screenHeightDp; }
    private int settingsWidth() {
        int w = dp(getResources().getConfiguration().screenWidthDp);
        return wide() ? Math.max(dp(260), Math.min(dp(360), w * 37 / 100)) : w;
    }
    private void parts(FrameLayout root) {
        boolean wide = wide();
        LinearLayout all = new LinearLayout(this);
        all.setOrientation(LinearLayout.VERTICAL);
        root.setOnApplyWindowInsetsListener((v, in) -> { // clear of the camera and the bars
            android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            all.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
        });
        root.addView(all, new FrameLayout.LayoutParams(-1, -1));
        all.addView(topBar(), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        all.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        TextView hint = word(L.t("المس زرًا لاختياره، ثم اسحبه لنقله.", "Touch a button to choose it, then drag it to move it."), 12, GREY);
        TextView whole = word(L.t("ملء الشاشة", "Full screen"), 13, WHITE);
        whole.setGravity(Gravity.CENTER);
        whole.setPadding(dp(12), dp(7), dp(12), dp(7));
        whole.setBackground(Launcher.round(FIELD, dp(10)));
        whole.setOnClickListener(v -> { full = true; build(); });
        LinearLayout under = new LinearLayout(this);
        under.setGravity(Gravity.CENTER_VERTICAL);
        under.addView(hint, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2);
        wp.setMarginStart(dp(8));
        under.addView(whole, wp);
        side.setPadding(dp(8), dp(4), dp(8), dp(4));
        Stage stage = new Stage(this, pad);
        int high = Stage.fit(settingsWidth() - dp(16), dp(getResources().getConfiguration().screenHeightDp) * 45 / 100, stage.shape)[1]; // the settings keep more than half
        side.addView(stage, new LinearLayout.LayoutParams(-1, wide ? 0 : high, wide ? 1 : 0));
        LinearLayout.LayoutParams up = new LinearLayout.LayoutParams(-1, -2);
        up.topMargin = dp(4);
        side.addView(under, up);

        LinearLayout set = new LinearLayout(this);
        set.setOrientation(LinearLayout.VERTICAL);
        set.setPadding(dp(8), dp(4), dp(8), 0);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        set.addView(panel, new LinearLayout.LayoutParams(-1, -1));
        int settings = settingsWidth();
        body.addView(side, wide ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, -2));
        body.addView(set, wide ? new LinearLayout.LayoutParams(settings, -1) : new LinearLayout.LayoutParams(-1, 0, 1));
        fill();
    }
    /** The picture of the whole screen: the pad in the screen's own shape, as large as fits, so that every place and
     *  distance (the layout's units are parts of the screen's height) is the game's. */
    static final class Stage extends ViewGroup {
        private final float shape;
        Stage(Activity a, View pad) {
            super(a);
            Rect screen = a.getWindowManager().getCurrentWindowMetrics().getBounds();
            shape = screen.width() / (float) Math.max(1, screen.height());
            pad.setBackground(Launcher.round(Color.rgb(40, 48, 60), a.getResources().getDisplayMetrics().density * 10));
            addView(pad, new LayoutParams(-1, -1));
        }
        /** Width and height of the largest picture of this shape in a room (h 0: as high as it needs). */
        static int[] fit(int w, int h, float shape) {
            int high = Math.round(w / shape);
            return h <= 0 || high <= h ? new int[] {w, high} : new int[] {Math.round(h * shape), h};
        }
        @Override protected void onMeasure(int w, int h) {
            int room = MeasureSpec.getMode(h) == MeasureSpec.UNSPECIFIED ? 0 : MeasureSpec.getSize(h);
            int[] s = fit(MeasureSpec.getSize(w), room, shape);
            getChildAt(0).measure(MeasureSpec.makeMeasureSpec(s[0], MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(s[1], MeasureSpec.EXACTLY));
            setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getMode(h) == MeasureSpec.EXACTLY ? room : s[1]);
        }
        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            View v = getChildAt(0);
            int x = (r - l - v.getMeasuredWidth()) / 2, y = (b - t - v.getMeasuredHeight()) / 2;
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
    }
    private View topBar() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(8), dp(4), dp(8), dp(4));
        r.setBackgroundColor(Color.rgb(22, 27, 37));
        TextView back = barButton((L.ar() ? "→  " : "←  ") + L.t("رجوع", "Back"), FIELD, WHITE);
        back.setOnClickListener(v -> leave());
        r.addView(back);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(12), 0, dp(12), 0);
        TextView name = word(L.t("التخطيط: ", "Layout: ") + layoutName(), 15, WHITE);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        names.addView(name);
        state = word("", 12, GREY);
        names.addView(state);
        r.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        save = barButton("", ACCENT, Color.BLACK);
        save.setOnClickListener(v -> done());
        r.addView(save);
        return r;
    }
    private TextView barButton(String s, int color, int letters) {
        TextView t = word(s, 15, letters);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(96));
        t.setPadding(dp(14), dp(9), dp(14), dp(9));
        t.setBackground(Launcher.round(color, dp(12)));
        return t;
    }

    // ---- the settings beside the picture ----
    private void fill() {
        if (panel == null) return;
        int at = scroll != null && tab.equals(scroll.getTag()) ? scroll.getScrollY() : 0;
        panel.removeAllViews();
        LinearLayout tabs = new LinearLayout(this);
        String[] keys = {BUTTON, TOGGLE, LAYOUT};
        String[] names = {L.t("الزر المختار", "Chosen button"), L.t("زر بوظيفتين", "Button Toggle"), L.t("التخطيط", "Layout")};
        // Each as wide as its longest word asks for, in letters small enough for all three: no word is cut.
        float[] widest = new float[names.length];
        float size = 13.5f, all;
        int settings = settingsWidth() - dp(16) - dp(10);
        do {
            size -= .5f;
            all = 0;
            android.text.TextPaint paint = new android.text.TextPaint();
            paint.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, size, getResources().getDisplayMetrics()));
            for (int i = 0; i < names.length; ++i) {
                widest[i] = 0;
                for (String s : names[i].split(" ")) widest[i] = Math.max(widest[i], paint.measureText(s));
                all += widest[i] = widest[i] * 1.04f + dp(9);
            }
        } while (all > settings && size > 9);
        for (int i = 0; i < keys.length; ++i) {
            final String k = keys[i];
            TextView t = word(names[i], size, k.equals(tab) ? Color.BLACK : WHITE);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(3), dp(9), dp(3), dp(9));
            t.setBackground(Launcher.round(k.equals(tab) ? ACCENT : CARD, dp(12)));
            t.setOnClickListener(v -> { if (k.equals(tab)) return; tab = k; advanced = false; fill(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, Math.max(widest[i], settings / 4f));
            if (all > settings * .95f) p.weight = widest[i];
            if (i > 0) p.setMarginStart(dp(5));
            tabs.addView(t, p);
        }
        panel.addView(tabs, new LinearLayout.LayoutParams(-1, -2));
        scroll = new ScrollView(this);
        scroll.setTag(tab);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, 0, 0, dp(12));
        scroll.addView(page);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (tab.equals(TOGGLE)) toggle(); else if (tab.equals(LAYOUT)) layouts(); else button();
        Launcher.localize(panel);
        final ScrollView s = scroll;
        if (at > 0) s.post(() -> s.scrollTo(0, at));
        bar();
    }
    private TextView word(String s, float size, int color) {
        TextView t = new Launcher.Words(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }
    private TextView text(String s, float size, int color) {
        TextView t = word(s, size, color);
        t.setPadding(0, dp(4), 0, dp(4));
        page.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }
    private void head(String s) { text(s, 16, WHITE).setTypeface(Typeface.DEFAULT_BOLD); }
    private void card(Runnable inside) {
        LinearLayout outer = page, p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(14), dp(8), dp(14), dp(12));
        p.setBackground(Launcher.round(CARD, dp(14)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        outer.addView(p, lp);
        page = p;
        try { inside.run(); } finally { page = outer; }
    }
    private TextView action(String s, Runnable r) {
        TextView t = word(s, 14, WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(11), dp(6), dp(11));
        t.setBackground(Launcher.round(FIELD, dp(10)));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(8);
        page.addView(t, p);
        return t;
    }
    private Switch onOff(String s, float size, boolean on, java.util.function.Consumer<Boolean> set) {
        Switch w = new Switch(this);
        w.setText(s);
        w.setTextColor(WHITE);
        w.setTextSize(size);
        w.setPadding(0, dp(9), 0, dp(9));
        w.setChecked(on);
        w.setOnCheckedChangeListener((v, to) -> set.accept(to));
        page.addView(w, new LinearLayout.LayoutParams(-1, -2));
        return w;
    }
    /** What few people need, closed until it is asked for. */
    private void more(Runnable inside) {
        card(() -> {
            TextView t = text((advanced ? "▾  " : L.ar() ? "◂  " : "▸  ") + L.t("خيارات متقدمة", "Advanced options"), 14, ACCENT);
            t.setPadding(0, dp(8), 0, dp(8));
            t.setOnClickListener(v -> { advanced = !advanced; fill(); });
            if (advanced) inside.run();
        });
    }
    private interface Percent { void set(float v); }
    private void slider(String name, int min, int max, float now, Percent set) {
        TextView t = text(name + "  " + L.ltr(Math.round(now * 100) + "%"), 14, WHITE);
        SeekBar s = new SeekBar(this);
        s.setMin(min);
        s.setMax(max);
        s.setProgress(Math.round(now * 100));
        s.setPadding(dp(16), dp(8), dp(16), dp(8));
        s.setContentDescription(name);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) {
                if (!user) return;
                set.set(v / 100f);
                t.setText(name + "  " + L.ltr(v + "%"));
                pad.invalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar b) { }
            @Override public void onStopTrackingTouch(SeekBar b) { changed(); }
        });
        page.addView(s, new LinearLayout.LayoutParams(-1, -2));
    }

    // ---- the chosen button ----
    private void button() {
        final int i = pad.selected;
        final Controls.Layout l = draft.layout;
        final ButtonToggle b = l.toggle;
        if (i < 0) {
            card(() -> {
                head(L.t("لم تختر زرًا بعد", "No button chosen yet"));
                text(L.t("المس زرًا في المعاينة لتغيير حجمه وشفافيته أو إخفائه، واسحبه لنقله.", "Touch a button in the preview to change its size and opacity or to hide it, and drag it to move it."), 13, GREY);
            });
        } else card(() -> {
            head(Controls.title(i));
            slider(L.t("الحجم", "Size"), 50, 200, l.size[i], v -> { l.size[i] = v; pad.place(i, pad.px(i), pad.py(i)); });
            slider(L.t("الشفافية", "Opacity"), 10, 100, l.alpha[i], v -> l.alpha[i] = v);
            boolean both = b.active() && i == b.primary;
            if (i == Controls.MENU) text(L.t("هذا الزر يظهر دائمًا: منه تفتح قائمة الإيقاف والخروج.", "This button is always shown: it opens the pause menu and the way out."), 12, GREY);
            else if (i == Controls.TOGGLE || both && !l.hidden[i]) text(L.t("هذا الزر جزء من «زر بوظيفتين» ويبقى ظاهرًا ما دامت الخاصية تعمل.", "This button is part of Button Toggle and stays shown while that is on."), 12, GREY);
            else onOff(L.t("إظهار هذا الزر", "Show this button"), 14, !l.hidden[i], on -> { l.hidden[i] = !on; changed(); });
            if (i < ButtonToggle.BUTTONS && !both) action(L.t("إضافة وظيفة ثانية لهذا الزر", "Add a second function to this button"), () -> {
                choose(true, i);
                b.enabled = true;
                turnedOn();
            });
        });
        more(() -> {
            if (i >= 0 && group(i) != null) {
                text(L.t("المسافة بين أزرار هذه المجموعة", "Distance between the buttons of this group"), 13, GREY);
                action(L.t("تقريب", "Closer together"), () -> space(1 / 1.06f));
                action(L.t("إبعاد", "Further apart"), () -> space(1.06f));
            }
            action(L.t("إظهار كل الأزرار المخفية", "Show all hidden buttons"), () -> { java.util.Arrays.fill(l.hidden, false); changed(); fill(); });
        });
    }
    private static int[] group(int i) {
        for (int[] g : Controls.GROUPS) for (int k : g) if (k == i) return g;
        return null;
    }
    /** Moves the chosen control's group apart (more than 1) or together around its middle. */
    private void space(float by) {
        int[] g = group(pad.selected);
        if (g == null) return;
        float cx = 0, cy = 0;
        for (int k : g) { cx += pad.px(k) / g.length; cy += pad.py(k) / g.length; }
        for (int k : g) pad.place(k, cx + (pad.px(k) - cx) * by, cy + (pad.py(k) - cy) * by);
        changed();
    }

    // ---- Button Toggle (ButtonToggle): one button, two functions, chosen with the ⇄ switch ----
    private void toggle() {
        final ButtonToggle b = draft.layout.toggle;
        card(() -> {
            Switch s = onOff(L.t("زر بوظيفتين", "Button Toggle"), 16, b.enabled, on -> {
                b.enabled = on;
                if (on) { turnedOn(); return; }
                if (pad.selected == Controls.TOGGLE) pad.selected = -1;
                changed();
                fill();
            });
            s.setTypeface(Typeface.DEFAULT_BOLD);
            text(L.t("زر لمس واحد يؤدي وظيفتين، وزر ⇄ صغير يبدّل بينهما.", "One touch button does two things, and a small ⇄ button switches between them."), 13, GREY);
            if (b.enabled) {
                pair(primary -> {
                    TextView t = text(L.ltr(primary ? "1" : "2") + " · " + (primary ? L.t("الوظيفة الأساسية", "Primary function") : L.t("الوظيفة الثانية", "Secondary function")), 13, primary ? WHITE : WARN);
                    t.setPadding(0, dp(6), 0, 0);
                    t.setGravity(Gravity.BOTTOM);
                });
                pair(primary -> action(L.ltr(Controls.title(primary ? b.primary : b.secondary)) + "  ▾", () -> pick(primary)));
                pair(primary -> text(primary ? L.t("الزر الذي تلمسه في اللعبة", "The button you touch in the game") : L.t("ما يؤديه الزر نفسه بعد التبديل", "What the same button does after switching"), 11, GREY));
            }
        });
        if (!b.enabled) return;
        card(() -> {
            head(L.t("طريقة التبديل", "How to switch"));
            mode(ButtonToggle.TAP, L.t("اللمس للتبديل", "Tap to switch"), L.t("لمسة على ⇄ تبدّل الوظيفة، وتبقى حتى تلمسه مرة أخرى.", "A tap on ⇄ changes the function. It stays until you tap again."));
            mode(ButtonToggle.HOLD, L.t("الضغط المستمر للتبديل", "Hold to switch"), L.t("الوظيفة الثانية تعمل ما دام إصبعك على ⇄، وتعود الأولى عند رفعه.", "The other function works while your finger is on ⇄, and goes back when you lift it."));
        });
        card(() -> {
            head(L.t("جرّبه هنا", "Try it here"));
            TextView now = word("", 13, WHITE);
            ToggleViews.Example[] e = new ToggleViews.Example[1];
            Runnable say = () -> {
                boolean second = e[0].toggle.secondaryNow();
                now.setText(L.t("الزر يؤدي الآن: ", "The button now does: ") + L.ltr(Controls.title(e[0].toggle.now())));
                now.setTextColor(second ? WARN : WHITE);
            };
            e[0] = new ToggleViews.Example(this, b, say);
            e[0].setContentDescription(L.t("جرّبه هنا", "Try it here"));
            page.addView(e[0], new LinearLayout.LayoutParams(-1, dp(92)));
            now.setGravity(Gravity.CENTER);
            page.addView(now, new LinearLayout.LayoutParams(-1, -2));
            say.run();
        });
        more(() -> {
            text(L.t("الوظيفة عند بداية اللعب", "Function at the start"), 13, GREY);
            RadioGroup g = new RadioGroup(this);
            for (int k = 0; k < 2; ++k) choice(g, 700 + k, L.ltr(Controls.title(k == 0 ? b.primary : b.secondary)), b.startSecondary == (k == 1));
            g.setOnCheckedChangeListener((v, id) -> { b.startSecondary = id == 701; changed(); fill(); });
            page.addView(g);
            text(L.t("يعود الزر إلى هذه الوظيفة بعد قائمة الإيقاف أو مغادرة التطبيق. والزر المضغوط يبقى على وظيفته حتى ترفع إصبعك.", "The button goes back to this function after the pause menu or leaving the app. A pressed button keeps its function until you lift your finger."), 12, GREY);
        });
    }
    private void turnedOn() {
        ButtonToggle b = draft.layout.toggle;
        b.reset();
        draft.layout.hidden[b.primary] = false; // a hidden button could not be touched
        pad.selected = Controls.TOGGLE;         // shows where the switch is
        tab = TOGGLE;
        changed();
        fill();
    }
    /** One row of the two functions, the first and the second side by side. Both views take the height of the taller
     *  one, whatever the letters or the number of lines: the names end, and the buttons start, on one level. */
    private void pair(java.util.function.Consumer<Boolean> make) {
        LinearLayout outer = page, row = new LinearLayout(this);
        row.setBaselineAligned(false);
        outer.addView(row, new LinearLayout.LayoutParams(-1, -2));
        page = row;
        make.accept(true);
        make.accept(false);
        page = outer;
        for (int i = 0; i < 2; ++i) {
            View v = row.getChildAt(i);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            p.topMargin = ((LinearLayout.LayoutParams) v.getLayoutParams()).topMargin;
            if (i == 1) p.setMarginStart(dp(10));
            v.setLayoutParams(p);
        }
    }
    private void pick(boolean primary) {
        ButtonToggle b = draft.layout.toggle;
        String[] items = new String[ButtonToggle.BUTTONS];
        for (int i = 0; i < items.length; ++i) items[i] = Controls.title(i);
        new Popup(this).setTitle(primary ? L.t("الوظيفة الأساسية", "Primary function") : L.t("الوظيفة الثانية", "Secondary function"))
            .setSingleChoiceItems(items, primary ? b.primary : b.secondary, (d, w) -> { d.dismiss(); choose(primary, w); turnedOn(); })
            .setNegativeButton(L.t("إلغاء", "Cancel"), null).show();
    }
    /** Sets one function; choosing the other one's button changes the two over, so they are never the same. */
    private void choose(boolean primary, int w) {
        ButtonToggle b = draft.layout.toggle;
        if (primary) { if (w == b.secondary) b.secondary = b.primary; b.primary = w; }
        else { if (w == b.primary) b.primary = b.secondary; b.secondary = w; }
    }
    private void mode(String key, String name, String what) {
        ButtonToggle b = draft.layout.toggle;
        boolean on = key.equals(b.mode);
        LinearLayout outer = page, r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(10), dp(8), dp(10), dp(8));
        android.graphics.drawable.GradientDrawable g = Launcher.round(on ? Color.rgb(48, 44, 42) : BG, dp(10));
        g.setStroke(dp(on ? 2 : 1), on ? ACCENT : FIELD);
        r.setBackground(g);
        r.setContentDescription(name + ". " + what);
        r.setOnClickListener(v -> { if (on) return; b.mode = key; b.reset(); changed(); fill(); });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(8);
        page.addView(r, p);
        page = r;
        text((on ? "◉  " : "○  ") + name, 14, on ? ACCENT : WHITE).setTypeface(Typeface.DEFAULT_BOLD);
        page.addView(new ToggleViews.Strip(this, b, key), new LinearLayout.LayoutParams(-1, dp(46)));
        text(what, 12, GREY);
        page = outer;
    }

    // ---- the layout ----
    private void layouts() {
        card(() -> {
            head(L.t("التخطيط الذي تعدّله", "The layout you are editing"));
            RadioGroup g = new RadioGroup(this);
            for (int i = 0; i < Controls.LAYOUTS.length; ++i) choice(g, 600 + i, Controls.layoutName(i), Controls.LAYOUTS[i].equals(draft.id));
            g.setOnCheckedChangeListener((v, id) -> switchTo(Controls.LAYOUTS[id - 600]));
            page.addView(g);
            text(L.t("الحفظ يجعله تخطيط اللعب.", "Saving makes it the one used in the game."), 12, GREY);
        });
        card(() -> {
            head(L.t("البدء من جديد", "Start over"));
            action(L.t("استعادة هذا التخطيط…", "Reset this layout…"), () -> new Popup(this).setTitle(L.t("استعادة التخطيط؟", "Reset the layout?"))
                .setMessage(L.t("يعود كل زر إلى مكانه وحجمه الأصليين، ويتوقف الزر بوظيفتين.", "Every button returns to its original place and size, and Button Toggle is turned off.")
                    + "\n" + L.t("لا يتغير التخطيط المحفوظ حتى تلمس «حفظ».", "The stored layout does not change until you touch Save."))
                .setPositiveButton(L.t("استعادة", "Reset"), (d, w) -> { draft.reset(); draft.keep(); show(); })
                .setNegativeButton(L.t("إلغاء", "Cancel"), null).show());
        });
    }
    private void choice(RadioGroup g, int id, String label, boolean on) {
        RadioButton r = new RadioButton(this);
        r.setId(id);
        r.setText(label);
        r.setTextSize(14);
        r.setTextColor(WHITE);
        r.setPadding(dp(6), dp(9), dp(6), dp(9));
        g.addView(r, new LinearLayout.LayoutParams(-1, -2));
        if (on) r.setChecked(true);
    }
    private void switchTo(String other) {
        if (other.equals(draft.id)) return;
        Runnable go = () -> { draft.select(other); draft.keep(); show(); };
        if (!draft.edited()) { go.run(); return; }
        fill(); // the mark stays on the present layout until the question is answered
        unsaved(L.t("حفظ التغييرات", "Save Changes"), () -> { if (store()) go.run(); else fill(); }, go);
    }
}

package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.TextView;

/** The monitor's panel over the picture (BB_PERF=1; BB_PERF_OVERLAY=0 leaves it out). A plain Android view drawn
 *  by the app's own UI thread, looked at four times a second and redrawn when a reading changed: nothing is added to the game's Vulkan work.
 *  In a corner (top left at first), over some touch controls but beside the indicators; its lines, text size and place follow the
 *  screen and the system's font scale so that no line is cut off (PanelLayout). It takes no finger
 *  itself (watch): every finger goes on to the controls. Tap: one line, compact or detailed. Drag: to the nearest corner. Double tap: hide to a small "perf" tag (tap the tag to show it again).
 *  Long press: text size (3 steps). adb: --es command "overlay on|off|line|short|detail|corner 0-3" (not stored). */
final class PerfOverlay extends TextView {
    private static final String NA = PanelLayout.NA;
    private final Monitor monitor;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private String view = PanelLayout.SHORT;
    private int corner;
    private boolean hidden;
    /** Stores a choice of the player (key, value): the view and the corner stay for the next game. */
    java.util.function.BiConsumer<String, String> store = (k, v) -> { };
    static final String VIEW = "overlay_view", CORNER = "overlay_corner";
    /** Told which finger drags the panel, so that it presses no control on its way. */
    java.util.function.IntConsumer taken = finger -> { };
    private float downX, downY;
    private boolean dragging;
    private final int slop;
    private int size = 1;
    private boolean watching;
    private final FrameGraph.Smooth fps = new FrameGraph.Smooth();
    private long lastFpsTick;
    private final Paint graphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path graphPath = new Path();
    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private final GestureDetector gestures;
    interface Under { boolean control(float x, float y); }
    /** Whether a touch control lies at this point of the screen, under the panel. */
    Under under = (x, y) -> false;
    /** The part at the top of the screen to leave free (the indicators and the button over them), or null. */
    java.util.function.Supplier<android.view.View> free = () -> null;
    private int freeLeft, freeBottom;
    private PanelLayout.Screen screen;
    private PanelLayout.Fit fit;
    private String fitView;
    private String fitLanguage;
    private final android.text.TextPaint measure = new android.text.TextPaint();
    private final PanelLayout.Font font = new PanelLayout.Font() {
        @Override public float width(String t, float px) { measure.setTextSize(px); return measure.measureText(t); }
        @Override public int height(String t, float px, int width) {
            measure.setTextSize(px);
            return android.text.StaticLayout.Builder.obtain(t, 0, t.length(), measure, width).setUseLineSpacingFromFallbacks(true).build().getHeight();
        }
    };
    private String shown = "";
    private float[] shownFrames;
    private boolean shownStalled;

    PerfOverlay(Context c, Monitor m) {
        super(c);
        monitor = m;
        slop = 2 * android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        setTypeface(Typeface.MONOSPACE);
        setTextColor(0xffe8f0e8);
        android.graphics.drawable.GradientDrawable panel = new android.graphics.drawable.GradientDrawable();
        panel.setColor(0xe60c1116);
        panel.setCornerRadius(dp(4));
        panel.setStroke(Math.max(1, dp(1)), 0xff52616b);
        setBackground(panel);
        measure.set(getPaint());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2);
        lp.gravity = android.view.Gravity.TOP | android.view.Gravity.LEFT;
        lp.leftMargin = lp.rightMargin = lp.bottomMargin = dp(PanelLayout.MARGIN);
        lp.topMargin = dp(PanelLayout.MARGIN);
        setLayoutParams(lp);
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onSingleTapConfirmed(MotionEvent e) { if (hidden) { hidden = false; refresh(); } else choose(PanelLayout.next(view)); return true; }
            @Override public boolean onDoubleTap(MotionEvent e) { hidden = !hidden; refresh(); return true; }
            @Override public void onLongPress(MotionEvent e) { size = (size + 1) % 3; refresh(); }
        });
    }

    void command(String what) {
        switch (what) {
            case "on": hidden = false; setVisibility(VISIBLE); break;
            case "off": setVisibility(GONE); break;
            case PanelLayout.LINE: case PanelLayout.SHORT: case PanelLayout.DETAIL: view = what; hidden = false; setVisibility(VISIBLE); break;
            default: if (what.startsWith("corner ")) place(PanelLayout.corner(what.substring(7)));
        }
        refresh();
    }
    /** The player's own choices, which stay. */
    void choose(String what) { command(what); store.accept(VIEW, view); }
    void nextCorner() { moveTo(PanelLayout.nextCorner(corner)); }
    private void moveTo(int to) { place(to); store.accept(CORNER, "" + corner); refresh(); }
    /** What was stored, before the panel is first shown. */
    void restore(java.util.Properties p) { view = PanelLayout.view(p.getProperty(VIEW)); place(PanelLayout.corner(p.getProperty(CORNER))); }
    private void place(int to) {
        if (to == corner) return;
        corner = to;
        freeLeft = freeBottom = 0; // the other side has its own room
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
        lp.gravity = ((to & PanelLayout.BOTTOM) != 0 ? android.view.Gravity.BOTTOM : android.view.Gravity.TOP)
                   | ((to & PanelLayout.RIGHT) != 0 ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT);
        setLayoutParams(lp);
    }

    /** Sees each touch of the screen before the views get it. One finger that lands on the panel, and not on a control
     *  under it, may tap, double tap, hold or drag; a second finger ends that. The strip of the right edge that opens the
     *  quick settings stays theirs. */
    void watch(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            float x = e.getX(), y = e.getY();
            watching = getVisibility() == VISIBLE && x >= getLeft() && x < getRight() && y >= getTop() && y < getBottom() && !under.control(x, y)
                && x < ((android.view.View) getParent()).getWidth() - dp(QuickPanel.EDGE);
            downX = x;
            downY = y;
            letGo();
        }
        if (!watching) return;
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            if (dragging) letGo(); else endGesture(e);
            watching = false;
            return;
        }
        if (action == MotionEvent.ACTION_MOVE && !dragging && Math.hypot(e.getX() - downX, e.getY() - downY) > slop) {
            endGesture(e);
            dragging = true;
            taken.accept(e.getPointerId(0));
        }
        if (!dragging) { gestures.onTouchEvent(e); return; }
        if (action == MotionEvent.ACTION_MOVE) {
            setTranslationX(e.getX() - downX);
            setTranslationY(e.getY() - downY);
        } else if (action == MotionEvent.ACTION_UP) {
            android.view.View parent = (android.view.View) getParent();
            int to = PanelLayout.corner(getX() + getWidth() / 2f, getY() + getHeight() / 2f, parent.getWidth(), parent.getHeight());
            letGo();
            if (to != corner) moveTo(to);
        } else if (action == MotionEvent.ACTION_CANCEL) letGo();
    }
    private void letGo() { dragging = false; setTranslationX(0); setTranslationY(0); }
    private void endGesture(MotionEvent e) {
        MotionEvent end = MotionEvent.obtain(e);
        end.setAction(MotionEvent.ACTION_CANCEL);
        gestures.onTouchEvent(end);
        end.recycle();
    }
    @Override public boolean onTouchEvent(MotionEvent e) { return false; }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        ui.post(this::tick);
    }
    @Override protected void onDetachedFromWindow() {
        ui.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }
    private void tick() {
        if (getVisibility() == VISIBLE) refresh();
        if (isAttachedToWindow()) ui.postDelayed(this::tick, 250);
    }
    private String g(String k) { String v = monitor.now.get(k); return v == null ? NA : v; }

    /** Only this number is smoothed, and only upward (FrameGraph.Smooth). Drops and graph data remain raw. */
    private String fpsText() {
        long now = android.os.SystemClock.uptimeMillis();
        long elapsed = lastFpsTick == 0 ? 250 : now - lastFpsTick;
        lastFpsTick = now;
        if (monitor.paused() || monitor.stalled()) { fps.reset(); return NA; }
        try {
            float real = Float.parseFloat(g("fps"));
            if (!Float.isFinite(real) || real < 0) throw new NumberFormatException();
            return String.format(java.util.Locale.US, "%.1f", fps.next(real, elapsed));
        } catch (NumberFormatException e) { fps.reset(); return NA; }
    }

    /** Each frame's time, oldest left. The bright line is the time a frame should take; a slow frame has an orange
     *  bar, a drop (3 times the target or more) a red one up to the top. Grey: no new frames are coming. */
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (hidden || view.equals(PanelLayout.LINE)) return;
        float left = dp(28), right = getWidth() - dp(9);
        float top = getHeight() - dp((fit == null ? PanelLayout.GRAPH : fit.graph) - 9), bottom = getHeight() - dp(9);
        if (right <= left || bottom <= top) return;
        float target = FrameGraph.target(monitor.fpsLimit), scale = (bottom - top) / FrameGraph.top(target);
        graphPaint.setStyle(Paint.Style.FILL);
        graphPaint.setTextSize(dp(9));
        for (int k = 0; k <= 3; ++k) {
            float y = bottom - scale * target * k;
            graphPaint.setStrokeWidth(dp(1));
            graphPaint.setColor(k == 1 ? 0xffc0cbd3 : 0xff54626c);
            canvas.drawLine(left, y, right, y, graphPaint);
            if (k == 2) continue;
            graphPaint.setColor(0xffc0cbd3);
            canvas.drawText(String.valueOf(Math.round(target * k)), dp(8), y + dp(k == 3 ? 7 : k == 0 ? 0 : 3), graphPaint);
        }
        float[] frames = monitor.recentFrames();
        boolean stalled = monitor.stalled();
        graphPath.reset();
        boolean started = false;
        graphPaint.setStrokeWidth(dp(2));
        for (int i = 0; i < frames.length; ++i) {
            int level = FrameGraph.level(frames[i], target);
            if (level == FrameGraph.UNKNOWN) { started = false; continue; }
            float x = right - (right - left) * (frames.length - 1 - i) / (FrameGraph.FRAMES - 1);
            float y = Math.max(top, bottom - scale * frames[i]);
            if (level != FrameGraph.GOOD) {
                graphPaint.setColor(level == FrameGraph.DROP ? Indicators.RED : Indicators.ORANGE);
                canvas.drawLine(x, bottom, x, y, graphPaint);
            }
            if (!started) { graphPath.moveTo(x, y); started = true; } else graphPath.lineTo(x, y);
        }
        graphPaint.setStyle(Paint.Style.STROKE);
        graphPaint.setStrokeWidth(dp(1));
        graphPaint.setColor(stalled ? 0xff8a949c : 0xff63dfbd);
        canvas.drawPath(graphPath, graphPaint);
    }

    /** The screen as it is now: its size, the font scale and what is to stay free at the top. */
    private PanelLayout.Screen screen(android.view.View parent) {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        android.view.View keep = free.get();
        if (keep == null || keep.getVisibility() != VISIBLE) freeLeft = freeBottom = 0;
        else if (keep.getWidth() > 0) { // 0: just made, its place is known at the next look
            freeLeft = PanelLayout.steady(freeLeft, (corner & PanelLayout.RIGHT) == 0 ? keep.getLeft() : parent.getWidth() - keep.getRight(), dp(24), true);
            freeBottom = PanelLayout.steady(freeBottom, keep.getBottom(), dp(24), false);
        }
        float[] sizes = new float[3];
        for (int i = 0; i < 3; ++i) sizes[i] = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, PanelLayout.SIZES[i], m);
        return new PanelLayout.Screen(parent.getWidth(), parent.getHeight(), m.density, sizes, freeLeft, freeBottom);
    }

    private void refresh() {
        if (!(getParent() instanceof android.view.View)) return;
        android.view.View parent = (android.view.View) getParent();
        if (parent.getWidth() == 0 || parent.getHeight() == 0) return; // not laid out yet
        boolean rtl = L.direction() == LAYOUT_DIRECTION_RTL;
        setTextDirection(rtl ? TEXT_DIRECTION_RTL : TEXT_DIRECTION_LTR);
        setGravity(rtl ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT);
        float target = FrameGraph.target(monitor.fpsLimit);
        String state = monitor.paused() ? L.t("إيقاف مؤقت", "Paused") : monitor.stalled() ? L.t("لا تصل إطارات جديدة", "No new frames") : null;
        boolean line = view.equals(PanelLayout.LINE);
        java.util.List<PanelLayout.Row> rows = line ? PanelLayout.line(monitor.now::get, hidden ? NA : fpsText()) : PanelLayout.rows(view.equals(PanelLayout.DETAIL), monitor.now::get, hidden ? NA : fpsText(), monitor.dir.getName(),
            PanelLayout.caption(new FrameGraph(monitor.recentFrames(), target), target, state));
        PanelLayout.Screen now = screen(parent);
        if (fit == null || !now.equals(screen) || !view.equals(fitView) || !L.code().equals(fitLanguage)) {
            fit = line ? PanelLayout.fit(now, rows, font, PanelLayout.TOP) : PanelLayout.fit(now, rows, font);
            screen = now;
            fitView = view;
            fitLanguage = L.code();
        } else if (!hidden) PanelLayout.keep(fit, now, rows, font);
        float px = fit.size(now, size);
        if (getTextSize() != px) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px);
        if (getMaxWidth() != fit.maxWidth) setMaxWidth(fit.maxWidth);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
        if (lp.topMargin != fit.top) { lp.topMargin = fit.top; setLayoutParams(lp); }
        if (hidden) { room(dp(4)); show("perf"); return; }
        room(dp(fit.graph));
        show(PanelLayout.flow(rows, font, px, fit.textWidth(now)));
    }
    /** Room under the text (the graph's). TextView.setPadding draws again even when nothing changes. */
    private void room(int below) { if (getPaddingBottom() != below || getPaddingLeft() != dp(8)) setPadding(dp(8), dp(4), dp(8), below); }
    /** Lays out and draws again only for a new text or new frames. */
    private void show(String text) {
        float[] frames = monitor.recentFrames();
        boolean stalled = monitor.stalled();
        if (frames != shownFrames || stalled != shownStalled) invalidate();
        shownFrames = frames;
        shownStalled = stalled;
        if (text.equals(shown)) return;
        shown = text;
        setText(text);
    }
}

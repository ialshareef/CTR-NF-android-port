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
 *  It lies where it covers no touch control, no indicator and nothing of the race display, as near as possible to the place the
 *  player chose (PanelLayout.fit; the top left at first), and finds a new place when the controls, the screen or the language
 *  change. It takes no finger itself (watch): every finger goes on to the controls. Tap: one line, compact or detailed. Drag: to
 *  another place. Double tap: hide to a small "perf" tag (tap the tag to show it again). Long press: text size (3 steps).
 *  adb: --es command "overlay on|off|line|short|detail|corner 0-3|at X Y" (X, Y from 0 to 1; not stored). */
final class PerfOverlay extends TextView {
    private static final String NA = PanelLayout.NA;
    private final Monitor monitor;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private String view = PanelLayout.SHORT;
    private int corner;
    private boolean hidden;
    /** Stores a choice of the player (key, value): the view and the corner stay for the next game. */
    java.util.function.BiConsumer<String, String> store = (k, v) -> { };
    static final String VIEW = "overlay_view", CORNER = "overlay_corner", PLACE = "overlay_place";
    private float[] wish = {0, 0};
    /** The wish is a place of the player's own: then the middle of the picture is as good as any other. */
    private boolean own;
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
    /** What else the panel may not cover, as {x, y, radius} or {left, top, right, bottom} in pixels of the parent: the
     *  touch controls and the race display. */
    java.util.function.Supplier<java.util.List<float[]>> obstacles = java.util.Collections::emptyList;
    /** The middle of the picture, where the kart is: covered only by one line that has no other place, or when the player drags the panel there; or null. */
    java.util.function.Supplier<float[]> middle = () -> null;
    private int freeLeft, freeRight, freeBottom;
    private PanelLayout.Fit fit;
    private boolean placed;
    private String fitFor = "";
    private int fitGround;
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
    static final int MS_COLOR = 0xff63dfbd, FPS_COLOR = 0xff4da3ff, OLD_COLOR = 0xff8a949c;
    private static final String TAG = "tag";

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
        lp.leftMargin = lp.topMargin = dp(PanelLayout.MARGIN);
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
            default:
                if (what.startsWith("corner ")) { corner = PanelLayout.corner(what.substring(7)); want(null); }
                else if (what.startsWith("at ")) want(what.substring(3).trim().replace(' ', ','));
        }
        refresh();
    }
    /** The player's own choices, which stay. */
    void choose(String what) { command(what); store.accept(VIEW, view); }
    void nextCorner() {
        corner = PanelLayout.nextCorner(corner);
        want(null);
        store.accept(CORNER, "" + corner);
        store.accept(PLACE, "");
        refresh();
    }
    /** What was stored, before the panel is first shown. */
    void restore(java.util.Properties p) {
        view = PanelLayout.view(p.getProperty(VIEW));
        corner = PanelLayout.corner(p.getProperty(CORNER));
        want(p.getProperty(PLACE));
    }
    /** To a place as it was stored, or (null, or nothing usable) to the corner. */
    private void want(String place) {
        wish = PanelLayout.wish(place, corner);
        own = !java.util.Arrays.equals(wish, PanelLayout.wish(null, corner));
        placed = false;
    }

    /** Sees each touch of the screen before the views get it. One finger that lands on the panel, and not on a control
     *  under it, may tap, double tap, hold or drag; a second finger ends that. The strip of the right edge that opens the
     *  quick settings stays theirs. */
    void watch(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            float x = e.getX(), y = e.getY();
            watching = getVisibility() == VISIBLE && fit != null && x >= getLeft() && x < getRight() && y >= getTop() && y < getBottom() && !under.control(x, y)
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
            String to = PanelLayout.dropped(getX(), getY(), getWidth(), getHeight(), new PanelLayout.Ground(parent.getWidth(), parent.getHeight(), getResources().getDisplayMetrics().density));
            letGo();
            want(to); // the nearest place there that is free
            store.accept(PLACE, to);
            refresh();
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

    /** Two lines over the same frames and the same time, the newest at the right edge: each frame's time (its scale at the left;
     *  the bright line is the time a frame should take) and, in blue, the frames per second that time stands for (its scale at the
     *  right; the upper line is the frame limit). A slow frame has an orange bar, a drop (3 times the target or more) a red one
     *  up to the top. A break: a pause or a missing reading. Empty at the right, both lines grey: no new frames are coming. */
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (hidden || fit == null || fit.graph == PanelLayout.TOP) return;
        float left = dp(26), right = getWidth() - dp(24), bottom = getHeight() - dp(8), top = getHeight() - dp(fit.graph - 13);
        if (right <= left || bottom <= top) return;
        float target = FrameGraph.target(monitor.fpsLimit), h = bottom - top;
        boolean stalled = monitor.stalled();
        int msColor = stalled ? OLD_COLOR : MS_COLOR, fpsColor = stalled ? OLD_COLOR : FPS_COLOR;
        // The legend, each name over its own scale.
        float key = top - dp(6);
        graphPaint.setStyle(Paint.Style.FILL);
        graphPaint.setTextSize(dp(8));
        graphPaint.setStrokeWidth(dp(2));
        graphPaint.setColor(MS_COLOR);
        canvas.drawLine(dp(8), key, dp(16), key, graphPaint);
        canvas.drawText("ms", dp(18), key + dp(3), graphPaint);
        graphPaint.setColor(FPS_COLOR);
        canvas.drawLine(getWidth() - dp(16), key, getWidth() - dp(8), key, graphPaint);
        graphPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("FPS", getWidth() - dp(18), key + dp(3), graphPaint);
        graphPaint.setTextAlign(Paint.Align.LEFT);
        graphPaint.setStrokeWidth(Math.max(1, dp(.7f)));
        for (int k = 0; k <= 3; ++k) {
            float y = bottom - h * k / 3;
            graphPaint.setColor(k == 1 ? 0xffc0cbd3 : 0xff54626c);
            canvas.drawLine(left, y, right, y, graphPaint);
            if (k == 2) continue;
            graphPaint.setColor(MS_COLOR);
            canvas.drawText(String.valueOf(Math.round(target * k)), dp(8), y + dp(k == 3 ? 6 : k == 0 ? 0 : 3), graphPaint);
        }
        int limit = Math.round(1000 / target);
        graphPaint.setColor(FPS_COLOR);
        for (int v : new int[] {0, limit / 2, limit}) {
            float y = bottom - h * v / FrameGraph.fpsTop(target);
            canvas.drawText(String.valueOf(v), right + dp(3), y + dp(v == 0 ? 0 : 3), graphPaint);
            if (v == limit) for (float x = left; x < right; x += dp(6)) canvas.drawLine(x, y, Math.min(right, x + dp(2)), y, graphPaint);
        }
        FrameGraph.Plot p = FrameGraph.plot(monitor.recentFrames(), target, monitor.waitMs(), left, top, right, bottom);
        for (int i = 0; i < p.level.length; ++i) {
            if (p.level[i] != FrameGraph.SLOW && p.level[i] != FrameGraph.DROP) continue;
            graphPaint.setColor(p.level[i] == FrameGraph.DROP ? Indicators.RED : Indicators.ORANGE);
            canvas.drawRect(Math.min(p.x0[i], p.x1[i] - dp(1.5f)), p.ms[i], p.x1[i], bottom, graphPaint);
        }
        graphPaint.setStyle(Paint.Style.STROKE);
        graphPaint.setStrokeWidth(dp(1));
        draw(canvas, p, p.ms, msColor);
        draw(canvas, p, p.fps, fpsColor);
    }
    private void draw(Canvas canvas, FrameGraph.Plot p, float[] y, int color) {
        graphPath.reset();
        boolean on = false;
        for (int i = 0; i < y.length; ++i) {
            if (p.level[i] == FrameGraph.UNKNOWN) { on = false; continue; }
            if (on) graphPath.lineTo(p.x0[i], y[i]); else graphPath.moveTo(p.x0[i], y[i]);
            graphPath.lineTo(p.x1[i], y[i]);
            on = true;
        }
        graphPaint.setColor(color);
        canvas.drawPath(graphPath, graphPaint);
    }

    /** What lies on the screen now; the indicators' edges are followed only when room is lost or clearly won. */
    private PanelLayout.Ground ground(android.view.View parent, java.util.List<float[]> on) {
        PanelLayout.Ground g = new PanelLayout.Ground(parent.getWidth(), parent.getHeight(), getResources().getDisplayMetrics().density);
        for (float[] o : on) if (o.length == 3) g.circle(o[0], o[1], o[2]); else g.rect(o[0], o[1], o[2], o[3]);
        return g;
    }
    private java.util.List<float[]> taken() {
        java.util.List<float[]> on = new java.util.ArrayList<>(obstacles.get());
        android.view.View keep = free.get();
        if (keep == null || keep.getVisibility() != VISIBLE) freeLeft = freeRight = freeBottom = 0;
        else if (keep.getWidth() > 0) { // 0: just made, its place is known at the next look
            freeLeft = PanelLayout.steady(freeLeft, keep.getLeft(), dp(24), true);
            freeRight = PanelLayout.steady(freeRight, keep.getRight(), dp(24), false);
            freeBottom = PanelLayout.steady(freeBottom, keep.getBottom(), dp(24), false);
        }
        if (freeBottom > 0) on.add(new float[] {freeLeft, 0, freeRight, freeBottom});
        return on;
    }
    private static int hash(java.util.List<float[]> on) { int h = 1; for (float[] o : on) h = 31 * h + java.util.Arrays.hashCode(o); return h; }
    private java.util.List<PanelLayout.Row> rows(String of, float target, String state) {
        if (of.equals(TAG)) return java.util.Collections.singletonList(new PanelLayout.Row(PanelLayout.BAR, true, java.util.Collections.singletonList("perf")));
        if (of.equals(PanelLayout.LINE) || of.equals(PanelLayout.GRAPHS)) return PanelLayout.line(monitor.now::get, fpsShown);
        java.util.List<PanelLayout.Row> caption = PanelLayout.caption(new FrameGraph(monitor.recentFrames(), target), target, state);
        return of.equals(PanelLayout.TIMINGS) ? PanelLayout.timings(monitor.now::get, fpsShown, caption)
            : PanelLayout.rows(of.equals(PanelLayout.DETAIL), monitor.now::get, fpsShown, monitor.dir.getName(), caption);
    }
    private String fpsShown = NA;

    private void refresh() {
        if (!(getParent() instanceof android.view.View)) return;
        android.view.View parent = (android.view.View) getParent();
        if (parent.getWidth() == 0 || parent.getHeight() == 0) return; // not laid out yet
        boolean rtl = L.direction() == LAYOUT_DIRECTION_RTL;
        setTextDirection(rtl ? TEXT_DIRECTION_RTL : TEXT_DIRECTION_LTR);
        setGravity(rtl ? android.view.Gravity.RIGHT : android.view.Gravity.LEFT);
        float target = FrameGraph.target(monitor.fpsLimit), density = getResources().getDisplayMetrics().density;
        String state = monitor.paused() ? L.t("إيقاف مؤقت", "Paused") : monitor.stalled() ? L.t("لا تصل إطارات جديدة", "No new frames") : null;
        fpsShown = hidden ? NA : fpsText();
        float asked = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, PanelLayout.SIZES[size], getResources().getDisplayMetrics());
        java.util.List<float[]> on = taken();
        float[] keepMiddle = own ? null : middle.get();
        String now = (hidden ? TAG : view) + " " + L.code() + " " + asked + " " + parent.getWidth() + "x" + parent.getHeight() + " " + java.util.Arrays.toString(keepMiddle);
        int groundNow = hash(on);
        if (!placed || groundNow != fitGround || !now.equals(fitFor) || fit != null && !PanelLayout.keep(fit, density, rows(fit.view, target, null), font)) {
            fit = PanelLayout.fit(ground(parent, on), keepMiddle, hidden ? TAG : view, v -> rows(v, target, null), font, asked, wish);
            placed = true;
            fitGround = groundNow;
            fitFor = now;
        }
        setAlpha(fit == null ? 0 : 1); // no free place at all: rather nothing than a covered button
        if (fit == null) return;
        if (getTextSize() != fit.px) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, fit.px);
        if (getMaxWidth() != fit.width || getMinWidth() != fit.width) setWidth(fit.width);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) getLayoutParams();
        if (lp.topMargin != fit.top || lp.leftMargin != fit.left) { lp.topMargin = fit.top; lp.leftMargin = fit.left; setLayoutParams(lp); }
        room(dp(fit.graph));
        show(PanelLayout.flow(rows(fit.view, target, state), font, fit.px, fit.textWidth(density)));
    }
    /** Room under the text (the graph's). TextView.setPadding draws again even when nothing changes. */
    private void room(int below) { if (getPaddingBottom() != below || getPaddingLeft() != dp(8)) setPadding(dp(8), dp(4), dp(8), below); }
    /** Lays out and draws again only for a new text or new frames. */
    private void show(String text) {
        float[] frames = monitor.recentFrames();
        boolean stalled = monitor.stalled();
        if (frames != shownFrames || stalled != shownStalled || stalled && !monitor.paused()) invalidate();
        shownFrames = frames;
        shownStalled = stalled;
        if (text.equals(shown)) return;
        shown = text;
        setText(text);
    }
}

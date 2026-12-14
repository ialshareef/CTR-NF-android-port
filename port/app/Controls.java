package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.SparseArray;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;

/** The PS4 pad on the screen. Every change replaces the pad file (BB_PAD_FILE), which the loader reads. */
final class Controls extends View {
    /** x and y from the nearer side edge and the bottom (negative: right edge), in units of the screen's height. */
    private static final class Button {
        final String name, label; final float x, y, r;
        Button(String name, String label, double x, double y, double r) { this.name = name; this.label = label; this.x = (float) x; this.y = (float) y; this.r = (float) r; }
    }
    private static final Button[] BUTTONS = {
        new Button("cross", "✕", -.26, .14, .085), new Button("circle", "○", -.12, .28, .085),
        new Button("square", "□", -.40, .28, .085), new Button("triangle", "△", -.26, .42, .085),
        new Button("l2", "L2", .10, .90, .07), new Button("l1", "L1", .10, .73, .07),
        new Button("r2", "R2", -.10, .90, .07), new Button("r1", "R1", -.10, .73, .07),
        new Button("up", "▲", .70, .25, .05), new Button("down", "▼", .70, .07, .05),
        new Button("left", "◀", .60, .16, .05), new Button("right", "▶", .80, .16, .05),
        new Button("touchpad", "PAD", .98, .07, .05), new Button("options", "OPT", -.98, .07, .05),
        new Button("l3", "L3", .30, .62, .045), new Button("r3", "R3", -.85, .34, .045),
    };
    /** The sticks' places: centre as above, then the radius of full travel. */
    private static final float[][] STICKS = {{.27f, .30f, .17f}, {-.72f, .17f, .12f}};
    private static final int NONE = -1, STICK = 100;

    private final File file, next;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SparseArray<Integer> held = new SparseArray<>(); // pointer -> button, or STICK + number
    private final int[] axes = {128, 128, 128, 128};
    private String written = "";

    Controls(Context context, File file) {
        super(context);
        this.file = file;
        next = new File(file.getPath() + ".new");
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
    }

    /** Lets go of everything: no button may stay down while nobody sees the screen. */
    void release() {
        held.clear();
        axes[0] = axes[1] = axes[2] = axes[3] = 128;
        hold("");
    }

    /** For tests by adb ("pad ..."): a held state besides the touches, in the pad file's own words (button names,
     *  lx= ly= rx= ry= l2= r2= from 0 to 255, 128 centred), until the next "pad" command; "ms=N" first lets go after
     *  N ms; "pad" alone lets go. The sticks written here win over the drawn sticks. Off unless a command asks. */
    private String script = "";
    private final Runnable letGo = () -> hold("");
    void hold(String tokens) {
        removeCallbacks(letGo);
        long ms = 0;
        tokens = tokens.trim();
        if (tokens.startsWith("ms=")) {
            int space = tokens.indexOf(' ');
            ms = Long.parseLong(space < 0 ? tokens.substring(3) : tokens.substring(3, space));
            tokens = space < 0 ? "" : tokens.substring(space + 1).trim();
        }
        script = tokens;
        publish();
        if (ms > 0 && !tokens.isEmpty()) postDelayed(letGo, ms);
    }

    private float px(float x) { return x < 0 ? getWidth() + x * getHeight() : x * getHeight(); }
    private float py(float y) { return (1 - y) * getHeight(); }

    private int find(float x, float y) {
        for (int i = 0; i < STICKS.length; ++i)
            if (Math.hypot(x - px(STICKS[i][0]), y - py(STICKS[i][1])) < STICKS[i][2] * 1.15 * getHeight()) return STICK + i;
        int best = NONE;
        double nearest = 1.25; // a little beyond the drawn edge still counts
        for (int i = 0; i < BUTTONS.length; ++i) {
            double d = Math.hypot(x - px(BUTTONS[i].x), y - py(BUTTONS[i].y)) / (BUTTONS[i].r * getHeight());
            if (d < nearest) { nearest = d; best = i; }
        }
        return best;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked(), index = e.getActionIndex(), id = e.getPointerId(index);
        switch (action) {
            case MotionEvent.ACTION_DOWN: case MotionEvent.ACTION_POINTER_DOWN:
                requestUnbufferedDispatch(e); // not once per display refresh: as the screen reports them
                held.put(id, find(e.getX(index), e.getY(index)));
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP: {
                Integer was = held.get(id);
                if (was != null && was >= STICK) axes[(was - STICK) * 2] = axes[(was - STICK) * 2 + 1] = 128;
                held.remove(id);
                break;
            }
            case MotionEvent.ACTION_CANCEL: release(); return true;
        }
        for (int p = 0; p < e.getPointerCount(); ++p) {
            Integer what = held.get(e.getPointerId(p));
            if (what == null) continue;
            float x = e.getX(p), y = e.getY(p);
            if (what < STICK) { // a finger may slide from button to button, but not into a stick
                int now = find(x, y);
                held.put(e.getPointerId(p), now >= STICK ? what : now);
                continue;
            }
            float[] s = STICKS[what - STICK];
            double dx = (x - px(s[0])) / (s[2] * getHeight()), dy = (y - py(s[1])) / (s[2] * getHeight()), far = Math.max(1, Math.hypot(dx, dy));
            axes[(what - STICK) * 2] = axis(dx / far);
            axes[(what - STICK) * 2 + 1] = axis(dy / far);
        }
        publish();
        return true;
    }
    private static int axis(double v) { return Math.abs(v) < .08 ? 128 : (int) Math.max(0, Math.min(255, Math.round(127.5 + v * 127.5))); }

    /** For tests: one finger after the other on the named buttons, half a second together (or "ms=N" first: N ms), then off again. */
    void press(String... names) {
        long hold = 500;
        if (names.length > 1 && names[0].startsWith("ms=")) {
            hold = Long.parseLong(names[0].substring(3));
            names = java.util.Arrays.copyOfRange(names, 1, names.length);
        }
        final String[] pressed = names;
        MotionEvent.PointerProperties[] who = new MotionEvent.PointerProperties[names.length];
        MotionEvent.PointerCoords[] where = new MotionEvent.PointerCoords[names.length];
        for (int i = 0; i < names.length; ++i) {
            who[i] = new MotionEvent.PointerProperties();
            who[i].id = i;
            where[i] = new MotionEvent.PointerCoords();
            for (Button b : BUTTONS) if (b.name.equals(names[i])) { where[i].x = px(b.x); where[i].y = py(b.y); }
            touch(i == 0 ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_POINTER_DOWN | i << MotionEvent.ACTION_POINTER_INDEX_SHIFT, i + 1, who, where);
        }
        postDelayed(() -> {
            for (int i = pressed.length - 1; i >= 0; --i)
                touch(i == 0 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_POINTER_UP | i << MotionEvent.ACTION_POINTER_INDEX_SHIFT, i + 1, who, where);
        }, hold);
    }
    private void touch(int action, int count, MotionEvent.PointerProperties[] who, MotionEvent.PointerCoords[] where) {
        long now = android.os.SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, count, who, where, 0, 0, 1, 1, 0, 0, android.view.InputDevice.SOURCE_TOUCHSCREEN, 0);
        dispatchTouchEvent(e);
        e.recycle();
    }

    private boolean down(int button) {
        for (int i = 0; i < held.size(); ++i) if (held.valueAt(i) == button) return true;
        return false;
    }

    private void publish() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < BUTTONS.length; ++i) if (down(i)) text.append(BUTTONS[i].name).append(' ');
        text.append("lx=").append(axes[0]).append(" ly=").append(axes[1]).append(" rx=").append(axes[2]).append(" ry=").append(axes[3]);
        if (!script.isEmpty()) text.append(' ').append(script); // later words win in the loader
        text.append('\n');
        put(text.toString());
        invalidate();
    }

    /** A whole new file in the old one's place: the loader never reads half of a change. */
    synchronized void put(String text) {
        if (text.equals(written)) return;
        try (FileOutputStream out = new FileOutputStream(next)) {
            out.write(text.getBytes("US-ASCII"));
        } catch (java.io.IOException e) { return; }
        if (next.renameTo(file)) written = text;
    }

    @Override protected void onDraw(Canvas canvas) {
        float h = getHeight();
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < BUTTONS.length; ++i) {
            Button b = BUTTONS[i];
            circle(canvas, px(b.x), py(b.y), b.r * h, down(i));
            paint.setColor(0xe0ffffff);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextSize(b.r * h * (b.label.length() > 1 ? .7f : 1));
            canvas.drawText(b.label, px(b.x), py(b.y) - (paint.ascent() + paint.descent()) / 2, paint);
        }
        for (int i = 0; i < STICKS.length; ++i) {
            float x = px(STICKS[i][0]), y = py(STICKS[i][1]), r = STICKS[i][2] * h;
            circle(canvas, x, y, r, false);
            circle(canvas, x + (axes[i * 2] - 128) / 128f * r, y + (axes[i * 2 + 1] - 128) / 128f * r, r * .42f, axes[i * 2] != 128 || axes[i * 2 + 1] != 128);
        }
    }
    private void circle(Canvas canvas, float x, float y, float r, boolean on) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(on ? 0x90ffffff : 0x28ffffff);
        canvas.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2, getHeight() / 400f));
        paint.setColor(0x80ffffff);
        canvas.drawCircle(x, y, r, paint);
    }
}

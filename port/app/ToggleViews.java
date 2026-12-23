package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** The two pictures on the editor's Button Toggle card: a working example of the button, and what each mode does. */
final class ToggleViews {
    private ToggleViews() { }
    private static final int AMBER = 0xffffb020;
    private static String label(int i) { return Controls.CONTROLS[i].label; }

    /** The button and its ⇄ switch, to be tried with a finger: the game's own logic (ButtonToggle) and drawing
     *  (Controls.twoWay) on a copy of the settings, so what happens here happens in the race. Nothing is sent. */
    static final class Example extends View {
        final ButtonToggle toggle;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Runnable onChange;
        private int onSwitch = -1, onButton = -1; // the finger on each
        Example(Context c, ButtonToggle settings, Runnable onChange) {
            super(c);
            toggle = settings.copy();
            this.onChange = onChange;
            setLayoutDirection(LAYOUT_DIRECTION_LTR);
        }
        private float r() { return Math.min(getHeight() * .42f, getWidth() * .16f); }
        private float buttonX() { return getWidth() * .3f; }
        private float switchX() { return getWidth() * .7f; }
        private boolean on(float cx, float x, float y) { return Math.hypot(x - cx, y - getHeight() / 2f) < r() * 1.25f; }

        @Override public boolean onTouchEvent(MotionEvent e) {
            int i = e.getActionIndex(), id = e.getPointerId(i);
            float x = e.getX(i), y = e.getY(i);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: case MotionEvent.ACTION_POINTER_DOWN:
                    if (onSwitch < 0 && on(switchX(), x, y)) { onSwitch = id; toggle.switchDown(); }
                    else if (onButton < 0 && on(buttonX(), x, y)) { onButton = id; toggle.press(id); }
                    else if (onSwitch < 0 && onButton < 0) return false; // beside both: the page may scroll
                    getParent().requestDisallowInterceptTouchEvent(true);
                    break;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_POINTER_UP:
                    if (id == onSwitch) { onSwitch = -1; toggle.switchUp(on(switchX(), x, y)); }
                    if (id == onButton) { onButton = -1; toggle.lift(id); }
                    break;
                case MotionEvent.ACTION_CANCEL: onSwitch = onButton = -1; toggle.reset(); break;
                default: return true;
            }
            invalidate();
            onChange.run();
            return true;
        }
        @Override protected void onDraw(Canvas canvas) {
            boolean second = toggle.secondaryNow();
            float y = getHeight() / 2f, line = Math.max(2, getHeight() / 60f);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(line);
            paint.setColor(0x60ffb020);
            canvas.drawLine(buttonX() + r(), y, switchX() - r(), y, paint);
            Controls.twoWay(canvas, paint, buttonX(), y, r(), label(second ? toggle.secondary : toggle.primary), label(second ? toggle.primary : toggle.secondary), onButton >= 0, second, 1, 0, line);
            Controls.twoWay(canvas, paint, switchX(), y, r() * .8f, "⇄", "", onSwitch >= 0, second, 1, 0, line);
        }
    }

    /** One mode in a picture, read in the language's direction: above, what the button sends (first, second, first);
     *  below, what the finger does on ⇄ (two taps, or one long hold). */
    static final class Strip extends View {
        private final ButtonToggle toggle;
        private final boolean hold;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Strip(Context c, ButtonToggle settings, String mode) { super(c); toggle = settings; hold = ButtonToggle.HOLD.equals(mode); }
        private float x(float at) { return (L.ar() ? 1 - at : at) * getWidth(); }

        @Override protected void onDraw(Canvas canvas) {
            float h = getHeight(), lane = h * .56f, gap = getWidth() * .008f, y = h * .82f, dot = h * .09f;
            float[] cut = {0, .33f, .67f, 1};
            paint.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < 3; ++i) {
                boolean second = toggle.startSecondary != (i == 1);
                float a = Math.min(x(cut[i]), x(cut[i + 1])) + gap, b = Math.max(x(cut[i]), x(cut[i + 1])) - gap;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(second ? AMBER : 0xff8c96a8);
                canvas.drawRoundRect(a, 0, b, lane, lane * .3f, lane * .3f, paint);
                paint.setColor(0xff101418);
                paint.setTextSize(lane * .62f);
                canvas.drawText(label(second ? toggle.secondary : toggle.primary), (a + b) / 2, lane / 2 - (paint.ascent() + paint.descent()) / 2, paint);
            }
            paint.setColor(0xffffffff);
            if (hold) canvas.drawRoundRect(Math.min(x(cut[1]), x(cut[2])), y - dot, Math.max(x(cut[1]), x(cut[2])), y + dot, dot, dot, paint);
            else for (int i = 1; i < 3; ++i) canvas.drawCircle(x(cut[i]), y, dot * 1.4f, paint);
            paint.setTextSize(h * .3f);
            paint.setColor(0xffaab2be);
            canvas.drawText("⇄", x(.06f), y - (paint.ascent() + paint.descent()) / 2, paint);
        }
    }
}

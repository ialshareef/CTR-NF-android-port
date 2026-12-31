package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Behind the menus over the running game (the quick settings, the pause menu): the start screen's own picture under a navy shade, coming
 *  slowly nearer, with small lights rising over it and a golden edge. The picture is read in the background, at half its size, and let go
 *  when the menu closes. It stands still when the phone's animations are off or it saves power. */
final class PanelBack extends View {
    private static final int EVERY_MS = 40;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), picture = new Paint(Paint.FILTER_BITMAP_FLAG), shade = new Paint(), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private final boolean moves, side;
    private final float dp;
    private volatile Bitmap back;

    /** side: a panel along the right edge of the screen, whose own left edge is golden; otherwise the whole of a dialog. */
    PanelBack(Context c, boolean side) {
        super(c);
        this.side = side;
        dp = getResources().getDisplayMetrics().density;
        android.os.PowerManager p = c.getSystemService(android.os.PowerManager.class);
        moves = android.animation.ValueAnimator.areAnimatorsEnabled() && (p == null || !p.isPowerSaveMode());
        edge.setStyle(Paint.Style.STROKE);
        edge.setColor(Look.EDGE);
        edge.setStrokeWidth(2 * dp);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Context app = getContext().getApplicationContext();
        Thread t = new Thread(() -> {
            try {
                Bitmap all = MenuPicture.load(app);
                if (all == null) return;
                Bitmap half = Bitmap.createScaledBitmap(all, Math.max(1, all.getWidth() / 2), Math.max(1, all.getHeight() / 2), true);
                if (half != all) all.recycle();
                back = half;
                postInvalidate();
            } catch (RuntimeException | OutOfMemoryError e) { /* the navy shade alone */ }
        }, "menu picture");
        t.setPriority(Thread.MIN_PRIORITY); // the game goes on under the quick settings
        t.start();
    }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); back = null; }
    /** It takes the size of what stands on it and asks for none. */
    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getMode(w) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(w) : 0, MeasureSpec.getMode(h) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(h) : 0);
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        shade.setShader(new LinearGradient(0, 0, 0, h, 0xa8142a5c, 0xd6081230, Shader.TileMode.CLAMP)); // the texts stay readable over the brightest part
    }
    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        double s = moves ? android.os.SystemClock.uptimeMillis() / 1000.0 : 0;
        Bitmap b = back;
        c.drawColor(Look.NIGHT);
        if (b != null) {
            float[] p = MenuPicture.part(b.getWidth(), b.getHeight(), w, h, 0, w, .5f + (float) Math.sin(s * .25) * .03f, 1.05f + .03f * (float) Math.sin(s * .4));
            matrix.setRectToRect(new RectF(p[0], p[1], p[2], p[3]), new RectF(0, 0, w, h), Matrix.ScaleToFit.FILL);
            c.drawBitmap(b, matrix, picture);
        }
        c.drawRect(0, 0, w, h, shade);
        if (moves) for (int i = 0; i < 14; ++i) {
            double way = (s * (.05 + .013 * (i % 5)) + i * .381) % 1;
            float x = w * (float) ((i * .618) % 1) + (float) Math.sin(s * 1.3 + i * 2.1) * w * .02f, y = h * (float) (1 - way), r = (1.1f + .6f * (i % 3)) * dp;
            int light = (int) (150 * Math.sin(Math.PI * way) * (.65 + .35 * Math.sin(s * 3 + i)));
            paint.setColor(light / 4 << 24 | 0xffe9a0);
            c.drawCircle(x, y, r * 2.6f, paint);
            paint.setColor(light << 24 | 0xfff6d0);
            c.drawCircle(x, y, r, paint);
        }
        if (side) c.drawLine(dp, 0, dp, h, edge);
        else c.drawRoundRect(dp, dp, w - dp, h - dp, 15 * dp, 15 * dp, edge);
        if (moves && isShown()) postInvalidateDelayed(EVERY_MS);
    }
}

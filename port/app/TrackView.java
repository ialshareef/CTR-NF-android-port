package dev.ctrnf.testapp;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Behind the start screen: a race track at sunset, drawn here (no picture of the game). On the main menu the kerbs and
 *  the middle line run towards the player; on the other pages it stands still and darker. It moves only while it is on
 *  screen, about 30 times a second, and not at all when the phone's animations or full power are off. */
final class TrackView extends View {
    static final int SLICES = 26;
    private static Bitmap kept;      // the still part, at half size; made again when the size changes
    private static int keptW, keptH;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), still = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final float[] corners = new float[(SLICES + 1) * 3 * 12]; // three stripes a slice, two triangles each, drawn in one call
    private final int[] colors = new int[corners.length]; // as long as Android asks for; one a corner is used
    private int used;
    private final boolean moves;
    private final int shade;

    TrackView(Context c, boolean menu) {
        super(c);
        shade = menu ? 0 : 0x8c050c24;
        boolean on = android.animation.ValueAnimator.areAnimatorsEnabled();
        android.os.PowerManager p = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
        moves = menu && on && (p == null || !p.isPowerSaveMode());
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
    }
    /** The still picture is not kept while the game runs. */
    static void forget() { kept = null; keptW = keptH = 0; }

    /** The road, for t from 0 (at the horizon) to 1 (at the bottom edge): height on the screen, middle and half width. */
    static float y(float t, float h) { return h * (.44f + .56f * t); }
    static float middle(float t, float w) { float far = 1 - t; return w * (.5f + .20f * far * far - .06f * far); }
    static float half(float t, float w, float h) { return Math.max(w * .014f, (.014f * w) + t * Math.max(w * .55f, h * .34f)); }
    /** How far down the screen a line across the road is: near lines are far apart, as the eye sees them. n counts from the player, phase 0..1 is how far it has come. */
    static float depth(float n, float phase) { return 1 / (1 + Math.max(0, n - phase) * .42f); }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int s = 0; s <= 24; s += 8) out |= Math.round((a >>> s & 255) * (1 - t) + (b >>> s & 255) * t) << s;
        return out;
    }
    private static Paint paint(int color) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(color); return p; }
    private static Paint shader(Shader s) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setShader(s); return p; }

    private static Bitmap picture(int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float hz = y(0, h), sun = middle(0, w), m = Math.min(w, h);
        c.drawRect(0, 0, w, hz + 1, shader(new LinearGradient(0, 0, 0, hz, new int[] {0xff0a1a6e, 0xff1f49c4, 0xff7a5bc0, 0xffff8a34, 0xffffd257}, new float[] {0, .38f, .62f, .86f, 1}, Shader.TileMode.CLAMP)));
        c.drawCircle(sun, hz, m * .62f, shader(new RadialGradient(sun, hz, m * .62f, new int[] {0xccfff2b0, 0x66ffb347, 0x00ff8a34}, null, Shader.TileMode.CLAMP)));
        c.drawCircle(sun, hz - m * .07f, m * .11f, paint(0xfffff3c4));
        // clouds, far hills, near hills
        Paint cloud = paint(0x38ffffff);
        for (int i = 0; i < 9; ++i) {
            float x = w * ((i * .37f + .05f) % 1f), y = hz * (.18f + .5f * ((i * .53f) % 1f)), r = m * (.03f + .02f * (i % 3));
            Path one = new Path(); // in one piece: overlapping parts would show
            for (int k = -2; k <= 2; ++k) one.op(oval(x + k * r * 1.2f - r * 1.3f, y - r * (.55f - .12f * Math.abs(k)), x + k * r * 1.2f + r * 1.3f, y + r * .4f), Path.Op.UNION);
            c.drawPath(one, cloud);
        }
        hills(c, w, hz, m * .15f, 0xff5a3f96, 1.7f);
        hills(c, w, hz, m * .08f, 0xff2c2a72, 4.1f);
        // the ground on both sides, then the road
        c.drawRect(0, hz, w, h, shader(new LinearGradient(0, hz, 0, h, new int[] {0xffffa53c, 0xffd9651c, 0xff7a2f16}, null, Shader.TileMode.CLAMP)));
        Path road = new Path();
        for (int i = 0; i <= 40; ++i) { float t = i / 40f; if (i == 0) road.moveTo(middle(t, w) - half(t, w, h), y(t, h)); else road.lineTo(middle(t, w) - half(t, w, h), y(t, h)); }
        for (int i = 40; i >= 0; --i) { float t = i / 40f; road.lineTo(middle(t, w) + half(t, w, h), y(t, h)); }
        road.close();
        c.drawPath(road, shader(new LinearGradient(0, hz, 0, h, 0xff6d6a92, 0xff23274c, Shader.TileMode.CLAMP)));
        gate(c, w, h, m);
        for (int i = 0; i < 4; ++i) {
            boolean left = i % 2 == 0;
            float t = i < 2 ? .16f : .05f, x = middle(t, w) + (left ? -1 : 1) * (half(t, w, h) + m * (i < 2 ? .20f : .11f));
            palm(c, x, y(t, h), m * (i < 2 ? .36f : .19f), left);
        }
        // darker towards the edges and the bottom, where the texts are
        float r = (float) Math.hypot(w, h) * .62f;
        c.drawRect(0, 0, w, h, shader(new RadialGradient(w * .5f, h * .42f, r, new int[] {0, 0, 0xb0040a22}, new float[] {0, .5f, 1}, Shader.TileMode.CLAMP)));
        c.drawRect(0, 0, w, h, shader(new LinearGradient(0, 0, 0, h, new int[] {0x80061030, 0, 0x22061030, 0xa0061030}, new float[] {0, .22f, .6f, 1}, Shader.TileMode.CLAMP)));
        return b;
    }
    private static Path oval(float l, float t, float r, float b) { Path p = new Path(); p.addOval(l, t, r, b, Path.Direction.CW); return p; }
    private static void hills(Canvas c, int w, float hz, float high, int color, float seed) {
        Path p = new Path();
        p.moveTo(0, hz + 1);
        for (int i = 0; i <= 60; ++i) {
            double x = i / 60.0 * 9 + seed;
            p.lineTo(w * i / 60f, hz - high * (float) (.45 + .3 * Math.sin(x) + .25 * Math.sin(x * 2.3 + seed)));
        }
        p.lineTo(w, hz + 1);
        p.close();
        c.drawPath(p, paint(color));
    }
    /** A checkered banner over the road. */
    private static void gate(Canvas c, int w, int h, float m) {
        float t = .11f, half = half(t, w, h) * 1.22f, x = middle(t, w), foot = y(t, h), top = foot - m * .30f, post = m * .014f, high = m * .055f;
        Paint p = paint(0xff1b2458);
        c.drawRect(x - half - post, top, x - half + post, foot, p);
        c.drawRect(x + half - post, top, x + half + post, foot, p);
        int n = Math.max(10, Math.round(half * 2 / (high / 2)));
        float cell = half * 2 / n;
        Paint a = paint(0xfffdfdfd), b = paint(0xff12172f);
        for (int i = 0; i < n; ++i) for (int k = 0; k < 2; ++k) c.drawRect(x - half + i * cell, top + k * high / 2, x - half + (i + 1) * cell + .5f, top + (k + 1) * high / 2, (i + k) % 2 == 0 ? a : b);
        Paint edge = paint(Look.GOLD);
        c.drawRect(x - half - post, top - post, x + half + post, top, edge);
        c.drawRect(x - half - post, top + high, x + half + post, top + high + post, edge);
    }
    private static void palm(Canvas c, float x, float foot, float high, boolean left) {
        Paint p = paint(0xff1c1746);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        float lean = (left ? 1 : -1) * high * .16f, tx = x + lean, ty = foot - high;
        Path trunk = new Path();
        trunk.moveTo(x, foot);
        trunk.quadTo(x, foot - high * .6f, tx, ty);
        p.setStrokeWidth(high * .055f);
        c.drawPath(trunk, p);
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 7; ++i) {
            double a = Math.toRadians(-200 + i * 220 / 6.0);
            float ex = tx + (float) Math.cos(a) * high * .42f, ey = ty + (float) Math.sin(a) * high * .22f + high * .15f;
            Path leaf = new Path();
            leaf.moveTo(tx, ty);
            leaf.quadTo((tx + ex) / 2, Math.min(ty, ey) - high * .17f, ex, ey);
            leaf.quadTo((tx + ex) / 2, Math.min(ty, ey) - high * .04f, tx, ty);
            c.drawPath(leaf, p);
        }
    }

    @Override protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (kept == null || keptW != w || keptH != h) {
            kept = picture(Math.max(1, w / 2), Math.max(1, h / 2));
            keptW = w; keptH = h;
        }
        c.drawBitmap(kept, null, new android.graphics.Rect(0, 0, w, h), still);
        float phase = moves ? android.os.SystemClock.uptimeMillis() % 1400 / 700f : 0; // two lines: one red, one white
        used = 0;
        for (int i = SLICES; i >= 0; --i) {
            float near = depth(i, phase % 1), far = depth(i + 1, phase % 1), a = (near - depth(SLICES, 0)) / (1 - depth(SLICES, 0));
            if (near <= far || a <= 0) continue;
            boolean odd = (i + (int) phase) % 2 == 0;
            float tn = Math.min(1, a), tf = Math.max(0, (far - depth(SLICES, 0)) / (1 - depth(SLICES, 0)));
            int dim = mix(0xffffffff, 0xff5a5f8a, tn * .75f);
            for (int side = -1; side <= 1; side += 2) band(w, h, tn, tf, side, 1, 1.13f, odd ? mix(0xffe8392b, 0xff5e1626, tn * .75f) : dim);
            if (odd) { band(w, h, tn, tf, 1, -.022f, .022f, mix(0xffffd257, 0xff8a6a30, tn * .7f)); }
        }
        c.drawVertices(Canvas.VertexMode.TRIANGLES, used, corners, 0, null, 0, colors, 0, null, 0, 0, paint);
        if (shade != 0) c.drawColor(shade);
        if (moves && isShown() && hasWindowFocus()) postInvalidateDelayed(33);
    }
    /** One piece of a stripe along the road, between two depths; from and to in half road widths from its middle. */
    private void band(int w, int h, float tn, float tf, int side, float from, float to, int color) {
        float mn = middle(tn, w), mf = middle(tf, w), hn = half(tn, w, h) * side, hf = half(tf, w, h) * side;
        float yn = y(tn, h), yf = y(tf, h), a = mf + hf * from, b = mf + hf * to, c = mn + hn * to, d = mn + hn * from;
        for (float v : new float[] {a, yf, b, yf, c, yn, a, yf, c, yn, d, yn}) { corners[used] = v; if (used % 2 == 0) colors[used / 2] = color; ++used; }
    }
    @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has && moves) invalidate(); }
}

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

/** Behind the start screen: a picture, or, where there is none, a race track at sunset drawn here (no picture of the game). On the main menu the kerbs and
 *  the middle line run towards the player; on the other pages it stands still and darker. On the main menu it fills one part of the
 *  screen, where the racers (RaceCast) take turns, and a leaning blue panel under the buttons the other. It moves only while it is on
 *  screen, about 30 times a second, and not at all when the phone's animations or full power are off. */
final class TrackView extends View {
    static final int SLICES = 26;
    private static Bitmap kept;      // the still part, at half size; made again when the size changes
    private static int keptW, keptH;
    private static boolean keptMenu;
    private static Bitmap own;               // the player's own picture, if one was chosen
    private static Bitmap page;              // the bundled picture behind the other pages, if there is one
    private static Bitmap side, wheel;       // the blue panel, a wheel, the racers and the lanterns
    private static final Bitmap[] racers = new Bitmap[RaceCast.DRIVERS], lanterns = new Bitmap[RaceCast.LANTERNS];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), still = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final float[] corners = new float[(SLICES + 1) * 3 * 12]; // three stripes a slice, two triangles each, drawn in one call
    private final int[] colors = new int[corners.length]; // as long as Android asks for; one a corner is used
    private int used;
    private final boolean moves, menu, mirrored;
    private final int shade;
    private final float at;

    TrackView(Context c, boolean menu, boolean mirrored) {
        super(c);
        this.menu = menu;
        this.mirrored = menu && mirrored; // the buttons stand on the other side in Arabic
        at = menu ? MenuPicture.at(Mods.load(Launcher.appState(c)).getProperty(MenuPicture.AT)) / 100f : .5f;
        shade = menu ? 0 : 0x8c050c24;
        boolean on = android.animation.ValueAnimator.areAnimatorsEnabled();
        android.os.PowerManager p = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
        moves = menu && on && (p == null || !p.isPowerSaveMode());
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
    }
    /** The still picture is not kept while the game runs. */
    static void forget() {
        kept = side = wheel = own = page = null;
        keptW = keptH = 0;
        java.util.Arrays.fill(racers, null);
        java.util.Arrays.fill(lanterns, null);
    }
    /** The part of the main menu's screen the track has: beside the buttons, or above them on an upright screen. */
    static float sceneW(float w, float h) { return w > h ? w * .58f : w; }
    static float sceneH(float w, float h) { return w > h ? h : h * .46f; }
    /** Where the blue panel's leaning edge is: across the screen at its top and bottom, or down it at its left and right. */
    static float[] edge(float w, float h) { return w > h ? new float[] {w * .485f, w * .535f} : new float[] {h * .385f, h * .345f}; }

    /** The blue panel under the buttons, with a tyre's tread running down it. */
    private static Bitmap panel(int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float[] e = edge(w, h);
        float m = Math.min(w, h), wide = m * .035f;
        boolean flat = w > h;
        for (int i = 0; i < 2; ++i) { // a lighter strip along the edge, then the panel
            float in = i == 0 ? 0 : wide;
            Path p = new Path();
            if (flat) { p.moveTo(e[0] + in, 0); p.lineTo(w, 0); p.lineTo(w, h); p.lineTo(e[1] + in, h); }
            else { p.moveTo(0, e[0] + in); p.lineTo(w, e[1] + in); p.lineTo(w, h); p.lineTo(0, h); }
            p.close();
            c.drawPath(p, i == 0 ? paint(0x994fb4ff) : shader(new LinearGradient(0, flat ? 0 : e[1], 0, h, new int[] {0xf51560c4, 0xf52f8ae6, 0xf569b8fa}, null, Shader.TileMode.CLAMP)));
            if (i == 1) c.clipPath(p);
        }
        Paint tread = paint(0x1cffffff);
        tread.setStyle(Paint.Style.STROKE);
        tread.setStrokeWidth(m * .022f);
        float step = m * .085f;
        for (int k = 0; k < 3; ++k) for (float y = -step; y < h + step; y += step) {
            float x = (flat ? w * .64f : w * .2f) + k * (flat ? w * .15f : w * .3f) + y * .09f, a = m * .05f;
            Path v = new Path();
            v.moveTo(x - a, y); v.lineTo(x, y + a * .7f); v.lineTo(x + a, y);
            c.drawPath(v, tread);
        }
        return b;
    }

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
        int fullW = w, fullH = h;
        if (menu) { w = Math.round(sceneW(fullW, fullH)); h = Math.round(sceneH(fullW, fullH)); }
        if (kept == null || keptW != fullW || keptH != fullH || keptMenu != menu) {
            forget();
            if (menu) { own = MenuPicture.load(getContext()); bundled = !MenuPicture.hasCustom(getContext()); }
            else page = pagePicture(getContext());
            kept = own != null ? own : page != null ? page : picture(Math.max(1, w / 2), Math.max(1, h / 2));
            keptW = fullW; keptH = fullH; keptMenu = menu;
            if (menu) side = panel(Math.max(1, fullW / 2), Math.max(1, fullH / 2));
        }
        if (own != null) {
            own(c, fullW, fullH);
            int all = c.save();
            if (mirrored) c.scale(-1, 1, fullW / 2f, 0);
            c.drawBitmap(side, null, new android.graphics.Rect(0, 0, fullW, fullH), still);
            c.restoreToCount(all);
            again();
            return;
        }
        if (page != null) { // still, and under a darker shade: it is brighter than the drawn track, and the text stands on it
            float[] p = MenuPicture.part(page.getWidth(), page.getHeight(), w, h, 0, w, .5f, 1);
            c.save();
            c.scale(w / (p[2] - p[0]), h / (p[3] - p[1]));
            c.drawBitmap(page, -p[0], -p[1], still);
            c.restore();
            c.drawColor(0xa6050c24);
            return;
        }
        int whole = c.save();
        if (mirrored) c.scale(-1, 1, fullW / 2f, 0);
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
        if (menu) {
            cast(c, w, h, fullW > fullH);
            c.drawBitmap(side, null, new android.graphics.Rect(0, 0, fullW, fullH), still);
        }
        c.restoreToCount(whole);
        if (shade != 0) c.drawColor(shade);
        again();
    }
    private static Bitmap pagePicture(Context c) {
        int id = c.getResources().getIdentifier("page_default_bg", "drawable", c.getPackageName());
        if (id == 0) return null;
        android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
        o.inScaled = false;
        return android.graphics.BitmapFactory.decodeResource(c.getResources(), id, o);
    }
    private void again() { if (moves && isShown() && hasWindowFocus()) postInvalidateDelayed(33); }
    /** The bundled picture: what should be seen of it stands between ART_L and ART_R of its width, and its top SKY rows (of ROWS) are only sky and leaves. */
    private static final float ART_L = .158f, ART_R = .9435f;
    private static final int ROWS = 96, SKY = 8;
    private static boolean bundled; // whether own is the bundled one

    /** Where the bundled picture goes in w x h: its scale, its left edge, its top edge and the sky added above it. It is made smaller than what fills the
     *  height when its sides would be cut off, by a quarter at most; beside the buttons (flat) its right side is the one that is kept. */
    static float[] place(float pw, float ph, float w, float h, boolean flat, float zoom, float sway) {
        float least = Math.max(w / pw, h * .76f / ph), k = Math.min(Math.max(w / pw, h / ph), Math.max(least, w / (pw * (ART_R - ART_L)))) * zoom;
        float x = (flat ? w - pw * ART_R * k : w / 2 - pw * (ART_L + ART_R) / 2 * k) + sway * pw * k, over = h - ph * k;
        return new float[] {k, Math.max(w - pw * k, Math.min(0, x)), over > 0 ? over : over / 2, Math.max(0, over)};
    }
    /** How far down row i of the bundled picture is: the sky rows are drawn out, more the higher they are, to fill what is above the picture. */
    static float row(int i, float ph, float[] at) {
        float up = Math.max(0, 1 - i / (float) SKY);
        return at[2] + ph * at[0] * i / ROWS - at[3] * up * up;
    }
    /** The player's own picture, or the bundled one: it comes slowly nearer and goes back, with small lights rising over it. It is never mirrored. */
    private void own(Canvas c, int fullW, int fullH) {
        boolean flat = fullW > fullH;
        float[] e = edge(fullW, fullH);
        float strip = Math.min(fullW, fullH) * .045f; // what shows through the panel's lighter edge
        int w = flat ? Math.round(e[1] + strip) : fullW, h = flat ? fullH - Math.round(48 * getResources().getDisplayMetrics().density) : Math.round(e[0] + strip); // down to the state bar, or to the panel
        c.drawColor(Look.NIGHT);
        double beat = moves ? android.os.SystemClock.uptimeMillis() / 1000.0 : 0;
        float x0 = mirrored ? fullW - w : 0;
        c.save();
        c.clipRect(x0, 0, x0 + w, h);
        if (bundled && (mirrored || !flat)) {
            float[] to = place(own.getWidth(), own.getHeight(), w, h, flat, 1.01f + .01f * (float) Math.sin(beat * .5), (float) Math.sin(beat * .35) * .003f);
            float[] mesh = new float[(ROWS + 1) * 4];
            for (int i = 0; i <= ROWS; ++i) {
                mesh[i * 4] = x0 + to[1];
                mesh[i * 4 + 2] = x0 + to[1] + own.getWidth() * to[0];
                mesh[i * 4 + 1] = mesh[i * 4 + 3] = row(i, own.getHeight(), to);
            }
            c.drawBitmapMesh(own, 1, ROWS, mesh, 0, null, 0, still);
        } else {
            float[] p = MenuPicture.part(own.getWidth(), own.getHeight(), w, h, mirrored && flat ? w - e[0] : 0, flat && !mirrored ? e[0] : w, (bundled ? .5f : at) + (float) Math.sin(beat * .35) * .006f, 1.02f + .02f * (float) Math.sin(beat * .5));
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setRectToRect(new android.graphics.RectF(p[0], p[1], p[2], p[3]), new android.graphics.RectF(x0, 0, x0 + w, h), android.graphics.Matrix.ScaleToFit.FILL);
            c.drawBitmap(own, m, still);
        }
        if (moves) for (int i = 0; i < 16; ++i) {
            double way = (beat * (.05 + .013 * (i % 5)) + i * .381) % 1, sway = Math.sin(beat * 1.3 + i * 2.1);
            float x = x0 + w * (float) ((i * .618) % 1) + (float) sway * w * .015f, y = h * (float) (1 - way), r = Math.min(w, h) * (.003f + .0016f * (i % 3));
            int light = (int) (150 * Math.sin(Math.PI * way) * (.65 + .35 * Math.sin(beat * 3 + i)));
            paint.setColor(light / 4 << 24 | 0xffe9a0);
            c.drawCircle(x, y, r * 2.6f, paint);
            paint.setColor(light << 24 | 0xfff6d0);
            c.drawCircle(x, y, r, paint);
        }
        paint.setColor(0xff000000);
        c.restore();
    }
    /** The racer whose turn it is, bouncing over the road, and the lanterns that float round it. */
    private void cast(Canvas c, int w, int h, boolean flat) {
        long now = moves ? android.os.SystemClock.uptimeMillis() : RaceCast.STAY / 2;
        float seen = flat ? w * .86f : w, k = Math.min(seen * .74f / RaceCast.W, h * (flat ? .56f : .50f) / RaceCast.H), beat = now / 1000f;
        float[] lx = {.13f, .86f, .70f}, ly = flat ? new float[] {.36f, .33f, .20f} : new float[] {.42f, .40f, .27f};
        for (int i = 0; i < lanterns.length; ++i) {
            if (lanterns[i] == null) lanterns[i] = RaceCast.lantern(i, k * (i == 2 ? .5f : .72f));
            Bitmap b = lanterns[i];
            c.save();
            c.translate(seen * lx[i], h * ly[i] + (float) Math.sin(beat * 1.6 + i * 2) * h * .015f);
            c.rotate((float) Math.sin(beat * 1.1 + i) * 7);
            c.drawBitmap(b, -b.getWidth() / 2f, -b.getHeight() / 2f, still);
            c.restore();
        }
        int who = (int) (now / RaceCast.STAY % RaceCast.DRIVERS);
        float at = RaceCast.place(now % RaceCast.STAY), hop = (float) Math.abs(Math.sin(beat * 3.2));
        if (racers[who] == null) { java.util.Arrays.fill(racers, null); racers[who] = RaceCast.driver(who, k); } // one is kept at a time
        if (wheel == null) wheel = RaceCast.wheel(Math.max(1, Math.round(RaceCast.WHEEL_R * 2.2f * k)));
        c.save();
        c.translate(seen * .5f + at * seen * 1.1f, h * (flat ? .59f : .55f));
        paint.setColor(0x50060c24);
        c.drawOval(-RaceCast.W * k * (.46f - .05f * hop), RaceCast.H * k * .40f, RaceCast.W * k * (.46f - .05f * hop), RaceCast.H * k * .50f, paint); // its shadow
        paint.setColor(0xff000000);
        c.translate(0, -hop * h * .022f);
        c.rotate(-5 - 3 * hop);
        c.translate(-RaceCast.W * k / 2, -RaceCast.H * k / 2);
        c.drawBitmap(racers[who], 0, 0, still);
        for (float x : RaceCast.WHEEL_X) {
            c.save();
            c.translate(x * k, RaceCast.WHEEL_Y * k);
            c.rotate(now % 700 * 360 / 700f);
            c.drawBitmap(wheel, -wheel.getWidth() / 2f, -wheel.getHeight() / 2f, still);
            c.restore();
        }
        c.restore();
    }
    /** One piece of a stripe along the road, between two depths; from and to in half road widths from its middle. */
    private void band(int w, int h, float tn, float tf, int side, float from, float to, int color) {
        float mn = middle(tn, w), mf = middle(tf, w), hn = half(tn, w, h) * side, hf = half(tf, w, h) * side;
        float yn = y(tn, h), yf = y(tf, h), a = mf + hf * from, b = mf + hf * to, c = mn + hn * to, d = mn + hn * from;
        for (float v : new float[] {a, yf, b, yf, c, yn, a, yf, c, yn, d, yn}) { corners[used] = v; if (used % 2 == 0) colors[used / 2] = color; ++used; }
    }
    @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has && moves) invalidate(); }
}

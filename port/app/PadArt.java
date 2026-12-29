package dev.ctrnf.testapp;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/** The racing look of the touch buttons: a blue button with a golden rim, a picture of what it does in a race, and the pad's own sign on a
 *  small badge, because the game's menus speak of signs. Drawn here from plain shapes: no picture of the game or of anyone else.
 *
 *  Everything is in units of the button's radius around its middle. Controls keeps the result as a bitmap: a button is drawn once,
 *  not at every change of the screen. */
final class PadArt {
    static final String LOOK = "touch_look"; // the setting: "plain" for the look before 1.4.0-beta.5
    static boolean racing(java.util.Properties app) { return !app.getProperty(LOOK, "racing").equals("plain"); }

    private static final int GOLD = 0xffffc93c, WHITE = 0xfff4f7fb, STEEL = 0xffb9c4d0, DARK = 0xff16202e, INK = 0xff0b1a33, RED = 0xffe8413a, GREEN = 0xff43c052;
    /** Room for the shadow, in radii: the bitmap's half side. */
    static final float ROOM = 1.12f;

    private final Canvas c;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private PadArt(Canvas c) { this.c = c; }

    /** Whether control i (Controls.CONTROLS) has a picture here; the app's own two keep their signs. */
    static boolean has(int i) { return i <= Controls.MENU; }

    /** Draws button i onto c, whose middle is (0, 0) and whose unit is the radius. sign: what the badge says. */
    static void button(Canvas c, int i, String sign) {
        PadArt a = new PadArt(c);
        boolean small = i >= 8 && i <= 15 || i == Controls.MENU;
        a.face(small ? .13f : .16f);
        switch (i) {
            case 0: a.boost(); break;
            case 1: a.crate(); break;
            case 2: a.tyre(); break;
            case 3: a.gauge(); break;
            case 4: a.camera(); break;
            case 5: a.hop(); break;
            case 6: a.mirror(); break;
            case 7: a.drift(); break;
            case 8: a.arrow(0); break;
            case 9: a.arrow(180); break;
            case 10: a.arrow(-90); break;
            case 11: a.arrow(90); break;
            case HoldToggle.OPTIONS: a.pause(); break;
            default: a.word(sign, 0, 0, sign.length() > 2 ? .62f : .86f, WHITE);
        }
        if (i < 8) a.badge(i, sign);
    }

    /** Button i for the game's menus, which say "✕ choose": its sign, large, in place of what it does in a race. */
    static void sign(Canvas c, int i, String sign) {
        if (i > 7) { button(c, i, sign); return; }
        PadArt a = new PadArt(c);
        a.face(.16f);
        if (i > 3) a.word(sign, 0, 0, .72f, WHITE); else a.mark(i, 0, 0, .34f);
    }

    private void fill(int color) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(color); }
    private void line(int color, float w) { p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(color); }
    private void shade(float y0, float y1, int... colors) { p.setStyle(Paint.Style.FILL); p.setColor(Color.BLACK); p.setShader(new LinearGradient(0, y0, 0, y1, colors, null, Shader.TileMode.CLAMP)); }
    private void box(float l, float t, float r, float b, float round) { c.drawRoundRect(new RectF(l, t, r, b), round, round, p); }
    private static Path shape(float... xy) {
        Path s = new Path();
        s.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) s.lineTo(xy[i], xy[i + 1]);
        s.close();
        return s;
    }
    /** A shape with a dark edge around it, so that it is read on any ground. */
    private void solid(Path s, int top, int bottom, float y0, float y1) {
        line(INK, .11f); c.drawPath(s, p);
        shade(y0, y1, top, bottom); c.drawPath(s, p);
    }

    private void face(float rim) {
        fill(0x50000000); c.drawCircle(0, .06f, 1.04f, p);
        fill(INK); c.drawCircle(0, 0, 1, p);
        shade(-1, 1, 0xfffff0a0, 0xffffc02e, 0xffb96a08); c.drawCircle(0, 0, .96f, p);
        fill(INK); c.drawCircle(0, 0, .96f - rim, p);
        p.setStyle(Paint.Style.FILL); p.setColor(Color.BLACK);
        p.setShader(new RadialGradient(-.2f, -.35f, 1.25f, new int[] {0xff4fa8f2, 0xff1f69c9, 0xff0d3a86}, null, Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, .92f - rim, p);
        line(0x55ffffff, .05f); c.drawArc(new RectF(-.7f, -.7f, .7f, .7f), 205, 110, false, p); // the light on the glass
    }

    /** The accelerator: an arrow on its own flame. */
    private void boost() {
        solid(shape(-.24f, .12f, .24f, .12f, .2f, .5f, .08f, .36f, 0, .64f, -.08f, .36f, -.2f, .5f), GOLD, 0xffff5a1f, .1f, .6f);
        solid(shape(0, -.62f, .46f, -.08f, .19f, -.08f, .19f, .2f, -.19f, .2f, -.19f, -.08f, -.46f, -.08f), 0xffffffff, 0xffffd873, -.6f, .2f);
    }
    /** A weapon out of its crate. */
    private void crate() {
        line(INK, .1f); box(-.42f, -.42f, .42f, .42f, .08f);
        shade(-.42f, .42f, 0xffd9924a, 0xff8f5423); box(-.42f, -.42f, .42f, .42f, .08f);
        line(0xff5d3413, .07f); box(-.33f, -.33f, .33f, .33f, .04f);
        fill(0xffffd873); for (int k = 0; k < 4; ++k) c.drawCircle(k % 2 == 0 ? -.33f : .33f, k < 2 ? -.33f : .33f, .045f, p);
        word("?", 0, 0, .68f, WHITE);
    }
    /** The brake: a wheel that stands. */
    private void tyre() {
        fill(DARK); c.drawCircle(0, 0, .5f, p);
        line(0xff3b4757, .1f);
        for (int k = 0; k < 12; ++k) { double a = k * Math.PI / 6; c.drawLine((float) Math.cos(a) * .44f, (float) Math.sin(a) * .44f, (float) Math.cos(a) * .5f, (float) Math.sin(a) * .5f, p); }
        shade(-.3f, .3f, 0xffe9eef3, 0xff8d99a6); c.drawCircle(0, 0, .29f, p);
        fill(DARK); for (int k = 0; k < 5; ++k) { double a = k * Math.PI * .4 - Math.PI / 2; c.drawCircle((float) Math.cos(a) * .185f, (float) Math.sin(a) * .185f, .045f, p); }
        fill(RED); c.drawCircle(0, 0, .09f, p);
    }
    /** The dials of the race. */
    private void gauge() {
        fill(DARK); c.drawArc(new RectF(-.54f, -.4f, .54f, .68f), 180, 180, true, p);
        RectF r = new RectF(-.42f, -.28f, .42f, .56f);
        int[] colors = {GREEN, GOLD, 0xffff8a24, RED};
        for (int k = 0; k < 4; ++k) { line(colors[k], .13f); p.setStrokeCap(Paint.Cap.BUTT); c.drawArc(r, 180 + k * 45 + 2, 41, false, p); }
        line(WHITE, .08f); c.drawLine(0, .12f, .24f, -.16f, p);
        fill(WHITE); c.drawCircle(0, .12f, .08f, p);
    }
    private void camera() {
        Path s = new Path();
        s.addRoundRect(new RectF(-.5f, -.26f, .5f, .38f), .1f, .1f, Path.Direction.CW);
        s.addPath(shape(-.24f, -.26f, -.15f, -.42f, .15f, -.42f, .24f, -.26f));
        solid(s, 0xff5b6878, 0xff27313e, -.4f, .4f);
        fill(STEEL); c.drawCircle(0, .06f, .25f, p);
        p.setShader(new RadialGradient(-.06f, -.02f, .24f, new int[] {0xffa8e2ff, 0xff2b7fd0, 0xff0c2c57}, null, Shader.TileMode.CLAMP)); p.setStyle(Paint.Style.FILL); c.drawCircle(0, .06f, .19f, p);
        fill(GOLD); c.drawCircle(.36f, -.14f, .05f, p);
    }
    /** The jump: up from a spring. */
    private void hop() {
        line(INK, .16f); spring(); line(STEEL, .08f); spring();
        solid(shape(0, -.62f, .38f, -.2f, .15f, -.2f, .15f, .1f, -.15f, .1f, -.15f, -.2f, -.38f, -.2f), 0xff8df07a, 0xff259a3a, -.6f, .1f);
    }
    private void spring() { for (int k = 0; k < 3; ++k) { float y = .22f + k * .12f; c.drawLine(-.22f, y, .22f, y + .06f, p); } }
    /** The jump that goes over into a slide: a bent arrow and its smoke. */
    private void drift() {
        Path s = new Path();
        s.moveTo(-.44f, .22f); s.cubicTo(-.4f, -.34f, .02f, -.44f, .2f, -.2f);
        line(INK, .36f); p.setStrokeCap(Paint.Cap.BUTT); c.drawPath(s, p);
        Path head = shape(.06f, .08f, .52f, .06f, .36f, -.42f);
        line(INK, .12f); c.drawPath(head, p);
        line(GOLD, .23f); p.setStrokeCap(Paint.Cap.BUTT); c.drawPath(s, p);
        fill(GOLD); c.drawPath(head, p);
        fill(0xe0ffffff); c.drawCircle(-.36f, .42f, .1f, p); c.drawCircle(-.16f, .47f, .075f, p); c.drawCircle(-.01f, .45f, .05f, p);
    }
    /** The look back: a mirror. */
    private void mirror() {
        line(INK, .14f); c.drawLine(0, -.4f, 0, -.2f, p); line(STEEL, .07f); c.drawLine(0, -.42f, 0, -.2f, p);
        fill(INK); box(-.56f, -.27f, .56f, .3f, .2f);
        shade(-.22f, .25f, 0xffe6f6ff, 0xff7fb6dd); box(-.5f, -.21f, .5f, .24f, .15f);
        fill(0xff48586a); c.drawPath(shape(-.2f, .24f, -.05f, -.05f, .05f, -.05f, .2f, .24f), p);
        line(WHITE, .04f); c.drawLine(0, .02f, 0, .18f, p);
        line(0xb0ffffff, .05f); c.drawLine(-.38f, .08f, -.26f, -.1f, p);
    }
    private void arrow(float turned) {
        c.save(); c.rotate(turned);
        solid(shape(0, -.46f, .46f, .3f, 0, .12f, -.46f, .3f), 0xffffe9a0, 0xffffb01f, -.4f, .3f);
        c.restore();
    }
    private void pause() {
        for (int k = -1; k <= 1; k += 2) { fill(INK); box(k * .22f - .17f, -.45f, k * .22f + .17f, .45f, .08f); shade(-.4f, .4f, 0xffffe9a0, 0xffffb01f); box(k * .22f - .11f, -.39f, k * .22f + .11f, .39f, .05f); }
    }

    /** The pad's sign at the lower right, in the signs' own shapes. */
    private void badge(int i, String sign) {
        float x = .62f, y = .6f, r = .33f, s = .15f;
        fill(0xfff4f7fb); c.drawCircle(x, y, r, p);
        fill(0xff1d2b45); c.drawCircle(x, y, r - .05f, p);
        if (i > 3) { word(sign, x, y, .33f, WHITE); return; }
        mark(i, x, y, s);
    }
    /** The sign itself, s: half its side. */
    private void mark(int i, float x, float y, float s) {
        line(i == 0 ? 0xff9cc3ff : i == 1 ? 0xffff8a80 : i == 2 ? 0xffff9fd6 : 0xff7ff0c0, s * .43f);
        if (i == 0) { c.drawLine(x - s, y - s, x + s, y + s, p); c.drawLine(x - s, y + s, x + s, y - s, p); }
        else if (i == 1) c.drawCircle(x, y, s * 1.1f, p);
        else if (i == 2) box(x - s, y - s, x + s, y + s, .02f);
        else c.drawPath(shape(x, y - s * 1.15f, x + s * 1.15f, y + s * .85f, x - s * 1.15f, y + s * .85f), p);
    }
    private void word(String s, float x, float middle, float size, int color) {
        p.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(100); // letters of less than a pixel's size have no widths: drawn large, made small
        float y = -(p.ascent() + p.descent()) / 2;
        c.save();
        c.translate(x, middle);
        c.scale(size / 100, size / 100);
        line(INK, 16); c.drawText(s, 0, y, p);
        fill(color); c.drawText(s, 0, y, p);
        c.restore();
    }

    /** The left stick's ground: a chequered ring with the four ways; of the right one a plain ring. */
    static void ring(Canvas c, boolean steer) {
        PadArt a = new PadArt(c);
        Paint p = a.p;
        a.fill(0x40000000); c.drawCircle(0, .02f, 1.02f, p);
        a.fill(0x700a1f45); c.drawCircle(0, 0, 1, p);
        if (steer) {
            for (int row = 0; row < 2; ++row) {
                float r = .945f - row * .085f;
                for (int k = 0; k < 36; ++k) { a.line((k + row) % 2 == 0 ? 0xfff4f7fb : 0xff1a2230, .085f); p.setStrokeCap(Paint.Cap.BUTT); c.drawArc(new RectF(-r, -r, r, r), k * 10, 10.4f, false, p); }
            }
        }
        a.line(GOLD, .035f); c.drawCircle(0, 0, .985f, p); c.drawCircle(0, 0, steer ? .81f : .9f, p);
        for (int k = 0; k < 4; ++k) { c.save(); c.rotate(k * 90); a.fill(steer ? GOLD : 0xc0ffffff); c.drawPath(shape(0, -.73f, .08f, -.6f, -.08f, -.6f), p); c.restore(); }
    }
    /** What the thumb moves: a steering wheel; of the right stick (the view) a plain knob. */
    static void knob(Canvas c, boolean steer) {
        PadArt a = new PadArt(c);
        Paint p = a.p;
        a.fill(0x50000000); c.drawCircle(0, .06f, 1.02f, p);
        if (!steer) { a.shade(-1, 1, 0xff8fb7e8, 0xff1f569f); c.drawCircle(0, 0, .95f, p); a.line(GOLD, .1f); c.drawCircle(0, 0, .92f, p); return; }
        a.fill(0x90101a2c); c.drawCircle(0, 0, .95f, p);
        for (int k = 0; k < 3; ++k) { c.save(); c.rotate(k * 120); a.line(INK, .3f); c.drawLine(0, .2f, 0, .76f, p); a.line(STEEL, .2f); c.drawLine(0, .2f, 0, .76f, p); c.restore(); }
        a.line(INK, .3f); c.drawCircle(0, 0, .82f, p);
        a.line(0xff3a4658, .2f); c.drawCircle(0, 0, .82f, p);
        a.line(0x60ffffff, .04f); c.drawArc(new RectF(-.88f, -.88f, .88f, .88f), 200, 100, false, p);
        a.fill(INK); c.drawCircle(0, 0, .34f, p);
        a.shade(-.3f, .3f, 0xffffe28a, 0xffff8a24); c.drawCircle(0, 0, .28f, p);
    }
}

package dev.ctrnf.testapp;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

/** The racers and the floating lanterns of the main menu. They are this app's own, drawn here from simple shapes: a toucan,
 *  an axolotl, an owl and a robot, each in a kart, and a sun, a moon and a star. None is a character of the game. */
final class RaceCast {
    private RaceCast() { }
    static final int DRIVERS = 4, LANTERNS = 3;
    static final float W = 320, H = 250; // the space a kart is drawn in
    static final float[] WHEEL_X = {76, 246};
    static final float WHEEL_Y = 200, WHEEL_R = 36;
    static final int STAY = 6500, MOVE = 900; // ms each driver has, and how long coming and going take of it
    private static final int[] KART = {0xff1fa463, 0xff19a7b8, 0xffffc02e, 0xffe5484d}, DARK = {0xff0e6b41, 0xff0c6573, 0xffc27a08, 0xff8f1f2c};

    /** Where the kart is at a time within its turn: -1 waits outside, 0 is its place, 1 has left. */
    static float place(long ms) {
        if (ms < MOVE) { float t = 1 - ms / (float) MOVE; return -t * t * t; }
        if (ms > STAY - MOVE) { float t = (ms - (STAY - MOVE)) / (float) MOVE; return t * t * t; }
        return 0;
    }

    private static Paint fill(int color) { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(color); return p; }
    private static Paint line(int color, float wide) { Paint p = fill(color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(wide); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); return p; }
    private static Paint down(float y0, float y1, int a, int b) { Paint p = fill(a); p.setShader(new LinearGradient(0, y0, 0, y1, a, b, Shader.TileMode.CLAMP)); return p; }
    private static Path shape(float... at) { Path p = new Path(); p.moveTo(at[0], at[1]); for (int i = 2; i < at.length; i += 2) p.lineTo(at[i], at[i + 1]); p.close(); return p; }
    private static Paint round(Paint p, float r) { p.setPathEffect(new android.graphics.CornerPathEffect(r)); return p; }

    static Bitmap wheel(int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(size / 80f, size / 80f);
        c.translate(40, 40);
        for (int i = 0; i < 14; ++i) { c.drawRect(-5, -39, 5, -30, fill(0xff20233a)); c.rotate(360 / 14f); }
        c.drawCircle(0, 0, 36, fill(0xff2b2f4a));
        c.drawCircle(0, 0, 27, line(0xff4b5178, 2));
        c.drawCircle(0, 0, 19, fill(0xffdfe6f5));
        for (int i = 0; i < 5; ++i) { c.drawCircle(0, -11, 4.5f, fill(0xff49507a)); c.rotate(72); }
        c.drawCircle(0, 0, 5, fill(0xffffb81f));
        return b;
    }

    /** A driver in the kart, looking to the right, without the two near wheels: those turn. */
    static Bitmap driver(int who, float k) {
        Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(W * k)), Math.max(1, Math.round(H * k)), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(k, k);
        int kart = KART[who], dark = DARK[who];
        for (float x : WHEEL_X) c.drawCircle(x + 20, WHEEL_Y - 16, 30, fill(0xff171a2e)); // the far wheels
        // exhaust, seat
        c.drawLine(52, 168, 20, 150, line(0xff8f9ab8, 13));
        c.drawLine(26, 153, 18, 149, line(0xff2b2f4a, 13));
        c.drawPath(shape(78, 100, 104, 96, 120, 178, 82, 178), round(fill(0xff2a2f55), 12));
        // the driver's body and arm
        int suit = new int[] {0xff2f5fd0, 0xfff4f6fb, 0xff7a3fb8, 0xff56607f}[who];
        c.drawPath(shape(104, 112, 156, 112, 166, 178, 98, 178), round(fill(suit), 16));
        // hull
        c.drawPath(shape(44, 158, 118, 160, 142, 178, 186, 150, 262, 160, 304, 182, 306, 202, 48, 206), round(down(150, 206, kart, dark), 12));
        c.drawPath(shape(188, 157, 256, 166, 290, 182, 200, 180), round(fill(0x55ffffff), 8));
        c.drawLine(60, 192, 292, 194, line(0x40000000, 5));
        c.drawCircle(214, 184, 13, fill(0xfffdfdfd));
        c.drawPath(shape(216, 173, 206, 186, 213, 186, 210, 196, 222, 182, 215, 182), fill(dark)); // a bolt for a number
        c.drawLine(300, 176, 312, 206, line(0xffdfe6f5, 8));
        // steering wheel and the arm on it
        c.drawLine(196, 160, 184, 130, line(0xff20233a, 9));
        c.drawLine(134, 132, 182, 140, line(suit, 17));
        c.drawCircle(184, 139, 10, fill(who == 3 ? 0xffb9c6de : 0xfffdfdfd));
        c.save();
        c.translate(138, 72);
        switch (who) {
            case 0: toucan(c); break;
            case 1: axolotl(c); break;
            case 2: owl(c); break;
            default: robot(c);
        }
        c.restore();
        return b;
    }
    private static void eye(Canvas c, float x, float y, float r, int iris) {
        c.drawCircle(x, y, r, fill(0xffffffff));
        c.drawCircle(x + r * .25f, y, r * .62f, fill(iris));
        c.drawCircle(x + r * .3f, y, r * .36f, fill(0xff10142a));
        c.drawCircle(x + r * .5f, y - r * .3f, r * .18f, fill(0xffffffff));
    }
    private static void toucan(Canvas c) {
        c.drawPath(shape(20, -16, 70, -24, 104, -2, 98, 14, 60, 12, 22, 14), round(down(-24, 14, 0xffffd64a, 0xffff8a1f), 14)); // the beak
        c.drawPath(shape(86, -16, 106, -2, 99, 15, 84, 10), round(fill(0xff1a1c2c), 8));
        c.drawPath(shape(24, 14, 80, 14, 60, 30, 26, 28), round(fill(0xffe8621c), 8));
        c.drawOval(-42, -42, 36, 44, fill(0xff1d2238));
        c.drawOval(-8, -16, 36, 40, fill(0xfffff6e0));
        c.drawPath(shape(-42, -8, -38, -40, 0, -54, 30, -34, 34, -14), round(down(-54, -8, 0xffff6a3a, 0xffc9321f), 18)); // a racing cap
        c.drawLine(-36, -14, 34, -18, line(0xffffffff, 6));
        eye(c, 14, -2, 11, 0xff2b8be8);
    }
    private static void axolotl(Canvas c) {
        for (int i = 0; i < 3; ++i) { // the gills
            float y = -26 + i * 22;
            c.drawPath(shape(-24, y + 4, -70, y - 16 + i * 6, -62, y + 4 + i * 4, -26, y + 18), round(fill(0xffe0457f), 8));
        }
        c.drawOval(-46, -40, 50, 42, down(-40, 42, 0xffffe3ec, 0xffffb3cc));
        c.drawOval(-40, -46, 40, -8, fill(0xff1c6fd0)); // a helmet with a white stripe
        c.drawPath(shape(-8, -46, 12, -46, 14, -12, -6, -12), fill(0xffffffff));
        c.drawLine(-42, -12, 44, -12, line(0xff12407c, 6));
        c.drawCircle(8, 6, 7, fill(0xff2a1733)); c.drawCircle(38, 6, 6, fill(0xff2a1733));
        c.drawCircle(10, 3, 2.4f, fill(0xffffffff)); c.drawCircle(40, 3, 2, fill(0xffffffff));
        Path smile = new Path(); smile.moveTo(8, 20); smile.quadTo(26, 36, 44, 18);
        c.drawPath(smile, line(0xffa82d5c, 4));
        c.drawCircle(-6, 20, 7, fill(0x66ff5f92));
    }
    private static void owl(Canvas c) {
        c.drawPath(shape(-40, -20, -44, -58, -14, -38, 16, -38, 44, -58, 42, -20), round(fill(0xff6a4a35), 6)); // ear tufts
        c.drawOval(-46, -44, 46, 44, down(-44, 44, 0xff8c6547, 0xff5b3e2c));
        c.drawCircle(-10, -2, 23, fill(0xffffe2ad)); c.drawCircle(28, -2, 20, fill(0xffffe2ad));
        eye(c, -8, -2, 16, 0xffff9d1f); eye(c, 28, -2, 14, 0xffff9d1f);
        c.drawPath(shape(6, 6, 20, 6, 14, 24), round(fill(0xffffb81f), 3));
        for (int i = 0; i < 4; ++i) c.drawArc(-26 + i * 13, 24, -12 + i * 13, 38, 0, 180, false, line(0xffd8b184, 3));
        c.drawLine(-44, -28, 42, -30, line(0xff20233a, 8)); // goggles pushed up
        c.drawCircle(-8, -32, 12, fill(0xff20233a)); c.drawCircle(20, -33, 12, fill(0xff20233a));
        c.drawCircle(-8, -32, 8, fill(0xff7fe0ff)); c.drawCircle(20, -33, 8, fill(0xff7fe0ff));
    }
    private static void robot(Canvas c) {
        c.drawLine(-4, -40, -14, -62, line(0xff8f9ab8, 5));
        c.drawCircle(-15, -63, 8, fill(0xffffc02e));
        c.drawRoundRect(-48, -40, 48, 42, 26, 26, down(-40, 42, 0xfff2f6ff, 0xffa3b1d0));
        c.drawRoundRect(-22, -22, 54, 14, 17, 17, fill(0xff14224a));
        c.drawArc(-6, -12, 12, 8, 180, 180, false, line(0xff5ff0ff, 6)); // glad eyes
        c.drawArc(24, -12, 42, 8, 180, 180, false, line(0xff5ff0ff, 6));
        c.drawLine(6, 28, 36, 26, line(0xff5a6890, 5));
        c.drawCircle(-34, 4, 11, fill(0xffe5484d)); c.drawCircle(-34, 4, 5, fill(0xffffffff));
    }

    /** A paper lantern with a face, 100 wide and high: sun, moon or star. */
    static Bitmap lantern(int which, float k) {
        int size = Math.max(1, Math.round(120 * k));
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(k, k);
        c.translate(60, 60);
        float fx = 0;
        if (which == 0) {
            for (int i = 0; i < 12; ++i) { c.drawPath(shape(-9, -36, 9, -36, 0, i % 2 == 0 ? -57 : -49), round(fill(i % 2 == 0 ? 0xffff7a1f : 0xffffb81f), 3)); c.rotate(30); }
            c.drawCircle(0, 0, 37, down(-37, 37, 0xffffe66b, 0xffffa51f));
        } else if (which == 1) {
            Path moon = new Path(), cut = new Path();
            moon.addCircle(-2, 0, 48, Path.Direction.CW); cut.addCircle(34, -14, 36, Path.Direction.CW);
            moon.op(cut, Path.Op.DIFFERENCE);
            c.drawPath(moon, down(-48, 48, 0xffe9f3ff, 0xff7fb0f5));
            fx = -20;
        } else {
            float[] at = new float[20];
            for (int i = 0; i < 10; ++i) { double a = Math.toRadians(i * 36 - 90); float r = i % 2 == 0 ? 56 : 31; at[2 * i] = (float) Math.cos(a) * r; at[2 * i + 1] = (float) Math.sin(a) * r; }
            c.drawPath(shape(at), round(down(-56, 56, 0xff8ff5c0, 0xff18b07a), 12));
        }
        int ink = 0xff2a2350;
        c.drawCircle(fx - 11, which == 1 ? 6 : -4, 5, fill(ink)); c.drawCircle(fx + 11, which == 1 ? 6 : -4, 5, fill(ink));
        float y = which == 1 ? 18 : 8;
        Path smile = new Path(); smile.moveTo(fx - 11, y); smile.quadTo(fx, y + 13, fx + 11, y);
        c.drawPath(smile, line(ink, 4));
        return b;
    }
}

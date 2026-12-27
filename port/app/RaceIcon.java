package dev.ctrnf.testapp;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

/** The start screen's own icons, drawn on a field of 24 by 24: a checkered flag, a tyre, a speedometer, a steering wheel, a trophy, a gear with a wrench, and the waves of Wi-Fi. */
final class RaceIcon extends Drawable {
    static final String[] NAMES = {"play", "drivers", "graphics", "controls", "saves", "settings"}; // the pages; "wifi" is an icon only;
    private final String name;
    private final int size;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG), cut = new Paint(Paint.ANTI_ALIAS_FLAG);

    RaceIcon(String name, int size, int color) {
        this.name = name; this.size = size;
        fill.setColor(color);
        line.setColor(color);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        cut.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        cut.setStrokeCap(Paint.Cap.ROUND);
        cut.setStyle(Paint.Style.FILL_AND_STROKE);
        setBounds(0, 0, size, size);
    }
    private void stroke(Canvas c, float w, float... p) { line.setStrokeWidth(w); c.drawLines(p, line); }
    private void ring(Canvas c, float r, float w) { line.setStrokeWidth(w); c.drawCircle(12, 12, r, line); }

    @Override public void draw(Canvas c) {
        int layer = c.saveLayer(getBounds().left, getBounds().top, getBounds().right, getBounds().bottom, null); // what is cut out shows what is behind
        c.translate(getBounds().left, getBounds().top);
        c.scale(getBounds().width() / 24f, getBounds().height() / 24f);
        switch (name) {
            case "play": flag(c); break;
            case "drivers": tyre(c); break;
            case "graphics": dial(c); break;
            case "controls": wheel(c); break;
            case "saves": trophy(c); break;
            case "wifi": waves(c); break;
            default: gear(c);
        }
        c.restoreToCount(layer);
    }
    private void flag(Canvas c) {
        stroke(c, 2, 4, 2.5f, 4, 22);
        for (int y = 0; y < 4; ++y) for (int x = 0; x < 5; ++x) {
            float l = 5.5f + x * 3.2f, wave = (float) Math.sin(x * .9) * .9f, next = (float) Math.sin((x + 1) * .9) * .9f, t = 3 + y * 3;
            Path p = new Path();
            p.moveTo(l, t + wave); p.lineTo(l + 3.2f, t + next); p.lineTo(l + 3.2f, t + 3 + next); p.lineTo(l, t + 3 + wave); p.close();
            fill.setAlpha((x + y) % 2 == 0 ? 255 : 70);
            c.drawPath(p, fill);
        }
        fill.setAlpha(255);
    }
    private void tyre(Canvas c) {
        ring(c, 8.4f, 4.4f);
        cut.setStrokeWidth(.9f);
        for (int i = 0; i < 12; ++i) { // the tread
            c.save(); c.rotate(i * 30, 12, 12); c.drawLine(12, 1, 12, 2.6f, cut); c.restore();
        }
        ring(c, 4, 1.4f);
        c.drawCircle(12, 12, 1.5f, fill);
        for (int i = 0; i < 5; ++i) { c.save(); c.rotate(i * 72, 12, 12); stroke(c, 1.3f, 12, 10.6f, 12, 8.2f); c.restore(); }
    }
    private void dial(Canvas c) {
        line.setStrokeWidth(2.2f);
        c.drawArc(2.5f, 4, 21.5f, 23, 170, 200, false, line);
        for (int i = 0; i < 5; ++i) { c.save(); c.rotate(-80 + i * 40, 12, 13.5f); stroke(c, 1.5f, 12, 7.2f, 12, 8.4f); c.restore(); }
        c.save();
        c.rotate(42, 12, 13.5f);
        Path n = new Path();
        n.moveTo(10.7f, 13.5f); n.lineTo(12, 5.6f); n.lineTo(13.3f, 13.5f); n.close();
        c.drawPath(n, fill);
        c.restore();
        c.drawCircle(12, 13.8f, 2.1f, fill);
        stroke(c, 2, 8, 19.6f, 16, 19.6f);
    }
    private void wheel(Canvas c) {
        ring(c, 9.2f, 2.8f);
        c.drawCircle(12, 12.4f, 2.9f, fill);
        stroke(c, 2.6f, 3.6f, 11, 9.6f, 12, 20.4f, 11, 14.4f, 12, 12, 14.6f, 12, 20.6f);
    }
    private void trophy(Canvas c) {
        Path cup = new Path();
        cup.moveTo(6.5f, 2.5f); cup.lineTo(17.5f, 2.5f); cup.cubicTo(17.6f, 9, 15.8f, 13.4f, 12, 14.2f); cup.cubicTo(8.2f, 13.4f, 6.4f, 9, 6.5f, 2.5f); cup.close();
        c.drawPath(cup, fill);
        line.setStrokeWidth(1.7f);
        c.drawArc(2.2f, 3.8f, 9, 11.4f, 90, 180, false, line);
        c.drawArc(15, 3.8f, 21.8f, 11.4f, -90, 180, false, line);
        stroke(c, 2.4f, 12, 14, 12, 18.4f);
        c.drawRoundRect(7, 18.4f, 17, 21.8f, 1, 1, fill);
    }
    private void waves(Canvas c) {
        line.setStrokeWidth(2.4f);
        for (int r = 6; r <= 16; r += 5) c.drawArc(12 - r, 19 - r, 12 + r, 19 + r, 225, 90, false, line);
        c.drawCircle(12, 18.6f, 2, fill);
    }
    private void gear(Canvas c) {
        for (int i = 0; i < 8; ++i) { c.save(); c.rotate(i * 45, 12, 12); c.drawRoundRect(10.1f, 1.2f, 13.9f, 6, .8f, .8f, fill); c.restore(); }
        c.drawCircle(12, 12, 8, fill);
        // a wrench cut out of it
        c.save();
        c.rotate(45, 12, 12);
        cut.setStrokeWidth(2.4f);
        c.drawLine(12, 10, 12, 17, cut);
        cut.setStrokeWidth(.1f);
        c.drawCircle(12, 8.6f, 2.9f, cut);
        c.drawRect(11.1f, 5, 12.9f, 8.4f, fill);
        c.restore();
    }
    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter f) { fill.setColorFilter(f); line.setColorFilter(f); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}

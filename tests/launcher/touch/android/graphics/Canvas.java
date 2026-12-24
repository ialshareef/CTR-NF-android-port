package android.graphics;

/** Stand-in for tests: remembers the words drawn and where a circle was filled with the "held" amber. */
public class Canvas {
    public final java.util.List<String> texts = new java.util.ArrayList<>();
    public final java.util.List<float[]> amber = new java.util.ArrayList<>();
    public void drawCircle(float x, float y, float r, Paint p) { if (p.style == Paint.Style.FILL && (p.color & 0xffffff) == 0xffa000) amber.add(new float[] {x, y}); }
    public void drawText(String s, float x, float y, Paint p) { texts.add(s); }
    public void drawLine(float a, float b, float c, float d, Paint p) { }
    public int boxes; // rounded ones: the locks of Sticky Hold
    public void drawRoundRect(float a, float b, float c, float d, float rx, float ry, Paint p) { ++boxes; }
    public void drawArc(float a, float b, float c, float d, float from, float sweep, boolean centre, Paint p) { }
}

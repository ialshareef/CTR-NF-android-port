package android.graphics;
public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1;
    public enum Style { FILL, STROKE }
    public enum Align { LEFT, CENTER, RIGHT }
    int color; Style style;
    public Paint(int flags) { }
    public void setColor(int c) { color = c; }
    public void setStyle(Style s) { style = s; }
    public void setStrokeWidth(float w) { }
    public PathEffect setPathEffect(PathEffect e) { return e; }
    public void setTextAlign(Align a) { }
    public void setTextSize(float s) { }
    public float ascent() { return -1; }
    public float descent() { return 0; }
    public float measureText(String s) { return s.length() * 10; }
}

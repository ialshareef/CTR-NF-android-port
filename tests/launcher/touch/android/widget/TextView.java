package android.widget;
import android.content.Context;
import android.view.View;
public class TextView extends View {
    public TextView(Context c) { super(c); }
    public final void setText(CharSequence s) { text = s; }
    public CharSequence getText() { return text; }
    public void setTextColor(int c) { }
    public void setTextSize(float s) { }
    public void setGravity(int g) { }
    public void setAllCaps(boolean on) { }
    public void setMinHeight(int h) { }
    public void setSingleLine(boolean on) { }
}

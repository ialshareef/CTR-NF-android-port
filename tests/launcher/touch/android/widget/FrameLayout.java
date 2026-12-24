package android.widget;
import android.content.Context;
import android.view.ViewGroup;
public class FrameLayout extends ViewGroup {
    public static class LayoutParams extends ViewGroup.MarginLayoutParams { public LayoutParams(int w, int h) { super(w, h); } public LayoutParams(int w, int h, int gravity) { super(w, h); } }
    public FrameLayout(Context c) { super(c); }
}

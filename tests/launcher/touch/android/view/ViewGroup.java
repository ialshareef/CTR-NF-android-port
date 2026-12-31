package android.view;

import android.content.Context;

public class ViewGroup extends View {
    public static class LayoutParams { public LayoutParams(int w, int h) { } }
    public static class MarginLayoutParams extends LayoutParams { public int leftMargin, topMargin, rightMargin, bottomMargin; public MarginLayoutParams(int w, int h) { super(w, h); } }
    public final java.util.ArrayList<View> children = new java.util.ArrayList<>();
    public ViewGroup(Context c) { super(c); }
    public void addView(View v) { v.parent = this; children.add(v); }
    public void addView(View v, LayoutParams p) { addView(v); }
    public void removeView(View v) { if (children.remove(v)) { v.parent = null; v.detach(); } }
    @Override public void dispatchWindowFocusChanged(boolean focus) { super.dispatchWindowFocusChanged(focus); for (View v : children) v.dispatchWindowFocusChanged(focus); }
}

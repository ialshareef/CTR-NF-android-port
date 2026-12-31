package android.view;

import android.content.Context;
import android.graphics.Canvas;

/** Stand-in for tests: the few parts of a view that the pad view and the game screen use. Posted work waits in `later`. */
public class View {
    public static final int VISIBLE = 0, GONE = 8, LAYOUT_DIRECTION_LTR = 0;
    public interface OnClickListener { void onClick(View v); }
    public interface OnLayoutChangeListener { void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob); }
    public static final java.util.ArrayDeque<Runnable> later = new java.util.ArrayDeque<>();
    private final Context context;
    private int visibility, width, height;
    private OnClickListener click;
    public ViewGroup parent;
    public CharSequence text = "";

    public View(Context c) { context = c; }
    public final Context getContext() { return context; }
    public android.content.res.Resources getResources() { return context.getResources(); }
    public final int getWidth() { return width; }
    public final int getHeight() { return height; }
    public void size(int w, int h) { width = w; height = h; }
    public boolean onTouchEvent(MotionEvent e) { return false; }
    public boolean dispatchTouchEvent(MotionEvent e) { return onTouchEvent(e); }
    public final void requestUnbufferedDispatch(MotionEvent e) { }
    public boolean post(Runnable r) { later.add(r); return true; }
    public boolean postDelayed(Runnable r, long ms) { return true; }
    public boolean removeCallbacks(Runnable r) { return true; }
    public void invalidate() { }
    protected void onDraw(Canvas c) { }
    public void draw(Canvas c) { onDraw(c); }

    // what Android calls when the screen goes away
    public void onWindowFocusChanged(boolean focus) { }
    public void dispatchWindowFocusChanged(boolean focus) { onWindowFocusChanged(focus); }
    protected void onVisibilityChanged(View of, int visibility) { }
    protected void onDetachedFromWindow() { }
    public void detach() { onDetachedFromWindow(); }
    public void setVisibility(int v) { if (v == visibility) return; visibility = v; onVisibilityChanged(this, v); }
    public int getVisibility() { return visibility; }

    public void setOnClickListener(OnClickListener l) { click = l; }
    public boolean performClick() { if (click == null) return false; click.onClick(this); return true; }
    public void setLayoutDirection(int d) { }
    public void setPadding(int l, int t, int r, int b) { }
    public void setBackgroundColor(int c) { }
    public void setBackground(android.graphics.drawable.Drawable d) { }
    public void setStateListAnimator(android.animation.StateListAnimator a) { }
    public void setMinimumHeight(int h) { }
    public void setClickable(boolean on) { }
    public void setContentDescription(CharSequence s) { }
    private boolean selected;
    public void setSelected(boolean on) { selected = on; }
    public boolean isSelected() { return selected; }
    public WindowInsets getRootWindowInsets() { return null; }
    public void addOnLayoutChangeListener(OnLayoutChangeListener l) { }
}

package android.app;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;

/** Stand-in for tests: a screen whose life the test drives; touches go to `content`. */
public class Activity extends Context {
    public View content;
    public boolean finished;
    protected void onResume() { }
    protected void onPause() { }
    public void onWindowFocusChanged(boolean focus) { }
    public Window getWindow() { return new Window(); }
    public void finish() { finished = true; }
    public boolean isTaskRoot() { return false; }
    public boolean dispatchTouchEvent(MotionEvent e) { return content.dispatchTouchEvent(e); }
    public boolean dispatchKeyEvent(android.view.KeyEvent e) { return false; }
}

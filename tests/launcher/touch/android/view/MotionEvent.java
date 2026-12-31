package android.view;

/** Stand-in for tests: a touch event as Android gives it, with every finger that is on the screen (the one that lifts included). */
public class MotionEvent {
    public static final int DOWN = 0, UP = 1, MOVE = 2, CANCEL = 3, POINTER_DOWN = 5, POINTER_UP = 6;
    private final int action, index;
    private final int[] id;
    private final float[] x, y;
    public MotionEvent(int action, int index, int[] id, float[] x, float[] y) { this.action = action; this.index = index; this.id = id; this.x = x; this.y = y; }
    public int getActionMasked() { return action; }
    public int getActionIndex() { return index; }
    public int getPointerCount() { return id.length; }
    public int getPointerId(int i) { return id[i]; }
    public float getX(int i) { return x[i]; }
    public float getY(int i) { return y[i]; }
    /** The time of every event, in ms: a test sets it. */
    public static long clock;
    private final long time = clock;
    public long getEventTime() { return time; }
    public int findPointerIndex(int pointer) { for (int i = 0; i < id.length; ++i) if (id[i] == pointer) return i; return -1; }
    public float getX() { return x[0]; }
    public float getY() { return y[0]; }
    public InputDevice getDevice() { return null; }
}

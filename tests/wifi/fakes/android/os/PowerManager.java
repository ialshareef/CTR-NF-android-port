package android.os;
public final class PowerManager {
    public static volatile boolean held;
    public final class WakeLock { public void setReferenceCounted(boolean b) { } public void acquire(long ms) { held = true; } public void release() { held = false; } public boolean isHeld() { return held; } }
    public WakeLock newWakeLock(int how, String tag) { return new WakeLock(); }
}

package android.net.wifi;
public class WifiManager {
    public static volatile boolean held;
    public class WifiLock { public void setReferenceCounted(boolean b) { } public void acquire() { held = true; } public void release() { held = false; } public boolean isHeld() { return held; } }
    public WifiLock createWifiLock(int how, String tag) { return new WifiLock(); }
}

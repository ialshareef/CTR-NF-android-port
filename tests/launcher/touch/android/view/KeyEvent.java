package android.view;
/** Stand-in for tests: one key of a controller. */
public class KeyEvent {
    private final int action, code;
    public KeyEvent(int action, int code) { this.action = action; this.code = code; }
    public int getAction() { return action; }
    public int getKeyCode() { return code; }
    public int getSource() { return InputDevice.SOURCE_GAMEPAD; }
    public int getDeviceId() { return 1; }
}

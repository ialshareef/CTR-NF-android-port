package dev.ctrnf.testapp;

import android.content.Context;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;

/** External controllers (Bluetooth or USB) as the PS4 pad: Android's gamepad keys and axes become the pad file's
 *  words (button names, lx= ly= rx= ry= l2= r2=), the same words the touch buttons write (Controls.java). The loader
 *  has one pad, so every controller drives player 1. A key may be remapped (settings/gamepad.properties:
 *  <Android key code>=<pad button>); the sticks and triggers keep their axes. */
final class Gamepad {
    /** The pad's buttons a controller key can be given, and "menu" (the app's pause menu). */
    static final String[] BUTTONS = {"cross", "circle", "square", "triangle", "l1", "r1", "l2", "r2", "l3", "r3",
                                     "up", "down", "left", "right", "options", "touchpad", "menu"};
    static final String[] LABELS = {"✕", "○", "□", "△", "L1", "R1", "L2", "R2", "L3", "R3", "▲", "▼", "◀", "▶", "OPTIONS", "TOUCHPAD", "☰"};

    static Map<Integer, String> defaults() {
        Map<Integer, String> m = new LinkedHashMap<>();
        m.put(KeyEvent.KEYCODE_BUTTON_A, "cross");    m.put(KeyEvent.KEYCODE_BUTTON_B, "circle");
        m.put(KeyEvent.KEYCODE_BUTTON_X, "square");   m.put(KeyEvent.KEYCODE_BUTTON_Y, "triangle");
        m.put(KeyEvent.KEYCODE_BUTTON_L1, "l1");      m.put(KeyEvent.KEYCODE_BUTTON_R1, "r1");
        m.put(KeyEvent.KEYCODE_BUTTON_L2, "l2");      m.put(KeyEvent.KEYCODE_BUTTON_R2, "r2");
        m.put(KeyEvent.KEYCODE_BUTTON_THUMBL, "l3");  m.put(KeyEvent.KEYCODE_BUTTON_THUMBR, "r3");
        m.put(KeyEvent.KEYCODE_DPAD_UP, "up");        m.put(KeyEvent.KEYCODE_DPAD_DOWN, "down");
        m.put(KeyEvent.KEYCODE_DPAD_LEFT, "left");    m.put(KeyEvent.KEYCODE_DPAD_RIGHT, "right");
        m.put(KeyEvent.KEYCODE_BUTTON_START, "options"); m.put(KeyEvent.KEYCODE_BUTTON_SELECT, "touchpad");
        m.put(KeyEvent.KEYCODE_BUTTON_MODE, "menu");
        return m;
    }

    static File state(Context c) { return new File(Mods.settingsDir(c), "gamepad.properties"); }
    /** The defaults with the user's changes. */
    static Map<Integer, String> mapping(Context c) {
        Map<Integer, String> m = defaults();
        Properties p = Mods.load(state(c));
        for (String k : p.stringPropertyNames()) {
            try {
                int code = Integer.parseInt(k);
                String v = p.getProperty(k);
                if (v.equals("none")) m.remove(code);
                else if (java.util.Arrays.asList(BUTTONS).contains(v)) m.put(code, v);
            } catch (NumberFormatException ignored) { }
        }
        return m;
    }
    /** Gives `button` to `code` (the key that had it before keeps nothing). */
    static void assign(Context c, int code, String button) throws Exception {
        Properties p = Mods.load(state(c));
        for (Map.Entry<Integer, String> e : mapping(c).entrySet())
            if (e.getValue().equals(button) && e.getKey() != code) p.setProperty(String.valueOf(e.getKey()), "none");
        p.setProperty(String.valueOf(code), button);
        Mods.store(state(c), p);
    }
    static void reset(Context c) { state(c).delete(); }

    static boolean isPad(InputDevice d) {
        if (d == null || d.isVirtual()) return false;
        int s = d.getSources();
        return (s & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (s & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }
    static boolean fromPad(int source) {
        return (source & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (source & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            || (source & InputDevice.SOURCE_DPAD) == InputDevice.SOURCE_DPAD;
    }
    /** The controllers connected now. */
    static List<InputDevice> connected() {
        List<InputDevice> out = new ArrayList<>();
        for (int id : InputDevice.getDeviceIds()) { InputDevice d = InputDevice.getDevice(id); if (isPad(d)) out.add(d); }
        return out;
    }
    static String describe(InputDevice d) {
        return d.getName() + String.format(java.util.Locale.ROOT, " (%04x:%04x)", d.getVendorId(), d.getProductId())
            + (d.isExternal() ? L.t("، خارجي", ", external") : "") + (d.getMotionRange(MotionEvent.AXIS_X) != null ? L.t("، عصا تناظرية", ", analog stick") : "");
    }

    // ---- live state: one per screen ----
    private final Map<Integer, String> map;
    private final TreeSet<String> keys = new TreeSet<>();
    private final float[] axis = new float[6]; // lx ly rx ry l2 r2, -1..1 / 0..1
    private int hatX, hatY;
    int lastDevice = -1;

    Gamepad(Context c) { map = mapping(c); }

    /** A key from a controller: true when it is one of ours (the event is then used up). `menu` runs on "menu". */
    boolean key(KeyEvent e, Runnable menu) {
        String b = map.get(e.getKeyCode());
        if (b == null) return false;
        lastDevice = e.getDeviceId();
        if (b.equals("menu")) { if (e.getAction() == KeyEvent.ACTION_UP && menu != null) menu.run(); return true; }
        if (e.getAction() == KeyEvent.ACTION_DOWN) keys.add(b); else if (e.getAction() == KeyEvent.ACTION_UP) keys.remove(b);
        return true;
    }
    /** Sticks, triggers and the hat of a controller. */
    boolean motion(MotionEvent e) {
        if (!fromPad(e.getSource()) || e.getAction() != MotionEvent.ACTION_MOVE) return false;
        lastDevice = e.getDeviceId();
        InputDevice d = e.getDevice();
        axis[0] = centred(e, d, MotionEvent.AXIS_X);  axis[1] = centred(e, d, MotionEvent.AXIS_Y);
        axis[2] = centred(e, d, MotionEvent.AXIS_Z);  axis[3] = centred(e, d, MotionEvent.AXIS_RZ);
        axis[4] = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE));
        axis[5] = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
        hatX = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_X));
        hatY = Math.round(e.getAxisValue(MotionEvent.AXIS_HAT_Y));
        return true;
    }
    private static float centred(MotionEvent e, InputDevice d, int a) {
        float v = e.getAxisValue(a);
        InputDevice.MotionRange r = d == null ? null : d.getMotionRange(a, e.getSource());
        float flat = r == null ? 0.1f : Math.max(r.getFlat(), 0.1f);
        return Math.abs(v) < flat ? 0 : v;
    }
    void clear() { keys.clear(); java.util.Arrays.fill(axis, 0); hatX = hatY = 0; }

    /** The pad file's words for this state ("" when nothing is held): later words win over the touch buttons'. */
    String words() {
        StringBuilder s = new StringBuilder();
        TreeSet<String> b = new TreeSet<>(keys);
        if (hatX < 0) b.add("left"); if (hatX > 0) b.add("right");
        if (hatY < 0) b.add("up");   if (hatY > 0) b.add("down");
        if (axis[4] > 0.3f) b.add("l2");
        if (axis[5] > 0.3f) b.add("r2");
        for (String x : b) s.append(x).append(' ');
        String[] names = {"lx", "ly", "rx", "ry"};
        for (int i = 0; i < 4; ++i) if (axis[i] != 0) s.append(names[i]).append('=').append(Math.max(0, Math.min(255, Math.round(128 + axis[i] * 127)))).append(' ');
        if (axis[4] > 0.02f) s.append("l2=").append(Math.round(axis[4] * 255)).append(' ');
        if (axis[5] > 0.02f) s.append("r2=").append(Math.round(axis[5] * 255)).append(' ');
        return s.toString().trim();
    }
}

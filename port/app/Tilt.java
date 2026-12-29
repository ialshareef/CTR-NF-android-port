package dev.ctrnf.testapp;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import java.util.Properties;

/** Steering by tilting the phone: its right side down steers right, and the further it is tilted the sharper the turn, up to
 *  the left stick's full travel. The angle is that of the screen's own left-right line against the ground, so it is the same
 *  for a phone held upright like a wheel and for one held flat.
 *
 *  Made to answer at once: the sensor is the phone's gyroscope joined with its accelerometer (Android's game rotation
 *  vector), 200 readings a second, and a real movement passes the filter whole; only the shaking of a hand is smoothed.
 *  Where it goes from here, and what comes before it: Controls.tilt. In a race only (runtime_race_state.c).
 *
 *  The arithmetic is plain Java: tests/launcher/TiltTest.java. */
final class Tilt implements SensorEventListener {
    /** Settings of the app: "1" on; an index into FULL; the player's own straight-ahead angle in degrees. */
    static final String ON = "tilt", FEEL = "tilt_feel", CENTRE = "tilt_centre";
    /** The tilt in degrees that is the stick's full travel: calm, normal, fast. */
    static final float[] FULL = {30, 20, 13};
    static final int NORMAL = 1, NONE = -1, PERIOD_US = 5000; // faster than 200 a second needs a permission
    /** Below DEAD degrees the kart goes straight; the first step after it is FIRST of the travel, or the game would not feel it. */
    static final float DEAD = 1.2f, FIRST = .1f, FAR = 45;

    private final SensorManager sensors;
    private final Sensor sensor;
    private final java.util.function.IntSupplier rotation;
    private final java.util.function.IntConsumer out;
    private final Filter filter = new Filter();
    private boolean on, running;
    private int feel = NORMAL, told = NONE;
    private float centre;

    /** rotation: the screen's (Surface.ROTATION_*); out: the left stick's place from 0 to 255, or NONE. */
    Tilt(Context c, java.util.function.IntSupplier rotation, java.util.function.IntConsumer out) {
        sensors = c.getSystemService(SensorManager.class);
        sensor = find(sensors);
        this.rotation = rotation;
        this.out = out;
    }
    private static Sensor find(SensorManager m) {
        if (m == null) return null;
        for (int type : new int[] {Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER}) {
            Sensor s = m.getDefaultSensor(type);
            if (s != null) return s;
        }
        return null;
    }
    static boolean possible(Context c) { return find(c.getSystemService(SensorManager.class)) != null; }

    static boolean on(Properties app) { return app.getProperty(ON, "0").equals("1"); }
    static int feel(Properties app) {
        try { int i = Integer.parseInt(app.getProperty(FEEL, "" + NORMAL)); return i >= 0 && i < FULL.length ? i : NORMAL; } catch (NumberFormatException e) { return NORMAL; }
    }
    static float centre(Properties app) {
        try { float v = Float.parseFloat(app.getProperty(CENTRE, "0")); return Math.abs(v) <= FAR ? v : 0; } catch (NumberFormatException e) { return 0; } // also for NaN
    }
    static String feelName(int i) {
        return i == 0 ? L.t("هادئة: ميل أوسع", "Calm: a wider tilt") : i == 2 ? L.t("سريعة: يكفي ميل بسيط", "Fast: a small tilt is enough") : L.t("متوسطة", "Medium");
    }
    void load(Properties app) { on = on(app); feel = feel(app); centre = centre(app); }

    /** Whether the game is in front of the player now: the sensor runs only then. */
    void run(boolean front) {
        boolean want = front && on && sensor != null;
        if (want == running) return;
        running = want;
        if (want) { filter.reset(); running = sensors.registerListener(this, sensor, PERIOD_US, 0); }
        else { sensors.unregisterListener(this); tell(NONE); }
    }
    /** The angle the phone is held at now, to be the player's straight ahead; NaN before the first reading. */
    float now() { return running && filter.any ? Math.max(-FAR, Math.min(FAR, filter.value)) : Float.NaN; }

    @Override public void onAccuracyChanged(Sensor s, int accuracy) { }
    @Override public void onSensorChanged(SensorEvent e) {
        if (!running) return;
        float[] v = e.values;
        boolean turned = e.sensor.getType() == Sensor.TYPE_GAME_ROTATION_VECTOR;
        float a = turned ? degrees(2 * (v[0] * v[2] - v[1] * v[3]), 2 * (v[1] * v[2] + v[0] * v[3]), 1 - 2 * (v[0] * v[0] + v[1] * v[1]), rotation.getAsInt())
            : degrees(v[0], v[1], v[2], rotation.getAsInt());
        if (Float.isNaN(a)) return;
        tell(steady(told, axis(filter.next(a, e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) - centre, feel)));
    }
    private void tell(int v) { if (v != told) { told = v; out.accept(v); } }

    // ---- the arithmetic ----
    /** From "up" along the phone's own axes (what an accelerometer at rest shows) to the angle its right side is down, right as the player
     *  sees the screen. NaN: no direction (free fall). */
    static float degrees(float x, float y, float z, int rotation) {
        double all = Math.sqrt(x * x + y * y + z * z);
        if (!(all > .1)) return Float.NaN;
        float right = rotation == 1 ? -y : rotation == 3 ? y : rotation == 2 ? -x : x;
        return (float) -Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, right / all))));
    }
    /** The left stick's place for an angle from straight ahead. */
    static int axis(float degrees, int feel) {
        float far = Math.abs(degrees);
        if (!(far > DEAD)) return 128;
        float part = Math.min(1, FIRST + (1 - FIRST) * (far - DEAD) / (FULL[feel] - DEAD));
        return Math.max(0, Math.min(255, Math.round(128 + Math.signum(degrees) * part * 128)));
    }
    /** One step of 255 is no movement: it would only write the pad file again. The middle and the ends are always reached. */
    static int steady(int told, int now) { return told != NONE && Math.abs(now - told) < 2 && now != 128 && now != 0 && now != 255 ? told : now; }

    /** The nearer a reading is to the last value, the less of it counts: a degree or more counts whole, at once. */
    static final class Filter {
        float value;
        boolean any;
        void reset() { any = false; }
        /** raw: an accelerometer alone, which shakes much more. */
        float next(float a, boolean raw) {
            if (!any) { any = true; return value = a; }
            float d = a - value, share = Math.min(1, Math.max(raw ? .1f : .3f, Math.abs(d) / (raw ? 6 : 1)));
            return value += d * share;
        }
    }
}

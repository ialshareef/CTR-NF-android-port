package dev.ctrnf.testapp;

import java.util.Properties;
import java.util.Random;

/** Steering by tilting the phone (Tilt.java): which way, how far, how fast, and what a shaking hand does. No sensor. */
public class TiltTest {
    static int passed, failed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static void near(double got, double want, double by, String what) { check(Math.abs(got - want) <= by, what + ": " + got + ", expected " + want); }

    /** "Up" along the phone's axes: the screen leaning back from upright by `back`, then its right side turned down by `right` degrees
     *  about the line of sight. rotation as Surface.ROTATION_*: landscape is 1 (the phone's top at the left) or 3. */
    static float[] held(double right, double back, int rotation) {
        double r = Math.toRadians(right), b = Math.toRadians(back);
        double sx = -Math.sin(r) * Math.cos(b), sy = Math.cos(r) * Math.cos(b), z = Math.sin(b); // along the screen's right, its top, out of it
        double x = rotation == 0 ? sx : rotation == 1 ? sy : rotation == 2 ? -sx : -sy, y = rotation == 0 ? sy : rotation == 1 ? -sx : rotation == 2 ? -sy : sx;
        return new float[] {(float) (x * 9.81), (float) (y * 9.81), (float) (z * 9.81)};
    }
    static float degrees(double right, double back, int rotation) { float[] u = held(right, back, rotation); return Tilt.degrees(u[0], u[1], u[2], rotation); }

    public static void main(String[] a) {
        for (int rotation = 0; rotation < 4; ++rotation) {
            for (int d = -60; d <= 60; d += 5) near(degrees(d, 0, rotation), d, .01, "upright, screen turned " + rotation);
            for (int back = 0; back <= 75; back += 15) {
                near(degrees(0, back, rotation), 0, .01, "level is straight, leaning back " + back);
                check(degrees(15, back, rotation) > 0 && degrees(-15, back, rotation) < 0, "right is right, leaning back " + back + ", screen turned " + rotation);
            }
        }
        check(Tilt.degrees(0, 9.81f, 0, 1) > 80, "landscape, the phone's top up: its right side is down");
        check(Tilt.degrees(0, 9.81f, 0, 3) < -80, "the other landscape: its left side is down");
        check(Float.isNaN(Tilt.degrees(0, 0, 0, 1)), "falling: no angle");

        for (int feel = 0; feel < Tilt.FULL.length; ++feel) {
            check(Tilt.axis(0, feel) == 128 && Tilt.axis(1, feel) == 128 && Tilt.axis(-1, feel) == 128, "about level is straight");
            check(Tilt.axis(Tilt.FULL[feel], feel) == 255 && Tilt.axis(-Tilt.FULL[feel], feel) == 0, "full tilt is full travel");
            check(Tilt.axis(80, feel) == 255 && Tilt.axis(-80, feel) == 0, "and no more after it");
            int before = -1;
            for (float d = -40; d <= 40; d += .25f) { int v = Tilt.axis(d, feel); check(v >= before && v >= 0 && v <= 255, "more tilt never turns less"); before = v; }
            for (float d = 0; d <= 40; d += .5f) check(Math.abs(Tilt.axis(d, feel) - 128 + Tilt.axis(-d, feel) - 128) <= 1, "left as right");
            check(Tilt.axis(1.5f, feel) >= 140, "the first step can be felt");
        }
        check(Tilt.axis(10, 0) < Tilt.axis(10, 1) && Tilt.axis(10, 1) < Tilt.axis(10, 2), "calm, medium, fast");
        check(Tilt.axis(Float.NaN, 1) == 128, "no angle is straight");

        // A quick turn of the hands, 200 readings a second: the filter is never more than a reading and a bit behind.
        Tilt.Filter f = new Tilt.Filter();
        f.next(0, false);
        check(f.next(15, false) == 15, "a jump counts at once");
        float worst = 0;
        f.reset();
        for (int i = 0; i <= 40; ++i) { float real = (float) (20 * Math.sin(i / 40.0 * Math.PI / 2)); worst = Math.max(worst, Math.abs(real - f.next(real, false))); }
        check(worst < 1, "20 degrees in 0.2 s: behind by " + worst + " degrees");
        // A hand held still, shaking by a fifth of a degree: the kart does not.
        Random r = new Random(29);
        f.reset(); int told = Tilt.NONE, changes = 0;
        for (int i = 0; i < 2000; ++i) { int v = Tilt.steady(told, Tilt.axis(f.next(8 + (float) r.nextGaussian() * .1f, false), 1)); if (v != told) ++changes; told = v; }
        check(changes < 200, "a still hand: " + changes + " changes in 10 s");
        near(told, Tilt.axis(8, 1), 3, "and the right place");
        check(Tilt.steady(129, 128) == 128 && Tilt.steady(254, 255) == 255 && Tilt.steady(1, 0) == 0 && Tilt.steady(150, 151) == 150 && Tilt.steady(150, 152) == 152, "small steps");

        Properties p = new Properties();
        check(!Tilt.on(p) && Tilt.feel(p) == Tilt.NORMAL && Tilt.centre(p) == 0, "off until the player turns it on");
        p.setProperty(Tilt.FEEL, "7"); p.setProperty(Tilt.CENTRE, "NaN"); check(Tilt.feel(p) == Tilt.NORMAL && Tilt.centre(p) == 0, "damaged settings");
        p.setProperty(Tilt.FEEL, "x"); p.setProperty(Tilt.CENTRE, "200"); check(Tilt.feel(p) == Tilt.NORMAL && Tilt.centre(p) == 0, "and others");
        p.setProperty(Tilt.ON, "1"); p.setProperty(Tilt.FEEL, "2"); p.setProperty(Tilt.CENTRE, "-6.5"); check(Tilt.on(p) && Tilt.feel(p) == 2 && Tilt.centre(p) == -6.5f, "as stored");
        System.out.println("TiltTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

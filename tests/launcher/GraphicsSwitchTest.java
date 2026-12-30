package dev.ctrnf.testapp;

import java.util.Properties;

/** The switches of the Graphics page (Mods.setMotionBlur, setLimit, setPreset): they write only the keys and values
 *  every earlier version reads, whatever was stored before. Run: tests/launcher/run.sh */
public class GraphicsSwitchTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static Properties p(String... kv) { Properties g = new Properties(); for (int i = 0; i < kv.length; i += 2) g.setProperty(kv[i], kv[i + 1]); return g; }

    public static void main(String[] args) {
        for (String preset : Mods.PRESETS) for (String res : Mods.RESOLUTIONS) for (String blur : new String[] {"0", "1"}) {
            Properties g = p("preset", preset, "render_res", res, "motion_blur", blur);
            String was = preset + " " + res + " " + blur, at = Mods.resolution(g);
            boolean before = Mods.motionBlur(g), fast = Mods.limit(g) > 30;
            Mods.setMotionBlur(g, !before);
            check(Mods.resolution(g).equals(at) && Mods.motionBlur(g) == (fast ? before : !before), "motion blur alone changes: " + was + " -> " + g);
            Mods.setMotionBlur(g, before);
            check(Mods.resolution(g).equals(at) && Mods.motionBlur(g) == before, "and back: " + was + " -> " + g);
            for (int[] way : new int[][] {{60}, {45}, {45, 60}, {60, 45}, {45, 60, 45}}) {
            g = p("preset", preset, "render_res", res, "motion_blur", blur);
            String how = was + " by " + java.util.Arrays.toString(way);
            for (int fps : way) {
                Mods.setLimit(g, fps);
                check(Mods.limit(g) == fps && Mods.fps60(g) == (fps == 60) && Mods.resolution(g).equals(Mods.FAST.contains(at) ? at : way[0] == 60 ? "360" : "480") && !Mods.motionBlur(g), fps + " FPS on: " + how + " -> " + g);
            }
            Mods.setLimit(g, 30);
            check(Mods.limit(g) == 30 && g.getProperty(Mods.BEFORE_60) == null, "back to 30: " + how + " -> " + g);
            check(fast ? g.getProperty("preset").equals("performance") : Mods.resolution(g).equals(at) && Mods.motionBlur(g) == before, "the choice before comes back: " + how + " -> " + g);
            }
        }
        // The resolution buttons, from every stored choice.
        for (String preset : Mods.PRESETS) for (String res : Mods.RESOLUTIONS) for (String to : Mods.RESOLUTIONS) {
            Properties g = p("preset", preset, "render_res", res, "motion_blur", "1");
            String was = preset + " " + res + " -> " + to;
            int fps = Mods.limit(g);
            boolean same = Mods.resolution(g).equals(to);
            Properties old = (Properties) g.clone();
            Mods.setResolution(g, to);
            check(Mods.resolution(g).equals(to), "the resolution asked for: " + was + " " + g);
            check(!same || g.equals(old), "the one in use changes nothing: " + was + " " + g);
            check(Mods.limit(g) == (Mods.FAST.contains(to) ? fps : 30), "a low one keeps the frame limit, a higher one is 30: " + was + " " + g);
            if (fps > 30 && !same && Mods.FAST.contains(to)) { Mods.setLimit(g, 30); check(Mods.resolution(g).equals(to) && Mods.limit(g) == 30, "30 FPS then stays at it: " + was + " " + g); }
            if (Mods.limit(g) == 30 && Mods.FAST.contains(to)) for (int f : new int[] {60, 45, 60}) { Mods.setLimit(g, f); check(Mods.resolution(g).equals(to) && Mods.limit(g) == f, f + " FPS at " + to + ": " + was + " " + g); }
        }
        check(Mods.resolution(p("preset", "fps60")).equals("480") && Mods.resolution(p("preset", "fps60", "fast_res", "1080")).equals("480"), "60 FPS stored by an earlier version, or an unknown value: 480p");
        java.util.List<String> shown = new java.util.ArrayList<>(java.util.Arrays.asList(Mods.MAIN));
        shown.addAll(java.util.Arrays.asList(Mods.MORE));
        check(shown.size() == Mods.RESOLUTIONS.length && shown.containsAll(java.util.Arrays.asList(Mods.RESOLUTIONS)), "every resolution has a button");
        Properties g = new Properties();
        Mods.setMotionBlur(g, true); Mods.setLimit(g, 30);
        check(g.isEmpty(), "nothing asked, nothing stored");
        Mods.setMotionBlur(g, false);
        check(g.equals(p("preset", "custom", "render_res", "1080", "motion_blur", "0")), "a new install without blur: " + g);
        Mods.setPreset(g, "quality");
        check(Mods.resolution(g).equals("1440") && Mods.motionBlur(g), "a preset's own values win over custom ones");
        System.out.println("GraphicsSwitchTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

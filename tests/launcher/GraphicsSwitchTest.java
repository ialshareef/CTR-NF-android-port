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
                check(Mods.limit(g) == fps && Mods.fps60(g) == (fps == 60) && Mods.resolution(g).equals("480") && !Mods.motionBlur(g), fps + " FPS on: " + how + " -> " + g);
            }
            Mods.setLimit(g, 30);
            check(Mods.limit(g) == 30 && g.getProperty(Mods.BEFORE_60) == null, "back to 30: " + how + " -> " + g);
            check(fast ? g.getProperty("preset").equals("performance") : Mods.resolution(g).equals(at) && Mods.motionBlur(g) == before, "the choice before comes back: " + how + " -> " + g);
            }
        }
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

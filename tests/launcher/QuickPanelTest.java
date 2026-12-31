package dev.ctrnf.testapp;

/** The quick panel's edge swipe (EdgeSwipe) and what the frame-time graph calls slow, a drop or no reading
 *  (FrameGraph). No Android: which view gets which finger is checked on a phone. Run: tests/launcher/run.sh */
public class QuickPanelTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }

    public static void main(String[] args) {
        // ---- the swipe: 135 px inward, at most 270 px up or down ----
        EdgeSwipe s = new EdgeSwipe(135, 270);
        check(!s.move(0, 0), "no swipe before a finger lands");
        s.down(2470, 600);
        check(!s.move(2400, 610), "a short move is not a swipe");
        check(s.move(2330, 620), "far enough inward: a swipe");
        check(!s.move(2200, 620), "one finger opens the panel once");
        s.down(2470, 600);
        check(!s.move(2465, 900) && !s.move(2200, 600), "a finger that went up or down is no swipe, even when it comes back");
        s.down(2470, 600); s.end();
        check(!s.move(2200, 600), "nothing after the finger left");
        s.down(2470, 600);
        check(!s.move(2479, 600), "outward is not a swipe");
        s.down(2470, 600);
        check(!s.move(2400, 600, 100) && s.move(2330, 600, EdgeSwipe.QUICK), "over a button: a swipe at once is one");
        s.down(2470, 600);
        check(!s.move(2460, 600, EdgeSwipe.QUICK + 1) && !s.move(2200, 600, EdgeSwipe.QUICK + 9), "over a button: a finger that held it first opens nothing");

        // ---- slow frames and drops ----
        float t30 = FrameGraph.target(30), t60 = FrameGraph.target(60);
        check(Math.abs(t30 - 33.33f) < .01 && Math.abs(t60 - 16.67f) < .01 && FrameGraph.target(0) == t30, "target times; an unknown limit is the game's 30");
        check(FrameGraph.level(33.4f, t30) == FrameGraph.GOOD && FrameGraph.level(40, t30) == FrameGraph.GOOD, "30 FPS: usual frames are not marked");
        check(FrameGraph.level(50, t30) == FrameGraph.SLOW, "30 FPS: one missed refresh of a 60 Hz screen is slow");
        check(FrameGraph.level(100, t30) == FrameGraph.DROP && FrameGraph.level(1350, t30) == FrameGraph.DROP, "30 FPS: three frames' time or more is a drop");
        check(FrameGraph.level(33.4f, t60) == FrameGraph.SLOW && FrameGraph.level(17, t60) == FrameGraph.GOOD, "60 FPS: a 33 ms frame is slow there");
        check(FrameGraph.level(0, t30) == FrameGraph.UNKNOWN && FrameGraph.level(-1, t30) == FrameGraph.UNKNOWN
            && FrameGraph.level(Float.NaN, t30) == FrameGraph.UNKNOWN && FrameGraph.level(Float.POSITIVE_INFINITY, t30) == FrameGraph.UNKNOWN, "no reading is not a frame");
        check(FrameGraph.top(t30) >= 99.9f && FrameGraph.level(FrameGraph.top(t30), t30) == FrameGraph.DROP, "a drop reaches the top of the graph");

        FrameGraph g = new FrameGraph(new float[] {0, 33.3f, 33.4f, 51, Float.NaN, 120, 34}, t30);
        check(g.frames == 5 && g.slow == 1 && g.drops == 1 && g.worst == 120, "counts leave out what is no reading: " + g.frames + " " + g.slow + " " + g.drops + " " + g.worst);
        FrameGraph none = new FrameGraph(new float[0], t30);
        check(none.frames == 0 && none.worst == 0, "no frames: nothing counted");

        // ---- pauses, and the measured size ----
        FrameGraph.Pauses p = new FrameGraph.Pauses();
        check(!p.covers(5000, 0), "no pause: a 5 s frame is a drop");
        p.add(8000, 100000);
        check(!p.covers(33.4f, 100500) && p.covers(8021, 101000) && !p.covers(8021, 101000), "the frame that spans a pause is left out, once");
        p.add(3000, 200000); p.add(4000, 201000);
        check(p.covers(7100, 202000) && !p.covers(4000, 202000), "two pauses inside one frame");
        p.add(200, 300000);
        check(!p.covers(250, 305001), "a pause without its frame is forgotten: a later drop is counted");
        p.add(3, 400000);
        check(!p.covers(120, 400500), "a pause of a few ms hides nothing");

        // ---- the FPS number: a fall at once, a rise eased ----
        FrameGraph.Smooth n = new FrameGraph.Smooth();
        check(n.next(30, 250) == 30 && n.next(27.4f, 250) == 27.4f && n.next(9, 250) == 9, "every fall shows at once and in full");
        float up = n.next(30, 250);
        check(up > 9 && up < 30, "a rise is eased: " + up);
        check(n.next(8, 250) == 8, "a fall during a rise too");
        boolean above = false; float v = 0;
        for (int i = 0; i < 12; ++i) { v = n.next(30, 250); above |= v > 30; }
        check(!above && v == 30, "it reaches the real number within 3 s and never goes over it: " + v);
        n.next(10, 250);
        check(n.next(30, 1500) == 30, "after a gap the real number at once");
        n.reset();
        check(n.next(12, 250) == 12, "after a pause the real number at once");
        check("1280x720".equals(FrameGraph.renderSize("FSR 1: display pass upscale 1280x720 -> 1920x1080")), "size from the display pass");
        check("1920x1080".equals(FrameGraph.renderSize("Depth target: a pass clears stencil with writes off; given a writable layout (1920x1080, first time)")), "size from the depth pass");
        check(FrameGraph.renderSize("Output size 1920x1080 (default)") == null && FrameGraph.renderSize("FSR 1: display pass upscale ?") == null, "the output size is not the render size");

        check(FrameGraph.noTemperature("pm8550b-ibat-lvl0") && FrameGraph.noTemperature("vbat") && FrameGraph.noTemperature("pm8550-bcl-lvl1") && FrameGraph.noTemperature("socd")
            && !FrameGraph.noTemperature("cpu-1-0-0") && !FrameGraph.noTemperature("skin-msm-therm") && !FrameGraph.noTemperature("battery"), "current and voltage zones are no temperatures");

        System.out.println("QuickPanelTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

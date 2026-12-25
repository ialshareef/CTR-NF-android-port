package dev.ctrnf.testapp;

/** Where the game draws its race display, as parts of its 16:9 picture (left, top, right, bottom from 0 to 1), read off
 *  pictures of a single-player race. The measurement panel keeps clear of these areas (PanelLayout), and the flash
 *  detector watches those that hold still (FlashDetector). Split screen and other modes put them elsewhere. */
final class Hud {
    static final float[][] AREAS = {
        {.038f, .052f, .197f, .137f}, // time
        {.450f, .030f, .550f, .190f}, // the item held
        {.650f, .052f, .742f, .142f}, // Wumpa Fruit
        {.845f, .050f, .955f, .150f}, // lap
        {.042f, .338f, .108f, .783f}, // standings
        {.038f, .800f, .122f, .957f}, // place
        {.826f, .482f, .912f, .800f}, // map
        {.788f, .845f, .957f, .957f}, {.940f, .690f, .957f, .850f}, // the boost meter
    };
    /** The road ahead and the kart: not the race display, but the last place for a panel. */
    static final float[] MIDDLE = {.38f, .30f, .62f, .90f};

    /** An area on the screen: src (in a picture of bw x bh) is shown in dst, as Display.rects gives them. */
    static float[] onScreen(float[] a, float bw, float bh, float[] src, float[] dst) {
        float kx = (dst[2] - dst[0]) / (src[2] - src[0]), ky = (dst[3] - dst[1]) / (src[3] - src[1]);
        return new float[] {dst[0] + (a[0] * bw - src[0]) * kx, dst[1] + (a[1] * bh - src[1]) * ky, dst[0] + (a[2] * bw - src[0]) * kx, dst[1] + (a[3] * bh - src[1]) * ky};
    }
}

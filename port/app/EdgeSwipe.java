package dev.ctrnf.testapp;

/** The rule of the quick panel's gesture: one finger that lands on the right edge and moves inward, mostly level. */
final class EdgeSwipe {
    private final float inward, drift;
    private float x, y;
    private boolean live;

    /** inward: how far the finger must move to the left; drift: how far up or down it may go meanwhile (pixels). */
    EdgeSwipe(float inward, float drift) { this.inward = inward; this.drift = drift; }

    void down(float x, float y) { this.x = x; this.y = y; live = true; }
    void end() { live = false; }
    /** True once, when the swipe is complete. A finger that strays up or down is no swipe until it lands again. */
    boolean move(float nx, float ny) {
        if (!live) return false;
        if (Math.abs(ny - y) > drift) { live = false; return false; }
        if (x - nx < inward) return false;
        live = false;
        return true;
    }
}

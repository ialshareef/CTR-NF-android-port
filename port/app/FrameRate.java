package dev.ctrnf.testapp;

import java.util.ArrayDeque;

/** The game's speed from the count of the frames it has handed to the app (BbPresent), for the seconds in which its own
 *  "Frame stats" line (every 5 s, and the first one after a pause holds the pause) says nothing yet. Only frames that
 *  arrived after reset() count: the first may have been on its way when the game was stopped, so the time runs from the
 *  one after it. Before a full second of frames there is no number. No Android classes, so that it is tested on a computer. */
final class FrameRate {
    /** Nanoseconds: the shortest time worth a number, the longest looked back on, and when no new frame means it stands still. */
    static final long LEAST = 1000000000L, SPAN = 2000000000L, STILL = 500000000L;
    private final ArrayDeque<long[]> seen = new ArrayDeque<>(); // {frames so far, when seen}
    private long count = -1;
    private boolean moving;

    void reset() { seen.clear(); count = -1; moving = false; }
    /** Frames are coming: look often, so that each one's time is known well. */
    boolean moving() { return moving; }
    /** The number of frames so far, looked at now. */
    void at(long frames, long now) {
        if (count < 0 || frames < count) { reset(); count = frames; return; }
        if (frames == count) return;
        count = frames;
        if (!moving) { moving = true; return; }
        seen.add(new long[] {frames, now});
        while (seen.size() > 2) {
            long[] oldest = seen.poll();
            if (now - seen.peek()[1] < SPAN) { seen.addFirst(oldest); break; }
        }
    }
    /** Frames a second; -1: not known yet. */
    float fps(long now) {
        if (seen.size() < 2) return -1;
        long[] a = seen.peekFirst(), b = seen.peekLast();
        long time = (now - b[1] > STILL ? now : b[1]) - a[1];
        return time < LEAST ? -1 : (b[0] - a[0]) * 1e9f / time;
    }
}

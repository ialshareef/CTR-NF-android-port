package dev.ctrnf.testapp;

/** The game's frame log and the presenter count frames each in its own way. Their times between frames are the same frames seen
 *  twice, so the log's line of a picture is found by laying one row of times over the other. Only a clear match counts:
 *  when all frames are alike there is none, and the reading is then N/A. */
final class FrameMatch {
    /** gaps: times between pictures at the presenter; log: the log's frame times. Returns the index in log of gaps[0], or -1. */
    static int find(float[] gaps, float[] log) {
        int n = gaps.length;
        if (n < 20 || log.length < n) return -1;
        double best = Double.MAX_VALUE, second = Double.MAX_VALUE;
        int at = -1;
        for (int s = 0; s + n <= log.length; ++s) {
            double sum = 0;
            for (int i = 0; i < n; ++i) sum += Math.min(20, Math.abs(gaps[i] - log[s + i]));
            sum /= n;
            if (sum < best) { second = best; best = sum; at = s; } else if (sum < second) second = sum;
        }
        return best < 3 && second > best + .2 && second > 1.3 * best ? at : -1;
    }
}

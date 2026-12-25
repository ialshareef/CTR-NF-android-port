package dev.ctrnf.testapp;

/** What the frame-time graph says about the frames it shows. Every value is a frame time the game's own log wrote. */
final class FrameGraph {
    static final int UNKNOWN = -1, GOOD = 0, SLOW = 1, DROP = 2;
    /** The time shown: the frames of the last 8 s, by their own times. */
    static final float WINDOW_MS = 8000;
    /** In a list of frame times: here the app held the game (a pause). It is no frame and has no time. */
    static final float PAUSE = Float.NaN;
    /** The width of a break in the lines (a pause, a reading that is missing), as time on the graph. */
    static final float BREAK_MS = 160;

    /** The time one frame should take at this frame limit. */
    static float target(int fpsLimit) { return 1000f / (fpsLimit > 0 ? fpsLimit : 30); }
    /** SLOW: at least 1.4 times the target (the frame missed its turn on the screen); DROP: at least 3 times. */
    static int level(float ms, float target) {
        if (Float.isNaN(ms) || Float.isInfinite(ms) || ms <= 0) return UNKNOWN;
        return ms >= 3 * target ? DROP : ms >= 1.4f * target ? SLOW : GOOD;
    }
    /** The top of the graph: a DROP reaches it. */
    static float top(float target) { return 3 * target; }

    /** Frames per second of one frame: 1000 / its own time, nothing averaged. A missing reading stays missing. */
    static float fps(float ms) { return level(ms, 1) == UNKNOWN ? Float.NaN : 1000 / ms; }
    /** The top of the FPS scale: the limit's line lies at 4/5 of the height, the time's line at 1/3, so they do not cover each other. */
    static float fpsTop(float target) { return 1.25f * 1000 / target; }

    /** The newest entries that fill the window (WINDOW_MS), oldest first. */
    static float[] window(java.util.List<Float> all) {
        int from = all.size();
        for (float ms = 0; from > 0 && ms < WINDOW_MS; --from) ms += span(all.get(from - 1));
        float[] out = new float[all.size() - from];
        for (int i = 0; i < out.length; ++i) out[i] = all.get(from + i);
        return out;
    }
    private static float span(float ms) { return level(ms, 1) == UNKNOWN ? BREAK_MS : ms; }

    /** Both lines on one time axis: entry i is shown from x0[i] to x1[i] at the heights ms[i] and fps[i]; level UNKNOWN: a break in
     *  both. The right edge is now: waitMs without a new frame leave that much of it empty. Each frame is as wide as it
     *  was long, so a long one is seen as long, and its FPS falls for just that time. */
    static final class Plot { float[] x0, x1, ms, fps; int[] level; }
    static Plot plot(float[] frames, float target, float waitMs, float left, float top, float right, float bottom) {
        int n = frames.length;
        Plot p = new Plot();
        p.x0 = new float[n]; p.x1 = new float[n]; p.ms = new float[n]; p.fps = new float[n]; p.level = new int[n];
        float x = right - Math.min(right - left, waitMs * (right - left) / WINDOW_MS);
        for (int i = n - 1; i >= 0; --i) {
            p.level[i] = level(frames[i], target);
            p.x1[i] = x;
            p.x0[i] = x = Math.max(left, x - span(frames[i]) * (right - left) / WINDOW_MS);
            if (p.level[i] == UNKNOWN) { p.ms[i] = p.fps[i] = Float.NaN; continue; }
            p.ms[i] = bottom - (bottom - top) * Math.min(1, frames[i] / top(target));
            p.fps[i] = bottom - (bottom - top) * Math.min(1, fps(frames[i]) / fpsTop(target));
        }
        return p;
    }

    /** The app's own pauses: the frame that was on its way when the game was stopped carries the whole pause in its
     *  time, and that is no drop. Pause lengths go in when the game continues; that frame is then left out once. A pause
     *  with no such frame (a very short one, or one while nothing was drawn) is forgotten soon, so that it can
     *  never take a real drop out later. */
    static final class Pauses {
        static final long KEEP_MS = 5000; // the frame log comes in batches of about a second, and is read once a second
        private final java.util.ArrayDeque<Float> waiting = new java.util.ArrayDeque<>();
        private long last;
        synchronized void add(float ms, long nowMs) { if (nowMs - last > KEEP_MS) waiting.clear(); last = nowMs; if (ms >= 10) waiting.add(ms); }
        synchronized boolean covers(float frameMs, long nowMs) {
            if (nowMs - last > KEEP_MS) waiting.clear();
            if (waiting.isEmpty() || frameMs < waiting.peek()) return false;
            for (float left = frameMs; !waiting.isEmpty() && waiting.peek() <= left; ) left -= waiting.poll(); // several within one frame
            return true;
        }
    }

    /** The FPS number on the panel: a fall shows at once and in full, only a rise is eased in over about a second. The
     *  graph, its marks and its counts never pass through here. */
    static final class Smooth {
        private float shown = -1;
        void reset() { shown = -1; }
        float next(float real, long elapsedMs) {
            if (shown < 0 || real <= shown || elapsedMs > 1000 || real - shown < .1f) shown = real;
            else shown += (real - shown) * Math.min(1f, elapsedMs / 500f);
            return shown;
        }
    }

    /** Thermal zones that hold no temperature: the battery's current, voltage and charge limits (ibat, vbat, bcl, soc). */
    static boolean noTemperature(String zone) { return zone.contains("ibat") || zone.contains("vbat") || zone.contains("bcl") || zone.startsWith("soc"); }

    /** The size the engine says it renders at, from its own output line ("... 1280x720 ..."), or null. The display
     *  pass (it appears when the picture is scaled up) is preferred to the first depth pass. */
    static String renderSize(String line) {
        String key = line.startsWith("FSR 1: display pass upscale ") ? "upscale " : line.startsWith("Depth target: ") ? "writable layout (" : null;
        int at = key == null ? -1 : line.indexOf(key);
        if (at < 0) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d{3,5}x\\d{3,5})\\b").matcher(line.substring(at + key.length()));
        return m.find() ? m.group(1) : null;
    }

    int frames, slow, drops;
    float worst;
    FrameGraph(float[] ms, float target) {
        for (float f : ms) {
            int l = level(f, target);
            if (l == UNKNOWN) continue;
            ++frames;
            if (l == SLOW) ++slow;
            if (l == DROP) ++drops;
            worst = Math.max(worst, f);
        }
    }
}

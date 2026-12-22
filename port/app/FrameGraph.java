package dev.ctrnf.testapp;

/** What the frame-time graph says about the frames it shows. Every value is a frame time the game's own log wrote. */
final class FrameGraph {
    static final int UNKNOWN = -1, GOOD = 0, SLOW = 1, DROP = 2;
    /** Frames shown: about 8 s at 30 FPS. */
    static final int FRAMES = 240;

    /** The time one frame should take at this frame limit. */
    static float target(int fpsLimit) { return 1000f / (fpsLimit > 0 ? fpsLimit : 30); }
    /** SLOW: at least 1.4 times the target (the frame missed its turn on the screen); DROP: at least 3 times. */
    static int level(float ms, float target) {
        if (Float.isNaN(ms) || Float.isInfinite(ms) || ms <= 0) return UNKNOWN;
        return ms >= 3 * target ? DROP : ms >= 1.4f * target ? SLOW : GOOD;
    }
    /** The top of the graph: a DROP reaches it. */
    static float top(float target) { return 3 * target; }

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

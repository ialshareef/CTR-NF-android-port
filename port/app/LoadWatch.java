package dev.ctrnf.testapp;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Follows the game's own lines about loading a level, and tells a load that can never end from one that is only long:
 *    "LOADING LEVEL: 'octane/t929_x/t929_x'"            it begins
 *    "Required file "..." for chunk ... failed to load" what is missing (or "Chunk info file "...")
 *    "[Streaming] Failed to load chunk '...'"           a part of the level failed: the engine does not try again
 *    "level finished loading in 4.90 secs"              it ended
 *  A failure is a part that failed and a level that has not finished 45 s after it: the rule of OCTR's load guard on the PC
 *  (runtime_load_guard.c). The phone's loader does not have that guard, so it is followed here; its own line counts too. A
 *  load without a failed part is never called stuck, however long: it is noted in the log each minute. Nothing is ended here;
 *  the player decides. No Android classes: tests/launcher/LoadWatchTest.java. */
final class LoadWatch {
    /** A load that cannot end. mod: the name of the mod that brings the level, "" for the game's own. */
    static final class Failure {
        final String level, chunk, file, mod;
        Failure(String level, String chunk, String file, String mod) { this.level = level; this.chunk = chunk; this.file = file; this.mod = mod; }
    }
    /** Archives that mods of this start bring (lower case, "t929_x.pak") -> the mod's name. */
    final Map<String, String> brought = new TreeMap<>();
    private static final long WAIT = 45_000;
    private String level, chunk = "", file = "";
    private boolean named; // a required file was named: the first counts
    private long since, noted, paused, pausedAt = -1, failed = -1; // failed: when a part failed, in time that was not paused

    private static String between(String s, String from, String to) {
        int a = s.indexOf(from);
        if (a < 0) return "";
        a += from.length();
        int b = s.indexOf(to, a);
        return b < 0 ? s.substring(a) : s.substring(a, b);
    }
    /** The mod that brings a level ("octane/t929_x/t929_x"), or "". */
    String mod(String level) { return brought.getOrDefault(level.substring(level.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT) + ".pak", ""); }

    /** One line of the game's output, at a time in ms. A failure, once for each load, or null. */
    synchronized Failure line(String s, long now) {
        if (s.startsWith("LOADING LEVEL: '")) { level = between(s, "'", "'"); since = noted = now; paused = 0; failed = -1; chunk = file = ""; named = false; if (pausedAt >= 0) pausedAt = now; return null; }
        if (level == null) return null;
        if (s.contains("level finished loading")) { level = null; return null; }
        if (s.contains(" failed to load")) {
            if (s.contains("Required file \"")) { if (!named) file = between(s, "Required file \"", "\""); named = true; }
            else if (file.isEmpty()) file = between(s, "Chunk info file \"", "\""); // the list of the level's parts itself
        }
        if (failed < 0 && s.contains("[Streaming] Failed to load chunk '")) { chunk = between(s, "chunk '", "'"); failed = now - paused; }
        if (!s.startsWith("Load guard: '") || !s.contains("' cannot finish loading: ")) return null;
        Failure f = new Failure(level, between(s, "chunk '", "'"), between(s, "(it needs \"", "\""), mod(level));
        level = null; // said once; a level that begins later is watched again
        return f;
    }
    /** Asked now and then: the failure, once for each load, when a part of the level failed long enough ago. */
    synchronized Failure due(long now) {
        if (level == null || failed < 0 || pausedAt >= 0 || now - paused - failed < WAIT) return null;
        Failure f = new Failure(level, chunk, file, mod(level));
        level = null;
        return f;
    }
    /** The time the game is stopped by the app does not count as loading. */
    synchronized void paused(boolean on, long now) {
        if (on && pausedAt < 0) pausedAt = now;
        else if (!on && pausedAt >= 0) { paused += now - pausedAt; pausedAt = -1; }
    }
    /** Something for the log when a load goes on (once a minute), or null. */
    synchronized String note(long now) {
        if (level == null || failed >= 0 || pausedAt >= 0) return null;
        long took = now - since - paused;
        if (now - noted < 60_000 || took < 60_000) return null;
        noted = now;
        String m = mod(level);
        return "still loading " + level + (m.isEmpty() ? "" : " (mod " + m + ")") + " after " + took / 1000 + " s; the game has reported no failure";
    }
}

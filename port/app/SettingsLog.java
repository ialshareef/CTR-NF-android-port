package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.TreeMap;
import java.util.TreeSet;

/** Who changed a setting, and when: settings-changes.log beside the settings folder (on this phone only). One line for
 *  every key that Mods.store changes, with the code that asked for it and the last touch before it (a finger on the
 *  screen, or a touch made by software). A file that differs from what the app last wrote was changed from outside
 *  (adb, a file manager, a restored copy), and that is written too when the app next sees it. Never stops a save. */
final class SettingsLog {
    static final String NAME = "settings-changes.log";
    static final int MAX = 64 * 1024;
    private static volatile String touch;
    private static volatile long touchNs;
    /** The last finger that landed on one of the app's screens. */
    static void touched(String what) { touch = what; touchNs = System.nanoTime(); }
    static void touched(android.app.Activity where, android.view.MotionEvent e) {
        if (e.getActionMasked() != android.view.MotionEvent.ACTION_DOWN && e.getActionMasked() != android.view.MotionEvent.ACTION_POINTER_DOWN) return;
        int i = e.getActionIndex();
        touched(source(e) + " at " + Math.round(e.getX(i)) + "," + Math.round(e.getY(i)) + " in " + where.getClass().getSimpleName());
    }
    private static String source(android.view.MotionEvent e) {
        android.view.InputDevice d = e.getDevice();
        return d == null || d.isVirtual() ? "software" : "screen " + d.getName();
    }
    /** A finger that landed while a popup was open. A popup is a window of its own: Android gives its touches to it alone,
     *  never to the screen behind it, so none is counted twice. The place is the screen's, not the popup's. */
    static void touchedPopup(String where, android.view.MotionEvent e) {
        if (e.getActionMasked() != android.view.MotionEvent.ACTION_DOWN && e.getActionMasked() != android.view.MotionEvent.ACTION_POINTER_DOWN) return;
        int i = e.getActionIndex();
        touched(source(e) + " at " + Math.round(e.getRawX(i)) + "," + Math.round(e.getRawY(i)) + " in a popup of " + where);
    }

    /** The log for a file in the settings folder (or a folder inside it); null: not a setting. */
    static File log(File f) {
        for (File p = f.getAbsoluteFile().getParentFile(); p != null; p = p.getParentFile())
            if (p.getName().equals("settings") && p.getParentFile() != null) return new File(p.getParentFile(), NAME);
        return null;
    }
    static String sum(Properties p) { return String.format("%08x", new TreeMap<Object, Object>(p).toString().hashCode()); }

    static synchronized void stored(File f, Properties before, Properties after) {
        try {
            File log = log(f);
            if (log == null) return;
            StringBuilder s = new StringBuilder(outside(log, f, before));
            String who = null;
            TreeSet<String> keys = new TreeSet<>(before.stringPropertyNames());
            keys.addAll(after.stringPropertyNames());
            for (String k : keys) {
                String a = before.getProperty(k), b = after.getProperty(k);
                if (java.util.Objects.equals(a, b)) continue;
                if (who == null) who = caller() + lastTouch();
                s.append(line(f, k + ": " + value(k, a) + " -> " + value(k, b) + " | " + who, sum(after)));
            }
            append(log, s.toString());
        } catch (Exception ignored) { }
    }
    /** Looks at a file without changing it: notes a change made outside the app. */
    static synchronized void look(File f) {
        try {
            File log = log(f);
            if (log != null && f.isFile()) append(log, outside(log, f, Mods.load(f)));
        } catch (Exception ignored) { }
    }

    private static String outside(File log, File f, Properties now) throws Exception {
        String last = lastSum(log, f), sum = sum(now);
        if (sum.equals(last) || last == null && now.isEmpty()) return "";
        return line(f, last == null ? "first seen" : "changed outside the app | file time " + time(f.lastModified()), sum);
    }
    private static String line(File f, String what, String sum) { return time(System.currentTimeMillis()) + " " + f.getName() + " " + what + " #" + sum + "\n"; }
    private static String time(long ms) { return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date(ms)); }
    private static String lastSum(File log, File f) throws Exception {
        if (!log.isFile()) return null;
        List<String> lines = Files.readAllLines(log.toPath(), StandardCharsets.UTF_8);
        for (int i = lines.size() - 1; i >= 0; --i) {
            String l = lines.get(i);
            if (l.length() > 24 && l.startsWith(f.getName() + " ", 24) && l.lastIndexOf('#') > 0) return l.substring(l.lastIndexOf('#') + 1).trim();
        }
        return null;
    }
    /** Folders, long values and the player's name stay out of the log: only that they changed. */
    private static String value(String key, String v) {
        if (v == null) return "(none)";
        return v.length() > 24 || key.equals(PlayerName.KEY) || v.indexOf('/') >= 0 ? "(not shown)" : v.replaceAll("[\\r\\n#]", " ");
    }
    /** The app's settings for a report that others read: without where the game's folders are, and without the player's name. */
    static java.util.TreeMap<String, String> forReport(java.util.Properties app) {
        java.util.TreeMap<String, String> m = new java.util.TreeMap<>();
        for (String k : app.stringPropertyNames()) {
            String v = app.getProperty(k);
            boolean place = k.endsWith("_where") || k.endsWith("_tree") || k.endsWith("_doc") || k.endsWith("_uri") || k.endsWith("_id") || k.endsWith("_dest") || k.equals("game_dir");
            m.put(k, v.isEmpty() ? v : k.equals(PlayerName.KEY) || place || v.indexOf('/') >= 0 ? "(not shown)" : v);
        }
        return m;
    }
    private static String caller() {
        StringBuilder s = new StringBuilder();
        int n = 0;
        for (StackTraceElement e : new Throwable().getStackTrace()) {
            String c = e.getClassName();
            if (!c.startsWith("dev.ctrnf.testapp.") || c.endsWith(".SettingsLog") || c.endsWith(".Mods") && e.getMethodName().equals("store")) continue;
            s.append(n == 0 ? "by " : " < ").append(c.substring("dev.ctrnf.testapp.".length())).append('.').append(e.getMethodName());
            if (++n == 3) break;
        }
        return s.toString();
    }
    private static String lastTouch() {
        return touch == null ? " | no touch yet" : String.format(Locale.US, " | last touch %.1f s before: %s", (System.nanoTime() - touchNs) / 1e9, touch);
    }
    private static void append(File log, String s) throws Exception {
        if (s.isEmpty()) return;
        byte[] add = s.getBytes(StandardCharsets.UTF_8);
        if (log.length() + add.length > MAX) { // the newer half stays
            byte[] old = Files.readAllBytes(log.toPath());
            int from = old.length / 2;
            while (from < old.length && old[from - 1] != '\n') ++from;
            try (FileOutputStream o = new FileOutputStream(log)) { o.write(old, from, old.length - from); }
        }
        try (FileOutputStream o = new FileOutputStream(log, true)) { o.write(add); }
    }
}

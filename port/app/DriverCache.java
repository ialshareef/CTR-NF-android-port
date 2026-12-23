package dev.ctrnf.testapp;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Set;

/** One shader cache per GPU driver. The graphics library clears the whole cache of an edition when the driver's abilities differ from
 *  those it was built with (PipelineCache::WarmUp), so trying another driver once would cost the player the cache of many races.
 *  Before a start, the cache of the driver used last is set aside and the one of the driver to be used is put in its place, by renames.
 *
 *    user/cache/TITLE                     the cache the library uses (ShaderCache.folder)
 *    user/driver-cache/TITLE/now          whose it is; "a>b" while changing from a to b
 *    user/driver-cache/TITLE/of-DRIVER    those set aside
 *
 *  Changing a>b: note "a>b"; the live folder becomes of-a (an empty of-a when there was none, so that its presence always means "this step
 *  is done"); of-b becomes the live folder; note "b". A change that was cut off is finished at the next start.
 *  Plain Java (tests/launcher/DriverCacheTest.java). */
final class DriverCache {
    private DriverCache() { }
    private static File home(File user, String title) { return new File(user, "driver-cache/" + title); }
    private static File aside(File user, String title, String driver) { return new File(home(user, title), "of-" + driver); }
    private static File note(File user, String title) { return new File(home(user, title), "now"); }

    /** Whose cache is in place; null: never noted. */
    static String now(File user, String title) {
        try { String s = new String(Files.readAllBytes(note(user, title).toPath()), StandardCharsets.UTF_8).trim(); return s.isEmpty() ? null : s; }
        catch (IOException e) { return null; }
    }
    private static void write(File user, String title, String s) throws IOException {
        File f = note(user, title), t = new File(f.getPath() + ".new");
        Files.write(t.toPath(), s.getBytes(StandardCharsets.UTF_8));
        Files.move(t.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Puts `driver`'s cache in place. `earlier`: the driver used before the first note (null: the same one). Returns whether anything
     *  moved. */
    static boolean use(File user, String title, String driver, String earlier) throws IOException {
        if (!title.matches("CUSA\\d{5}") || !driver.matches("[a-z0-9_-][a-z0-9_.-]*")) throw new IOException("driver cache: " + title + " " + driver);
        if (!home(user, title).isDirectory() && !home(user, title).mkdirs()) throw new IOException("driver cache folder");
        String now = now(user, title);
        if (now == null) now = earlier != null && earlier.matches("[a-z0-9_-][a-z0-9_.-]*") ? earlier : driver;
        else if (now.contains(">")) { String[] p = now.split(">"); move(user, title, p[0], p[1]); now = p[1]; }
        if (now.equals(driver)) { if (!driver.equals(now(user, title))) write(user, title, driver); return false; }
        delete(aside(user, title, now)); // cannot be: its cache is the live one
        write(user, title, now + ">" + driver);
        move(user, title, now, driver);
        return true;
    }
    private static void move(File user, String title, String from, String to) throws IOException {
        File live = ShaderCache.folder(user, title), old = aside(user, title, from), next = aside(user, title, to);
        if (!old.exists()) {
            if (live.exists()) Files.move(live.toPath(), old.toPath(), StandardCopyOption.ATOMIC_MOVE);
            else if (!old.mkdir()) throw new IOException("driver cache folder");
        }
        if (next.exists()) {
            live.getParentFile().mkdirs();
            Files.move(next.toPath(), live.toPath(), StandardCopyOption.ATOMIC_MOVE);
        }
        write(user, title, to);
        String[] in = old.list();
        if (in != null && in.length == 0) old.delete();
    }
    /** Deletes the set-aside caches of drivers that are no longer installed, of every edition. */
    static void sweep(File user, Set<String> installed) {
        File[] titles = new File(user, "driver-cache").listFiles();
        if (titles == null) return;
        for (File t : titles) {
            String now = now(user, t.getName());
            if (now == null || now.contains(">")) continue; // a change that was cut off is finished first (use)
            File[] in = t.listFiles((d, n) -> n.startsWith("of-"));
            if (in != null) for (File f : in) if (!installed.contains(f.getName().substring(3))) delete(f);
        }
    }
    static void delete(File f) {
        if (java.nio.file.Files.isSymbolicLink(f.toPath())) { f.delete(); return; }
        File[] in = f.listFiles();
        if (in != null) for (File x : in) delete(x);
        f.delete();
    }
}

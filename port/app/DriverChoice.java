package dev.ctrnf.testapp;

import java.io.File;
import java.util.Properties;
import java.util.Set;

/** Which driver the next start uses, and what follows when one fails.
 *    settings/driver.properties   active: bundled, system, or an added driver's id; missing: not chosen
 *    drivers/tries.properties     trying: the driver of a start that has not shown a picture yet; losses: starts in a row in which the
 *                                 GPU stopped while playing; bundled.status, system.status, ... for these two what
 *                                 driver.properties of an added driver holds: ok or failed, error, gpu
 *  Plain Java (tests/launcher/DriverChoiceTest.java); Game.java tells it what happened.
 *
 *  Falling back: an added driver or the phone's own -> the bundled one, where that one knows the GPU (bundledFits);
 *  otherwise -> the phone's own. The bundled driver on a GPU it knows is never left by itself: on the phone this was made on, the
 *  phone's own driver is the one the game stops with. */
final class DriverChoice {
    static final String BUNDLED = "bundled", SYSTEM = "system", INTERRUPTED = "the last try stopped before its first picture", LOST = "the GPU stopped twice in a row while playing";
    private final File state, home, tries;
    DriverChoice(File state, File home) { this.state = state; this.home = home; tries = new File(home, "tries.properties"); }

    private Properties load() { return Mods.load(tries); }
    private void store(Properties p) { try { home.mkdirs(); Mods.store(tries, p); } catch (Exception ignored) { } }
    private void choose(String id) throws Exception {
        Properties p = Mods.load(state);
        if (id == null) p.remove("active"); else p.setProperty("active", id);
        Mods.store(state, p);
        p = load();
        p.remove("trying");
        p.setProperty("losses", "0");
        store(p);
    }
    boolean installed(String id) { return id.equals(BUNDLED) || id.equals(SYSTEM) || DriverStore.library(home, id) != null; }

    /** The driver of the next start. Without a choice of the player's: the bundled one, or the phone's own on a GPU that the bundled
     *  one cannot drive. */
    String active(boolean bundledFits) {
        String a = Mods.load(state).getProperty("active");
        return a != null && installed(a) ? a : bundledFits ? BUNDLED : SYSTEM;
    }
    void set(String id) throws Exception {
        if (!installed(id)) throw new Exception(id);
        choose(id);
    }

    Properties facts(String id) {
        if (!id.equals(BUNDLED) && !id.equals(SYSTEM)) return Mods.load(new File(new File(home, id), DriverStore.META));
        Properties p = load(), out = new Properties();
        for (String k : new String[] {"status", "error", "gpu"}) if (p.getProperty(id + "." + k) != null) out.setProperty(k, p.getProperty(id + "." + k));
        return out;
    }
    String status(String id) { return facts(id).getProperty("status", "untested"); }
    private void mark(String id, String status, String error, String gpu) {
        boolean own = !id.equals(BUNDLED) && !id.equals(SYSTEM);
        File f = own ? new File(new File(home, id), DriverStore.META) : tries;
        if (own && !f.isFile()) return;
        Properties p = Mods.load(f);
        String at = own ? "" : id + ".";
        p.setProperty(at + "status", status);
        if (error != null) p.setProperty(at + "error", error); else p.remove(at + "error");
        if (gpu != null) p.setProperty(at + "gpu", gpu);
        try { Mods.store(f, p); } catch (Exception ignored) { }
    }

    /** What became of a driver, for the player: `from` failed for `why`, the next start uses `to` (null: the same). */
    static final class Fall {
        final String from, why, to;
        Fall(String from, String why, String to) { this.from = from; this.why = why; this.to = to; }
    }
    /** Before a start. A try that never ended (the phone restarted, or the app was closed, before the first picture) counts as
     *  failed first; then the result is in fall. The driver to use is active() afterwards. */
    Fall fall;
    String next(boolean bundledFits) {
        fall = null;
        String a = active(bundledFits), trying = load().getProperty("trying");
        if (a.equals(trying) && !a.equals(BUNDLED)) { fall = failed(a, INTERRUPTED, null, bundledFits); ended(false); a = active(bundledFits); }
        return a;
    }
    /** The game is about to be started with it (written before the start: the phone may go down with it). */
    void trying(String id) {
        Properties p = load();
        p.setProperty("trying", id);
        store(p);
    }
    /** Its first picture. */
    void worked(String id, String gpu) {
        mark(id, "ok", null, gpu);
        Properties p = load();
        p.remove("trying");
        store(p);
    }
    /** No picture. */
    Fall failed(String id, String why, String gpu, boolean bundledFits) {
        mark(id, "failed", why, gpu);
        return fallTo(id, why, bundledFits);
    }
    private Fall fallTo(String id, String why, boolean bundledFits) {
        Properties p = load();
        String to = id.equals(BUNDLED) ? bundledFits ? null : SYSTEM : bundledFits ? BUNDLED : id.equals(SYSTEM) ? null : SYSTEM;
        if (id.equals(BUNDLED) && "failed".equals(p.getProperty("system.status"))) to = null; // both failed here: no going to and fro
        p.remove("trying");
        p.setProperty("losses", "0");
        store(p);
        if (to != null) try { choose(to); } catch (Exception ignored) { }
        return new Fall(id, why, to);
    }
    /** The GPU stopped while playing. The first time only counts; the second in a row leaves the driver. */
    Fall lost(String id, boolean bundledFits) {
        Properties p = load();
        int n = 1;
        try { n += Integer.parseInt(p.getProperty("losses", "0")); } catch (NumberFormatException ignored) { }
        p.setProperty("losses", String.valueOf(n));
        store(p);
        if (n < 2 || id.equals(BUNDLED) && bundledFits) return null;
        mark(id, "failed", LOST, null);
        return fallTo(id, LOST, bundledFits);
    }
    /** The player left the game; `drew`: after a picture. */
    void ended(boolean drew) {
        Properties p = load();
        p.remove("trying");
        if (drew) p.setProperty("losses", "0");
        store(p);
    }
    /** An added driver is taken away; if it was in use, the choice goes back to none. */
    void remove(String id) throws Exception {
        if (id.equals(Mods.load(state).getProperty("active"))) choose(null);
        DriverStore.remove(home, id);
    }
    Set<String> all() { Set<String> s = DriverStore.ids(home); s.add(BUNDLED); s.add(SYSTEM); return s; }
}

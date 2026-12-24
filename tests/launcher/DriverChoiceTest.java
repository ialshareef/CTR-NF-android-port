package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;
import java.util.Properties;

/** The chosen driver is kept, and what follows when one fails (DriverChoice.java): back to the bundled driver, or to the phone's own where the
 *  bundled one does not know the GPU; no going to and fro. Each step reads the files anew, as a restarted app does.
 *  Run: tests/launcher/run.sh */
public class DriverChoiceTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static File root, state, home;
    static DriverChoice app() { return new DriverChoice(state, home); }
    static String start(DriverChoice c, boolean bundledFits) { String a = c.next(bundledFits); c.trying(a); return a; } // as Game does
    static String add(String mesa) throws Exception { return DriverStore.install(home, DriverStore.open("t" + mesa + ".so", DriverStoreTest.turnip(mesa, "FD750")), new Properties(), null); }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        root = Files.createTempDirectory("choice").toFile();
        state = new File(root, "settings/driver.properties"); home = new File(root, "drivers");
        state.getParentFile().mkdirs();
        try {
            check(app().active(true).equals("bundled") && app().active(false).equals("system"), "nothing chosen: the bundled driver, or the phone's own on a GPU it does not know");
            Files.write(state.toPath(), "active=bundled\n".getBytes()); // as earlier versions of the app wrote it
            check(app().active(true).equals("bundled") && app().active(false).equals("bundled"), "a choice of an earlier version is read");
            String a = add("26.2.3"), b = add("27.0.0");
            app().set(a);
            check(app().active(true).equals(a) && app().status(a).equals("untested"), "the choice is kept");
            try { app().set("nothing-there"); check(false, "chose a driver that is not there"); } catch (Exception e) { check(app().active(true).equals(a), "a driver that is not there cannot be chosen"); }

            // works
            check(start(app(), true).equals(a), "the start uses it");
            app().worked(a, "Turnip 750");
            check(app().status(a).equals("ok") && app().facts(a).getProperty("gpu").equals("Turnip 750"), "marked as working");
            app().ended(true);
            DriverChoice c = app();
            check(start(c, true).equals(a) && c.fall == null, "and used again");
            app().ended(false);

            // no picture
            app().set(b);
            start(app(), true);
            DriverChoice.Fall f = app().failed(b, Drivers.NO_PICTURE, null, true);
            check(f.from.equals(b) && f.to.equals("bundled") && app().active(true).equals("bundled") && app().status(b).equals("failed") && app().facts(b).getProperty("error").equals(Drivers.NO_PICTURE), "no picture: marked, back to the bundled driver");
            check(app().status(a).equals("ok") && DriverStore.ids(home).size() == 2, "the others stay as they are");

            // the phone restarted, or the app was closed, before the first picture
            app().set(b);
            start(app(), true);
            c = app();
            check(start(c, true).equals("bundled") && c.fall != null && c.fall.from.equals(b) && c.fall.why.equals(DriverChoice.INTERRUPTED), "a try that never ended counts as failed");
            c = app();
            check(start(c, true).equals("bundled") && c.fall == null, "the bundled driver is not left for that");
            app().ended(false);
            app().set(b); start(app(), true); app().ended(false); // the player left before the first picture
            c = app();
            check(start(c, true).equals(b) && c.fall == null, "leaving before the first picture is not a failure");

            app().ended(false);
            app().next(true); c = app();
            check(c.next(true).equals(b) && c.fall == null, "a start that never got as far as the game is not a failure");

            // the GPU stops while playing
            app().worked(b, null);
            check(app().lost(b, true) == null && app().active(true).equals(b), "one stop only counts");
            start(app(), true); app().worked(b, null); app().ended(true);
            check(app().lost(b, true) == null, "a good run in between starts the count again");
            f = app().lost(b, true);
            check(f != null && f.to.equals("bundled") && app().active(true).equals("bundled") && app().status(b).equals("failed"), "two in a row: back to the bundled driver");
            check(app().lost("bundled", true) == null && app().lost("bundled", true) == null && app().lost("bundled", true) == null && app().active(true).equals("bundled"), "the bundled driver on a GPU it knows is never left");

            // the phone's own
            app().set("system");
            check(start(app(), true).equals("system"), "the phone's own driver can be chosen");
            f = app().failed("system", "x", null, true);
            check(f.to.equals("bundled") && app().active(true).equals("bundled") && app().status("system").equals("failed"), "and falls back to the bundled one");

            // a GPU that the bundled driver does not know
            Files.delete(state.toPath()); new File(home, "tries.properties").delete();
            app().set(a);
            f = app().failed(a, "x", null, false);
            check(f.to.equals("system") && app().active(false).equals("system"), "there the phone's own is the fallback");
            f = app().failed("system", "x", null, false);
            check(f.to == null && app().active(false).equals("system"), "nothing is left to fall back to: it stays");
            app().set("bundled");
            f = app().failed("bundled", "x", null, false);
            check(f.to == null && app().active(false).equals("bundled"), "both failed: no going to and fro");
            app().set(a);
            check(app().failed(a, "x", null, false).to.equals("system"), "an added one still falls back to the phone's own");

            // removed
            app().set(a);
            app().remove(a);
            check(app().active(true).equals("bundled") && DriverStore.ids(home).toString().equals("[" + b + "]"), "removing the one in use goes back to the bundled driver");
            app().set(b);
            DriverCache.delete(new File(home, b)); // its files are gone
            check(app().active(true).equals("bundled") && app().active(false).equals("system"), "a driver whose files are gone is not used");
            check(!new String(Files.readAllBytes(state.toPath())).contains("trying") && !new String(Files.readAllBytes(state.toPath())).contains("losses"), "the settings file holds the choice only");
        } finally { DriverCache.delete(root); }
        System.out.println("DriverChoiceTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

package dev.ctrnf.testapp;

/** Which added Turnip is older than the bundled one (Drivers.older), for the note in the driver list; an unknown version
 *  is never called older. Run: tests/launcher/run.sh */
public class DriverVersionTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    public static void main(String[] args) {
        String ours = "26.3.2";
        for (String v : new String[] {"25.2.0", "26.3.1", "26.3", "26.2.9", "9.9.9", "25.2.0-devel"}) check(Drivers.older(v, ours), v + " is older");
        for (String v : new String[] {"26.3.2", "26.3.10", "26.4.0", "26.4.0-devel", "27.0", "100.0.0"}) check(!Drivers.older(v, ours), v + " is not older");
        for (String v : new String[] {"", null, "?", "unknown", "Vulkan 1.4.315", "v25.2.0-R8", "99999999999.1"}) {
            check(!Drivers.older(v, ours), "unknown version " + v + " gets no note");
            check(!Drivers.older(ours, v), "no note when the bundled version is unknown (" + v + ")");
        }
        System.out.println("DriverVersionTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

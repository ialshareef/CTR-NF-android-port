package dev.ctrnf.testapp;

import java.util.Arrays;
import java.util.List;

/** The launcher by controller (PadFocus): which item has the focus after a page is rebuilt, and which page L1 and R1
 *  turn to. The keys and the frame are checked on a phone. Run: tests/launcher/run.sh */
public class PadFocusTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    public static void main(String[] args) {
        List<String> page = Arrays.asList("Menu", "Play", "720p", "Delete", "900p", "Delete", "Restore");
        check(PadFocus.find(page, "900p", 4) == 4, "the same item in the same place");
        check(PadFocus.find(page, "900p", 2) == 4, "an item that moved");
        check(PadFocus.find(page, "Delete", 5) == 5 && PadFocus.find(page, "Delete", 3) == 3 && PadFocus.find(page, "Delete", 6) == 5, "of two with one name, the nearest");
        check(PadFocus.find(page, "Hide", 2) == 2, "a button whose name changed: its place");
        check(PadFocus.find(page, "Gone", 40) == 6, "a shorter page: its last item");
        check(PadFocus.find(Arrays.asList("", "", "x"), "", 1) == 1, "items without a name: the place");
        check(PadFocus.find(Arrays.asList(), "Play", 3) == -1, "an empty page has none");
        for (boolean mirrored : new boolean[] {false, true}) for (int n = 0; n < 5; ++n) {
            int next = PadFocus.page(n, 5, true, mirrored);
            check(next == (mirrored ? n + 4 : n + 1) % 5, "R1 goes to the page drawn at the right, mirrored " + mirrored);
            check(PadFocus.page(next, 5, false, mirrored) == n, "L1 comes back");
        }
        System.out.println("PadFocusTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

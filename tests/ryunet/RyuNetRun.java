package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One start as the app would make it, for ryunet_test.py: PORT FILES NAME ANDROID_ID, or "refuses HOST...". Prints KEY=value. */
final class RyuNetRun {
    public static void main(String[] a) throws Exception {
        if (a[0].equals("refuses")) {
            for (int i = 1; i < a.length; ++i) try { new RyuNet(a[i], 8080, new File("x"), ""); System.out.println(a[i] + " TAKEN"); } catch (java.io.IOException e) { System.out.println(a[i] + " refused"); }
            return;
        }
        RyuNet r = new RyuNet("127.0.0.1", Integer.parseInt(a[0]), new File(a[1]), RyuNet.machine(a[3]));
        List<String> notes = new ArrayList<>();
        try {
            for (Map.Entry<String, String> e : r.prepare(a[2], "clean", notes).entrySet()) System.out.println(e.getKey() + "=" + e.getValue());
            Files.write(new File(a[1], "host_overrides.json").toPath(), r.overrides().getBytes("UTF-8"));
        } catch (java.io.IOException e) { System.out.println("STOPPED=" + e.getMessage()); }
        for (String n : notes) System.out.println("NOTE=" + n);
    }
}

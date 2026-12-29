package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** The two halves of an online start as OnlineStart joins them, for start_test.py: the server first, then the files.
 *  PORT FILES NAME SCRIPT OCTR GAME OUT TITLE. Prints KEY=value as the game gets them. */
final class StartRun {
    public static void main(String[] a) throws Exception {
        RyuNet r = new RyuNet("127.0.0.1", Integer.parseInt(a[0]), new File(a[1]), RyuNet.machine("a1b2c3d4e5f60718"));
        List<String> notes = new ArrayList<>();
        Map<String, String> got = r.prepare(a[2], OnlineContent.MODIFIED, notes), env = new LinkedHashMap<>();
        env.put("BB_LANGUAGE", "1");
        env.putAll(RyuNet.forScripts(got));
        OnlinePrep.Place at = new OnlinePrep.Place(new File(a[3]), new File(a[4]), new File(a[6]), a[7]);
        at.game = new File(a[5]);
        File eboot = new File(at.game, "eboot.bin");
        at.stamp = eboot.length() + " " + eboot.lastModified();
        try (FileInputStream in = new FileInputStream(eboot)) {
            at.eboot = in.getChannel();
            OnlinePrep.Result files = OnlinePrep.run(Arrays.asList("python3", "-I"), null, at, env, r.items, 150, l -> { }, n -> { }, new AtomicBoolean());
            got.putAll(files.env);
            notes.addAll(files.notes);
        }
        for (Map.Entry<String, String> e : got.entrySet()) System.out.println(e.getKey() + "=" + e.getValue());
        for (String n : notes) System.out.println("NOTE=" + n);
    }
}

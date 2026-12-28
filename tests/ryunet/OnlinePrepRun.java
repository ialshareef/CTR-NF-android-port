package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** OnlinePrep on a computer:  OnlinePrepRun SCRIPT OCTR GAME OUT TITLE ELF_OF_OCTR REQUEST.json [THE_APP'S_CODE_CHANGES...]
 *  REQUEST: one of prep_test.py's, for its env and items. */
final class OnlinePrepRun {
    public static void main(String[] a) throws Exception {
        Map<String, Object> q = MiniJson.object(MiniJson.parse(new String(Files.readAllBytes(new File(a[6]).toPath()), "UTF-8")));
        Map<String, String> env = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : MiniJson.object(q.get("env")).entrySet()) env.put(e.getKey(), (String) e.getValue());
        File out = new File(a[3]);
        String[] line = {""};
        int[] percent = {0};
        OnlinePrep.Place at = place(new File(a[0]), a, out);
        for (String wrong : new String[] {"import sys; sys.exit(3)", "print('no answer')", "import time; time.sleep(9)"}) {
            File bad = new File(out.getPath() + "-bad.py");
            Files.write(bad.toPath(), wrong.getBytes());
            try {
                OnlinePrep.run(Arrays.asList("python3", "-I"), null, place(bad, a, out), env, MiniJson.object(q.get("items")), 1, l -> { }, n -> { }, new AtomicBoolean());
                throw new AssertionError("taken: " + wrong);
            } catch (java.io.IOException e) { System.out.println("ok    refused: " + e.getMessage()); }
        }
        System.out.println((same(new File(out, "eboot.elf"), new File(a[5])) ? "ok  " : "FAIL") + "  eboot.elf is OCTR's");
        OnlinePrep.Result r = OnlinePrep.run(Arrays.asList("python3", "-I"), null, at, env, MiniJson.object(q.get("items")), 150, l -> line[0] = l, n -> { if (n < percent[0]) throw new AssertionError("back to " + n); percent[0] = n; }, new AtomicBoolean());
        System.out.println((percent[0] == 100 ? "ok  " : "FAIL") + "  progress to " + percent[0]);
        try { OnlinePrep.run(Arrays.asList("python3", "-I"), null, at, env, MiniJson.object(q.get("items")), 150, l -> { }, n -> { }, new AtomicBoolean(true)); System.out.println("FAIL  not stopped"); }
        catch (java.io.IOException e) { System.out.println("ok    refused: " + e.getMessage()); }
        System.out.println((r.notes.isEmpty() && r.env.size() > 9 && r.code.length() > 24 ? "ok  " : "FAIL") + "  " + a[4] + ": " + r.env.size() + " values, code " + r.code.length() + ", notes " + r.notes + ", files " + r.env.get("BB_ONLINE_CONTENT") + ", rules " + r.env.get("BB_ITEM_RULES_ID"));
        for (int i = 7; i < a.length; ++i) {
            File mine = new File(a[i]), both = new File(out, "both.bin");
            Mods.joinCode(mine, r.code, both);
            int n = Mods.readPatch(both).size(), one = Mods.readPatch(r.code).size(), two = Mods.readPatch(mine).size();
            System.out.println((n == one + two ? "ok  " : "FAIL") + "  with " + mine.getName() + ": " + one + " + " + two + " changes, none on the same bytes");
        }
        try { Mods.joinCode(r.code, r.code, new File(out, "both.bin")); System.out.println("FAIL  the same bytes twice"); }
        catch (Exception e) { System.out.println("ok    refused: " + e.getMessage()); }
    }
    private static OnlinePrep.Place place(File script, String[] a, File out) throws Exception {
        OnlinePrep.Place p = new OnlinePrep.Place(script, new File(a[1]), out, a[4]);
        File eboot = new File(a[2], "eboot.bin");
        p.game = new File(a[2]); p.eboot = new FileInputStream(eboot).getChannel(); p.stamp = eboot.length() + " " + eboot.lastModified();
        return p;
    }
    private static boolean same(File x, File y) throws Exception {
        try (FileInputStream p = new FileInputStream(x); FileInputStream q = new FileInputStream(y)) {
            return p.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, x.length()).equals(q.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, y.length()));
        }
    }
}

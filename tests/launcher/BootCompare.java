package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Runs the app's "Prepare game files" (GamePrep) on a real game, for comparing the result with OCTR's own tools: see
 *  boot-compare.sh. Arguments: the game folder, port/app, an empty output folder. Not a test by itself: needs a game. */
public class BootCompare {
    static String read(File f) throws Exception { return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8); }
    public static void main(String[] a) throws Exception {
        File game = new File(a[0]), boot = new File(a[1], "boot"), out = new File(a[2]), work = new File(a[2] + "-work");
        GamePrep.Parts p = new GamePrep.Parts();
        String title = String.valueOf(GameInfo.readSfo(Files.readAllBytes(new File(game, "sce_sys/param.sfo").toPath())).get("TITLE_ID"));
        p.names = read(new File(boot, "import-symbols.txt"));
        p.unlock = read(new File(boot, "unlock-" + title + ".xml"));
        p.madeBy = "BootCompare";
        GamePrep.Source s = path -> { File f = new File(game, path); return f.isFile() ? new FileInputStream(f) : null; };
        boolean ok = true;
        for (String want : new String[] {"made made made", "kept kept kept", "same same same"}) {
            long t = System.nanoTime();
            GamePrep.Report r = GamePrep.run(s, p, out, work, want.startsWith("same"));
            String got = r.boot + " " + r.graphics + " " + r.mod;
            System.out.printf("%s: %s in %.1f s %s%n", title, got, (System.nanoTime() - t) / 1e9, r.problem);
            ok &= got.equals(want);
        }
        System.exit(ok ? 0 : 1);
    }
}

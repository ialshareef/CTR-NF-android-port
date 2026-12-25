package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Makes a real mod package from a real game folder, for mod-compare.sh (not a test by itself: it needs both).
 *  Arguments: package.zip, game folder, title ID, output folder, and a file with one set of options per line (a=b c=d). */
public class ModCompare {
    public static void main(String[] a) throws Exception {
        File out = new File(a[3]), game = new File(a[1]);
        long t0 = System.nanoTime();
        ModPackage.Added added = ModPackage.unpack(new File(a[0]), new File(out, "package"));
        System.out.printf("added %s %s for %s in %d ms%n", added.pack.id, added.pack.version, added.titles, (System.nanoTime() - t0) / 1000000);
        String sha = Importer.sha256(new File(game, "eboot.bin"));
        int n = 0;
        List<String> sets = new ArrayList<>(Files.readAllLines(new File(a[4]).toPath(), StandardCharsets.UTF_8));
        for (String line : sets) {
            Map<String, String> v = new HashMap<>();
            for (String w : line.trim().split(" ")) if (w.contains("=")) v.put(w.substring(0, w.indexOf('=')), w.substring(w.indexOf('=') + 1));
            t0 = System.nanoTime();
            ModBuild.make(added.pack, added.dir, added.pack.chosen(v), a[2], sha, p -> { File f = new File(game, p); return f.isFile() ? new FileInputStream(f) : null; },
                new File(out, "made-" + n), new File(out, "work"));
            System.out.printf("options %d made in %d ms%n", n++, (System.nanoTime() - t0) / 1000000);
        }
    }
}

package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;

/** Mods in RAR files through the app's own steps with the real reader: rar.sh gives it READER and the files. */
public class RarTry {
    public static void main(String[] a) throws Exception {
        File t = Files.createTempDirectory("ctr-rar").toFile();
        boolean ok = true;
        try {
            for (int i = 1; i < a.length; ++i) {
                File rar = new File(a[i]), zip = new File(t, "mod.zip");
                long from = System.nanoTime();
                try {
                    ModRar.toZip(new File(a[0]), rar, zip, ModPackage.MAX_MEMBERS, ModPackage.MAX_BYTES, 0);
                    long read = System.nanoTime();
                    ModPackage.Added m = ModPackage.unpack(zip, new File(t, "mod"), rar.getName());
                    System.out.println(rar.getName() + ": " + m.pack.name + " " + m.pack.version + ", " + m.pack.files.size() + " files, " + zip.length() + " bytes, read in " + (read - from) / 1000000 + " ms, checked in " + (System.nanoTime() - read) / 1000000 + " ms");
                } catch (Exception e) { ok = false; System.out.println(rar.getName() + ": " + e.getMessage()); }
            }
        } finally { Saves.deleteTree(t); }
        System.exit(ok ? 0 : 1);
    }
}

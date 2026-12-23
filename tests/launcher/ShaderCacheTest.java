package dev.ctrnf.testapp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Date;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** The shader cache as a file (ShaderCache): out and back the same, and every damaged, foreign or cut-short file refused
 *  with the present cache untouched. Made-up files only. Run: tests/launcher/run.sh */
public class ShaderCacheTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    static byte[] words(int... w) { ByteBuffer b = ByteBuffer.allocate(4 * w.length).order(ByteOrder.LITTLE_ENDIAN); for (int x : w) b.putInt(x); return b.array(); }
    static byte[] profile(int gpu, int padding) {
        byte[] p = new byte[76];
        Arrays.fill(p, 0, 63, (byte) gpu);
        p[63] = (byte) padding;
        System.arraycopy(words(9, 11, 7), 0, p, 64, 12);
        return p;
    }
    static void put(File d, String n, byte[] b) throws IOException { d.mkdirs(); Files.write(new File(d, n).toPath(), b); }
    static Map<String, String> tree(File d) throws IOException {
        Map<String, String> m = new TreeMap<>();
        File[] k = d.listFiles();
        if (k != null) for (File f : k) m.put(f.getName(), Arrays.toString(Files.readAllBytes(f.toPath())));
        return m;
    }
    static final String M = "0x00000000000000aa.meta", S = "0x00000000000000bb_0.spv", G = "g_0x00000000000000cc.key", C = "c_0x00000000000000dd.key";
    static void fill(File d, int seed) throws IOException {
        put(d, "profile.bin", profile(1, seed));
        put(d, M, words(9, 11, seed));
        put(d, S, words(0x07230203, 0x10600, 0, seed, 0, 1));
        put(d, G, words(7, 0, seed));
        put(d, C, words(7, 1, seed));
    }
    static byte[] export(File d, String title) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        ShaderCache.export(d, title, "1.1.0", new Date(0), b, null);
        return b.toByteArray();
    }
    interface Change { byte[] of(String name, byte[] data); }
    /** The zip again, each entry through c (null leaves it out), then an extra entry if named. */
    static byte[] change(byte[] zip, Change c, String extra) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip)); ZipOutputStream out = new ZipOutputStream(b)) {
            boolean first = true;
            for (ZipEntry e; (e = in.getNextEntry()) != null; first = false) {
                byte[] d = c.of(e.getName(), in.readAllBytes());
                if (d != null) { out.putNextEntry(new ZipEntry(e.getName())); out.write(d); }
                if (first && extra != null) { out.putNextEntry(new ZipEntry(extra)); out.write(words(9, 11, 0)); }
            }
        }
        return b.toByteArray();
    }
    static File live, base;
    static void refused(byte[] file, String title, String why, String what) throws Exception {
        Map<String, String> before = tree(live);
        try {
            ShaderCache.stage(new ByteArrayInputStream(file), title, live, null);
            check(false, what + ": accepted");
        } catch (IOException e) { check(e.getMessage().contains(why), what + ": said \"" + e.getMessage() + "\""); }
        check(tree(live).equals(before) && live.getParentFile().list().length == 1, what + ": something changed");
    }

    public static void main(String[] args) throws Exception {
        base = Files.createTempDirectory("cache").toFile();
        String us = GameInfo.USA, eu = GameInfo.EUROPE;
        File from = new File(base, "a/" + us);
        live = ShaderCache.folder(new File(base, "user"), us);
        fill(from, 5);
        Map<String, String> own = tree(from);
        put(from, "0x00000000000000aa.meta.tmp", words(1));            // a write in progress
        put(from, "0x00000000000000ee.meta", words(8, 11, 0));         // of an older format
        put(from, "0x00000000000000ef_0.spv", words(0, 0, 0, 0, 0));   // damaged
        byte[] zip = export(from, us);

        // out and back, over another cache and into none
        fill(live, 6);
        put(live, "0x0000000000000099.meta", words(9, 11, 1));
        ShaderCache.Info m = ShaderCache.stage(new ByteArrayInputStream(zip), us, live, null);
        check(m.files == 5 && m.app.equals("1.1.0") && m.title.equals(us) && m.bytes > 0, "what the file says");
        check(!tree(live).equals(own), "nothing replaced before the yes");
        ShaderCache.put(live);
        check(tree(live).equals(own), "the cache is the exported one, not merged, without foreign files");
        check(live.getParentFile().list().length == 1, "nothing left beside it");
        Saves.deleteTree(live);
        ShaderCache.stage(new ByteArrayInputStream(zip), us, live, null);
        ShaderCache.put(live);
        check(tree(live).equals(own), "into an empty place");
        check(Arrays.equals(export(live, us), zip), "exported again: the same file");

        // given up, or cut short between the renames
        ShaderCache.stage(new ByteArrayInputStream(zip), us, live, null);
        ShaderCache.recover(live);
        check(tree(live).equals(own) && live.getParentFile().list().length == 1, "given up: as before");
        live.renameTo(new File(live.getPath() + ".old"));
        ShaderCache.recover(live);
        check(tree(live).equals(own), "cut short: the previous cache is back");

        // refused
        refused(zip, eu, "other edition", "the other edition's file");
        refused(new byte[0], us, "Not a CTR port", "an empty file");
        refused("hello, not a zip".getBytes(), us, "Not a CTR port", "not a zip");
        refused(change(zip, (n, d) -> d, "../evil.meta"), us, "damaged", "a path out of the folder");
        refused(change(zip, (n, d) -> n.equals("profile.bin") ? null : d, null), us, "Not a CTR port", "no profile");
        refused(change(zip, (n, d) -> n.equals(ShaderCache.LIST) ? null : d, null), us, "incomplete", "no list");
        refused(change(zip, (n, d) -> n.equals(M) ? null : d, null), us, "damaged", "a file missing");
        refused(change(zip, (n, d) -> d, "0x00000000000000fe.meta"), us, "incomplete", "a file not listed");
        refused(change(zip, (n, d) -> n.equals(M) ? words(9, 11, 77) : d, null), us, "damaged", "contents that do not match the list");
        refused(change(zip, (n, d) -> n.equals(S) ? words(1, 2, 3, 4, 5, 6) : d, null), us, "damaged", "SPIR-V without its magic");
        refused(change(zip, (n, d) -> n.equals("profile.bin") ? profile(2, 5) : d, null), us, "another GPU", "another GPU");
        refused(change(zip, (n, d) -> n.equals(S) ? new byte[(int) ShaderCache.MAX_FILE + 1] : d, null), us, "larger", "a file far too large");
        for (int cut = 1; cut < zip.length; cut += Math.max(1, zip.length / 97)) {
            Map<String, String> before = tree(live);
            try {
                ShaderCache.stage(new ByteArrayInputStream(zip, 0, cut), us, live, null);
                ShaderCache.recover(live); // only the zip's own index was missing: every file was there and matched
                check(cut > zip.length - 600, "cut at " + cut + " accepted");
            } catch (IOException e) { check(tree(live).equals(before), "cut at " + cut); }
        }
        int same = 0;
        for (int at = 0; at < zip.length; at += 7) { // one byte changed anywhere: refused, or what comes out is the same
            byte[] b = zip.clone();
            b[at] ^= 0x15;
            try {
                ShaderCache.stage(new ByteArrayInputStream(b), us, live, null);
                boolean ok = tree(new File(live.getPath() + ".importing")).equals(own);
                check(ok, "byte " + at + " changed: other contents accepted");
                ++same;
            } catch (IOException e) { ++passed; }
            ShaderCache.recover(live);
        }
        check(same < zip.length / 7, "damage is noticed");
        check(ShaderCache.same(profile(1, 0), profile(1, 9)) && !ShaderCache.same(profile(1, 0), profile(3, 0)), "the padding byte does not count, the rest does");
        try { export(new File(base, "none"), us); check(false, "an empty cache exported"); }
        catch (IOException e) { check(e.getMessage().contains("no shader cache"), "nothing to export: " + e.getMessage()); }
        check(ShaderCache.fileName(eu, new Date(0)).matches("CTR-port-shader-cache-EU-19[67]\\d-\\d\\d-\\d\\d\\.zip"), "the file's name");

        Saves.deleteTree(base);
        System.out.println("ShaderCacheTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

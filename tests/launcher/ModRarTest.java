package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** RAR files made into ZIP files (ModRar.java), with a stand-in for the program that reads them: what it says is taken only when it is
 *  whole. The program itself is tried by tests/launcher/rar.sh. Run: tests/launcher/run.sh */
public class ModRarTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final byte[] V4 = {'R', 'a', 'r', '!', 0x1a, 7, 0, 0, 0, 0x73, 0, 0, 13, 0}, V5 = {'R', 'a', 'r', '!', 0x1a, 7, 1, 0, 0, 0, 0, 0, 3, 1, 0, 0, 0, 0};

    static byte[] n32(int v) { return new byte[] {(byte) v, (byte) (v >> 8), (byte) (v >> 16), (byte) (v >> 24)}; }
    static byte[] join(byte[]... parts) { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] p : parts) o.write(p, 0, p.length); return o.toByteArray(); }
    static byte[] ascii(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    static byte[] file(String name, byte[]... pieces) {
        byte[] b = join(ascii("F"), n32(ascii(name).length), ascii(name));
        for (byte[] p : pieces) b = join(b, n32(p.length), p);
        return join(b, n32(0));
    }
    static byte[] with(byte[] b, int at, int v) { byte[] c = b.clone(); c[at] = (byte) v; return c; }

    static File t;
    /** The error, or null; the program gives `out`, says `err` and ends with `code`. */
    static String run(byte[] rar, byte[] out, String err, int code, int files, long max, long spare) throws Exception {
        Files.write(new File(t, "a.rar").toPath(), rar);
        Files.write(new File(t, "out").toPath(), out);
        File p = new File(t, "program");
        Files.write(p.toPath(), ascii("#!/bin/sh\necho ran >> '" + t + "/ran'\ncat '" + t + "/out'\nprintf '" + err + "' >&2\nexit " + code + "\n"));
        p.setExecutable(true);
        try { ModRar.toZip(p, new File(t, "a.rar"), new File(t, "a.zip"), files, max, spare); return null; }
        catch (IOException e) { check(!new File(t, "a.zip").exists(), "nothing left: " + e.getMessage()); return String.valueOf(e.getMessage()); }
    }
    static String run(byte[] out, String err, int code) throws Exception { return run(V5, out, err, code, 100, 1 << 24, 0); }
    static void has(String what, String said, String part) { check(said != null && said.contains(part), what + ": " + said); }
    static Map<String, byte[]> zip() throws IOException {
        Map<String, byte[]> m = new TreeMap<>();
        try (ZipFile z = new ZipFile(new File(t, "a.zip"))) { for (ZipEntry e : Collections.list(z.entries())) m.put(e.getName(), z.getInputStream(e).readAllBytes()); }
        return m;
    }

    public static void main(String[] a) throws Exception {

        t = Files.createTempDirectory("ctr-rar").toFile();
        try {
            byte[] big = new byte[1 << 20];
            new java.util.Random(5).nextBytes(big);
            for (byte[] v : List.of(V4, V5)) {
                check(run(v, join(file("mod\\archives\\x.pak", big, big, ascii("end")), file("mod/اسم.txt"), ascii("E")), "", 0, 2, 2 * big.length + 3, 0) == null, "two files");
                Map<String, byte[]> m = zip();
                check(m.keySet().equals(java.util.Set.of("mod/archives/x.pak", "mod/اسم.txt")) && java.util.Arrays.equals(m.get("mod/archives/x.pak"), join(big, big, ascii("end"))) && m.get("mod/اسم.txt").length == 0, "the same names and bytes: " + m.keySet());
                check(ModRar.is(new File(t, "a.rar")), "known as RAR");
            }
            check(!ModRar.is(new File(t, "a.zip")) && !ModRar.is(new File(t, "ran")) && ModRar.named("a.RAR") && !ModRar.named("rar.zip"), "others are not");
            byte[] one = file("a.pak", ascii("abc"));
            has("a password", run(new byte[0], "", 3), "password");
            has("damage while a file is read", run(java.util.Arrays.copyOf(one, one.length - 2), "File CRC error", 4), "File CRC error");
            has("damage after whole files", run(one, "Truncated", 4), "Truncated");
            has("the program killed", run(one, "", 134), "code 134");
            has("no end mark though it says all is well", run(one, "", 0), "damaged");
            has("an end mark though it failed", run(join(one, ascii("E")), "late", 4), "late");
            has("nonsense", run(ascii("hello"), "", 0), "damaged");
            has("a name without end", run(join(ascii("F"), n32(1 << 30)), "", 0), "damaged");
            has("no name", run(join(ascii("F"), n32(0)), "", 0), "damaged");
            has("a piece with a made-up length", run(join(ascii("F"), n32(1), ascii("a"), n32(-1)), "", 0), "damaged");
            has("the same name twice", run(join(one, one, ascii("E")), "", 0), "damaged");
            has("too many files", run(V5, join(one, file("b"), ascii("E")), "", 0, 1, 99, 0), "too many files");
            has("too large", run(V5, join(one, ascii("E")), "", 0, 9, 2, 0), "too large");
            has("no room", run(V5, join(one, ascii("E")), "", 0, 9, 99, Long.MAX_VALUE), "Not enough storage");
            new File(t, "ran").delete();
            has("RAR 4, one part of several", run(with(V4, 10, 1), new byte[0], "", 0, 9, 99, 0), "split");
            has("RAR 5, one part of several", run(with(V5, 15, 1), new byte[0], "", 0, 9, 99, 0), "split");
            has("RAR 5, one part, with more in its header", run(with(with(with(V5, 14, 1), 15, 5), 16, 3), new byte[0], "", 0, 9, 99, 0), "split");
            has("RAR 4, its list locked", run(with(V4, 10, 0x80), new byte[0], "", 0, 9, 99, 0), "password");
            has("RAR 5, its list locked", run(with(V5, 13, 4), new byte[0], "", 0, 9, 99, 0), "password");
            check(!new File(t, "ran").exists(), "said without starting the program");
            check(run(java.util.Arrays.copyOf(V5, 9), join(one, ascii("E")), "", 0, 9, 99, 0) == null, "a short start is left to the program");
        } finally { Saves.deleteTree(t); }
        System.out.println("ModRarTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

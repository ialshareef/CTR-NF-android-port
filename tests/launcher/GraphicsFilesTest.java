package dev.ctrnf.testapp;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.List;

/** Resolution files per edition (Mods.graphicsFolder, Mods.graphicsFilesProblem, Mods.readPatch): the USA edition keeps
 *  graphics/, the European edition gets graphics-CUSA14876/, and an edition's files are taken only for that edition and
 *  the exact executable they were made from (SHA-256). Files from before 0.9.1 name no edition: USA only.
 *  Synthetic values and a synthetic patch file only: no game data. Run: tests/launcher/run.sh */
public class GraphicsFilesTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static final String US = GameInfo.USA, EU = GameInfo.EUROPE;
    static final String US_SHA = "a12aefe380e8607e6c85f1c8bb72da184107d2c0d7b19a16e99f962d80b201de";
    static final String EU_SHA = "39d716b70a299b2546bd39996c8592f9375d3f18f9bb8bf11f9139e9af1eb3f5";

    public static void main(String[] args) throws Exception {
        // Folders: one per edition, the USA one unchanged from earlier versions.
        check(Mods.graphicsFolder(US).equals("graphics"), "folder: USA keeps graphics/");
        check(Mods.graphicsFolder(EU).equals("graphics-CUSA14876"), "folder: Europe has graphics-CUSA14876/");
        check(Mods.graphicsFolder("").equals("graphics") && Mods.graphicsFolder("CUSA99999").equals("graphics"), "folder: an unknown title falls back to graphics/ (and is refused below)");
        check(GameLocator.APP_FOLDERS.contains("graphics-CUSA14876") && GameLocator.APP_FOLDERS.contains("graphics"), "game search: both graphics folders are the app's, never a game copy");

        // Matching files are accepted.
        check(Mods.graphicsFilesProblem(US, Mods.FORMAT, "", US_SHA, US_SHA) == null, "USA: files from before 0.9.1 (no title) still work");
        check(Mods.graphicsFilesProblem(US, Mods.FORMAT, US, US_SHA, US_SHA) == null, "USA: files naming the USA edition work");
        check(Mods.graphicsFilesProblem(EU, Mods.FORMAT, EU, EU_SHA, EU_SHA) == null, "Europe: files made from its own executable work");
        check(Mods.graphicsFilesProblem(EU, Mods.FORMAT, EU, EU_SHA.toUpperCase(), EU_SHA) == null, "Europe: the SHA-256 compares without case");

        // Everything else is refused, so one edition's patches never reach the other.
        check(Mods.graphicsFilesProblem(EU, Mods.FORMAT, "", EU_SHA, EU_SHA) != null, "Europe: files without a title are the USA's: refused");
        check(Mods.graphicsFilesProblem(EU, Mods.FORMAT, US, US_SHA, EU_SHA) != null, "Europe: USA files refused");
        check(Mods.graphicsFilesProblem(US, Mods.FORMAT, EU, EU_SHA, US_SHA) != null, "USA: European files refused");
        check(Mods.graphicsFilesProblem(EU, Mods.FORMAT, EU, US_SHA, EU_SHA) != null, "Europe: title right but made from another executable: refused");
        check(Mods.graphicsFilesProblem(EU, Mods.FORMAT, EU, EU_SHA, US_SHA) != null, "Europe files with the USA executable in use: refused");
        check(Mods.graphicsFilesProblem(EU, Mods.FORMAT, EU, "", "") != null, "no SHA-256 on either side: refused");
        check(Mods.graphicsFilesProblem(US, Mods.FORMAT + 1, US, US_SHA, US_SHA) != null, "another format: refused");
        check(Mods.graphicsFilesProblem("", Mods.FORMAT, "", US_SHA, US_SHA) != null, "unknown edition: refused");
        check(Mods.graphicsFilesProblem("CUSA99999", Mods.FORMAT, "CUSA99999", US_SHA, US_SHA) != null, "another title: refused");

        // A BBPATCH2 file as make_packages.py writes it for the European 720p size: the same three writes as the USA
        // file, 0x10 lower (synthetic here: the values are the patch's own bytes, a float and NOPs).
        File f = File.createTempFile("render-720", ".bin");
        try {
            byte[][] data = {{(byte) 0xb8, (byte) 0xab, (byte) 0xaa, 0x2a, 0x3f}, {(byte) 0x90, (byte) 0x90}, {(byte) 0x90, (byte) 0x90, (byte) 0x90}};
            long[] off = {0x13aa652L, 0x13aa638L, 0x13aa648L};
            ByteBuffer b = ByteBuffer.allocate(24 + 3 * 16 + 10).order(ByteOrder.LITTLE_ENDIAN);
            b.put("BBPATCH2".getBytes("US-ASCII")).putLong(0x400000L).putLong(3);
            for (int i = 0; i < 3; ++i) b.putLong(off[i]).putLong(data[i].length).put(data[i]);
            Files.write(f.toPath(), b.array());
            List<Mods.Write> w = Mods.readPatch(f);
            check(w.size() == 3 && Mods.base == 0x400000L, "patch file: three writes, base 0x400000");
            check(w.get(0).offset == 0x13aa652L && w.get(0).data.length == 5 && (w.get(0).data[0] & 0xff) == 0xb8, "patch file: the scale instruction at the European site");
            float scale = ByteBuffer.wrap(w.get(0).data, 1, 4).order(ByteOrder.LITTLE_ENDIAN).getFloat();
            check(Math.abs(scale - 720f / 1080f) < 1e-4, "patch file: scale 720/1080");
            check(w.get(1).offset == 0x13aa638L && w.get(2).offset == 0x13aa648L, "patch file: the two NOP writes at the European sites");
        } finally { f.delete(); }

        System.out.println("GraphicsFilesTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

package dev.ctrnf.testapp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** "Prepare game files" from beginning to end with a made-up game: tiny modules and an executable written here, holding
 *  only what the makers look for (no game data). The real thing is compared with OCTR's tools by boot-compare.sh.
 *  Run: tests/launcher/run.sh */
public class GamePrepTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    /** A small ELF: code at vaddr 0, more loaded pieces, dynamic tables. */
    static final class Maker {
        final ByteArrayOutputStream strings = new ByteArrayOutputStream(), symbols = new ByteArrayOutputStream(), relocs = new ByteArrayOutputStream(), dynamic = new ByteArrayOutputStream();
        final List<long[]> heads = new ArrayList<>(); final List<byte[]> bodies = new ArrayList<>();
        Maker() { strings.write(0); symbol("", 0, 0, 0, 0); }
        static byte[] le(Object... v) {
            ByteBuffer b = ByteBuffer.allocate(v.length * 8).order(ByteOrder.LITTLE_ENDIAN);
            for (Object x : v) { if (x instanceof Long) b.putLong((Long) x); else if (x instanceof Integer) b.putInt((Integer) x); else if (x instanceof Short) b.putShort((Short) x); else b.put((Byte) x); }
            return java.util.Arrays.copyOf(b.array(), b.position());
        }
        int string(String s) { int at = strings.size(); byte[] b = s.getBytes(StandardCharsets.US_ASCII); strings.write(b, 0, b.length); strings.write(0); return at; }
        void put(ByteArrayOutputStream o, byte[] b) { o.write(b, 0, b.length); }
        int symbol(String name, int info, int section, long value, long size) {
            put(symbols, le(name.isEmpty() ? 0 : string(name), (byte) info, (byte) 0, (short) section, value, size));
            return symbols.size() / 24 - 1;
        }
        void reloc(long at, int kind, int symbol, long addend) { put(relocs, le(at, ((long) symbol << 32) | kind, addend)); }
        void tag(long t, long v) { put(dynamic, le(t, v)); }
        void library(int id, String name) { long v = (long) id << 48 | 1L << 32 | string(name); tag(0x61000015L, v); }
        void module(int id, String name) { long v = (long) id << 48 | 1L << 32 | string(name); tag(0x6100000fL, v); }
        void segment(long type, long flags, long vaddr, long mem, byte[] body) { heads.add(new long[] {type, flags, vaddr, mem}); bodies.add(body); }
        byte[] build(boolean self) {
            ByteArrayOutputStream blob = new ByteArrayOutputStream();
            tag(0x61000035L, 0); tag(0x61000037L, strings.size()); put(blob, strings.toByteArray());
            while (blob.size() % 8 != 0) blob.write(0);
            tag(0x61000039L, blob.size()); tag(0x6100003fL, symbols.size()); put(blob, symbols.toByteArray());
            tag(0x61000029L, blob.size()); tag(0x6100002dL, 0); tag(0x6100002fL, blob.size()); tag(0x61000031L, relocs.size()); put(blob, relocs.toByteArray());
            tag(0, 0);
            segment(0x61000000L, 4, 0, 0, blob.toByteArray());
            segment(2, 6, 0, 0, dynamic.toByteArray());
            int n = heads.size(), start = 64 + n * 56, base = self ? 32 + n * 32 : 0;
            ByteArrayOutputStream table = new ByteArrayOutputStream(), body = new ByteArrayOutputStream(), wrap = new ByteArrayOutputStream();
            if (self) { put(wrap, new byte[] {0x4f, 0x15, 0x3d, 0x1d}); put(wrap, new byte[20]); put(wrap, le((short) n, (short) 0, 0)); }
            for (int i = 0; i < n; ++i) {
                long[] h = heads.get(i); long len = bodies.get(i).length, off = start + body.size();
                put(table, le((int) h[0], (int) h[1], off, h[2], h[2], len, h[3], 0x4000L));
                if (self) put(wrap, le(0x800L | (long) i << 20, base + off, len, len));
                put(body, bodies.get(i));
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            put(out, wrap.toByteArray());
            put(out, new byte[] {0x7f, 'E', 'L', 'F', 2, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0});
            put(out, le((short) 0xfe10, (short) 62, 1, 0x10L, 64L, 0L, 0, (short) 64, (short) 56, (short) n, (short) 0, (short) 0, (short) 0));
            put(out, table.toByteArray()); put(out, body.toByteArray());
            return out.toByteArray();
        }
    }

    static byte[] sfo(String title, String version) {
        String[] k = {"APP_VER", "TITLE_ID", "USER_DEFINED_PARAM_1", "USER_DEFINED_PARAM_3"};
        ByteBuffer b = ByteBuffer.allocate(400).order(ByteOrder.LITTLE_ENDIAN);
        int keys = 20 + k.length * 16, data = keys + 64;
        b.putInt(0x46535000).putInt(0x101).putInt(keys).putInt(data).putInt(k.length);
        int ko = 0;
        for (int i = 0; i < k.length; ++i) {
            byte[] v = i == 0 ? version.getBytes() : i == 1 ? title.getBytes() : ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(i == 2 ? 7 : 9).array();
            b.putShort((short) ko).putShort((short) (i < 2 ? 0x0204 : 0x0404)).putInt(v.length).putInt(16).putInt(i * 16);
            ByteBuffer c = b.duplicate(); c.position(keys + ko); c.put(k[i].getBytes()); c = b.duplicate(); c.position(data + i * 16); c.put(v);
            ko += k[i].length() + 1;
        }
        return b.array();
    }

    static final long CODE = 0x100;
    static byte[] eboot(boolean self, String importName, boolean wrongSite) {
        Maker m = new Maker();
        m.library(1, "libc"); m.library(2, "libSceLibcInternal"); m.library(3, "libkernel"); m.module(1, "libc"); m.module(2, "libkernel");
        byte[] code = new byte[0x200];
        code[0x20] = 0x64; code[0x21] = 0x48; code[0x22] = (byte) 0x8b; code[0x23] = 0x04; code[0x24] = 0x25; // mov rax, fs:[0]
        m.segment(1, 5, 0, 0x200, code);
        m.segment(1, 6, 0x4000, 0x100, new byte[0x80]);
        for (GamePatches.Line l : lines()) { // the code the patches look for, at its places
            byte[] around = GamePatches.hex(l.signature == null ? (l.value.length == 7 ? "80bb8100000000" : "4180be8100000000") : l.signature.replace("??", "00"));
            long at = l.address - 0x400000L - l.shift;
            if (wrongSite && l.signature == null) { around[1] = 0x11; wrongSite = false; }
            boolean there = false;
            for (long[] h : m.heads) there |= h[2] == at;
            if (!there) m.segment(1, 5, at, around.length, around);
        }
        m.segment(0x61000001L, 4, 0x4010, 0x40, new byte[0]);
        m.reloc(0x4000, 8, 0, 0x4020);
        m.reloc(0x4008, 1, m.symbol(BootMaker.nid("strlen") + "#B#B", 0x12, 0, 0, 0), 0);      // libc's own
        m.reloc(0x4010, 7, m.symbol(BootMaker.nid("memcpy") + "#C#B", 0x12, 0, 0, 0), 0);      // libSceLibcInternal: libc has it
        m.reloc(0x4018, 7, m.symbol(BootMaker.nid(importName) + "#D#C", 0x12, 0, 0, 0), 0);    // the system's
        m.reloc(0x4020, 1, m.symbol("", 0x11, 0xfff1, 0x1234, 0), 1);                          // an absolute value
        return m.build(self);
    }
    static List<GamePatches.Line> lines() {
        List<GamePatches.Line> l = new ArrayList<>();
        for (String r : GamePatches.RENDER) l.addAll(GamePatches.render(r));
        try { l.addAll(GamePatches.xml(XML)); } catch (Exception e) { throw new RuntimeException(e); }
        return l;
    }
    static final String XML = "<Patch><TitleID><ID>CUSA13795</ID></TitleID><PatchList>\n<Line Type=\"bytes\" Address=\"0x0126B342\" Value=\"4885E40F1F4000\"/>\n<Line Type=\"bytes\" Address=\"0x013A2BF7\" Value=\"4885E40F1F440000\"/>\n</PatchList></Patch>";
    static byte[] module(boolean libc) {
        Maker m = new Maker();
        m.library(1, "libc"); m.module(1, "libc");
        byte[] code = new byte[0x40]; code[0x30] = (byte) 0xc3;
        m.segment(1, 5, 0, 0x40, code); m.segment(1, 6, 0x4000, 0x20, new byte[0x20]);
        m.tag(12, 0x10);
        if (libc) {
            m.symbol(BootMaker.nid("strlen") + "#B#B", 0x12, 1, 0x20, 8); m.symbol(BootMaker.nid("memcpy") + "#B#B", 0x12, 1, 0x28, 8);
            m.symbol(BootMaker.nid("_init_env") + "#B#B", 0x12, 1, 0x30, 1);
        }
        m.reloc(0x4000, 8, 0, 0x20);
        return m.build(false);
    }

    static Map<String, byte[]> game(byte[] eboot, String version) {
        Map<String, byte[]> g = new HashMap<>();
        g.put("eboot.bin", eboot); g.put("sce_sys/param.sfo", sfo("CUSA13795", version));
        for (String m : BootMaker.MODULES) g.put("sce_module/" + m, module(m.equals("libc.prx")));
        return g;
    }
    static GamePrep.Parts parts() { GamePrep.Parts p = new GamePrep.Parts(); p.names = "# a comment\nsceKernelUsleep\n"; p.unlock = XML; p.madeBy = "test"; return p; }
    static GamePrep.Report run(Map<String, byte[]> g, File root, boolean again) throws Exception {
        return GamePrep.run(p -> g.containsKey(p) ? new ByteArrayInputStream(g.get(p)) : null, parts(), root, new File(root.getPath() + "-work"), again);
    }
    static void refused(Map<String, byte[]> g, String kind, String what) throws Exception {
        File root = Files.createTempDirectory("prep").toFile();
        try { run(g, root, false); check(false, what + " is refused"); }
        catch (java.io.IOException e) { check((e instanceof BootMaker.BadGame ? ((BootMaker.BadGame) e).kind : "said").equals(kind), what + " is refused as " + kind + ", not: " + e); check(!GamePrep.message(e).isEmpty(), what + " has a message"); }
        check(root.list().length == 0, what + ": nothing is left behind");
        check(!new File(root.getPath() + "-work").exists(), what + ": no scratch files");
        Saves.deleteTree(root);
    }

    public static void main(String[] args) throws Exception {
        check(BootMaker.nid("sceKernelUsleep").equals("1jfXLRVzisc"), "NID of a known function: " + BootMaker.nid("sceKernelUsleep"));
        check(BootMaker.encodeId(0).equals("A") && BootMaker.encodeId(63).equals("-") && BootMaker.encodeId(64).equals("BA"), "library ids");
        File root = Files.createTempDirectory("prep").toFile();
        Map<String, byte[]> g = game(eboot(true, "sceKernelUsleep", false), "01.21");
        GamePrep.Report r = run(g, root, false);
        check(r.boot.equals("made") && r.graphics.equals("made") && r.mod.equals("made"), "a first run makes everything: " + r.boot + " " + r.graphics + " " + r.mod + " " + r.problem);
        check(GamePrep.message(r).contains("Unlock Everything mod was added"), "a new mod is announced: " + GamePrep.message(r));
        File boot = new File(root, "boot-CUSA13795");
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(new File(boot, "boot-linked.bin").toPath())).order(ByteOrder.LITTLE_ENDIAN);
        check(new String(b.array(), 0, 8, StandardCharsets.US_ASCII).equals("BBPROBE5"), "boot-linked.bin's format");
        long image = b.getLong(8), segments = b.getLong(24), relocs = b.getLong(32), names = b.getLong(40);
        check(names == 3 && b.getLong(48) == 1 && b.getLong(56) == 0x4010, "imports, the _init_env flag, process parameters");
        check(b.getLong(96) == 3 && b.getLong(96 + 8 + 3 * 56) == 2, "three modules, two imports served by libc: " + b.getLong(96) + " " + b.getLong(96 + 8 + 3 * 56));
        long libc = b.getLong(104);
        int bindings = 96 + 16 + 3 * 56;
        check(b.getLong(bindings + 8) == libc + 0x20 && b.getLong(bindings + 32) == libc + 0x28 && libc % 65536 == 0, "strlen and memcpy lead to libc's own");
        int at = b.capacity() - (int) image;
        check(at == bindings + 48 + segments * 24 + names * 128 + relocs * 32, "the sections add up");
        check(b.get(at + 0x20) == 0x65 && b.getLong(at + 0x4020) == 0x1235, "the thread register and an absolute value");
        String n = new String(Files.readAllBytes(new File(boot, "import_names.txt").toPath()));
        check(n.endsWith("\n" + BootMaker.nid("sceKernelUsleep") + " libkernel sceKernelUsleep\n"), "import_names.txt");
        ByteBuffer c = ByteBuffer.wrap(Files.readAllBytes(new File(boot, "content.bin").toPath())).order(ByteOrder.LITTLE_ENDIAN);
        check(c.capacity() == 32 && c.getInt(8) == 3 && c.getInt(12) == 7 && c.getInt(16) == 0 && c.getInt(20) == 9 && c.getInt(28) == 0, "content.bin from param.sfo");
        String sha = GameLocator.madeFor(boot);
        GameLocator.Result w = new GameLocator.Result();
        w.game = new GameLocator.Candidate(new File("x"), "folder", "CUSA13795", "01.21");
        GameLocator.boot(root, w, sha);
        check(w.bootState.equals("ok") && w.boot.equals(boot), "the app takes the files as this game's");
        check(!GamePrep.needed(root, "CUSA13795", sha, "ok") && GamePrep.needed(root, "CUSA13795", sha, "missing"), "nothing more is needed");
        check(Mods.readPatch(new File(root, "graphics/render-720.bin")).size() == 3 && Mods.readPatch(new File(root, "graphics/render-1440.bin")).isEmpty(), "resolution files");
        check(Mods.readPatch(new File(root, "mods/unlock-everything/patches.bin")).size() == 2, "the mod's writes");

        // again: what is right stays; made again it is the same; what differs is replaced and kept aside
        r = run(g, root, false);
        check((r.boot + r.graphics + r.mod).equals("keptkeptkept"), "a second run leaves all as it is");
        long time = new File(boot, "boot-linked.bin").lastModified();
        r = run(g, root, true);
        check((r.boot + r.graphics + r.mod).equals("samesamesame") && new File(boot, "boot-linked.bin").lastModified() == time && root.list().length == 3, "made again, identical: nothing moved");
        byte[] list = java.util.Arrays.copyOf(c.array(), 52); list[28] = 1; list[32] = 'X'; // an add-on list from a computer
        Files.write(new File(boot, "content.bin").toPath(), list);
        Files.write(new File(boot, "import_names.txt").toPath(), "damaged".getBytes());
        Files.write(new File(root, "mods/unlock-everything/patches.bin").toPath(), new byte[3]);
        check(GamePrep.needed(root, "CUSA13795", sha, "ok"), "a damaged mod is noticed");
        r = run(g, root, true);
        check((r.boot + r.graphics + r.mod).equals("madesamerenewed"), "damaged files are replaced: " + r.boot + r.graphics + r.mod);
        check(!GamePrep.message(r).contains("Unlock"), "a mod that was there already is not called added: " + GamePrep.message(r));
        check(java.util.Arrays.equals(Files.readAllBytes(new File(boot, "content.bin").toPath()), list), "the add-on list is kept");
        int old = 0;
        for (String f : root.list()) if (f.startsWith("boot-CUSA13795.old-")) { ++old; check(new String(Files.readAllBytes(new File(root, f + "/import_names.txt").toPath())).equals("damaged"), "the old boot files are kept"); }
        check(old == 1 && new File(root, "replaced").list().length == 1, "the old mod is kept aside");
        check(GameLocator.scan(root).isEmpty() && Mods.modDirs(root, "CUSA13795").size() == 1, "nothing kept aside is taken for a game or a mod");
        Saves.deleteTree(root);

        // an executable whose code is not as expected at one place: the game's boot files, and no mod
        root = Files.createTempDirectory("prep").toFile();
        r = run(game(eboot(false, "sceKernelUsleep", true), "01.21"), root, false);
        check((r.boot + r.graphics + r.mod).equals("mademadefailed") && !new File(root, "mods").exists() && !new File(root, "preparing").exists(), "a patch place that differs is never written: " + r.boot + r.graphics + r.mod);
        Saves.deleteTree(root);

        byte[] good = eboot(true, "sceKernelUsleep", false), bad = good.clone();
        ByteBuffer.wrap(bad).order(ByteOrder.LITTLE_ENDIAN).putLong(32, 0x802);
        refused(game(bad, "01.21"), "damaged", "an encrypted executable");
        refused(game(java.util.Arrays.copyOf(good, good.length / 2), "01.21"), "damaged", "a cut executable");
        refused(game(new byte[0], "01.21"), "damaged", "an empty executable");
        refused(game("not a program at all, only text that is long enough to be looked at by it".getBytes(), "01.21"), "damaged", "another file");
        refused(game(eboot(true, "someNewFunction", false), "01.21"), "unknown", "another build");
        refused(game(good, "01.00"), "said", "version 1.00");
        Map<String, byte[]> none = game(good, "01.21");
        none.remove("sce_module/libSceFios2.prx");
        refused(none, "said", "a game without its modules");
        java.util.Random random = new java.util.Random(7); // damaged anywhere in its tables: refused or made, never anything else
        int other = 0;
        for (int i = 0; i < 60; ++i) {
            byte[] x = module(true);
            for (int j = 0; j < 6; ++j) x[random.nextInt(x.length)] = (byte) random.nextInt(256);
            Map<String, byte[]> d = game(good, "01.21");
            d.put("sce_module/libc.prx", x);
            File t = Files.createTempDirectory("prep").toFile();
            try { run(d, t, false); } catch (java.io.IOException e) { if (t.list().length != 0) ++other; } catch (Throwable e) { ++other; System.out.println(e); }
            Saves.deleteTree(t);
        }
        check(other == 0, "damaged modules never crash the app or leave files");
        System.out.println("GamePrepTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

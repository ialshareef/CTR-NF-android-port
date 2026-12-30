package dev.ctrnf.testapp;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The same path for both editions, USA (CUSA13795) and Europe (CUSA14876): "Prepare game files" from a made-up game
 *  with the app's own patch files, then what each edition is offered. The made-up European executable has the patched
 *  code where the real one has it: the USA places minus 0x10, the 2160p heap place minus 0x20, and the first six places
 *  of the mod unmoved (measured: analysis/EU_PARITY.md). No game data; real executables: boot-compare.sh and
 *  tests/region/compare_editions.py. Run: tests/launcher/run.sh */
public class EditionParityTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final String US = GameInfo.USA, EU = GameInfo.EUROPE;
    static final long BASE = 0x400000L, HEAP = 0x01fbb93eL;

    static String asset(String title) throws Exception {
        return new String(Files.readAllBytes(new File(System.getProperty("ctrnf.app"), "boot/unlock-" + title + ".xml").toPath()), StandardCharsets.UTF_8);
    }
    /** Where the code of a resolution line is in an edition. */
    static long place(GamePatches.Line l, String title) { return l.address - (title.equals(US) ? 0 : l.address == HEAP ? 0x20 : 0x10); }

    /** An executable of this edition: the code each line looks for, at its place there. `broken`: one place differs. */
    static byte[] eboot(String title, long broken) throws Exception {
        GamePrepTest.Maker m = new GamePrepTest.Maker();
        m.library(1, "libc"); m.library(3, "libkernel"); m.module(1, "libc"); m.module(2, "libkernel");
        m.segment(1, 5, 0, 0x200, new byte[0x200]);
        m.segment(1, 6, 0x4000, 0x100, new byte[0x80]);
        TreeMap<Long, byte[]> code = new TreeMap<>();
        for (String r : GamePatches.RENDER) for (GamePatches.Line l : GamePatches.render(r)) code.put(place(l, title) - BASE - l.shift, GamePatches.hex(l.signature.replace("??", "00")));
        for (GamePatches.Line l : GamePatches.xml(asset(title)))
            code.put(l.address - BASE - l.shift, GamePatches.hex(l.signature == null ? (l.value.length == 7 ? "80bb8100000000" : "4180be8100000000") : l.signature.replace("??", "00")));
        for (Map.Entry<Long, byte[]> e : code.entrySet()) {
            if (broken >= e.getKey() && broken < e.getKey() + e.getValue().length) e.getValue()[(int) (broken - e.getKey())] ^= 0x55;
            m.segment(1, 5, e.getKey(), e.getValue().length, e.getValue());
        }
        m.segment(0x61000001L, 4, 0x4010, 0x40, new byte[0]);
        m.reloc(0x4000, 8, 0, 0x4020);
        m.reloc(0x4018, 7, m.symbol(BootMaker.nid("sceKernelUsleep") + "#D#C", 0x12, 0, 0, 0), 0);
        return m.build(true);
    }
    static GamePrep.Report prepare(String title, byte[] eboot, String xml, File root) throws Exception {
        Map<String, byte[]> g = new HashMap<>();
        g.put("eboot.bin", eboot); g.put("sce_sys/param.sfo", GamePrepTest.sfo(title, "01.21"));
        for (String m : BootMaker.MODULES) g.put("sce_module/" + m, GamePrepTest.module(m.equals("libc.prx")));
        GamePrep.Parts p = new GamePrep.Parts();
        p.names = "sceKernelUsleep\n"; p.unlock = xml; p.madeBy = "test";
        return GamePrep.run(f -> g.containsKey(f) ? new ByteArrayInputStream(g.get(f)) : null, p, root, new File(root.getPath() + "-work"), false);
    }
    static Map<Long, String> writes(File f) throws Exception {
        Map<Long, String> out = new LinkedHashMap<>();
        for (Mods.Write w : Mods.readPatch(f)) out.put(w.offset, java.util.Arrays.toString(w.data));
        return out;
    }

    public static void main(String[] args) throws Exception {
        Map<String, File> roots = new HashMap<>();
        for (String t : new String[] {US, EU}) {
            File root = Files.createTempDirectory("parity").toFile();
            roots.put(t, root);
            GamePrep.Report r = prepare(t, eboot(t, -1), asset(t), root);
            check(r.boot.equals("made") && r.graphics.equals("made") && r.mod.equals("made"), t + ": boot files, resolutions and the mod are all made: " + r.boot + " " + r.graphics + " " + r.mod + " " + r.problem);
            check(new File(root, "boot-" + t + "/boot-linked.bin").isFile() && root.list().length == 3, t + ": in its own three folders, nothing else");
            for (String res : GamePatches.RENDER) {
                Map<Long, String> want = new LinkedHashMap<>();
                for (GamePatches.Line l : GamePatches.render(res)) want.put(place(l, t) - BASE, java.util.Arrays.toString(l.value));
                check(writes(new File(root, Mods.graphicsFolder(t) + "/render-" + res + ".bin")).equals(want), t + " " + res + "p: every write at this edition's own place");
            }
            check(writes(new File(root, Mods.modsFolder(t) + "/unlock-everything/patches.bin")).size() == 24, t + ": Unlock Everything has its 24 writes");
            String sha = GameLocator.madeFor(new File(root, "boot-" + t));
            check(!GamePrep.needed(root, t, sha, "ok"), t + ": nothing more to prepare");
        }
        List<Long> us = new ArrayList<>(writes(new File(roots.get(US), "mods/unlock-everything/patches.bin")).keySet());
        List<Long> eu = new ArrayList<>(writes(new File(roots.get(EU), "mods-CUSA14876/unlock-everything/patches.bin")).keySet());
        java.util.Collections.sort(us); java.util.Collections.sort(eu);
        int same = 0, moved = 0;
        for (int i = 0; i < us.size(); ++i) { long d = us.get(i) - eu.get(i); if (d == 0) ++same; else if (d == 0x10) ++moved; }
        check(same == 6 && moved == 18, "the mod: 6 places the same in both editions, 18 of them 0x10 lower in Europe: " + same + " " + moved);

        // One edition's patch file never reaches the other's executable, and a place that differs stops the set it is in.
        for (String t : new String[] {US, EU}) {
            String other = t.equals(US) ? EU : US;
            File root = Files.createTempDirectory("parity").toFile();
            GamePrep.Report r = prepare(t, eboot(t, -1), asset(other), root);
            check(r.boot.equals("made") && r.graphics.equals("made") && r.mod.equals("failed") && !new File(root, Mods.modsFolder(t)).exists(), t + ": the other edition's mod file is refused, the rest is made");
            Saves.deleteTree(root);
            root = Files.createTempDirectory("parity").toFile();
            r = prepare(t, eboot(t, place(GamePatches.render("720").get(0), t) - BASE), asset(t), root);
            check(r.graphics.equals("failed") && r.mod.equals("made") && !new File(root, Mods.graphicsFolder(t)).exists(), t + ": different code at a resolution place: no resolution files: " + r.graphics + " " + r.mod);
            Saves.deleteTree(root);
        }

        // The sizes without a file of their own: what comes out of the edition's 480p or 720p file is what a file made for them would hold.
        for (String t : new String[] {US, EU}) for (String res : new String[] {"180", "360", "480", "720", "900"}) {
            List<Mods.Write> w = Mods.scaled(new File(new File(roots.get(t), Mods.graphicsFolder(t)), Mods.renderFile(res)), res);
            List<GamePatches.Line> want = GamePatches.render(res);
            boolean alike = w.size() == want.size();
            for (int i = 0; alike && i < w.size(); ++i) alike = java.util.Arrays.equals(w.get(i).data, want.get(i).value) && w.get(i).offset == place(want.get(i), t) - BASE;
            check(alike, t + ": " + res + "p from " + Mods.renderFile(res));
        }

        // What an edition is offered. Whatever this list does not name must be the alike for both.
        for (int fps : new int[] {30, 45, 60}) for (String res : new String[] {null, "no 480p file"})
            check(java.util.Objects.equals(Mods.limitProblem(fps, true, res), Mods.limitProblem(fps, false, res)), fps + " FPS: the alike answer for both editions");
        check(Mods.motionBlurProblem(US) == null && Mods.motionBlurProblem(EU) == null, "motion blur can be turned off on both");
        for (String t : new String[] {US, EU}) {
            check(GameFolder.known(t) && SaveBackup.titleOf(SaveBackup.regionCode(t)).equals(t), t + ": a known edition with its own save backups");
            String sha = t.equals(US) ? GameInfo.USA_121_SHA : GameInfo.EU_121_SHA, otherSha = t.equals(US) ? GameInfo.EU_121_SHA : GameInfo.USA_121_SHA;
            check(GameFolder.editionProblem(t, "01.21", sha) == null && GameFolder.editionProblem(t, "01.21", otherSha) != null, t + ": its own executable is accepted, the other edition's is not");
        }
        for (File f : roots.values()) Saves.deleteTree(f);
        System.out.println("EditionParityTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

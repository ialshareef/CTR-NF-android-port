package dev.ctrnf.testapp;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What a custom track lacks, taken from the player's own game (ModFill): the shared files, the stand-in icon, their place
 *  before the mods' archives. Archives made here. With MOD_FILL_GAME (a European game folder) the real list is made too, and
 *  with MOD_FILL_OUT kept there. Run: tests/launcher/run.sh */
public class ModFillTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static byte[] of(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    static String read(File pak, String path) throws Exception {
        try (FileInputStream in = new FileInputStream(pak)) {
            ModArchive a = new ModArchive(in.getChannel());
            String[] p = a.paths();
            for (int i = 0; i < p.length; ++i) if (p[i].equals(path)) return new String(a.extract(i), StandardCharsets.UTF_8);
            return null;
        }
    }

    public static void main(String[] args) throws Exception {
        check(ModFill.level(Arrays.asList("archives/update3.pak", "archives/T929_new.pak")) && !ModFill.level(Arrays.asList("archives/update3.pak", "archives/crashracer.pak", "archives/stickers.pak")), "a level is told from a racer");
        File t = Files.createTempDirectory("modfill").toFile(), archives = new File(t, "archives");
        archives.mkdirs();
        try {
            final String ico = "textures/a!raceselect!octane_ui_raceselect_ico_";
            ModCheckTest.pak(archives, "t100_a.pak", "textures/One.igz", of("one"), "textures/not_listed.igz", of("no"));
            ModCheckTest.pak(archives, "t200_b.pak", "textures/two.igz", of("two, longer"));
            ModCheckTest.pak(archives, "update.pak", ico + "cove`tga,101.igz", of("icon"), ico + "cove`tga,55.igz", of("other kind"));
            ModBuild.Game game = p -> new File(t, p).isFile() ? new FileInputStream(new File(t, p)) : null;
            Map<String, String> list = ModFill.list(new BufferedReader(new StringReader("# note\nTextures/one.igz\tt100_a.pak\ntextures/two.igz\tt200_b.pak\ntextures/gone.igz\tt200_b.pak\ntextures/x.igz\tt300_none.pak\n\n")));
            check(list.size() == 4, "the list is read without its notes");
            byte[] before = Files.readAllBytes(new File(archives, "t100_a.pak").toPath());
            File out = new File(t, "shared.pak");
            check(ModFill.shared(out, list, game) == 2, "what this game has of it");
            check("one".equals(read(out, "textures/One.igz")) && "two, longer".equals(read(out, "textures/two.igz")) && read(out, "textures/not_listed.igz") == null, "their contents, under the game's own spelling, and nothing else");
            check(Arrays.equals(before, Files.readAllBytes(new File(archives, "t100_a.pak").toPath())), "the game's archives are unchanged");
            check(ModFill.shared(new File(t, "none.pak"), Collections.singletonMap("a", "t100_a.pak"), game) == 0 && !new File(t, "none.pak").exists(), "nothing found: no archive");

            // the change that lets an added track be left: the same length, and its jump goes where the game's own went
            File linked = new File(t, "boot-linked.bin"), changed = new File(t, "changed.bin"), old = new File(t, "old.bin"), cut = new File(t, "cut.bin");
            byte[] image = new byte[100 + 0x14d7300];
            java.nio.ByteBuffer.wrap(image).order(java.nio.ByteOrder.LITTLE_ENDIAN).put(of("BBPROBE5")).putLong(0x14d7300);
            for (int at : new int[] {0x14d720e, 0x14d71fe}) System.arraycopy(ModFill.RELEASE, 0, image, 100 + at, ModFill.RELEASE.length);
            Files.write(linked.toPath(), image);
            Files.write(cut.toPath(), Arrays.copyOf(image, 5000));
            Mods.Write usa = ModFill.release(ModFill.USA_SHA, linked), eu = ModFill.release(ModFill.EU_SHA.toUpperCase(), linked);
            check(usa.offset == 0x14d720e && eu.offset == 0x14d71fe, "in the two games that are known");
            check(ModFill.release("", linked) == null && ModFill.release(ModFill.USA_SHA.replace('a', 'b'), linked) == null, "in no other game");
            boolean each = true; // one byte of the 14 that is not as expected
            for (int i = 0; i < ModFill.RELEASE.length; ++i) {
                image[100 + 0x14d720e + i] ^= 1;
                Files.write(changed.toPath(), image);
                each &= ModFill.release(ModFill.USA_SHA, changed) == null && ModFill.release(ModFill.EU_SHA, changed) != null;
                image[100 + 0x14d720e + i] ^= 1;
            }
            check(each, "not over code that differs in any byte");
            image[7] = '4';
            Files.write(old.toPath(), image);
            check(ModFill.release(ModFill.USA_SHA, old) == null && ModFill.release(ModFill.USA_SHA, cut) == null && ModFill.release(ModFill.USA_SHA, new File(t, "gone.bin")) == null, "not without an image that can be checked");
            File his = new File(t, ModFill.BOWSER_SHA), other = new File(t, "a5173ff41fccc61c3d07ad4246c8f41e31a9c2654cbcb3fa2b4de2784526a66c");
            check(ModFill.badHandle(Collections.singletonMap("archives/T929_neo_bowser_city.pak", his)), "for the track that needs it");
            check(!ModFill.badHandle(Collections.singletonMap(ModFill.BOWSER, other)) && !ModFill.badHandle(Collections.singletonMap("archives/t929_neo_cortex_city.pak", his))
                && !ModFill.badHandle(Collections.singletonMap("archives/t906_custom_map.pak", other)) && !ModFill.badHandle(Collections.emptyMap()), "not for another track or another version of it");
            check(usa.data.length == ModFill.RELEASE.length && 9 + ModFill.RELEASE[8] == 7 + usa.data[6], "same length, same end");
            if (System.getenv("MOD_FILL_GAME") != null) {
                File exe = new File(System.getenv("MOD_FILL_GAME"), "eboot.bin");
                byte[] there = ModBuild.original(new BootMaker.Elf("eboot.bin", BootMaker.map(exe)), eu.offset, 14, "release");
                check(Arrays.equals(there, ModFill.RELEASE), "the bytes in the European game are the ones that are replaced");
            }

            // a track kept by OCTR's PC version for itself: the archive and 48 bytes that begin with its mark
            byte[] tail = Arrays.copyOf(of("OCTRENC1"), 48), whole = Arrays.copyOf(before, before.length + 48);
            System.arraycopy(tail, 0, whole, before.length, 48);
            File kept = new File(t, "locked.pak"), tiny = new File(t, "tiny.pak");
            Files.write(kept.toPath(), whole); Files.write(tiny.toPath(), of("OCTRENC1"));
            check(ModArchive.locked(kept) && !ModArchive.locked(new File(archives, "t100_a.pak")) && !ModArchive.locked(tiny), "a locked track is known, an ordinary archive is not");

            List<String> names = Arrays.asList("t100_a.pak", "t200_b.pak", "update.pak");
            File icons = new File(t, "icons.pak");
            Set<String> done = ModFill.standIns(icons, Arrays.asList(ico + "new`tga,101.igz", "textures/other.igz", "materialinstances/m.igz"), game, names);
            check(done.size() == 1 && "icon".equals(read(icons, ico + "new`tga,101.igz")), "an icon of the same kind stands in, nothing else does: " + done);
            check(ModFill.standIns(new File(t, "no.pak"), Arrays.asList("textures/other.igz"), game, names).isEmpty() && !new File(t, "no.pak").exists(), "other missing files are not invented");

            // Before the mods' own archives, whatever numbers they have: what a mod brings wins.
            ModJoin.Member mod = new ModJoin.Member(), more = new ModJoin.Member();
            mod.id = "a-mod"; mod.key = "k"; mod.files.put("archives/update3.pak", ModCheckTest.pak(t, "m.pak", "x/y.igz", of("y"))); mod.files.put(ModFill.TARGET, icons);
            more.id = "(shared files)"; more.key = "s"; more.files.put(ModFill.TARGET, out);
            File made = new File(t, "together");
            ModJoin.make(Arrays.asList(mod, more), "key", game, made);
            String said = String.join(" | ", ModJoin.said(made));
            check(said.equals("(shared files) update0.pak as update3.pak | a-mod update0.pak as update4.pak | a-mod update3.pak as update5.pak"), "order: " + said);
            check(ModJoin.clash(mod, more) == null, "they are nobody's clash");

            Map<String, String> real;
            try (BufferedReader r = Files.newBufferedReader(new File(System.getProperty("ctrnf.app"), "boot/shared-CUSA14876.txt").toPath())) { real = ModFill.list(r); }
            check(real.size() == 281, "the European list has 281 files (" + real.size() + ")");
            String root = System.getenv("MOD_FILL_GAME"), keep = System.getenv("MOD_FILL_OUT");
            if (root != null) {
                ModBuild.Game g = p -> new File(root, p).isFile() ? new FileInputStream(new File(root, p)) : null;
                File big = keep != null ? new File(keep) : new File(t, "big.pak");
                long from = System.nanoTime();
                int n = ModFill.shared(big, real, g);
                System.out.println("real: " + n + " files, " + big.length() + " bytes, " + (System.nanoTime() - from) / 1_000_000 + " ms");
                check(n == real.size(), "the real game has them all");
            }
        } finally { Saves.deleteTree(t); }
        System.out.println("ModFillTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

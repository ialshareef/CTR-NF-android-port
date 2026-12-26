package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Missing pictures and materials of a track mod (ModCheck), on archives made here. With MOD_CHECK_GAME (a game folder) and
 *  MOD_CHECK_PAKS (archives of one mod, separated by the path separator) it reads real ones too, and only reads them.
 *  Run: tests/launcher/run.sh */
public class ModCheckTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    /** An IGZ file with a list of what it loads first. */
    static byte[] igz(String... places) {
        StringBuilder t = new StringBuilder();
        for (String p : places) t.append("name\0").append(p).append('\0');
        byte[] text = t.toString().getBytes(StandardCharsets.UTF_8);
        ByteBuffer b = ByteBuffer.allocate(0x800 + 16 + text.length).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0, 0x49475A01).putInt(4, 10).putInt(0x10, 1).putInt(0x18, 0x800);
        b.position(0x800);
        b.put("TDEP".getBytes(StandardCharsets.US_ASCII)).putInt(places.length).putInt(16 + text.length).putInt(16).put(text);
        return b.array();
    }
    static File pak(File dir, String name, Object... entries) throws Exception {
        Map<String, byte[]> m = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) m.put((String) entries[i], (byte[]) entries[i + 1]);
        File f = new File(dir, name);
        ModArchive.write(f, m, 7);
        return f;
    }

    public static void main(String[] args) throws Exception {
        File t = Files.createTempDirectory("modcheck").toFile(), archives = new File(t, "archives");
        archives.mkdirs();
        try {
            byte[] some = new byte[100];
            pak(archives, "update.pak", "textures/stock.igz", some);
            pak(archives, "t100_stock.pak", "materialinstances/ui/stock_materials.igz", some);
            ModBuild.Game game = p -> new File(t, p).isFile() ? new FileInputStream(new File(t, p)) : null;
            List<String> names = Arrays.asList("t100_stock.pak", "update.pak", "readme.txt", "gone.pak");
            check(ModCheck.needs(igz("textures:/A/b.igz", "materials:/ui/x.igz", "sounds:/s.snd", "odd")).toString().equals("[textures/a/b.igz, materialinstances/ui/x.igz]"), "the list is read: textures and materials only");
            byte[] cut = Arrays.copyOf(igz("textures:/a.igz"), 0x808);
            check(ModCheck.needs(cut).isEmpty() && ModCheck.needs(new byte[5]).isEmpty() && ModCheck.needs(new byte[4096]).isEmpty(), "damaged or foreign files: nothing, no exception");

            Map<String, File> files = new LinkedHashMap<>();
            files.put("archives/t900_new.pak", pak(t, "a.pak", "maps/t900.igz", igz("textures:/stock.igz", "materials:/ui/stock_materials.igz", "textures:/own.igz"), "Textures/Own.igz", some));
            files.put("archives/update3.pak", pak(t, "b.pak", "materialinstances/ui/map.igz", igz("textures:/ui!octane!raceselect!ico_new`tga,101.igz"), "maps/secret.igz", some));
            byte[] before = Files.readAllBytes(files.get("archives/update3.pak").toPath());
            ModCheck.Result r = ModCheck.look(files, game, names);
            check(r.missing.size() == 1 && "materialinstances/ui/map.igz".equals(r.missing.get("textures/ui!octane!raceselect!ico_new`tga,101.igz")), "one missing picture is found, and who needs it: " + r.missing);
            check(r.unreadable == 1, "a protected file is counted, not guessed");
            check(ModCheck.shown(r.missing.keySet().iterator().next()).equals("ico_new"), "its short name");
            check(Arrays.equals(before, Files.readAllBytes(files.get("archives/update3.pak").toPath())), "the mod's file is unchanged");
            files.put("archives/update4.pak", pak(t, "c.pak", "textures/ui!octane!raceselect!ico_new`tga,101.igz", some));
            check(ModCheck.look(files, game, names).missing.isEmpty(), "with the picture there, nothing is missing");

            File made = new File(t, "made");
            made.mkdirs();
            check(ModCheck.kept(made) == null, "not looked at yet");
            ModCheck.keep(made, r);
            check(ModCheck.kept(made).missing.equals(r.missing) && ModCheck.kept(made).unreadable == 1, "kept and read back");
            Files.write(new File(made, ModCheck.FILE).toPath(), "old\n".getBytes());
            check(ModCheck.kept(made) == null, "a list of another kind is made again");

            String root = System.getenv("MOD_CHECK_GAME"), paks = System.getenv("MOD_CHECK_PAKS");
            if (root != null && paks != null) {
                Map<String, File> real = new LinkedHashMap<>();
                for (String p : paks.split(File.pathSeparator)) real.put("archives/" + new File(p).getName(), new File(p));
                long from = System.nanoTime();
                ModCheck.Result x = ModCheck.look(real, p -> new File(root, p).isFile() ? new FileInputStream(new File(root, p)) : null, Arrays.asList(new File(root, "archives").list()));
                System.out.println("real: " + new File(root).getName() + " " + real.keySet() + "\n  missing " + x.missing + ", unreadable " + x.unreadable + ", " + (System.nanoTime() - from) / 1_000_000 + " ms");
            }
        } finally { Saves.deleteTree(t); }
        System.out.println("ModCheckTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

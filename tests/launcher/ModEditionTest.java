package dev.ctrnf.testapp;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/** Mods per edition (Mods.modsFolder, modDirs, modGameProblem, modsStateName, motionBlurProblem): the USA edition keeps
 *  mods/ and mods.properties, the European one has mods-CUSA14876/ and its own switches; a mod is used only for the
 *  edition, version and (with byte writes) the exact executable it names, wherever its folder is.
 *  Synthetic folders only: no game data. Run: tests/launcher/run.sh */
public class ModEditionTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static final String US = GameInfo.USA, EU = GameInfo.EUROPE, V = "01.21";
    static final String US_SHA = GameInfo.USA_121_SHA, EU_SHA = GameInfo.EU_121_SHA;

    static List<String> dirs(File root, String title) {
        List<String> out = new ArrayList<>();
        for (File d : Mods.modDirs(root, title)) out.add(d.getParentFile().getName() + "/" + d.getName());
        return out;
    }
    static void mod(File root, String path) throws IOException { if (!new File(root, path).mkdirs()) throw new IOException(path); }

    public static void main(String[] args) throws Exception {
        // Places: the USA ones as in every earlier version.
        check(Mods.modsFolder(US).equals("mods") && Mods.modsStateName(US).equals("mods.properties"), "USA: mods/ and mods.properties, unchanged");
        check(Mods.modsFolder(EU).equals("mods-CUSA14876") && Mods.modsStateName(EU).equals("mods-CUSA14876.properties"), "Europe: its own folder and switches");
        check(Mods.modsFolder("").equals("mods") && Mods.modsStateName("CUSA99999").equals("mods.properties"), "unknown title: the USA places (and every mod is refused below)");
        check(GameLocator.APP_FOLDERS.contains("mods-CUSA14876") && GameLocator.APP_FOLDERS.contains("mods"), "game search: both mod folders are the app's, never a game copy");

        // The right edition, version and executable.
        check(Mods.modGameProblem(US, V, US_SHA, true, US, US_SHA) == null, "USA mod, USA game: accepted");
        check(Mods.modGameProblem(EU, V, EU_SHA, true, EU, EU_SHA) == null, "European mod, European game: accepted");
        check(Mods.modGameProblem(EU, V, EU_SHA.toUpperCase(), true, EU, EU_SHA) == null, "the SHA-256 compares without case");
        check(Mods.modGameProblem(US, V, "", false, US, US_SHA) == null, "a mod of settings only needs no SHA-256");

        // Never across editions, with or without byte writes.
        check(Mods.modGameProblem(US, V, US_SHA, true, EU, EU_SHA) != null, "USA mod, European game: refused");
        check(Mods.modGameProblem(EU, V, EU_SHA, true, US, US_SHA) != null, "European mod, USA game: refused");
        check(Mods.modGameProblem(US, V, "", false, EU, EU_SHA) != null, "USA settings mod, European game: refused");
        check(Mods.modGameProblem(US, V, US_SHA, true, EU, EU_SHA).contains("USA edition") && Mods.modGameProblem(US, V, US_SHA, true, EU, EU_SHA).contains(EU), "the refusal names both editions");
        check(Mods.modGameProblem(EU, V, EU_SHA, true, US, US_SHA).contains("European edition"), "the refusal names the European edition");

        // The title right, the rest wrong.
        check(Mods.modGameProblem(EU, V, US_SHA, true, EU, EU_SHA) != null, "European title, USA executable's writes: refused");
        check(Mods.modGameProblem(EU, V, "", true, EU, EU_SHA) != null, "byte writes without a SHA-256: refused");
        check(Mods.modGameProblem(EU, V, "", true, EU, "") != null, "no SHA-256 on either side (executable not read): refused");
        check(Mods.modGameProblem(EU, "01.20", EU_SHA, true, EU, EU_SHA) != null, "another version: refused");
        check(Mods.modGameProblem("CUSA99999", V, US_SHA, true, "CUSA99999", US_SHA) != null, "another title, even the same as the game's: refused");
        check(Mods.modGameProblem("", V, "", false, "", "") != null, "no title: refused");

        // Folders: the edition's own first; the other edition's only for ids it does not have.
        File root = Files.createTempDirectory("mods").toFile();
        try {
            check(dirs(root, US).isEmpty() && dirs(root, EU).isEmpty(), "no folders: no mods");
            mod(root, "mods/fps60"); mod(root, "mods/unlock-everything");
            check(dirs(root, US).equals(Arrays.asList("mods/fps60", "mods/unlock-everything")), "USA only: as in earlier versions");
            check(dirs(root, EU).equals(Arrays.asList("mods/fps60", "mods/unlock-everything")), "Europe without its own: the USA mods are listed (and refused by title)");
            mod(root, "mods-CUSA14876/unlock-everything");
            check(dirs(root, EU).equals(Arrays.asList("mods-CUSA14876/unlock-everything", "mods/fps60")), "Europe: its own unlock-everything, not the USA one");
            check(dirs(root, US).equals(Arrays.asList("mods/fps60", "mods/unlock-everything")), "USA: its own unlock-everything, not the European one");
            Files.write(new File(root, "mods/readme.txt").toPath(), new byte[1]);
            check(dirs(root, US).size() == 2, "a file in the folder is not a mod");

            // Switches: one edition's never turn on the other's.
            Properties on = new Properties();
            on.setProperty("unlock-everything", "1");
            Mods.store(new File(root, Mods.modsStateName(US)), on);
            check("1".equals(Mods.load(new File(root, Mods.modsStateName(US))).getProperty("unlock-everything")), "USA switch stored");
            check(Mods.load(new File(root, Mods.modsStateName(EU))).isEmpty(), "on for the USA edition: still off for the European one");
        } finally { Saves.deleteTree(root); }

        // Motion blur: a shader swap in the GPU library, the same on both editions; nothing else.
        check(Mods.motionBlurProblem(US) == null && Mods.motionBlurProblem(EU) == null, "motion blur off: both editions");
        check(Mods.motionBlurProblem("") != null && Mods.motionBlurProblem("CUSA99999") != null, "motion blur off: no other title");

        System.out.println("ModEditionTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

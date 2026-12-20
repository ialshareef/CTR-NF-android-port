package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Game discovery, boot-file pairing and import bookkeeping, on synthetic folders only: a param.sfo written here with
 *  the title and version, an eboot.bin of a few bytes. No game data. Run: tests/launcher/run.sh */
public class GameLocatorTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    static final String US = GameInfo.USA, EU = GameInfo.EUROPE;
    static final String SHA_A = "a".repeat(64), SHA_B = "b".repeat(64);

    /** A PS4 param.sfo (PSF 1.1) with string values only. */
    static byte[] sfo(Map<String, String> values) {
        ByteArrayOutputStream keys = new ByteArrayOutputStream(), data = new ByteArrayOutputStream();
        int n = values.size();
        ByteBuffer idx = ByteBuffer.allocate(n * 16).order(ByteOrder.LITTLE_ENDIAN);
        for (Map.Entry<String, String> e : values.entrySet()) {
            byte[] v = (e.getValue() + "\0").getBytes(StandardCharsets.UTF_8);
            int max = (v.length + 3) & ~3;
            idx.putShort((short) keys.size()).putShort((short) 0x0204).putInt(v.length).putInt(max).putInt(data.size());
            keys.writeBytes((e.getKey() + "\0").getBytes(StandardCharsets.US_ASCII));
            data.writeBytes(Arrays.copyOf(v, max));
        }
        while (keys.size() % 4 != 0) keys.write(0);
        int keyOff = 20 + n * 16, dataOff = keyOff + keys.size();
        ByteBuffer h = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(0x46535000).putInt(0x101).putInt(keyOff).putInt(dataOff).putInt(n);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(h.array()); out.writeBytes(idx.array()); out.writeBytes(keys.toByteArray()); out.writeBytes(data.toByteArray());
        return out.toByteArray();
    }
    static File game(File root, String rel, String title, String version) throws Exception {
        File d = new File(root, rel);
        new File(d, "sce_sys").mkdirs();
        Map<String, String> v = new LinkedHashMap<>();
        v.put("APP_VER", version); v.put("TITLE", "Synthetic test title"); v.put("TITLE_ID", title);
        Files.write(new File(d, "sce_sys/param.sfo").toPath(), sfo(v));
        Files.write(new File(d, "eboot.bin").toPath(), "synthetic".getBytes(StandardCharsets.US_ASCII));
        return d;
    }
    static File boot(File root, String name, String sha) throws Exception {
        File b = new File(root, name);
        b.mkdirs();
        for (String f : GameLocator.BOOT_FILES) Files.write(new File(b, f).toPath(), "BBPROBE5 synthetic".getBytes(StandardCharsets.US_ASCII));
        if (sha != null) Files.write(new File(b, "boot.json").toPath(), ("{\"title\":\"x\",\"eboot_sha256\":\"" + sha + "\"}\n").getBytes(StandardCharsets.UTF_8));
        return b;
    }
    /** As GameInfo.locate builds it for a registered folder. */
    static GameLocator.Result folderResult(File root, String title, String sha) {
        GameLocator.Result x = new GameLocator.Result();
        x.game = new GameLocator.Candidate(new File(GameInfo.FOLDER_APP0), "folder", title, "01.21");
        x.found.add(x.game);
        GameLocator.boot(root, x, sha);
        return x;
    }
    static File fresh(String name) throws Exception {
        File d = Files.createTempDirectory("ctrnf-loc-" + name).toFile();
        d.deleteOnExit();
        return d;
    }

    public static void main(String[] a) throws Exception {
        // 1. the layout of 0.7: files/game + files/boot
        File r = fresh("legacy");
        game(r, "game", US, "01.21"); boot(r, "boot", null);
        GameLocator.Result x = GameLocator.locate(r, "", "");
        check(x.game != null && x.game.rel.equals("game") && x.state.isEmpty(), "legacy game/ found");
        check(x.boot != null && x.boot.getName().equals("boot") && x.bootState.equals("unverified"), "legacy boot/ paired, unverified");
        check(x.game.title.equals(US) && x.game.version.equals("01.21"), "param.sfo read: title and version");

        // 2. the reported case: the game one folder deeper, files/game/ctrnf
        r = fresh("nested");
        game(r, "game/ctrnf", US, "01.21"); boot(r, "boot", null);
        x = GameLocator.locate(r, "", "");
        check(x.game != null && x.game.rel.equals("game/ctrnf"), "game/ctrnf found");
        check(x.bootState.equals("unverified") && x.boot.getName().equals("boot"), "game/ctrnf paired with boot/");

        // 3. any name, three levels at most
        r = fresh("depth");
        game(r, "a/b/My CTR copy", US, "01.21");
        x = GameLocator.locate(r, "", "");
        check(x.game != null && x.game.rel.equals("a/b/My CTR copy"), "three levels, any name");
        r = fresh("toodeep");
        game(r, "a/b/c/d", US, "01.21");
        x = GameLocator.locate(r, "", "");
        check(x.game == null && x.state.equals("none"), "four levels: not searched");

        // 4. incomplete folders are not games
        r = fresh("incomplete");
        File g = game(r, "game", US, "01.21");
        new File(g, "eboot.bin").delete();
        x = GameLocator.locate(r, "", "");
        check(x.state.equals("none"), "no eboot.bin: not a game");
        r = fresh("nosfo");
        g = game(r, "game", US, "01.21");
        new File(g, "sce_sys/param.sfo").delete();
        check(GameLocator.locate(r, "", "").state.equals("none"), "no param.sfo: not a game");
        r = fresh("importing");
        g = game(r, "game-" + US, US, "01.21");
        Files.write(new File(g, ".ctrnf-importing").toPath(), new byte[0]);
        check(GameLocator.locate(r, "", "").state.equals("none"), "copy still being made: skipped");

        // 5. the app's own folders and a game's subfolders are not searched
        r = fresh("appdirs");
        game(r, "saves/x", US, "01.21"); game(r, "trials/t1", US, "01.21"); game(r, "progress-test/y", US, "01.21"); game(r, "boot-" + US + "/z", US, "01.21");
        check(GameLocator.locate(r, "", "").state.equals("none"), "app folders skipped");
        r = fresh("inside");
        game(r, "game", US, "01.21"); game(r, "game/sub", EU, "01.21");
        x = GameLocator.locate(r, "", "");
        check(x.found.size() == 1, "a game's own subfolders are not searched");

        // 6. two editions: game/ wins without a choice; a choice is kept; each edition has its boot folder
        r = fresh("two");
        game(r, "game", US, "01.21"); game(r, "game-" + EU, EU, "01.21");
        boot(r, "boot", null); boot(r, "boot-" + EU, null);
        x = GameLocator.locate(r, "", "");
        check(x.game.title.equals(US) && x.boot.getName().equals("boot"), "two editions: game/ (USA) with boot/");
        x = GameLocator.locate(r, "game-" + EU, "");
        check(x.game.title.equals(EU) && x.boot.getName().equals("boot-" + EU), "choice: Europe with boot-CUSA14876");
        x = GameLocator.locate(r, "no-such-folder", "");
        check(x.game.title.equals(US), "a choice that is gone falls back to game/");

        // 7. a second edition never takes the bare boot/ of the first
        r = fresh("nomix");
        game(r, "game", US, "01.21"); game(r, "game-" + EU, EU, "01.21"); boot(r, "boot", null);
        x = GameLocator.locate(r, "game-" + EU, "");
        check(x.game.title.equals(EU) && x.bootState.equals("missing") && x.boot.getName().equals("boot-" + EU), "Europe does not use USA boot/");

        // 8. several copies, none in game/ and none chosen: the user chooses
        r = fresh("choose");
        game(r, "copy1", US, "01.21"); game(r, "copy2", EU, "01.21");
        x = GameLocator.locate(r, "", "");
        check(x.game == null && x.state.equals("choose") && x.found.size() == 2, "several copies: choose");
        x = GameLocator.locate(r, "copy2", "");
        check(x.game != null && x.game.title.equals(EU), "several copies: the chosen one");

        // 9. boot.json: made from this executable, from another, or not known yet
        r = fresh("bootjson");
        game(r, "game", US, "01.21"); boot(r, "boot-" + US, SHA_A);
        x = GameLocator.locate(r, "", "");
        GameLocator.boot(r, x = GameLocator.locate(r, "", ""), SHA_A);
        check(x.bootState.equals("ok") && x.boot.getName().equals("boot-" + US), "boot.json names this executable: ok");
        x = GameLocator.locate(r, "", "");
        x.bootMissing.clear(); x.boot = null;
        GameLocator.boot(r, x, SHA_B);
        check(x.bootState.equals("other"), "boot.json names another executable: other");
        x = GameLocator.locate(r, "", "");
        check(x.bootState.equals("unchecked"), "executable hash not known: unchecked");
        boot(r, "boot", null); // a bare boot/ beside a mismatched boot-TITLE/: paired with game/
        x = GameLocator.locate(r, "", "");
        x.bootMissing.clear(); x.boot = null;
        GameLocator.boot(r, x, SHA_B);
        check(x.bootState.equals("unverified") && x.boot.getName().equals("boot"), "mismatched boot-TITLE skipped, boot/ used");

        // 10. missing boot files are listed
        r = fresh("bootmissing");
        game(r, "game", US, "01.21");
        File b = boot(r, "boot", null);
        new File(b, "content.bin").delete();
        x = GameLocator.locate(r, "", "");
        check(x.bootState.equals("missing") && x.bootMissing.equals(List.of("content.bin")), "missing content.bin listed");

        // 11. region and version come from param.sfo, never from the folder's name
        r = fresh("names");
        game(r, "CUSA13795-USA", EU, "01.00");
        x = GameLocator.locate(r, "", "");
        check(x.game.title.equals(EU) && x.game.version.equals("01.00"), "folder named USA, param.sfo says Europe 1.00");

        // 12. records of the executable: OCTR's manifest.json and a prepared boot.json
        String manifest = "{\"inputs\": {\"generators\": {\"boot_cache.py\": \"" + SHA_B + "\"}, \"inputs\": {\"eboot.bin\": \"" + SHA_A + "\"}}}";
        check(SHA_A.equals(Importer.manifestEboot(manifest)), "manifest.json: the eboot.bin input");
        check(SHA_B.equals(Importer.manifestEboot("{\"eboot_sha256\": \"" + SHA_B + "\"}")), "boot.json: eboot_sha256");
        check(Importer.manifestEboot("{\"eboot.bin\": \"short\"}") == null, "no 64-digit hash: none");

        // 13. a copy that stopped goes on: only files missing or of another size are left
        r = fresh("resume");
        Files.write(new File(r, "done.bin").toPath(), new byte[10]);
        Files.write(new File(r, "short.bin").toPath(), new byte[3]);
        List<Importer.Item> items = List.of(new Importer.Item("done.bin", "1", 10), new Importer.Item("short.bin", "2", 7), new Importer.Item("sub/new.bin", "3", 5));
        check(Importer.remaining(items, r) == 12, "resume: 7 + 5 bytes left");

        // 14. the PSF reader on the synthetic file
        Map<String, String> v = new LinkedHashMap<>();
        v.put("APP_VER", "01.21"); v.put("TITLE_ID", EU);
        Map<String, Object> p = GameInfo.readSfo(sfo(v));
        check(EU.equals(p.get("TITLE_ID")) && "01.21".equals(p.get("APP_VER")), "readSfo on a synthetic param.sfo");
        boolean threw = false;
        try { GameInfo.readSfo(new byte[32]); } catch (IllegalArgumentException e) { threw = true; }
        check(threw, "readSfo refuses a file that is not a param.sfo");

        // 15. a game read in place (GameFolder): its boot files are the app's, chosen by the edition it was added as
        r = fresh("folder");
        boot(r, "boot-" + US, SHA_A);
        boot(r, "boot-" + EU, SHA_B);
        x = folderResult(r, EU, SHA_B);
        check(x.bootState.equals("ok") && x.boot.getName().equals("boot-" + EU), "in place, Europe: the Europe boot files, never the USA ones");
        x = folderResult(r, US, SHA_A);
        check(x.bootState.equals("ok") && x.boot.getName().equals("boot-" + US), "in place, USA: the USA boot files");
        x = folderResult(r, EU, SHA_A); // the folder now holds another executable than the boot files were made for
        check(!x.bootState.equals("ok") && !x.boot.getName().equals("boot-" + US), "in place: a fingerprint that does not match is not ok, and the USA files are not taken instead");
        check(x.bootState.equals("other"), "in place: boot files for another executable: other");
        x = folderResult(r, EU, "");
        check(x.bootState.equals("unchecked"), "in place: fingerprint not computed yet: unchecked");
        r = fresh("folder-none");
        x = folderResult(r, US, SHA_A);
        check(x.bootState.equals("missing") && x.boot.getName().equals("boot-" + US), "in place, no boot files: missing, expected in boot-TITLE");

        // 16. names the loader's index can hold
        check(GameFolder.safeName("eboot.bin") && GameFolder.safeName("Été 2.pak"), "index: ordinary names");
        check(!GameFolder.safeName("..") && !GameFolder.safeName(".") && !GameFolder.safeName("a/b") && !GameFolder.safeName("a\tb") && !GameFolder.safeName(""), "index: '..', '.', separators and control characters refused");

        // 17. a bare boot/ (no boot.json, the USA-only layout of earlier versions) is never taken for Europe
        r = fresh("bare-eu-folder");
        boot(r, "boot", null);
        x = folderResult(r, EU, GameInfo.EU_121_SHA);
        check(x.bootState.equals("missing") && x.boot.getName().equals("boot-" + EU), "in place, Europe, only a bare boot/: not used, boot-CUSA14876 expected");
        x = folderResult(r, US, GameInfo.USA_121_SHA);
        check(x.bootState.equals("unverified") && x.boot.getName().equals("boot"), "in place, USA, bare boot/: used, shown as unverified");
        r = fresh("bare-eu-sole");
        game(r, "game-" + EU, EU, "01.21");
        boot(r, "boot", null);
        x = GameLocator.locate(r, "", "");
        GameLocator.boot(r, x, "");
        check(x.game != null && x.bootState.equals("missing") && x.boot.getName().equals("boot-" + EU), "sole Europe copy inside the app, bare boot/: not used");
        r = fresh("bare-eu-game");
        game(r, "game", EU, "01.21");
        boot(r, "boot", null);
        x = GameLocator.locate(r, "", "");
        GameLocator.boot(r, x, "");
        check(x.bootState.equals("missing"), "Europe in files/game, bare boot/: not used");
        r = fresh("eu-json-boot");
        game(r, "game", EU, "01.21");
        boot(r, "boot", GameInfo.EU_121_SHA); // a boot/ that says which executable it was made for is fine
        x = GameLocator.locate(r, "", "");
        GameLocator.boot(r, x, GameInfo.EU_121_SHA);
        check(x.bootState.equals("ok") && x.boot.getName().equals("boot"), "Europe, boot/ with a boot.json naming its executable: ok");

        // 18. an executable of one edition under the other's param.sfo (files mixed)
        check(GameInfo.editionMismatch(EU, GameInfo.USA_121_SHA) && GameInfo.editionMismatch(US, GameInfo.EU_121_SHA), "edition mismatch: USA executable with Europe param.sfo, and the reverse");
        check(!GameInfo.editionMismatch(US, GameInfo.USA_121_SHA) && !GameInfo.editionMismatch(EU, GameInfo.EU_121_SHA) && !GameInfo.editionMismatch(EU, "") && !GameInfo.editionMismatch(US, SHA_A),
              "no mismatch: matching, not computed, or unknown executable (the boot.json check covers that)");

        // 19. the documents list Broker reads (rel TAB document), names with spaces and UTF-8
        r = fresh("docs");
        File docsFile = new File(r, "docs");
        Files.write(docsFile.toPath(), "eboot.bin\tprimary:CTR/eboot.bin\nsce_sys/My File (1).bin\tprimary:CTR/sce_sys/My File (1).bin\ndonnées/Été.bin\tprimary:CTR/x\n".getBytes(StandardCharsets.UTF_8));
        Map<String, String> docs = GameFolder.docs(docsFile);
        check(docs.size() == 3 && "primary:CTR/sce_sys/My File (1).bin".equals(docs.get("sce_sys/My File (1).bin")) && "primary:CTR/x".equals(docs.get("données/Été.bin")),
              "documents list: spaces and UTF-8 names read back exactly");

        System.out.println(passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }
}

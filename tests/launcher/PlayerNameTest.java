package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Properties;

/** The player's name (PlayerName): what is accepted, how it is kept, and "Player" where there is none. That the game's
 *  own question gets it as answer: tests/player-name. Made-up folders only. Run: tests/launcher/run.sh */
public class PlayerNameTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static int problem(String typed) { return PlayerName.problem(PlayerName.clean(typed)); }

    public static void main(String[] args) throws Exception {
        // ---- what is typed ----
        for (String s : new String[] {"a", "Rocky", "Player 2", "x_X-99", "0", "ABCDEFGHIJKLMNOP", "a b c"}) check(problem(s) == PlayerName.FINE && PlayerName.clean(s).equals(s), "a name: " + s);
        for (String s : new String[] {" Rocky ", "\tRocky\n", "\u00a0Rocky\u2003", "\u200fRocky\u200e", "\ufeff \u2066Rocky\u2069 \r\n", "\0Rocky\u001b"}) check(PlayerName.clean(s).equals("Rocky") && problem(s) == PlayerName.FINE, "trimmed at both ends");
        for (String s : new String[] {"", " ", "\t\r\n", "\u00a0\u200f\u3000"}) check(problem(s) == PlayerName.EMPTY, "nothing typed is no name");
        check(problem("ABCDEFGHIJKLMNOPQ") == PlayerName.LONG && problem("  ABCDEFGHIJKLMNOP  ") == PlayerName.FINE, "16 fit, 17 do not; spaces around do not count");
        for (String s : new String[] {"لاعب", "José", "名前", "a/b", "a\\b", "a=b", "a%s", "a\nb", "a\tb", "a\0b", "a\u200fb", "a\u00a0b", "x\ud83d\ude00", "a\"b", "$HOME", "a;b", "\u0661\u0662", "Ａ"})
            check(problem(s) == PlayerName.UNKNOWN, "refused: " + s.codePointAt(s.length() - 1));
        check(PlayerName.unknown("x\ud83d\ude00y").equals("\ud83d\ude00") && PlayerName.unknown("abفc").equals("ف") && PlayerName.unknown("ok").isEmpty(), "it says which character, whole");
        check(problem("اسم طويل جدا للاعب واحد") == PlayerName.UNKNOWN, "the letters are said before the length");
        for (int c = 0; c < 0x10000; ++c) { // whatever is accepted is plain ASCII: one byte a letter, 16 at most
            String s = "a" + (char) c + "b";
            boolean ok = c < 128 && (Character.isLetterOrDigit(c) || c == ' ' || c == '_' || c == '-');
            if ((problem(s) == PlayerName.FINE) != ok) check(false, "character " + c);
        }
        check(PlayerName.MAX + 1 == 17, "with its closing zero it fills the 17 bytes the game has for it");

        // ---- kept ----
        File top = Files.createTempDirectory("name").toFile(), app = new File(top, "settings/app.properties"), save = new File(top, "user/savedata/slot"), graphics = new File(top, "settings/graphics.properties");
        app.getParentFile().mkdirs(); save.getParentFile().mkdirs();
        byte[] saved = new byte[5000]; new java.util.Random(1).nextBytes(saved);
        Files.write(save.toPath(), saved); Files.write(graphics.toPath(), "preset=performance\n".getBytes());
        long time = save.lastModified();
        check(PlayerName.of(Mods.load(app)).equals("Player") && !app.exists(), "a new install: Player, and asking stores nothing");
        Properties p = Mods.load(app); p.setProperty("lang", "ar"); p.setProperty("touch_hidden", "1"); Mods.store(app, p);
        check(PlayerName.of(Mods.load(app)).equals("Player"), "settings without a name: Player");
        p = Mods.load(app); PlayerName.set(p, "Rocky_7"); Mods.store(app, p);
        p = Mods.load(app);
        check(PlayerName.of(p).equals("Rocky_7") && p.getProperty("lang").equals("ar") && p.getProperty("touch_hidden").equals("1"), "read again from the file: the name, and the other settings as they were");
        for (String s : new String[] {"", "لاعب", "ABCDEFGHIJKLMNOPQ", " a"  + "\n"}) {
            boolean refused = false;
            try { PlayerName.set(p, s); } catch (IllegalArgumentException e) { refused = true; }
            check(refused && PlayerName.of(p).equals("Rocky_7"), "what is no name does not get in");
        }
        PlayerName.set(p, "Player"); Mods.store(app, p);
        check(PlayerName.of(Mods.load(app)).equals("Player") && !Mods.load(app).containsKey(PlayerName.KEY), "back to Player: as without a choice");
        for (String s : new String[] {"", "   ", "لاعب", "ABCDEFGHIJKLMNOPQRSTUVWXYZ", "a/../b", "\0"}) { p.setProperty(PlayerName.KEY, s); check(PlayerName.of(p).equals("Player"), "a broken setting: Player"); }
        p.setProperty(PlayerName.KEY, " Ann "); check(PlayerName.of(p).equals("Ann"), "spaces around a stored name do not reach the game");
        Files.write(app.toPath(), new byte[] {0, 1, 2, (byte) 0xff}); check(PlayerName.of(Mods.load(app)).equals("Player"), "a damaged settings file: Player");
        check(Arrays.equals(saved, Files.readAllBytes(save.toPath())) && save.lastModified() == time && new String(Files.readAllBytes(graphics.toPath())).equals("preset=performance\n"), "saves and the other settings files are as they were");
        File log = new File(top, SettingsLog.NAME);
        check(log.isFile() && new String(Files.readAllBytes(log.toPath()), "UTF-8").contains(PlayerName.KEY) && !new String(Files.readAllBytes(log.toPath()), "UTF-8").contains("Rocky"), "the settings log says that it changed, not to what");

        // ---- where it goes (the text of the code: starting a game needs a phone) ----
        String dir = System.getProperty("ctrnf.app");
        if (dir != null) {
            String game = new String(Files.readAllBytes(new File(dir, "Game.java").toPath()), "UTF-8"), all = "";
            for (File f : new File(dir).listFiles((d, n) -> n.endsWith(".java"))) all += new String(Files.readAllBytes(f.toPath()), "UTF-8");
            check(game.contains("env.put(\"BB_USER_NAME\", PlayerName.of(Mods.load(Launcher.appState(c))));"), "each start of the game gets the stored name");
            check(all.split("\"BB_USER_NAME\"", -1).length == 5, "and only a Wi-Fi room's start and an online one (RyuNet, not open yet; OnlineStart, a test) set it again");
        }
        try (java.util.stream.Stream<java.nio.file.Path> f = Files.walk(top.toPath())) { f.sorted(java.util.Comparator.reverseOrder()).forEach(x -> x.toFile().delete()); }
        System.out.println("PlayerNameTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

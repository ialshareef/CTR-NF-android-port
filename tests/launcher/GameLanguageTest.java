package dev.ctrnf.testapp;

import java.util.Properties;

/** The game's own language (GameLanguage): what each edition offers, the number sent for it, English until chosen, one
 *  choice per edition, and a choice an edition does not have never sent. Settings only. Run: tests/launcher/run.sh */
public class GameLanguageTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static String list(String title) { StringBuilder s = new StringBuilder(); for (GameLanguage.Choice c : GameLanguage.of(title)) s.append(c.code).append('=').append(c.system).append(' '); return s.toString().trim(); }

    public static void main(String[] args) throws Exception {
        final String US = GameInfo.USA, EU = GameInfo.EUROPE;
        check(list(EU).equals("en=1 fr=2 de=4 es=3 it=5 ar=21"), "Europe: " + list(EU));
        check(list(US).equals("en=1 fr=22 es=20 pt=17"), "USA: " + list(US));
        check(list("").equals("en=1") && list("CUSA99999").equals("en=1"), "an unknown game: English only");
        check(!GameLanguage.has(US, "ar") && GameLanguage.has(EU, "ar"), "Arabic: in the European edition only");
        check(!GameLanguage.has(EU, "zh-Hans") && !GameLanguage.has(EU, "ja") && !GameLanguage.has(US, "de"), "no language is invented");

        Properties a = new Properties();
        a.setProperty("lang", "ar");
        check(GameLanguage.get(a, EU).system == 1 && !GameLanguage.chosen(a, EU), "no choice: English as before, whatever the app's language");
        check(GameLanguage.sameAsLauncher(a, EU, "ar").code.equals("ar"), "the app's language is offered when the edition has it");
        check(GameLanguage.sameAsLauncher(a, US, "ar") == null, "and not when it does not");
        check(GameLanguage.sameAsLauncher(a, EU, "en") == null, "nor when the game has it already");

        GameLanguage.set(a, EU, "ar");
        check(GameLanguage.get(a, EU).system == 21 && GameLanguage.get(a, US).system == 1, "a choice is its edition's alone");
        check(a.getProperty("lang").equals("ar") && a.size() == 2, "the app's language and other settings are untouched");
        a.setProperty("lang", "fr");
        check(GameLanguage.get(a, EU).code.equals("ar"), "changing the app's language does not change the game's");
        for (String bad : new String[] {"ar", "de", "", "zh"}) {
            boolean refused = false;
            try { GameLanguage.set(a, US, bad); } catch (IllegalArgumentException e) { refused = true; }
            check(refused && !GameLanguage.chosen(a, US), "USA refuses \"" + bad + "\"");
        }
        a.setProperty("game_language_" + US, "ar"); // a damaged or edited settings file
        check(GameLanguage.get(a, US).system == 1, "a stored language the edition does not have is not sent");
        Properties kept = new Properties();
        GameLanguage.copy(a, kept);
        check(kept.size() == 1 && GameLanguage.get(kept, EU).code.equals("ar"), "Restore Defaults keeps a valid choice, and only that");
        GameLanguage.set(a, EU, "en");
        check(GameLanguage.get(a, EU).system == 1, "back to English");

        String game = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(System.getProperty("ctrnf.app"), "Game.java")), "UTF-8");
        check(game.contains("env.put(\"BB_LANGUAGE\", String.valueOf(speaks.system))") && !game.contains("env.put(\"BB_LANGUAGE\", \"1\")"), "Game sends the choice");
        System.out.println("GameLanguageTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** The language of the game's own texts and voices. It is not the launcher's language: the game asks the system for one while
 *  it runs (sceSystemServiceParamGetInt, the PS4's language number), the loader answers with BB_LANGUAGE, which Game sets at
 *  each start, and the game then reads its own texts of that language (..._en.lng, ..._ar.lng). No game file and no save is
 *  touched, and the next start with another choice goes back.
 *
 *  Each edition was sold with its own languages, and only those are offered: read from the files of both, 1.21 (the text
 *  tables in update.pak, update2.pak, permanent.pak and languagestartup.pak). A number that an edition has no texts for is
 *  never sent. Until the player chooses, the game gets what it always got here, English.
 *
 *  Kept in settings/app.properties for each edition by itself. Plain Java (no Android): tests/launcher/GameLanguageTest.java. */
final class GameLanguage {
    /** A language of the game: its short name (as kept), the PS4's number, the ending of its files, and its own name. */
    static final class Choice {
        final String code, files, nativeName; final int system;
        Choice(String code, int system, String files, String nativeName) { this.code = code; this.system = system; this.files = files; this.nativeName = nativeName; }
    }
    static final Choice ENGLISH = new Choice("en", 1, "en", "English");
    private static final Choice[] USA = {ENGLISH, new Choice("fr", 22, "fr", "Français (Canada)"), new Choice("es", 20, "mx", "Español (Latinoamérica)"), new Choice("pt", 17, "pt", "Português (Brasil)")};
    private static final Choice[] EUROPE = {ENGLISH, new Choice("fr", 2, "fr", "Français"), new Choice("de", 4, "de", "Deutsch"), new Choice("es", 3, "es", "Español"),
        new Choice("it", 5, "it", "Italiano"), new Choice("ar", 21, "ar", "العربية")};

    private GameLanguage() { }

    /** The languages of an edition, English first; only English for a game that is neither. */
    static List<Choice> of(String title) {
        List<Choice> out = new ArrayList<>();
        for (Choice c : GameInfo.EUROPE.equals(title) ? EUROPE : GameInfo.USA.equals(title) ? USA : new Choice[] {ENGLISH}) out.add(c);
        return out;
    }
    private static Choice find(String title, String code) { for (Choice c : of(title)) if (c.code.equals(code)) return c; return null; }
    private static String key(String title) { return "game_language_" + title; }

    /** The language for a start: the player's choice, or English without one or with one this edition does not have. */
    static Choice get(Properties app, String title) {
        Choice c = find(title, app.getProperty(key(title), ""));
        return c != null ? c : ENGLISH;
    }
    /** Whether an edition has a language of the launcher (its code). */
    static boolean has(String title, String launcher) { return find(title, launcher.split("-")[0]) != null; }
    static boolean chosen(Properties app, String title) { return find(title, app.getProperty(key(title), "")) != null; }
    static void set(Properties app, String title, String code) {
        if (!GameFolder.known(title) || find(title, code) == null) throw new IllegalArgumentException("not a language of this edition");
        app.setProperty(key(title), code);
    }
    /** The choices of both editions, from one set of settings to another (Restore Defaults: a language is a choice, as the name is). */
    static void copy(Properties from, Properties to) { for (String t : GameFolder.EDITIONS) if (chosen(from, t)) to.setProperty(key(t), get(from, t).code); }
    /** Whether the edition has the launcher's language (its code, L.code()) while the game is set to another: worth saying. */
    static Choice sameAsLauncher(Properties app, String title, String launcher) {
        Choice c = find(title, launcher.split("-")[0]);
        return c == null || c == get(app, title) ? null : c;
    }
}

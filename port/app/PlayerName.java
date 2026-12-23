package dev.ctrnf.testapp;

import java.util.Properties;

/** The player's name in the game. The game keeps no name of its own: it asks the system for the user's name while it runs
 *  (sceUserServiceGetUserName), and the loader answers with BB_USER_NAME, which Game sets at each start. So a name is one
 *  line in the app's own settings; no game file and no save is touched.
 *
 *  The game gives the answer room for 17 bytes with the closing zero (USA and Europe 1.21): a longer name would be
 *  refused and leave it without any. PS4 names are letters, digits, "-" and "_"; a space is known to work too (the
 *  loader's own "Player 2"). Other letters are not accepted: nothing shows that the game's fonts have them.
 *
 *  Plain Java (no Android): tests/launcher/PlayerNameTest.java. */
final class PlayerName {
    static final String KEY = "player_name", DEFAULT = "Player";
    static final int MAX = 16;
    static final int FINE = 0, EMPTY = 1, UNKNOWN = 2, LONG = 3;

    private PlayerName() { }

    /** Without the spaces, line ends and invisible marks (direction marks that keyboards add) at both ends. */
    static String clean(String typed) {
        int from = 0, to = typed.length();
        while (from < to && blank(typed.charAt(from))) ++from;
        while (to > from && blank(typed.charAt(to - 1))) --to;
        return typed.substring(from, to);
    }
    private static boolean blank(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || Character.isISOControl(c) || Character.getType(c) == Character.FORMAT;
    }
    private static boolean known(char c) { return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c >= '0' && c <= '9' || c == ' ' || c == '_' || c == '-'; }

    /** What is wrong with a cleaned name (FINE: nothing). */
    static int problem(String name) {
        return name.isEmpty() ? EMPTY : !unknown(name).isEmpty() ? UNKNOWN : name.length() > MAX ? LONG : FINE;
    }
    /** The first character that a name cannot have, whole ("" without one). */
    static String unknown(String name) {
        for (int i = 0; i < name.length(); ++i) if (!known(name.charAt(i))) return new String(Character.toChars(name.codePointAt(i)));
        return "";
    }

    /** The name for the game: the stored one, or "Player" without one, also where the stored one is no name (a settings file changed by hand). */
    static String of(Properties app) {
        String name = clean(app.getProperty(KEY, DEFAULT));
        return problem(name) == FINE ? name : DEFAULT;
    }
    /** Puts a cleaned name into the settings; "Player" is no choice and leaves nothing there. */
    static void set(Properties app, String name) {
        if (problem(name) != FINE) throw new IllegalArgumentException("not a name");
        if (name.equals(DEFAULT)) app.remove(KEY); else app.setProperty(KEY, name);
    }
}

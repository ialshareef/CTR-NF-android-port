package dev.ctrnf.testapp;

import android.content.Context;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/** The interface language. Every shown text is written as L.t(arabic, english): Arabic and English are in the code
 *  (both complete, reviewed with the project). The other languages come from assets/i18n/strings.txt (port/app/i18n),
 *  a table keyed by the English text that holds every text the app shows (I18nTest). A text it did not hold would be
 *  shown in English (the fallback), never empty, so a missing translation can never hide a screen's meaning.
 *
 *  Arabic is right to left; every other language left to right. The choice is kept in settings/app.properties
 *  ("lang" = a code of LANGUAGES); without one, the phone's language decides when it is one of them, else English.
 *  The table is read once per process (a few hundred kilobytes); tests/launcher/I18nTest.java checks it. */
final class L {
    /** A language: its code (as stored and as the table's column), its English name and its own name. */
    static final class Lang {
        final String code, english, nativeName;
        Lang(String code, String english, String nativeName) { this.code = code; this.english = english; this.nativeName = nativeName; }
        /** "Français — French" (the English name alone for English). */
        String label() { return english.equals(nativeName) ? english : nativeName + " — " + english; }
        Locale locale() { return Locale.forLanguageTag(code); }
    }
    /** The languages offered, sorted by English name (locale-independent: plain String order of ASCII names). */
    static final List<Lang> LANGUAGES;
    static {
        List<Lang> l = new ArrayList<>();
        l.add(new Lang("ar", "Arabic", "العربية"));
        l.add(new Lang("zh-Hans", "Chinese (Simplified)", "简体中文"));
        l.add(new Lang("zh-Hant", "Chinese (Traditional)", "繁體中文"));
        l.add(new Lang("en", "English", "English"));
        l.add(new Lang("fr", "French", "Français"));
        l.add(new Lang("de", "German", "Deutsch"));
        l.add(new Lang("it", "Italian", "Italiano"));
        l.add(new Lang("ja", "Japanese", "日本語"));
        l.add(new Lang("ko", "Korean", "한국어"));
        l.add(new Lang("pl", "Polish", "Polski"));
        l.add(new Lang("pt", "Portuguese", "Português"));
        l.add(new Lang("ru", "Russian", "Русский"));
        l.add(new Lang("es", "Spanish", "Español"));
        l.sort((a, b) -> a.english.compareTo(b.english));
        LANGUAGES = Collections.unmodifiableList(l);
    }
    static Lang lang(String code) {
        for (Lang x : LANGUAGES) if (x.code.equals(code)) return x;
        return null;
    }

    private static volatile String code = "en";
    private static volatile Map<String, String> table = Collections.emptyMap(); // English (trimmed) -> this language
    private static boolean loaded;

    private L() { }

    static synchronized void init(Context c) {
        if (loaded) return;
        String stored = Mods.load(Launcher.appState(c)).getProperty("lang", "");
        use(c, choose(stored, Locale.getDefault()));
        loaded = true;
    }
    /** The language the person chose, always; the phone's only while none was chosen (a new install). */
    static String choose(String stored, Locale phone) { return lang(stored) != null ? stored : fromPhone(phone); }
    /** The phone's language as one of ours: Chinese by script (or region), else the language itself, else English. */
    static String fromPhone(Locale p) {
        String l = p.getLanguage();
        if (l.equals("zh")) {
            String s = p.getScript(), r = p.getCountry();
            return s.equals("Hant") || (s.isEmpty() && (r.equals("TW") || r.equals("HK") || r.equals("MO"))) ? "zh-Hant" : "zh-Hans";
        }
        return lang(l) != null ? l : "en";
    }
    private static void use(Context c, String to) {
        Map<String, String> t = Collections.emptyMap();
        if (!to.equals("ar") && !to.equals("en") && c != null) {
            try (InputStream in = c.getAssets().open("i18n/strings.txt")) { t = column(in, to); }
            catch (Exception e) { t = Collections.emptyMap(); } // no table: English, never a broken screen
        }
        table = t;
        code = to;
    }

    /** Tests only (tests/launcher/I18nTest.java): a language and its table without a Context. */
    static void useForTest(String to, Map<String, String> t) { code = to; table = t == null ? Collections.<String, String>emptyMap() : t; loaded = true; }

    static boolean ar() { return code.equals("ar"); }
    /** Left to right (every language but Arabic). Kept under its old name: the code uses it for direction only. */
    static boolean en() { return !ar(); }
    static String code() { return code; }
    static Lang current() { Lang x = lang(code); return x != null ? x : lang("en"); }

    static void set(Context c, String to) throws Exception {
        if (lang(to) == null) throw new IllegalArgumentException("language " + to);
        Properties app = Mods.load(Launcher.appState(c));
        app.setProperty("lang", to);
        Mods.store(Launcher.appState(c), app);
        use(c, to);
        loaded = true;
    }

    /** The text in the chosen language: Arabic, English, or the table's translation of the English (keeping the
     *  English text's leading and trailing spaces, which join the pieces of a sentence), else the English. */
    static String t(String arabic, String eng) {
        if (code.equals("ar")) return arabic;
        if (table.isEmpty()) return eng;
        return translate(table, eng);
    }
    /** A text kept in both languages (english, arabic), shown later with t(): written like t(), so that the language
     *  table and its checks see it. */
    static String[] pair(String arabic, String eng) { return new String[] {eng, arabic}; }
    /** The name of a choice listed as "name (note) — what it does". */
    static String head(String label) { return label.split(" — ")[0].replaceFirst("\\s*[(（].*", "").trim(); }
    private static final String WIDE = "，。、；：）？！";
    private static final String CLOSING = ",.，。、；：）)”」？";
    static String translate(Map<String, String> table, String eng) {
        int a = 0, b = eng.length();
        while (a < b && Character.isWhitespace(eng.charAt(a))) ++a;
        while (b > a && Character.isWhitespace(eng.charAt(b - 1))) --b;
        String tr = table.get(eng.substring(a, b));
        if (tr == null || tr.isEmpty()) return eng;
        // a piece that begins with a closing mark in this language ("X, …" for "X is …") stands right after the value
        String lead = CLOSING.indexOf(tr.charAt(0)) >= 0 ? "" : eng.substring(0, a);
        if (tr.charAt(0) == '（') lead = "";
        // Chinese and Japanese: no space after a mark (it fills a whole square), nor between two halves of a long sentence
        char end = tr.charAt(tr.length() - 1);
        String tail = WIDE.indexOf(end) >= 0 || tr.length() > 25 && end >= 0x3040 && end <= 0x9FFF ? eng.substring(b).replace(" ", "") : eng.substring(b);
        return lead + tr + tail;
    }

    /** One language's column of the table: a header line "en | code | code…", then one row per English text, the
     *  columns separated by " | " (readable side by side for a reviewer); "#" lines are comments; \n is an escape.
     *  An empty cell, or a row with fewer columns, leaves that text in English for that language. */
    static Map<String, String> column(InputStream in, String lang) throws java.io.IOException {
        Map<String, String> m = new HashMap<>();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        int col = -1;
        for (String line; (line = r.readLine()) != null; ) {
            if (line.trim().isEmpty() || line.startsWith("#")) continue;
            String[] f = line.split(" \\| ", -1);
            if (col < 0) {
                for (int i = 1; i < f.length; ++i) if (f[i].trim().equals(lang)) col = i;
                if (col < 0) return m; // the language is not in the table
                continue;
            }
            if (f.length > col && !f[col].trim().isEmpty()) m.put(unescape(f[0].trim()), unescape(f[col].trim()));
        }
        return m;
    }
    static String unescape(String s) { return s.replace("\\n", "\n").replace("\\t", "\t"); }

    /** A left-to-right piece (a path, a version, a file name) inside a sentence of either direction: kept whole and in
     *  its own order (Unicode isolate marks), so numbers and Latin text do not mix with the Arabic around them. */
    static String ltr(String s) { return "⁦" + s + "⁩"; }

    /** A name inside another sentence, kept in one piece; one with Arabic in it ("Turnip المدمج (Mesa …)") reads from the right. */
    static String name(String s) { return Mods.arabicText(s) ? "\u2067" + s + "\u2069" : ltr(s); }

    /** View layout direction for the chosen language. */
    static int direction() { return ar() ? android.view.View.LAYOUT_DIRECTION_RTL : android.view.View.LAYOUT_DIRECTION_LTR; }
    /** The chosen language's locale, for text shaping and the right CJK glyphs (Han characters differ by locale). */
    static Locale locale() { return current().locale(); }
}

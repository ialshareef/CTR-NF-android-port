package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The interface languages (L.java and port/app/i18n/strings.txt): the language list (13, native names, sorted by
 *  English name with a locale-independent order), the phone-language default, direction (Arabic RTL, the rest LTR),
 *  the table's format and keys (every key is a text the code shows; every cell filled; punctuation that the code
 *  relies on kept, with the numbers, paths and file names), every text the code shows translated in every language,
 *  a missing key falling back to English, and the spaces that join sentence pieces. Run: tests/launcher/run.sh */
public class I18nTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }

    static final String S = "\"(?:[^\"\\\\]|\\\\.)*\"", ARG = "\\s*" + S + "(?:\\s*\\+\\s*" + S + ")*\\s*";
    static final Pattern CALL = Pattern.compile("\\bL\\.(?:t|pair)\\((" + ARG + "),(" + ARG + ")\\)", Pattern.DOTALL);
    static final Pattern LIT = Pattern.compile(S);

    /** What must stay as it is in every language: title IDs, file names and paths, versions, checksums' name, signs. */
    static final Pattern KEPT = Pattern.compile("CUSA\\d+|[\\w-]+\\.(?:bin|sfo|txt|json|py)\\b|(?:files|saves|boot|trophies)/|SHA-256|_unlockAll|\\d+p\\b|\\d+\\.\\d+|[✕▼⇄☰●]|CTRNF-saves-<date>|CTR-port-Save-Backup-<date>");

    /** The number formats of a text given to String.format: another order or type would stop the app. */
    static java.util.List<String> specs(String s) {
        java.util.List<String> l = new java.util.ArrayList<>();
        for (Matcher m = Pattern.compile("%(?:\\.\\d)?[df]|%%").matcher(s); m.find(); ) l.add(m.group());
        return l;
    }

    static String literal(String arg) {
        StringBuilder b = new StringBuilder();
        Matcher m = LIT.matcher(arg);
        while (m.find()) {
            String body = m.group().substring(1, m.group().length() - 1);
            for (int i = 0; i < body.length(); ++i) {
                char c = body.charAt(i);
                if (c == '\\' && i + 1 < body.length()) {
                    char n = body.charAt(++i);
                    b.append(n == 'n' ? '\n' : n == 't' ? '\t' : n);
                } else b.append(c);
            }
        }
        return b.toString();
    }

    public static void main(String[] args) throws Exception {
        File app = new File(System.getProperty("ctrnf.app", "port/app"));
        // ---- the texts the code shows (English argument of every literal L.t) ----
        Map<String, String> english = new HashMap<>(); // trimmed -> as written
        Map<String, String> arabicOf = new HashMap<>();
        for (File f : app.listFiles((d, n) -> n.endsWith(".java") && !n.equals("L.java"))) {
            String src = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            Matcher m = CALL.matcher(src);
            while (m.find()) {
                String en = literal(m.group(2)), ar = literal(m.group(1));
                english.put(en.trim(), en);
                arabicOf.put(en.trim(), ar);
            }
        }
        check(english.size() > 500, "the code shows more than 500 distinct texts (" + english.size() + ")");
        int arabicMissing = 0;
        for (Map.Entry<String, String> e : arabicOf.entrySet()) if (e.getValue().trim().isEmpty() && !e.getKey().isEmpty()) ++arabicMissing;
        check(arabicMissing == 0, "every text has an Arabic form (" + arabicMissing + " empty)");

        // ---- the language list ----
        String[] want = {"ar", "zh-Hans", "zh-Hant", "en", "fr", "de", "it", "ja", "ko", "pl", "pt", "ru", "es"};
        check(L.LANGUAGES.size() == want.length, "13 languages");
        Set<String> codes = new HashSet<>();
        for (L.Lang x : L.LANGUAGES) { codes.add(x.code); check(!x.nativeName.isEmpty() && !x.english.isEmpty(), "names of " + x.code); }
        for (String w : want) check(codes.contains(w), "language offered: " + w);
        for (int i = 1; i < L.LANGUAGES.size(); ++i)
            check(L.LANGUAGES.get(i - 1).english.compareTo(L.LANGUAGES.get(i).english) < 0, "sorted by English name: " + L.LANGUAGES.get(i - 1).english + " < " + L.LANGUAGES.get(i).english);
        List<String> order = new ArrayList<>();
        for (L.Lang x : L.LANGUAGES) order.add(x.english);
        check(order.toString().equals("[Arabic, Chinese (Simplified), Chinese (Traditional), English, French, German, Italian, Japanese, Korean, Polish, Portuguese, Russian, Spanish]"), "exact order: " + order);
        Locale saved = Locale.getDefault();
        Locale.setDefault(new Locale("tr", "TR")); // a locale with unusual case rules must not change the order
        List<L.Lang> again = new ArrayList<>(L.LANGUAGES);
        again.sort((a, b) -> a.english.compareTo(b.english));
        check(again.equals(L.LANGUAGES), "order independent of the phone's locale");
        Locale.setDefault(saved);
        check(L.lang("fr").label().equals("Français — French") && L.lang("en").label().equals("English") && L.lang("ar").label().equals("العربية — Arabic"), "labels: native — English");
        check(L.lang("xx") == null, "unknown code");

        // ---- the phone's language as the first default ----
        check(L.fromPhone(Locale.forLanguageTag("ar-SA")).equals("ar"), "phone ar-SA -> ar");
        check(L.fromPhone(Locale.forLanguageTag("fr-CA")).equals("fr"), "phone fr-CA -> fr");
        check(L.fromPhone(Locale.forLanguageTag("zh-Hant-TW")).equals("zh-Hant"), "phone zh-Hant-TW -> zh-Hant");
        check(L.fromPhone(Locale.forLanguageTag("zh-TW")).equals("zh-Hant") && L.fromPhone(Locale.forLanguageTag("zh-HK")).equals("zh-Hant"), "phone zh-TW / zh-HK -> zh-Hant");
        check(L.fromPhone(Locale.forLanguageTag("zh-CN")).equals("zh-Hans") && L.fromPhone(Locale.forLanguageTag("zh")).equals("zh-Hans"), "phone zh-CN / zh -> zh-Hans");
        check(L.fromPhone(Locale.forLanguageTag("pt-BR")).equals("pt"), "phone pt-BR -> pt");
        check(L.fromPhone(Locale.forLanguageTag("tr-TR")).equals("en") && L.fromPhone(Locale.forLanguageTag("hi-IN")).equals("en"), "phone in another language -> English");

        // ---- the person's choice wins over the phone's language; nothing but a Traditional Chinese phone starts in zh-Hant ----
        String[] phones = {"en-US", "ar-SA", "zh-TW", "zh-CN", "ko-KR", "it-IT", "tr-TR"};
        for (L.Lang x : L.LANGUAGES) for (String p : phones)
            check(L.choose(x.code, Locale.forLanguageTag(p)).equals(x.code), "saved " + x.code + " kept on a " + p + " phone");
        for (String none : new String[] {"", "xx"}) for (String p : phones)
            check(L.choose(none, Locale.forLanguageTag(p)).equals(L.fromPhone(Locale.forLanguageTag(p))), "no choice (" + none + "): the phone's " + p);
        for (Locale p : Locale.getAvailableLocales()) {
            boolean traditional = p.getLanguage().equals("zh") && (p.getScript().equals("Hant") || p.getScript().isEmpty() && java.util.Arrays.asList("TW", "HK", "MO").contains(p.getCountry()));
            check(L.choose("", p).equals("zh-Hant") == traditional, "new install on " + p + ": Traditional Chinese only for a phone set to it");
        }
        String restore = new String(Files.readAllBytes(new File(app, "Launcher.java").toPath()), StandardCharsets.UTF_8);
        check(restore.contains("kept.setProperty(\"lang\", L.code());") && restore.contains("Mods.store(appState(this), kept);"), "Restore Defaults keeps the language");

        // ---- the table ----
        File table = new File(app, "i18n/strings.txt");
        check(table.isFile(), "port/app/i18n/strings.txt exists");
        List<String> lines = Files.readAllLines(table.toPath(), StandardCharsets.UTF_8);
        String header = null;
        int rows = 0, badRows = 0, unknownKeys = 0;
        Set<String> keys = new HashSet<>();
        for (String line : lines) {
            if (line.trim().isEmpty() || line.startsWith("#")) continue;
            String[] f = line.split(" \\| ", -1);
            if (header == null) { header = line; continue; }
            ++rows;
            if (f.length != 12) { ++badRows; System.out.println("  row with " + f.length + " columns: " + line); continue; }
            for (String cell : f) if (cell.trim().isEmpty()) { ++badRows; System.out.println("  empty cell: " + line); break; }
            if (!keys.add(L.unescape(f[0].trim()))) { ++badRows; System.out.println("  duplicate key: " + f[0]); }
            if (!english.containsKey(L.unescape(f[0].trim()))) { ++unknownKeys; System.out.println("  key not shown by the code: " + f[0]); }
        }
        check(header != null && header.equals("en | zh-Hans | zh-Hant | fr | de | it | ja | ko | pl | pt | ru | es"), "header lists the 11 table languages");
        check(badRows == 0, "every row has 12 filled columns and a unique key");
        check(unknownKeys == 0, "every key is a text the code shows (no stale rows)");
        for (String en : english.keySet()) if (!en.isEmpty() && !keys.contains(en)) check(false, "every text the code shows is in the table: " + en);
        check(rows > 700, "more than 700 rows (" + rows + ")");

        System.out.println("  coverage (texts the code shows: " + english.size() + "; Arabic and English complete):");
        for (String code : new String[] {"zh-Hans", "zh-Hant", "fr", "de", "it", "ja", "ko", "pl", "pt", "ru", "es"}) {
            Map<String, String> col;
            try (InputStream in = new FileInputStream(table)) { col = L.column(in, code); }
            check(col.size() == rows, code + ": every row translated (" + col.size() + ")");
            int nonAscii = 0;
            for (Map.Entry<String, String> e : col.entrySet()) {
                String k = e.getKey(), v = e.getValue();
                if (k.endsWith(":")) check(v.endsWith(":") || v.endsWith("："), code + ": keeps the colon of \"" + k + "\"");
                if (k.endsWith("…")) check(v.endsWith("…"), code + ": keeps the ellipsis of \"" + k + "\"");
                if (k.contains("(CUSA")) check(v.contains(k.substring(k.indexOf("(CUSA") + 1, k.indexOf("(CUSA") + 10)), code + ": keeps the title ID in \"" + k + "\"");
                check(specs(k).equals(specs(v)), code + ": the same format codes in the same order in \"" + k + "\"");
                Matcher token = KEPT.matcher(k);
                while (token.find()) check(v.contains(token.group()) || v.replace(',', '.').contains(token.group()), code + ": keeps " + token.group() + " of \"" + k + "\"");
                check(k.split("\n", -1).length == v.split("\n", -1).length, code + ": keeps the line breaks of \"" + k + "\"");
                if (k.startsWith("Not done")) check(v.startsWith(col.get("Not done")), code + ": \"" + k + "\" begins as \"Not done\"");
                if (k.startsWith("Error")) check(v.startsWith(col.get("Error")), code + ": \"" + k + "\" begins as \"Error\"");
                for (char c : v.toCharArray()) if (c > 127) { ++nonAscii; break; }
                check(!v.contains(" | ") && !v.contains("\uFFFD"), code + ": clean cell for \"" + k + "\"");
            }
            if (code.startsWith("zh") || code.equals("ja") || code.equals("ko") || code.equals("ru"))
                check(nonAscii > rows * 0.8, code + ": written in its own script (UTF-8 read correctly)");
            // The code tests a message with startsWith(L.t("لم يتم", "Not done")) when the message began with "Not done: ".
            check(col.get("Not done:").startsWith(col.get("Not done")), code + ": \"Not done:\" begins with \"Not done\"");
            System.out.println(String.format(Locale.ROOT, "    %-7s %3d of %d texts", code, col.size(), rows));
        }

        // ---- lookups, fallback and direction ----
        Map<String, String> fr = new HashMap<>();
        fr.put("Button:", "Bouton :"); fr.put("Play", "Jouer");
        L.useForTest("fr", fr);
        check(L.t("زر", "Play").equals("Jouer"), "translated");
        check(L.t("زر", "  Button: ").equals("  Bouton : "), "leading and trailing spaces of the English kept around the translation");
        check(L.t("نص", "Not in the table").equals("Not in the table"), "missing key -> English");
        fr.put("is not applied", ", n'est pas appliqué");
        check(L.t("نص", " is not applied ").equals(", n'est pas appliqué "), "a piece that begins with a comma stands right after the value before it");
        fr.put("Touch:", "觸控："); fr.put("(changed)", "（已變更）");
        check(L.t("نص", "Touch: ").equals("觸控："), "no space after a full-width mark");
        check(L.t("نص", " (changed) ").equals("（已變更）"), "no space around full-width brackets");
        fr.put("A first half of a long sentence, said in Chinese, that goes on", "這是一個很長的句子的前半部分，它會在下一段文字中繼續，中間沒有空格");
        check(!L.t("نص", "A first half of a long sentence, said in Chinese, that goes on ").endsWith(" "), "no space inside a Chinese sentence");
        check(L.head("Fit / Keep (default) — the whole picture").equals("Fit / Keep") && L.head("Custom").equals("Custom"), "a choice's name alone");
        check(L.t("نص", "").isEmpty(), "empty text stays empty");
        check(!L.ar() && L.en() && L.direction() == android.view.View.LAYOUT_DIRECTION_LTR, "French: left to right");
        Map<String, String> emptyCell = new HashMap<>(); emptyCell.put("Play", "");
        check(L.translate(emptyCell, "Play").equals("Play"), "empty translation -> English");
        L.useForTest("ar", null);
        check(L.t("لعب", "Play").equals("لعب") && L.ar() && L.direction() == android.view.View.LAYOUT_DIRECTION_RTL, "Arabic: the code's Arabic, right to left");
        L.useForTest("en", null);
        check(L.t("لعب", "Play").equals("Play") && L.direction() == android.view.View.LAYOUT_DIRECTION_LTR, "English: the code's English, left to right");
        L.useForTest("ja", null);
        check(L.t("لعب", "Play").equals("Play"), "no table loaded -> English, never empty");
        try (InputStream in = new FileInputStream(table)) { check(L.column(in, "xx").isEmpty(), "a language not in the table -> nothing (English)"); }
        L.useForTest("en", null);

        System.out.println("I18nTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

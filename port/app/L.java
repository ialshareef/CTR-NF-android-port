package dev.ctrnf.testapp;

import android.content.Context;
import java.util.Locale;
import java.util.Properties;

/** The interface language: Arabic (right to left) or English (left to right). One code base: every shown text is
 *  written as L.t(arabic, english). The choice is kept in settings/app.properties ("lang" = ar | en); without one, the
 *  phone's first language decides (Arabic if it is Arabic, English otherwise). */
final class L {
    private static volatile boolean english;
    private static boolean loaded;

    private L() { }

    static synchronized void init(Context c) {
        if (loaded) return;
        String lang = Mods.load(Launcher.appState(c)).getProperty("lang", "");
        english = lang.isEmpty() ? !Locale.getDefault().getLanguage().equals("ar") : lang.equals("en");
        loaded = true;
    }
    static boolean en() { return english; }
    static String code() { return english ? "en" : "ar"; }

    static void set(Context c, boolean toEnglish) throws Exception {
        Properties app = Mods.load(Launcher.appState(c));
        app.setProperty("lang", toEnglish ? "en" : "ar");
        Mods.store(Launcher.appState(c), app);
        english = toEnglish;
        loaded = true;
    }

    /** The text in the chosen language. */
    static String t(String arabic, String eng) { return english ? eng : arabic; }

    /** A left-to-right piece (a path, a version, a file name) inside a sentence of either direction: kept whole and in
     *  its own order (Unicode isolate marks), so numbers and Latin text do not mix with the Arabic around them. */
    static String ltr(String s) { return "⁦" + s + "⁩"; }

    /** View layout direction for the chosen language. */
    static int direction() { return english ? android.view.View.LAYOUT_DIRECTION_LTR : android.view.View.LAYOUT_DIRECTION_RTL; }
}

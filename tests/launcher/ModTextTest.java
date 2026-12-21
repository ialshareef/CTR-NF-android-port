package dev.ctrnf.testapp;

/** Which mod description the Mods page shows (Mods.description) and in which direction (Mods.arabicText): English
 *  (description) for every interface language but Arabic, description_ar for Arabic, and the one there is when a
 *  package has only one (packages made before 0.9.2 have Arabic in description). Run: tests/launcher/run.sh */
public class ModTextTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }

    public static void main(String[] args) {
        String en = "Raises the frame limit from 30 to 60.", ar = "يرفع حد الإطارات من 30 إلى 60.";
        check(Mods.description(en, ar, false).equals(en), "English interface: English description");
        check(Mods.description(en, ar, true).equals(ar), "Arabic interface: Arabic description");
        check(Mods.description(en, "", true).equals(en), "Arabic interface, no description_ar: English");
        check(Mods.description(ar, "", false).equals(ar), "older package (Arabic in description): shown as it is");
        check(Mods.description("", ar, false).equals(ar), "only description_ar: shown in any language");
        check(Mods.description("", "", false).isEmpty() && Mods.description("", "", true).isEmpty(), "no description: nothing");

        check(Mods.arabicText(ar), "Arabic text is right to left");
        check(Mods.arabicText("كل فحص لعلامة _unlockAll"), "Arabic with a Latin word is right to left");
        check(!Mods.arabicText(en), "English text is left to right");
        check(!Mods.arabicText("") && !Mods.arabicText("60 FPS 33–35"), "empty, numbers and dashes: left to right");

        System.out.println("ModTextTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

package dev.ctrnf.testapp;

/** Which mod description the Mods page shows (Mods.description) and in which direction (Mods.arabicText): English
 *  (description) for every interface language but Arabic, description_ar for Arabic, and the one there is when a
 *  package has only one (packages made before 0.9.2 have Arabic in description). Run: tests/launcher/run.sh */
public class ModTextTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }

    public static void main(String[] args) throws Exception {
        String en = "Raises the frame limit from 30 to 60.", ar = "يرفع حد الإطارات من 30 إلى 60.";
        check(Mods.description(en, ar, false).equals(en), "English interface: English description");
        check(Mods.description(en, ar, true).equals(ar), "Arabic interface: Arabic description");
        check(Mods.description(en, "", true).equals(en), "Arabic interface, no description_ar: English");
        check(Mods.description(ar, "", false).equals(ar), "older package (Arabic in description): shown as it is");
        check(Mods.description("", ar, false).equals(ar), "only description_ar: shown in any language");
        check(Mods.description("", "", false).isEmpty() && Mods.description("", "", true).isEmpty(), "no description: nothing");

        // Packages made before 0.9.2 (Arabic only in description) of the two known mods get both texts from the app.
        String oldFps = "يرفع حد الإطارات من 30 إلى 60. على هذا الهاتف بدقة 1080p (analysis/CTR_GAME_PATCHES_TEST.md). تجريبي.";
        String[] fps = Mods.descriptions("fps60", "1.0", oldFps, "");
        check(fps[0].startsWith("Raises the frame limit") && !Mods.arabicText(fps[0]), "older fps60: English description from the app");
        check(Mods.arabicText(fps[1]) && !fps[1].contains("analysis/"), "older fps60: Arabic description without the report path");
        check(Mods.description(fps[0], fps[1], false).startsWith("Raises"), "older fps60 in English interface: English");
        String[] un = Mods.descriptions("unlock-everything", "1.0", "يفتح كل الشخصيات والمحتوى", "");
        check(un[0].startsWith("Unlocks every character") && Mods.arabicText(un[1]), "older unlock-everything: both texts from the app");
        String[] fresh = Mods.descriptions("fps60", "1.0", en, ar);
        check(fresh[0].equals(en) && fresh[1].equals(ar), "new package (both texts): kept as it is");
        String[] english = Mods.descriptions("fps60", "1.0", en, "");
        check(english[0].equals(en) && english[1].isEmpty(), "package with an English description only: kept");
        String[] other = Mods.descriptions("someone-elses", "1.0", ar, "");
        check(other[0].equals(ar), "unknown mod with an Arabic description: kept");
        String[] later = Mods.descriptions("fps60", "2.0", ar, "");
        check(later[0].equals(ar), "another version of a known mod: not replaced");

        // The project's own mods are shown in the interface's language, whichever language it is; someone else's as written.
        for (L.Lang x : L.LANGUAGES) {
            java.util.Map<String, String> column = null;
            if (!x.code.equals("en") && !x.code.equals("ar"))
                try (java.io.InputStream in = new java.io.FileInputStream(new java.io.File(System.getProperty("ctrnf.app", "port/app"), "i18n/strings.txt"))) { column = L.column(in, x.code); }
            L.useForTest(x.code, column);
            for (String id : new String[] {"fps60", "unlock-everything"}) {
                String[] own = Mods.descriptions(id, "1.0", ar, "");
                String shown = Mods.about(id, "1.0", own[0], own[1]);
                check(x.code.equals("en") ? shown.equals(own[0]) : x.code.equals("ar") ? shown.equals(own[1]) : !shown.equals(own[0]) && !shown.equals(own[1]) && !shown.isEmpty(),
                      x.code + ": " + id + " described in this language");
            }
            check(Mods.about("someone-elses", "1.0", en, "").equals(en), x.code + ": another author's mod keeps its own words");
        }
        L.useForTest("en", null);

        check(Mods.arabicText(ar), "Arabic text is right to left");
        check(Mods.arabicText("كل فحص لعلامة _unlockAll"), "Arabic with a Latin word is right to left");
        check(!Mods.arabicText(en), "English text is left to right");
        check(!Mods.arabicText("") && !Mods.arabicText("60 FPS 33–35"), "empty, numbers and dashes: left to right");

        // The 60 FPS preset (0.9.5): 480p, no motion blur; the limit lifted only on the USA edition with 480p available.
        java.util.Properties g = new java.util.Properties();
        g.setProperty("preset", "fps60");
        check(Mods.resolution(g).equals("480") && !Mods.motionBlur(g) && Mods.fps60(g), "fps60 preset: 480p, no motion blur, 60 FPS");
        check(java.util.Arrays.asList(Mods.PRESETS).indexOf("fps60") == Mods.PRESETS.length - 2, "fps60 listed just before Custom");
        check(Mods.fps60Problem(true, null) == null, "fps60 on the USA edition with 480p: limit lifted");
        check(Mods.fps60Problem(false, null) == null, "fps60 on the European edition: from 1.5");
        check("no 480p file".equals(Mods.fps60Problem(true, "no 480p file")), "fps60 without the 480p file: left out, with the reason");
        g.setProperty("preset", "fps45");
        check(Mods.resolution(g).equals("480") && !Mods.motionBlur(g) && Mods.limit(g) == 45 && !Mods.fps60(g), "fps45 preset: 480p, no motion blur, 45 FPS");
        check(Mods.limitProblem(45, true, null) == null && Mods.limitProblem(45, false, null) == null, "45 FPS on both editions");
        check("no 480p file".equals(Mods.limitProblem(45, true, "no 480p file")) && Mods.limitProblem(30, false, "no 480p file") == null, "45 FPS needs the 480p file, 30 nothing");
        check(Mods.limitProblem(60, false, null) == null && Mods.limitProblem(60, true, null) == null, "60 FPS on both editions");
        Mods.Plan plan = new Mods.Plan();
        plan.env.put("BB_VBLANK_HZ", "480"); // the fps60 mod, also on
        Mods.limit45(plan);
        check(plan.fpsLimit == 45 && plan.env.toString().equals("{BB_VBLANK_HZ=60, BB_FPS_LIMIT=45}"), "45 FPS starts as measured: " + plan.env);
        for (String id : new String[] {"fps45", "fps60"}) check(Mods.presetWhat(id).startsWith("480p rendering") || Mods.presetWhat(id).contains("480p"), id + " says what it does: " + Mods.presetWhat(id));
        int[] w = {1116, 1116, 1116, 720, 1116}, h = {2480, 2480, 2480, 1600, 2480};
        float[] hz = {120, 60.000004f, 90, 45, 180};
        check(Display.evenMode(45, 1116, 2480, w, h, hz) == 2, "45 FPS: 90 Hz at the same size");
        check(Display.evenMode(30, 1116, 2480, w, h, hz) == -1 && Display.evenMode(60, 1116, 2480, w, h, hz) == -1, "30 and 60 FPS: the screen is left alone");
        check(Display.evenMode(45, 1116, 2480, new int[] {1116, 1116}, new int[] {2480, 2480}, new float[] {60, 120}) == -1, "no 90 Hz: nothing asked");
        g.setProperty("preset", "performance");
        check(!Mods.fps60(g) && Mods.resolution(g).equals("720"), "performance preset unchanged: 720p, 30 FPS");
        g.setProperty("preset", "custom"); g.setProperty("render_res", "480");
        check(!Mods.fps60(g), "custom 480p alone does not lift the limit (the fps60 mod does)");

        System.out.println("ModTextTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

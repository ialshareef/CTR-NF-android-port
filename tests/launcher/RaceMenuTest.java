package dev.ctrnf.testapp;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** The start screen's race menu, as far as a computer can tell: texts readable over the brightest track (Look), the road's shape
 *  (TrackView), the focus that stays on the screen (PadFocus.scale), the sounds (MenuSound), and that every page has its icon, its
 *  names and its place in the menu. What it looks like is seen on a phone. Run: tests/launcher/run.sh */
public class RaceMenuTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    public static void main(String[] args) throws Exception {
        // ---- colours: WCAG asks 4.5 for small texts ----
        int[] behind = {0xffffffff, 0xffffd257, 0xffff8a34, 0xff0a1a6e, 0xff000000};
        int[] glass = {Look.PANEL_TOP, Look.PANEL, Look.INNER, Look.RAIL, Look.BUTTON_TOP, Look.BUTTON};
        for (int b : behind) for (int g : glass) for (int t : new int[] {Look.WHITE, Look.GREY, Look.WARN, Look.GOOD, Look.BAD, Look.GOLD}) {
            double c = Look.contrast(t, Look.over(g, b));
            check(c >= 4.5, String.format("text %08x on %08x over %08x: %.1f", t, g, b, c));
        }
        for (int gold : new int[] {0xffffe066, 0xffffd04a, Look.ORANGE}) check(Look.contrast(Look.NIGHT, gold) >= 4.5, "dark letters on gold " + Integer.toHexString(gold));
        for (int b : behind) for (int g : new int[] {Look.TILE_TOP, Look.TILE}) check(Look.contrast(Look.SKY, Look.over(g, b)) >= 4.5, "light blue letters on a button " + Integer.toHexString(g));
        for (int ice : new int[] {Look.ICE_TOP, Look.ICE}) check(Look.contrast(Look.INK, ice) >= 4.5, "dark blue letters on the chosen button " + Integer.toHexString(ice));
        check(Math.abs(Look.contrast(0xffffffff, 0xff000000) - 21) < .01 && Look.over(0x80ffffff, 0xff000000) == 0xff808080, "the measure itself");

        // ---- the road: from the horizon to the bottom edge, wider all the way, on the screen ----
        for (float[] s : new float[][] {{1116, 2480}, {2480, 1116}, {1600, 2560}, {720, 1280}}) {
            float w = s[0], h = s[1], wide = 0, low = 0;
            for (int i = 0; i <= 20; ++i) {
                float t = i / 20f, m = TrackView.middle(t, w), hw = TrackView.half(t, w, h), y = TrackView.y(t, h);
                check(hw > wide && y > low && m > 0 && m < w, "the road at " + t + " on " + w + "x" + h);
                wide = hw; low = y;
            }
            check(Math.abs(low - h) < 1, "it reaches the bottom edge");
        }
        for (float phase = 0; phase < 1; phase += .1f) for (int i = 0; i < TrackView.SLICES; ++i) {
            float near = TrackView.depth(i, phase), far = TrackView.depth(i + 1, phase);
            check(near > far && near <= 1 && far > 0, "stripe " + i + " at " + phase);
            check(phase == 0 || i == 0 || TrackView.depth(i, phase) > TrackView.depth(i, 0), "it comes towards the player");
        }

        // ---- the racers: come, stay and leave without a jump; the panel leaves them room ----
        check(RaceCast.place(0) == -1 && RaceCast.place(RaceCast.STAY) == 1 && RaceCast.place(RaceCast.STAY / 2) == 0, "a racer's turn");
        for (int ms = 0; ms < RaceCast.STAY; ms += 33) check(RaceCast.place(ms + 33 > RaceCast.STAY ? RaceCast.STAY : ms + 33) - RaceCast.place(ms) < .15f && RaceCast.place(ms + 1) >= RaceCast.place(ms), "no jump at " + ms);
        for (float[] s : new float[][] {{1116, 2480}, {2480, 1116}, {1600, 2560}, {720, 1280}}) {
            boolean flat = s[0] > s[1];
            for (float e : TrackView.edge(s[0], s[1])) check(e < (flat ? TrackView.sceneW(s[0], s[1]) : TrackView.sceneH(s[0], s[1])), "no gap between track and panel");
        }

        // ---- the player's own picture: fills its place, not stretched, never past its edges ----
        for (float[] s : new float[][] {{1344, 756, 1438, 1116}, {1344, 756, 1116, 1141}, {600, 2000, 1438, 1116}, {50, 50, 1116, 1141}}) for (float at = -.1f; at <= 1.1f; at += .1f) for (float zoom : new float[] {1, 1.07f}) {
            float[] p = MenuPicture.part(s[0], s[1], s[2], s[3], 0, s[2] * .9f, at, zoom);
            check(p[0] >= -.01 && p[1] >= -.01 && p[2] <= s[0] + .01 && p[3] <= s[1] + .01 && Math.abs((p[2] - p[0]) / (p[3] - p[1]) - s[2] / s[3]) < .01, "part of a picture at " + at);
        }
        check(MenuPicture.sample(1344, 756) == 1 && MenuPicture.sample(12000, 9000) == 4, "a large photo is read smaller");

        // ---- the focus ----
        check(Math.abs(PadFocus.scale(300, 150, 3) - 1.05f) < 1e-6, "1.05 for a button");
        for (int w : new int[] {1, 100, 1008, 2300, 5000}) check((PadFocus.scale(w, 100, 3) - 1) * w / 2 <= 9 * 3 + .01, "at most 9 dp on a side, " + w);

        // ---- the sounds: short, quiet, and they end in silence (no click) ----
        for (int k = 0; k < 3; ++k) {
            short[] s = MenuSound.tone(k);
            int peak = 0;
            for (short v : s) peak = Math.max(peak, Math.abs(v));
            check(s.length > 500 && s.length < MenuSound.RATE / 5 && peak > 500 && peak < 32767 / 4, "sound " + k + ": " + s.length + " samples, peak " + peak);
            check(s[0] == 0 && Math.abs(s[s.length - 1]) < 60, "sound " + k + " begins and ends in silence");
        }

        // ---- the titles' fonts have every letter of the languages they are used for ----
        String app = System.getProperty("ctrnf.app", "port/app");
        java.awt.Font latin = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, new File(app, "fonts/" + Look.LATIN)), arabic = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, new File(app, "fonts/" + Look.ARABIC));
        StringBuilder missing = new StringBuilder();
        for (String line : Files.readAllLines(new File(app, "i18n/strings.txt").toPath(), StandardCharsets.UTF_8)) {
            String[] cells = line.split(" \\| ", -1);
            if (line.startsWith("#") || cells.length != 12) continue;
            for (int k : new int[] {0, 3, 4, 5, 8, 9, 11}) if (cells[k].length() < 28) for (char x : (cells[k] + cells[k].toUpperCase(java.util.Locale.ROOT)).toCharArray())
                if (Character.isLetterOrDigit(x) && Look.LATIN.equals(Look.font("" + x)) && !latin.canDisplay(x) && missing.indexOf("" + x) < 0) missing.append(x);
        }
        for (char x : "ابتثجحخدذرزسشصضطظعغفقكلمنهويىةءآأإؤئ٠١٢٣٤٥٦٧٨٩".toCharArray()) if (!arabic.canDisplay(x)) missing.append(x);
        check(missing.length() == 0, "letters the titles' fonts lack: " + missing);
        check(Look.LATIN.equals(Look.font("SAVES & MODS")) && Look.ARABIC.equals(Look.font("مودات GameBanana")), "Latin and Arabic each get their font");
        for (String other : new String[] {"Графика", "图形", "グラフィック", "그래픽"}) check(Look.font(other) == null, "other scripts keep the phone's font");
        for (int i = 0; i < 20; ++i) check(Math.abs(Look.lift(i)) <= .05f, "a letter stays near its line");

        // ---- the pages ----
        String src = new String(Files.readAllBytes(new File(System.getProperty("ctrnf.app", "port/app"), "Launcher.java").toPath()), StandardCharsets.UTF_8);
        String icons = new String(Files.readAllBytes(new File(System.getProperty("ctrnf.app", "port/app"), "RaceIcon.java").toPath()), StandardCharsets.UTF_8);
        int n = RaceIcon.NAMES.length;
        for (String list : new String[] {"pageNames()", "navNames()"}) {
            int a = src.indexOf("String[] " + list), b = src.indexOf("}; }", a);
            check(src.substring(a, b).split("L\\.t\\(", -1).length - 1 == n, list + " names " + n + " pages");
        }
        for (String p : RaceIcon.NAMES) {
            check(src.contains("            case \"" + p + "\": "), "the page " + p + " is built");
            check(p.equals("settings") || icons.contains("case \"" + p + "\": "), "the page " + p + " has an icon");
        }
        System.out.println("RaceMenuTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

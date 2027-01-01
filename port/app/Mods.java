package dev.ctrnf.testapp;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/** Optional mods and graphics settings (analysis/CTR_ANDROID_MODS_AND_GRAPHICS_SETTINGS.md). All of it is in the app's
 *  external files folder, next to the user's game files and never in the APK:
 *    mods/ID/mod.json (+ patches.bin)        a package, made on the PC by tools/mods/make_packages.py
 *    mods/ID/mod.json + data/                a mod made for OCTR's PC port, added from a ZIP or RAR file (ModPackage.java, ModRar.java)
 *    graphics/graphics.json, render-RES.bin  the render resolutions, from the same tool
 *    mods-CUSA14876/, graphics-CUSA14876/    the same two for the European edition, from its own executable
 *    settings/mods.properties                which mods are on (ID=1); mods-CUSA14876.properties: the European edition's
 *    settings/mod-options.properties         the options chosen for added mods (also one for each edition)
 *    settings/graphics.properties            the quality preset and its custom values
 *    settings/bbport.ini                     written at each start for the GPU library (BB_CONFIG), when needed
 *    saves/mods-IDS/                         the progress of sessions with mods that change saves
 *  With nothing chosen (the defaults) the game starts exactly as before: no patch file, no settings file, base PS4.
 *  A mod that is broken, incompatible or in conflict is left out of that start, with a line in game.log; the game
 *  still starts. This project's own packages hold byte writes checked against the user's own executable, and settings and
 *  environment values from short allow-lists. An added mod may also put code of its own into the game: the player is told
 *  before it is turned on, it always plays on a save of its own, and what the game gets of it is made by ModBuild. */
final class Mods {
    static final int FORMAT = 1;
    static final String APP_VERSION = "01.21";
    /** Settings a mod may set in bbport.ini, and environment values it may set (nothing that reaches files or code). */
    static final Set<String> SETTING_KEYS = Set.of("patch_60fps", "patch_no_motion_blur", "fps_limit");
    static final Set<String> ENV_KEYS = Set.of("BB_VBLANK_HZ");
    /** Render resolutions (height of the 3D scene). 1080 is the game's own; the others need render-RES.bin (180 and 360 are made
     *  from the 480 file, 900 from the 720 one: renderPatch). */
    static final String[] RESOLUTIONS = {"180", "360", "480", "720", "900", "1080", "1440", "2160"};
    /** The five that stand as buttons on the Graphics page; the others are under "More resolutions". */
    static final String[] MAIN = {"180", "360", "480", "720", "1080"}, MORE = {"900", "1440", "2160"};
    /** Those that 45 and 60 FPS can be had at: above them the test phone's GPU does not reach 60 (720p: about 45). */
    static final List<String> FAST = Arrays.asList("180", "360", "480");
    /** The file of a resolution that has none of its own. */
    static String renderFile(String res) { return "render-" + (res.equals("900") ? "720" : res.equals("180") || res.equals("360") ? "480" : res) + ".bin"; }
    /** The presets as the graphics page lists them, "name — what it does", in the order of PRESETS. */
    static String[] presetLabels() {
        return new String[] {L.t("الأداء — تصيير 720p، دون ضبابية الحركة (أبرد: سخونة أقل بنحو 70%)", "Performance — 720p rendering, no motion blur (coolest: about 70% less heat)"),
                           L.t("موفّر — تصيير 900p مكبَّرًا بـ FSR 1 إلى 1080p (سخونة أقل بنحو 35%، و1.9 واط أقل)", "Saver — 900p rendering upscaled with FSR 1 to 1080p (about 35% less heat, 1.9 W less)"),
                           L.t("الأصلية — 1080p، إعداد اللعبة الأصلي (الافتراضي)", "Native — 1080p, the game's own setting (default)"),
                           L.t("جودة — 1440p (مسار PS4 Pro؛ بطيء جدًا: نحو 19 إطارًا في سباق على هاتف الاختبار، النسخة الأوروبية)", "Quality — 1440p (PS4 Pro path; very slow: about 19 FPS in a race on the test phone, European edition)"), L.t("فائق — 2160p (تجريبي، ثقيل جدًا)", "Ultra — 2160p (experimental, very heavy)"),
                           L.t("‏45 FPS — تصيير 180p إلى 480p، دون ضبابية الحركة (تجريبي: أنعم من 30، وأقل حرارة من 60؛ بلغ سطح هاتف الاختبار نحو 50° بعد 9 دقائق)", "45 FPS — 180p to 480p rendering, no motion blur (experimental: smoother than 30, less heat than 60; the test phone's surface reached about 50 °C after 9 minutes)"),
                           L.t("‏60 FPS — تصيير 180p إلى 480p، دون ضبابية الحركة (تجريبي: أنعم، لكن الهاتف يسخن أسرع بنحو 3.5 مرات، وقد تتوقف اللعبة بخطأ في معالج الرسوم؛ للجلسات القصيرة)", "60 FPS — 180p to 480p rendering, no motion blur (experimental: smoother, but the phone heats about 3.5 times faster and the game may stop with a GPU error; for short sessions)"),
                           L.t("مخصص", "Custom")};
    }
    /** The chosen preset's name alone. */
    static String presetName(Properties g) {
        int i = Arrays.asList(PRESETS).indexOf(g.getProperty("preset", "balanced"));
        return i < 0 ? g.getProperty("preset") : L.head(presetLabels()[i]);
    }
    static final String[] PRESETS = {"performance", "efficient", "balanced", "quality", "ultra", "fps45", "fps60", "custom"};

    static final class Mod {
        String id, name = "", description = "", descriptionAr = "", version = "", author = "", save = "none", patchSha = "";
        File dir, patch;
        final Map<String, String> settings = new TreeMap<>(), env = new TreeMap<>();
        final List<String> conflicts = new ArrayList<>();
        /** Why the mod cannot be used, or null. */
        String problem;
        boolean enabled;
        // Of an added mod only:
        ModPackage pack;                                     // null for this project's own packages
        Map<String, String> values = new LinkedHashMap<>();  // its options as chosen
        ModJoin.Member brings = new ModJoin.Member();        // the game's archives it changes and the files it adds
        File made;                                           // where ModBuild puts what the game gets
        String key = "";
        boolean stale;                                       // not made yet for this game and these options
        boolean anyEdition;                                  // it does not say which edition it was made for
    }

    /** What one start of the game gets. */
    static final class Plan {
        String renderResolution = "1080"; // the render resolution asked for, in lines
        int fpsLimit = 30;                // the game's own, or 45 or 60 with the 60 FPS patch
        final Map<String, String> env = new LinkedHashMap<>();
        File patches;
        final List<String> applied = new ArrayList<>();
        final Map<String, File> code = new TreeMap<>(); // the files its patches of the game's code come from, for OnlineContent
        final Map<String, String> brought = new TreeMap<>(); // the archives of the mods of this start (lower case) -> the mod's name
    }

    static File root(Context c) { return c.getExternalFilesDir(null); }
    static File settingsDir(Context c) { File d = new File(root(c), "settings"); d.mkdirs(); return d; }

    // ---- stored choices ----

    /** A settings file as it was read, so that store() can tell what was changed since. */
    private static final class Read extends Properties {
        final transient File file; final transient Properties was = new Properties();
        Read(File f) { file = f.getAbsoluteFile(); }
    }
    static Properties load(File f) {
        Read p = new Read(f);
        if (f.isFile()) try (InputStream in = new FileInputStream(f)) { p.load(in); } catch (Exception e) { /* defaults */ }
        p.was.putAll(p);
        return p;
    }

    /** Settings read with load() and changed: only the changed keys are written, over what the file holds now. Two
     *  screens or threads that had read the same file then cannot put each other's settings back. Settings made any
     *  other way (Restore Defaults), or whose file is gone, are written whole. */
    static synchronized void store(File f, Properties p) throws Exception {
        Properties before = load(f);
        if (f.isFile() && p instanceof Read && ((Read) p).file.equals(f.getAbsoluteFile())) {
            Properties was = ((Read) p).was, now = new Properties();
            now.putAll(before);
            for (String k : was.stringPropertyNames()) if (!p.containsKey(k)) now.remove(k);
            for (String k : p.stringPropertyNames()) if (!p.getProperty(k).equals(was.getProperty(k))) now.setProperty(k, p.getProperty(k));
            p.clear();
            p.putAll(now);
            was.clear();
            was.putAll(now);
        }
        File tmp = new File(f.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) { p.store(out, "CTR test app"); }
        if (!tmp.renameTo(f)) { Files.copy(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); tmp.delete(); }
        SettingsLog.stored(f, before, p);
    }
    /** Notes settings that something other than the app changed since it last wrote them (SettingsLog). */
    static void lookAtSettings(Context c) {
        File[] files = settingsDir(c).listFiles((d, n) -> n.endsWith(".properties"));
        if (files != null) for (File f : files) SettingsLog.look(f);
    }

    /** Which mods are on is kept per edition: a mod turned on for one edition is not on for the other. */
    static String modsStateName(String title) { return GameInfo.EUROPE.equals(title) ? "mods-" + GameInfo.EUROPE + ".properties" : "mods.properties"; }
    static File modsState(Context c) { return new File(settingsDir(c), modsStateName(GameInfo.read(c).title)); }
    static File optionsState(Context c) { return new File(settingsDir(c), modsStateName(GameInfo.read(c).title).replace("mods", "mod-options")); }
    static File graphicsState(Context c) { return new File(settingsDir(c), "graphics.properties"); }

    static void setEnabled(Context c, String id, boolean on) throws Exception {
        Properties p = load(modsState(c));
        if (on) p.setProperty(id, "1"); else p.remove(id);
        store(modsState(c), p);
        if (!on) tidyShared(c);
    }

    static void disableAll(Context c) throws Exception { store(modsState(c), new Properties()); tidyShared(c); }
    /** Restore Defaults: the mods of both editions, whichever is in use (no file is made for an edition without one). */
    static void disableAllEditions(Context c) throws Exception {
        for (String t : GameFolder.EDITIONS) {
            File f = new File(settingsDir(c), modsStateName(t));
            if (f.isFile() || t.equals(GameInfo.USA)) store(f, new Properties());
        }
    }

    // ---- graphics ----

    /** The preset's resolution and motion blur (on = the game's own). */
    static String resolution(Properties g) {
        switch (g.getProperty("preset", "balanced")) {
            case "performance": return "720";
            case "efficient": return "900";
            case "quality": return "1440";
            case "ultra": return "2160";
            case "fps45": case "fps60": return FAST.contains(g.getProperty(FAST_RES)) ? g.getProperty(FAST_RES) : "480"; // earlier versions: always 480
            case "custom": return Arrays.asList(RESOLUTIONS).contains(g.getProperty("render_res")) ? g.getProperty("render_res") : "1080";
            default: return "1080";
        }
    }

    static boolean motionBlur(Properties g) {
        switch (g.getProperty("preset", "balanced")) {
            case "performance": case "fps45": case "fps60": return false;
            case "custom": return !"0".equals(g.getProperty("motion_blur"));
            default: return true;
        }
    }

    // The switches of the Graphics page, on the same stored keys as always (preset, render_res, motion_blur). A choice
    // that a preset already describes is stored as that preset; any other is "custom", with its two values.
    static void setPreset(Properties g, String preset) { g.setProperty("preset", preset); g.remove(BEFORE_60); g.remove(FAST_RES); }
    static void setMotionBlur(Properties g, boolean on) {
        if (limit(g) > 30 || on == motionBlur(g)) return; // 45 and 60 FPS are always without it
        String res = resolution(g);
        for (String p : PRESETS) {
            Properties x = new Properties();
            x.setProperty("preset", p);
            if (!p.equals("custom") && limit(x) == 30 && resolution(x).equals(res) && motionBlur(x) == on) { setPreset(g, p); return; }
        }
        g.setProperty("preset", "custom");
        g.setProperty("render_res", res);
        g.setProperty("motion_blur", on ? "1" : "0");
    }
    /** What to go back to when 45 or 60 FPS is turned off (only kept while it is on; older versions pass over it). */
    static final String BEFORE_60 = "before_fps60";
    /** The resolution of 45 and 60 FPS, one of FAST. */
    static final String FAST_RES = "fast_res";
    /** A resolution's button: the preset of that resolution, or for the low ones a custom choice without motion blur. With 45 or
     *  60 FPS on, a low resolution keeps them; a higher one goes back to 30. */
    static void setResolution(Properties g, String res) {
        if (res.equals(resolution(g))) return;
        if (limit(g) > 30 && FAST.contains(res)) { // and 30 FPS, when chosen again, is then at this resolution too
            g.setProperty(FAST_RES, res);
            g.setProperty(BEFORE_60, "custom");
            g.setProperty("render_res", res);
            g.setProperty("motion_blur", "0");
            return;
        }
        for (String p : PRESETS) {
            Properties x = new Properties();
            x.setProperty("preset", p);
            if (!p.equals("custom") && limit(x) == 30 && resolution(x).equals(res)) { setPreset(g, p); return; }
        }
        setPreset(g, "custom");
        g.setProperty("render_res", res);
        g.setProperty("motion_blur", "0");
    }
    /** The frame limits offered: the game's own 30, and two that need its 60 FPS patch and a low resolution. */
    static final int[] LIMITS = {30, 45, 60};
    static void setLimit(Properties g, int fps) {
        int now = limit(g);
        if (fps == now) return;
        boolean fast = fps > 30;
        String res = FAST.contains(resolution(g)) ? resolution(g) : fps == 60 ? "360" : "480"; // a low resolution stays; from a higher one, the largest that holds the limit (measured: a race at 480p falls to 48 at the start, 360p keeps 60)
        String before = now > 30 ? g.getProperty(BEFORE_60, "performance") : g.getProperty("preset", "balanced");
        if (!Arrays.asList(PRESETS).contains(before) || before.startsWith("fps")) before = "performance";
        setPreset(g, fast ? "fps" + fps : before);
        if (fast) { g.setProperty(BEFORE_60, before); g.setProperty(FAST_RES, res); }
    }
    /** The frame limit the stored choice asks for. */
    static int limit(Properties g) {
        String p = g.getProperty("preset", "balanced");
        return p.equals("fps60") ? 60 : p.equals("fps45") ? 45 : 30;
    }
    /** What a preset does: its label without its name. */
    static String presetWhat(String preset) {
        String all = presetLabels()[Arrays.asList(PRESETS).indexOf(preset)];
        return all.substring(all.indexOf(" — ") + 3);
    }

    /** The 60 FPS preset: 480p, no motion blur and the game's 30 FPS limit lifted. 480p is the resolution at which this
     *  phone holds 60 (59.3 FPS in a race; 720p reaches about 45), at a cost of heat (about 3.5 times faster warming;
     *  analysis/CTR_60FPS_DEVICE_RESULTS.md); 360p and 180p leave the GPU room (from 1.5). The limit is lifted only with the files. */
    static boolean fps60(Properties g) { return limit(g) == 60; }

    /** Why this frame limit cannot be used, or null. 45 FPS (the same patch, limited by BB_FPS_LIMIT) ran without a GPU
     *  error on both editions (analysis/CTR_60FPS_DEVICE_RESULTS.md). */
    static String limitProblem(int fps, boolean usa, String resolutionProblem) {
        return fps <= 30 ? null : fps == 60 ? fps60Problem(usa, resolutionProblem) : resolutionProblem;
    }

    /** Why the 60 FPS preset cannot lift the limit, or null. Until 1.4.1 it was refused on the European edition (3 of 17 test sessions
     *  at 480p ended with a GPU error, analysis/EU_PARITY.md); the label warns of that error on both. */
    static String fps60Problem(boolean usa, String resolutionProblem) {
        return resolutionProblem;
    }

    /** Why motion blur cannot be turned off, or null. It is no change to the game's code: the GPU library swaps the
     *  blur pixel shaders (known by their hash) for ones without blur. Both editions 1.21 draw with the same shader
     *  (d027e2eb), and the switch was seen working in a race on each (analysis/EU_PARITY.md). */
    static String motionBlurProblem(String title) {
        return GameFolder.known(title) ? null : L.t("إيقاف ضبابية الحركة للنسختين الأمريكية والأوروبية فقط", "Turning motion blur off is for the USA and European editions only");
    }

    /** The folder of an edition's resolution files, made by tools/mods/make_packages.py from that edition's own
     *  executable: graphics/ for the USA edition (as before 0.9.1), graphics-CUSA14876/ for the European one. Each
     *  edition's files are found by code signatures in its own executable (the European patch sites are the same
     *  code 0x10 lower, analysis/EU_720P_INVESTIGATION.md), so one edition's files never serve the other. */
    static String graphicsFolder(String title) { return GameInfo.EUROPE.equals(title) ? "graphics-" + GameInfo.EUROPE : "graphics"; }

    /** Why an edition's graphics.json does not fit the executable in use, or null: a known edition, the format, the
     *  title it names (files from before 0.9.1 name none: USA only) and the SHA-256 of the exact executable. */
    static String graphicsFilesProblem(String title, int format, String fileTitle, String fileSha, String gameSha) {
        if (!GameInfo.USA.equals(title) && !GameInfo.EUROPE.equals(title))
            return L.t("رقع الدقة للنسختين الأمريكية والأوروبية فقط", "The resolution patches are for the USA and European editions only");
        if (format != FORMAT) return L.t("graphics.json: صيغة غير مدعومة", "graphics.json: unsupported format");
        if (!(fileTitle.isEmpty() ? GameInfo.USA : fileTitle).equals(title)) return L.t("ملفات الدقة صُنعت لنسخة أخرى", "The resolution files were made for another edition");
        if (fileSha.isEmpty() || !fileSha.equalsIgnoreCase(gameSha)) return L.t("ملفات الدقة صُنعت لملف تشغيل آخر", "The resolution files were made for another executable");
        return null;
    }

    /** Why a render resolution cannot be used now, or null. */
    static String resolutionProblem(Context c, String res) {
        if (res.equals("1080")) return null;
        String title = GameInfo.read(c).title;
        if (!GameInfo.USA.equals(title) && !GameInfo.EUROPE.equals(title))
            return L.t("رقع الدقة للنسختين الأمريكية والأوروبية فقط", "The resolution patches are for the USA and European editions only");
        // Tested on the REDMAGIC 9 Pro (2026-12-14): the game faults at boot (guest thread LegalScreen, signal 11 at
        // its stack's end) with 2160p's larger GPU heap and BB_DMEM_MB=7168. Kept out until that is understood.
        if (res.equals("2160")) return L.t("يتعطل عند التشغيل على هذا الهاتف (خطأ ذاكرة في خيط LegalScreen)", "Crashes at start on this phone (memory error in the LegalScreen thread)");
        File dir = new File(root(c), graphicsFolder(title));
        try {
            JSONObject j = new JSONObject(new String(Files.readAllBytes(new File(dir, "graphics.json").toPath()), StandardCharsets.UTF_8));
            String why = graphicsFilesProblem(title, j.optInt("format"), j.optString("title"), j.optString("eboot_sha256"), gameSha(c));
            if (why != null) return why;
            File blob = new File(dir, renderFile(res));
            if (!blob.isFile()) return L.t("لا يوجد ", "No ") + blob.getName();
            renderPatch(c, res);
            return null;
        } catch (java.io.FileNotFoundException | java.nio.file.NoSuchFileException e) {
            return L.t("لم تُجهَّز ملفات الدقة بعد: «جهّز ملفات اللعبة» في «إعداد اللعبة»", "The resolution files are not prepared yet: \"Prepare game files\" in Game setup");
        } catch (Exception e) {
            return L.t("ملفات الدقة تالفة: ", "The resolution files are damaged: ") + e.getMessage();
        }
    }

    // ---- the user's executable ----

    /** SHA-256 of the game's eboot.bin (GameInfo.gameDir), kept with its size and time so it is read once. */
    static String gameSha(Context c) throws Exception {
        GameFolder.Reg f = GameFolder.get(c);
        if (f != null) return GameFolder.sha(c, f); // read in place: through the read grant
        File eboot = new File(GameInfo.gameDir(c), "eboot.bin");
        if (!eboot.isFile()) return "";
        File cache = new File(settingsDir(c), "eboot.sha256");
        String key = eboot.length() + " " + eboot.lastModified();
        Properties p = load(cache);
        boolean same = p.getProperty("path", eboot.getPath()).equals(eboot.getPath()); // the hash is kept for one executable: the one in use
        if (same && key.equals(p.getProperty("key")) && p.getProperty("sha256") != null) return p.getProperty("sha256");
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        byte[] buf = new byte[1 << 20];
        try (InputStream in = new FileInputStream(eboot)) { for (int n; (n = in.read(buf)) > 0; ) d.update(buf, 0, n); }
        StringBuilder s = new StringBuilder();
        for (byte b : d.digest()) s.append(String.format("%02x", b));
        p.setProperty("key", key);
        p.setProperty("sha256", s.toString());
        p.setProperty("path", eboot.getPath());
        store(cache, p);
        return s.toString();
    }

    // ---- patch files (the loader's BBPATCH2: magic, base, count, then offset, length, bytes) ----

    static final class Write { long offset; byte[] data; String owner; }

    /** The render-scale patch for a resolution. 900p has no file of its own: it is the 720p patch (made on the PC
     *  from the user's executable) with its scale, the float in `mov $imm32,%eax` that replaces the game's
     *  `mov 0x48(%r12),%eax` (docs/sacredfire/13-resolution.md, relative to 1920x1080), set to 900/1080 instead of
     *  720/1080. The 720p file must have exactly that instruction with 0.6667, or 900p is refused. */
    static List<Write> renderPatch(Context c, String res) throws Exception {
        File dir = new File(root(c), graphicsFolder(GameInfo.read(c).title));
        return scaled(new File(dir, renderFile(res)), res);
    }
    /** The writes of a resolution file. Where the resolution has none of its own (900p, 360p, 180p) the scale of the file it is made from is changed. */
    static List<Write> scaled(File f, String res) throws Exception {
        List<Write> w = readPatch(f);
        String own = f.getName().replaceAll("[^0-9]", "");
        if (own.equals(res)) return w;
        Write scale = null;
        for (Write x : w) if (x.data.length == 5 && (x.data[0] & 0xff) == 0xb8) scale = x;
        if (scale == null) throw damaged(f.getName(), "no scale instruction");
        ByteBuffer b = ByteBuffer.wrap(scale.data, 1, 4).order(ByteOrder.LITTLE_ENDIAN);
        if (Math.abs(b.getFloat() - Integer.parseInt(own) / 1080f) > 1e-4) throw damaged(f.getName(), "unexpected scale");
        ByteBuffer.wrap(scale.data, 1, 4).order(ByteOrder.LITTLE_ENDIAN).putFloat(Integer.parseInt(res) / 1080f);
        return w;
    }

    static long base;

    /** Said in the interface's language with the file's name; what exactly is wrong with it is the exception's cause. */
    private static Exception damaged(String file, String why) {
        return new Exception(L.t("ملف التعديل تالف: ", "The patch file is damaged: ") + file, new Exception(why));
    }
    static List<Write> readPatch(File f) throws Exception {
        if (f.length() > (8 << 20)) throw damaged(f.getName(), "patch file too large");
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(f.toPath())).order(ByteOrder.LITTLE_ENDIAN);
        byte[] magic = new byte[8];
        if (b.remaining() < 24) throw damaged(f.getName(), "short patch file");
        b.get(magic);
        if (!new String(magic, StandardCharsets.US_ASCII).equals("BBPATCH2")) throw damaged(f.getName(), "not a BBPATCH2 file");
        base = b.getLong();
        long count = b.getLong();
        List<Write> out = new ArrayList<>();
        for (long i = 0; i < count; ++i) {
            if (b.remaining() < 16) throw damaged(f.getName(), "truncated patch entry");
            Write w = new Write();
            w.offset = b.getLong();
            long len = b.getLong();
            if (len <= 0 || len > 4096 || len > b.remaining() || w.offset < 0 || w.offset > (1L << 30)) throw damaged(f.getName(), "bad patch entry");
            w.data = new byte[(int) len];
            b.get(w.data);
            out.add(w);
        }
        if (b.hasRemaining()) throw damaged(f.getName(), "trailing data in patch file");
        return out;
    }

    static void writePatch(File f, long base, List<Write> writes) throws Exception {
        int size = 24;
        for (Write w : writes) size += 16 + w.data.length;
        ByteBuffer b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        b.put("BBPATCH2".getBytes(StandardCharsets.US_ASCII)).putLong(base).putLong(writes.size());
        for (Write w : writes) b.putLong(w.offset).putLong(w.data.length).put(w.data);
        Files.write(f.toPath(), b.array());
    }

    /** The changes to the code for an online start: this app's for the picture and the ones every online player has, which
     *  must stay whole. Refused when both change the same bytes. MINE: null for none. */
    static void joinCode(File mine, File online, File to) throws Exception {
        List<Write> all = readPatch(online);
        long at = base;
        for (Write w : all) w.owner = "online";
        if (mine != null) {
            List<Write> own = readPatch(mine);
            if (base != at) throw damaged(mine.getName(), "different patch base");
            if (overlap(all, own) != null) throw new Exception("the graphics settings change the same code as online play");
            all.addAll(own);
        }
        writePatch(to, at, all);
    }

    static String overlap(List<Write> have, List<Write> add) {
        for (Write a : add) for (Write h : have)
            if (a.offset < h.offset + h.data.length && h.offset < a.offset + a.data.length) return h.owner;
        return null;
    }

    // ---- packages ----

    /** The description to show: description_ar for the Arabic interface, description (English) for every other language;
     *  a package with only one of them shows that one (older packages, made before 0.9.2, have Arabic in description). */
    static String description(String english, String arabic, boolean arabicUi) {
        if (arabicUi) return arabic.isEmpty() ? english : arabic;
        return english.isEmpty() ? arabic : english;
    }

    /** The name and the description to show, in the interface's language. The project's own mods are in the language table
     *  like every other text; a mod made by someone else keeps its author's words (description_ar for Arabic). */
    static String name(Mod m) {
        return m.id.equals("unlock-everything") && m.name.equals("Unlock Everything") ? L.t("فتح كل شيء", "Unlock Everything") : m.name;
    }
    static String about(Mod m) { return about(m.id, m.version, m.description, m.descriptionAr); }
    static String about(String id, String version, String english, String arabic) {
        String[] known = knownDescription(id, version);
        if (known != null && english.equals(known[0])) return L.t(known[1], known[0]);
        return description(english, arabic, L.ar());
    }

    /** The two descriptions of the packages tools/mods/make_packages.py makes, for packages made before 0.9.2 (Arabic only
     *  in description, no description_ar): {english, arabic} by id and version, or null. Kept in step with the script. */
    static String[] knownDescription(String id, String version) {
        if (!"1.0".equals(version)) return null;
        switch (id) {
            case "unlock-everything": return L.pair(
                "يفتح كل الشخصيات والمحتوى: كل فحص لعلامة \u2066_unlockAll\u2069 في اللعبة يرى أنها مفعّلة (علامة نسخ العرض). 24 تعديلًا في كود اللعبة أثناء التشغيل.",
                "Unlocks every character and all content: every check of the game's _unlockAll flag (a demo-build flag) sees it as on. 24 changes to the game's code while it runs.");
            case "fps60": return L.pair(
                "يرفع حد الإطارات من 30 إلى 60. على هاتف الاختبار بدقة 1080p: القوائم 60 إطارًا، والسباق نحو 33–35 إطارًا مع حرارة أعلى. لم يُقَس بدقة أقل بعد. تجريبي.",
                "Raises the frame limit from 30 to 60. On the test phone at 1080p: menus at 60 FPS, races about 33–35 FPS, with more heat. Not measured at lower resolutions yet. Experimental.");
            default: return null;
        }
    }

    /** An older package of a known mod (Arabic only in description) gets both texts from knownDescription; any other
     *  package keeps what it says. Returns {description, description_ar}. */
    static String[] descriptions(String id, String version, String description, String descriptionAr) {
        String[] known = descriptionAr.isEmpty() && arabicText(description) ? knownDescription(id, version) : null;
        return known != null ? known : new String[] {description, descriptionAr};
    }

    /** True if the text holds Arabic letters: shown right to left whatever the interface language. */
    static boolean arabicText(String s) {
        for (int i = 0; i < s.length(); ++i) { char ch = s.charAt(i); if (ch >= 0x0600 && ch <= 0x06FF) return true; }
        return false;
    }


    /** The folder of an edition's mods: mods/ for the USA edition (as before), mods-CUSA14876/ for the European one, so
     *  both editions can have a mod of the same id, each made from its own executable. */
    static String modsFolder(String title) { return GameInfo.EUROPE.equals(title) ? "mods-" + GameInfo.EUROPE : "mods"; }

    /** The mod folders to list for an edition: its own, then those of the other folder whose id it does not have. Those
     *  are only shown, with the reason they cannot be used: what a mod is for is decided by its mod.json, not its place. */
    static List<File> modDirs(File root, String title) {
        List<File> out = new ArrayList<>();
        Set<String> ids = new java.util.HashSet<>();
        String own = modsFolder(title);
        for (String folder : new String[] {own, own.equals("mods") ? "mods-" + GameInfo.EUROPE : "mods"}) {
            File[] dirs = new File(root, folder).listFiles(File::isDirectory);
            if (dirs == null) continue;
            Arrays.sort(dirs);
            for (File d : dirs) if (!d.getName().startsWith(".") && ids.add(d.getName())) out.add(d);
        }
        return out;
    }

    /** Why a mod made for modTitle/modVersion and the executable modSha cannot be used with this game, or null. A mod is
     *  for one edition (its byte writes are at that executable's addresses) and is never applied to another. A mod with
     *  byte writes (patched) must also name the exact executable. */
    static String modGameProblem(String modTitle, String modVersion, String modSha, boolean patched, String gameTitle, String gameSha) {
        if (!GameFolder.known(modTitle) || !APP_VERSION.equals(modVersion)) return L.t("للعبة أو إصدار آخر", "For another game or version");
        if (!modTitle.equals(gameTitle))
            return (modTitle.equals(GameInfo.USA) ? L.t("للنسخة الأمريكية (CUSA13795) فقط، ولعبتك ", "For the USA edition (CUSA13795) only; your game is ")
                                                  : L.t("للنسخة الأوروبية (CUSA14876) فقط، ولعبتك ", "For the European edition (CUSA14876) only; your game is "))
                + GameInfo.regionArabic(gameTitle) + " (" + gameTitle + ")";
        if (patched && (modSha.isEmpty() || !modSha.equalsIgnoreCase(gameSha))) return L.t("صُنع لملف تشغيل آخر غير ملف لعبتك", "Made for another executable than your game's");
        return null;
    }

    static List<Mod> list(Context c) {
        List<Mod> mods = new ArrayList<>();
        final String gameTitle = GameInfo.read(c).title;
        List<File> dirs = modDirs(root(c), gameTitle);
        Properties on = load(modsState(c)), options = load(optionsState(c));
        String sha;
        try { sha = gameSha(c); } catch (Exception e) { sha = ""; }
        for (File dir : dirs) {
            Mod m = new Mod();
            m.id = dir.getName();
            m.dir = dir;
            m.enabled = "1".equals(on.getProperty(m.id));
            try {
                Known known = known(dir);
                if (known != null) { added(c, m, known, gameTitle, sha, options); mods.add(m); continue; }
                JSONObject j = new JSONObject(new String(Files.readAllBytes(new File(dir, "mod.json").toPath()), StandardCharsets.UTF_8));
                m.name = j.optString("name", m.id);
                m.description = j.optString("description");
                m.descriptionAr = j.optString("description_ar");
                String[] texts = descriptions(m.id, j.optString("version"), m.description, m.descriptionAr); // older packages: both languages
                m.description = texts[0]; m.descriptionAr = texts[1];
                m.version = j.optString("version");
                m.author = j.optString("author");
                m.save = j.optString("save", "none");
                if (j.optInt("format") != FORMAT) throw new Exception(L.t("صيغة المود ", "Mod format ") + j.optInt("format") + L.t(" غير مدعومة (المدعومة ", " is not supported (supported: ") + FORMAT + ")");
                if (!m.id.matches("[a-z0-9][a-z0-9_-]{0,39}") || !m.id.equals(j.optString("id"))) throw new Exception(L.t("اسم المجلد لا يطابق id", "The folder name does not match id"));
                JSONObject game = j.optJSONObject("game");
                String patch = j.optString("patch");
                String wrong = game == null ? L.t("للعبة أو إصدار آخر", "For another game or version")
                    : modGameProblem(game.optString("title"), game.optString("version"), game.optString("eboot_sha256"), !patch.isEmpty(), gameTitle, sha);
                if (wrong != null) throw new Exception(wrong);
                if (!m.save.equals("none") && !m.save.equals("separate")) throw new Exception(L.t("save: none أو separate", "save: none or separate"));
                JSONObject s = j.optJSONObject("settings");
                if (s != null) for (String k : iterable(s.keys())) {
                    if (!SETTING_KEYS.contains(k)) throw new Exception(L.t("إعداد غير مسموح: ", "Setting not allowed: ") + k);
                    m.settings.put(k, s.getString(k));
                }
                JSONObject e = j.optJSONObject("env");
                if (e != null) for (String k : iterable(e.keys())) {
                    if (!ENV_KEYS.contains(k)) throw new Exception(L.t("متغير غير مسموح: ", "Variable not allowed: ") + k);
                    m.env.put(k, e.getString(k));
                }
                JSONArray cs = j.optJSONArray("conflicts");
                if (cs != null) for (int i = 0; i < cs.length(); ++i) m.conflicts.add(cs.getString(i));
                if (!patch.isEmpty()) {
                    if (!patch.equals("patches.bin")) throw new Exception(L.t("patch: patches.bin فقط", "patch: patches.bin only"));
                    m.patch = new File(dir, patch);
                    readPatch(m.patch);
                }
                if (m.patch == null && m.settings.isEmpty() && m.env.isEmpty()) throw new Exception(L.t("لا يغيّر شيئًا", "Changes nothing"));
            } catch (Exception ex) {
                m.problem = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            }
            mods.add(m);
        }
        return mods;
    }

    // ---- added mods (ModPackage, ModBuild) ----

    /** A package as read, kept while its mod.json stays the same: the list is made again with every touch of the page. */
    private static final class Known { long size, time; ModPackage pack; String title; boolean locked; }
    private static final Map<String, Known> read = new java.util.HashMap<>();
    /** null for a package of this project's own format. */
    private static synchronized Known known(File dir) throws Exception {
        File f = new File(dir, "mod.json");
        Known k = read.get(dir.getPath());
        if (k == null || k.size != f.length() || k.time != f.lastModified()) {
            k = new Known();
            k.size = f.length(); k.time = f.lastModified();
            byte[] b = k.size > ModPackage.MAX_MANIFEST ? new byte[0] : Files.readAllBytes(f.toPath());
            if (ModPackage.isFormat2(b)) { k.pack = ModPackage.parse(b); k.title = k.pack.title(dir); k.locked = k.pack.locked(dir); }
            read.put(dir.getPath(), k);
        }
        return k.pack == null ? null : k;
    }
    private static File madeDir(Context c, String title, String id) { return new File(c.getFilesDir(), "mods-made/" + title + "/" + id); }

    private static void added(Context c, Mod m, Known k, String gameTitle, String sha, Properties options) throws Exception {
        ModPackage p = m.pack = k.pack;
        m.name = p.name; m.description = p.description; m.version = p.version; m.author = p.author;
        if (p.plain) { // nothing but archives: there is no author's text to show
            m.version = m.author = "";
            m.description = L.t("ملفات لعبة دون بيان من مؤلفها، ولا يعرف التطبيق ما تفعله.", "Game files without a description by their author; the app cannot tell what they do.");
        }
        m.conflicts.addAll(p.conflicts);
        m.anyEdition = k.title.isEmpty();
        m.save = "separate"; // whatever it says of itself: it may change more than it says
        m.values = p.chosen(ModPackage.saved(options, p.id));
        if (!p.id.equals(m.id)) throw new Exception(L.t("اسم المجلد لا يطابق id", "The folder name does not match id"));
        String wrong = modGameProblem(k.title.isEmpty() ? gameTitle : k.title, APP_VERSION, "", false, gameTitle, sha);
        if (wrong != null) throw new Exception(wrong);
        if (k.locked) throw new Exception(L.t("ملفات هذا المضمار مقفلة لنسخة الكمبيوتر من OCTR، ولا تُفتح على أندرويد", "This track's files are locked for OCTR's PC version and cannot be opened on Android"));
        m.key = ModBuild.key(p, m.values, sha);
        m.made = madeDir(c, gameTitle, m.id);
        m.stale = !ModBuild.ready(m.made, m.key);
        if (m.stale) return;
        m.patch = ModBuild.writes(m.made);
        m.brings = ModBuild.member(p, m.dir, m.made, m.key);
    }

    /** Unpacks and checks a picked ZIP or RAR file; add() then puts it in its place. Not on the UI thread. */
    static ModPackage.Added unpack(Context c, android.net.Uri picked) throws Exception {
        String called = "Mod";
        try (android.database.Cursor q = c.getContentResolver().query(picked, new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst() && q.getString(0) != null) called = q.getString(0);
        } catch (RuntimeException unknown) { /* it is only a name */ }
        File copy = new File(c.getCacheDir(), "mod.zip");
        try (InputStream in = c.getContentResolver().openInputStream(picked); OutputStream out = new FileOutputStream(copy)) {
            byte[] b = new byte[1 << 16];
            long all = 0;
            for (int n; (n = in.read(b)) > 0; ) { if ((all += n) > ModPackage.MAX_BYTES) throw ModPackage.invalid("too large"); out.write(b, 0, n); }
        } catch (Exception e) { copy.delete(); throw e; }
        return unpack(c, copy, called);
    }
    /** The same for a file the app downloaded; the file goes when it is unpacked, or cannot be. */
    static ModPackage.Added unpack(Context c, File file, String called) throws Exception {
        File zip = file;
        try {
            if (ModRar.is(file)) {
                zip = new File(c.getCacheDir(), "mod-rar.zip");
                ModRar.toZip(new File(c.getApplicationInfo().nativeLibraryDir, ModRar.PROGRAM), file, zip, ModPackage.MAX_MEMBERS, ModPackage.MAX_BYTES, 128L << 20);
                file.delete(); // its files are in the ZIP file now: no need for the room of both
            }
            return ModPackage.unpack(zip, new File(root(c), ADDING), called);
        } finally { file.delete(); zip.delete(); }
    }
    static final String ADDING = "mods-adding";
    /** Where an unpacked mod goes: the folder of the edition its patches are for, else of the game in use. */
    static File place(File root, ModPackage.Added a, String gameTitle) { return new File(root, modsFolder(a.titles.isEmpty() ? gameTitle : a.titles.iterator().next()) + "/" + a.pack.id); }
    /** The version there now, or null. A mod this project made is never replaced by an added one of the same name. */
    static String installed(File place) throws Exception {
        if (!place.exists()) return null;
        File f = new File(place, "mod.json");
        byte[] b = f.isFile() ? Files.readAllBytes(f.toPath()) : new byte[0];
        if (!ModPackage.isFormat2(b)) throw new Exception(L.t("يوجد مود آخر بالاسم نفسه: ", "There is another mod with the same name: ") + L.ltr(place.getName()));
        try { return ModPackage.parse(b).version; } catch (Exception damaged) { return "?"; }
    }
    static void add(File root, ModPackage.Added a, File place) throws Exception {
        installed(place);
        File old = new File(root, ADDING + ".old");
        Saves.deleteTree(old);
        GamePrep.replace(a.dir, place, old);
        Saves.deleteTree(old);
    }
    /** Removes an added mod, what was made of it and its options. Its save stays. */
    static void remove(Context c, Mod m) throws Exception {
        if (m.pack == null) throw new IllegalStateException(m.id);
        setEnabled(c, m.id, false);
        Properties p = load(optionsState(c));
        ModPackage.forget(p, m.id);
        store(optionsState(c), p);
        Saves.deleteTree(m.dir);
        if (m.made != null) Saves.deleteTree(m.made);
    }
    static void setOption(Context c, Mod m, String option, String value) throws Exception {
        Properties p = load(optionsState(c));
        ModPackage.save(p, m.id, option, value);
        store(optionsState(c), p);
    }

    /** The game's files, for reading at any place in them. */
    private static ModBuild.Game game(Context c) {
        GameFolder.Reg r = GameFolder.get(c);
        if (r == null) { File dir = GameInfo.gameDir(c); return path -> { File f = new File(dir, path); return f.isFile() ? new FileInputStream(f) : null; }; }
        Map<String, Map<String, String>> seen = new java.util.HashMap<>(); // folders already listed in this piece of work
        return path -> {
            String doc;
            try {
                doc = GameLayers.find(r.doc, path, (parent, name) -> {
                    Map<String, String> in = seen.get(parent);
                    if (in == null) seen.put(parent, in = GameFolder.documents(c, r.tree, parent));
                    return in.get(name);
                });
            } catch (RuntimeException e) { throw e; } catch (Exception e) { throw new java.io.IOException(e); }
            if (doc == null) return null;
            return new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                c.getContentResolver().openFileDescriptor(android.provider.DocumentsContract.buildDocumentUriUsingTree(r.tree, doc), "r"));
        };
    }
    /** The names of the game's own archives. */
    private static List<String> archives(Context c) {
        List<String> out = new ArrayList<>();
        GameFolder.Reg r = GameFolder.get(c);
        if (r != null) { out.addAll(GameFolder.children(c, r, "archives")); return out; }
        String[] in = new File(GameInfo.gameDir(c), "archives").list();
        if (in != null) out.addAll(java.util.Arrays.asList(in));
        return out;
    }
    /** Whether files that a mod's own files need are nowhere (ModCheck), looked for once for what was made of it. */
    private static void check(Context c, Mod m) {
        if (m.brings.files.isEmpty() || ModCheck.kept(m.made) != null) return;
        try {
            List<String> archives = archives(c);
            ModCheck.Result r = ModCheck.look(m.brings.files, game(c), archives);
            r.replaced.addAll(ModFill.standIns(new File(m.made, ModFill.STAND_IN), r.missing.keySet(), game(c), archives));
            r.missing.keySet().removeAll(r.replaced);
            ModCheck.keep(m.made, r);
            m.brings = ModBuild.member(m.pack, m.dir, m.made, m.key);
        }
        catch (java.io.IOException | RuntimeException e) { /* only advice: the mod is used without it, and it is looked at again next time */ }
    }
    /** Makes what the game gets of an added mod, if it is not there already. Seconds: not on the UI thread. */
    static void prepare(Context c, Mod m) throws Exception {
        if (m.problem != null) throw new Exception(m.problem);
        if (m.pack == null) return;
        if (!m.stale) { check(c, m); return; }
        ModBuild.make(m.pack, m.dir, m.values, GameInfo.read(c).title, gameSha(c), game(c), m.made, new File(c.getCacheDir(), "mod-work"));
        m.stale = false;
        m.patch = ModBuild.writes(m.made);
        m.brings = ModBuild.member(m.pack, m.dir, m.made, m.key);
        check(c, m);
    }
    /** What the added mods of a start bring: those that are on, can be used and fit the ones before them. */
    static List<ModJoin.Member> together(List<Mod> all) throws Exception {
        List<Mod> with = new ArrayList<>();
        List<ModJoin.Member> out = new ArrayList<>();
        for (Mod m : all) {
            if (!m.enabled || m.problem != null || m.stale) continue;
            boolean fits = true;
            for (Mod o : with) fits &= clash(m, o) == null;
            if (!fits) continue;
            with.add(m);
            if (!m.brings.files.isEmpty() || !m.brings.archives.isEmpty()) out.add(m.brings);
        }
        return out;
    }
    // ---- files that tracks made on the USA game count on, and the European one keeps elsewhere (ModFill) ----
    private static final String SHARED = ".shared-1-";
    private static File sharedFile(Context c) throws Exception { String sha = gameSha(c); return new File(togetherDir(c).getParentFile(), SHARED + (sha.length() < 16 ? "none" : sha.substring(0, 16).toLowerCase(java.util.Locale.ROOT)) + ".pak"); }
    private static boolean wantsShared(Context c, List<Mod> all) {
        if (!GameInfo.EUROPE.equals(GameInfo.read(c).title)) return false;
        for (Mod m : all) if (m.enabled && m.problem == null && !m.stale && m.anyEdition && ModFill.level(m.brings.files.keySet())) return true;
        return false;
    }
    private static boolean roomForShared(Context c) { return c.getFilesDir().getUsableSpace() > 700L << 20; } // the archive has 213 MB
    /** Removes it when no mod that is on asks for it, or it is another game's: whether it is wanted. */
    private static boolean tidyShared(Context c) {
        try {
            File f = sharedFile(c);
            boolean wanted = wantsShared(c, list(c));
            File[] in = f.getParentFile().listFiles();
            if (in != null) for (File x : in) if (x.getName().startsWith(SHARED) && !(wanted && x.equals(f))) x.delete();
            return wanted;
        } catch (Exception unreadable) { return false; } // PLAY says why
    }
    /** Makes it: some seconds, once for each game. Without it a mod is used as before. */
    private static void shareFiles(Context c) throws Exception {
        File f = sharedFile(c);
        if (!tidyShared(c) || f.isFile() || !roomForShared(c)) return;
        f.getParentFile().mkdirs();
        try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(c.getAssets().open("boot/shared-" + GameInfo.EUROPE + ".txt"), "UTF-8"))) { ModFill.shared(f, ModFill.list(r), game(c)); }
        catch (java.io.IOException | RuntimeException e) { android.util.Log.w("CTR", "shared files", e); }
    }
    /** What a start gets of the mods, with the shared files when a track asks for them and they are there. */
    private static List<ModJoin.Member> members(Context c, List<Mod> all) throws Exception {
        List<ModJoin.Member> out = together(all);
        File f = sharedFile(c);
        if (!wantsShared(c, all) || !f.isFile()) return out;
        ModJoin.Member s = new ModJoin.Member();
        s.id = "(shared files)"; s.key = f.getName();
        s.files.put(ModFill.TARGET, f);
        out.add(s);
        return out;
    }

    private static File togetherDir(Context c) { return new File(c.getFilesDir(), "mods-made/" + GameInfo.read(c).title + "/.together"); }
    /** Puts together what several mods bring (ModJoin), if that is needed and not there already. */
    private static void join(Context c) throws Exception {
        shareFiles(c);
        List<ModJoin.Member> all = members(c, list(c));
        String key = ModJoin.key(all, gameSha(c));
        if (!ModJoin.needed(all) || ModJoin.ready(togetherDir(c), key)) return;
        ModJoin.make(all, key, game(c), togetherDir(c));
    }
    /** Whether PLAY has something of the added mods to make first (their options, which are on, or the game changed). */
    static boolean waiting(Context c) {
        List<Mod> all = list(c);
        for (Mod m : all) if (m.enabled && m.problem == null && m.stale) return true;
        try {
            if (wantsShared(c, all) && !sharedFile(c).isFile() && roomForShared(c)) return true;
            List<ModJoin.Member> t = members(c, all);
            return ModJoin.needed(t) && !ModJoin.ready(togetherDir(c), ModJoin.key(t, gameSha(c)));
        } catch (Exception e) { return true; } // then PLAY says why
    }
    static void prepareAll(Context c) throws Exception {
        for (Mod m : list(c)) if (m.enabled && m.problem == null) try { prepare(c, m); } catch (Exception e) { throw new Exception(name(m) + ": " + e.getMessage(), e); }
        join(c);
    }
    /** Turns an added mod on: made first, so a mod that does not fit this game is never on, and only beside mods it can be with. */
    static void turnOn(Context c, Mod m) throws Exception {
        prepare(c, m);
        for (Mod o : list(c)) if (o.enabled && o.problem == null && !o.id.equals(m.id) && clash(m, o) != null)
            throw new Exception(L.t("لا يعمل مع مود مفعّل: ", "Does not work together with a mod that is on: ") + name(o));
        setEnabled(c, m.id, true);
        try { join(c); } catch (Exception e) { setEnabled(c, m.id, false); throw e; }
    }
    /** Why two mods cannot be on together, or null. */
    static String clash(Mod a, Mod b) throws Exception {
        if (a.conflicts.contains(b.id) || b.conflicts.contains(a.id)) return "conflicts with " + b.id;
        String same = ModJoin.clash(a.brings, b.brings);
        if (same != null) return same;
        if (a.patch != null && b.patch != null) {
            List<Write> theirs = readPatch(b.patch);
            for (Write w : theirs) w.owner = b.id;
            if (overlap(theirs, readPatch(a.patch)) != null) return "changes the same bytes as " + b.id;
        }
        return null;
    }

    private static <T> Iterable<T> iterable(java.util.Iterator<T> it) { return () -> it; }

    // ---- one start ----

    /** The 45 FPS choice, after the mods: as measured, so 60 Hz vblank also with the fps60 mod on (it asks for 480). */
    static void limit45(Plan p) {
        p.fpsLimit = 45;
        p.env.put("BB_FPS_LIMIT", "45");
        p.env.put("BB_VBLANK_HZ", "60");
    }

    private static List<File> archivePatches(Plan p) {
        List<File> out = new ArrayList<>();
        String now = p.env.get("BB_ARCHIVE_PATCHES");
        if (now != null) for (String f : now.split("\\|")) out.add(new File(f));
        return out;
    }
    private static Map<String, File> broughtFiles(Plan p) throws Exception {
        String map = p.env.get("BB_MOD_FILE_MAP");
        return map == null ? new TreeMap<>() : ModJoin.read(new File(map));
    }
    /** What this start would play online with (OnlineContent). A plan that could not be made is not a clean one. */
    static String content(Context c, Plan p, Consumer<String> log) {
        if (p.applied.contains("none (error)")) return OnlineContent.MODIFIED;
        try {
            OnlineContent k = OnlineContent.of(game(c), archives(c), p.code, archivePatches(p), broughtFiles(p));
            log.accept("A| online: played with " + k.kind + " files" + (k.reasons.isEmpty() ? "" : ": " + String.join("; ", k.reasons)));
            return k.kind;
        } catch (Exception e) { log.accept("A| online: the files could not be looked at (" + e + ")"); return OnlineContent.MODIFIED; }
    }
    /** Puts the server's rules for item boxes into this start, over the mods'. Only then does the start say that it has them. */
    static void itemRules(Context c, Plan p, Map<String, Object> rules, String id, Consumer<String> log) {
        p.env.remove("BB_ITEM_RULES_ID");
        try {
            List<String> notes = new ArrayList<>(), files = new ArrayList<>();
            for (File f : ItemRules.prepare(game(c), archives(c), broughtFiles(p), archivePatches(p), rules, new File(c.getFilesDir(), "item-rules"), notes)) files.add(f.getPath());
            if (!files.isEmpty()) p.env.put("BB_ARCHIVE_PATCHES", String.join("|", files));
            if (id.equals("none") || !id.isEmpty() && !rules.isEmpty()) p.env.put("BB_ITEM_RULES_ID", id);
            for (String n : notes) log.accept("A| item rules: " + n);
        } catch (Exception e) { log.accept("A| item rules: " + e.getMessage() + "; the game's own odds"); }
    }

    /** The environment and patch file for a start, from the stored choices. Never throws: what fails is left out. */
    /** Set before a start in a Wi-Fi room: no mods and the game's own 30 pictures a second, so that all play the same game. */
    static volatile boolean room;
    static Plan plan(Context c, Consumer<String> log) {
        Plan p = new Plan();
        try {
            List<Write> writes = new ArrayList<>();
            long writesBase = -1;
            Map<String, String> ini = new TreeMap<>(), iniOwner = new TreeMap<>();
            Properties g = load(graphicsState(c));
            String res = resolution(g);
            String problem = resolutionProblem(c, res);
            if (problem != null) { log.accept("A| graphics: " + res + "p not available (" + problem + "), using 1080p"); res = "1080"; }
            p.renderResolution = res;
            if (!res.equals("1080")) {
                List<Write> r = renderPatch(c, res);
                writesBase = base;
                for (Write w : r) w.owner = "graphics " + res + "p";
                writes.addAll(r);
                p.code.put("graphics " + res + "p", new File(new File(root(c), graphicsFolder(GameInfo.read(c).title)), renderFile(res)));
                p.env.put("BB_NEO", "1"); // the game's PS4 Pro path takes the render scale (docs/sacredfire/13-resolution.md)
                if (res.equals("2160")) p.env.put("BB_DMEM_MB", "7168"); // the larger GPU heap of native 4K
            }
            boolean usa = GameInfo.read(c).usa(), blur = motionBlur(g);
            if (!blur) {
                String why = motionBlurProblem(GameInfo.read(c).title);
                if (why == null) { ini.put("patch_no_motion_blur", "1"); iniOwner.put("patch_no_motion_blur", "graphics"); }
                else { blur = true; log.accept("A| graphics: motion blur stays on (" + why + ")"); }
            }
            int fps = room ? 30 : limit(g);
            boolean lifted = false;
            if (fps > 30) { // the fps60 mod's game patch (tools/mods/make_packages.py), the same value, so the two never conflict
                String why = limitProblem(fps, usa, problem);
                if (why != null) log.accept("A| graphics: " + fps + " FPS left out (" + why + "), the game keeps its 30 FPS limit");
                // vblank stays at 60 Hz: with the mod's 480 Hz the GPU hung in 3 of 9 races, at 60 Hz in none of 4, and the
                // frame rate held better (analysis/CTR_60FPS_DEVICE_RESULTS.md, GPU hang study). The mod, if also on, sets 480.
                else { ini.put("patch_60fps", "1"); iniOwner.put("patch_60fps", "graphics"); p.env.put("BB_VBLANK_HZ", "60"); lifted = true; }
            }
            p.applied.add("graphics " + g.getProperty("preset", "balanced") + " " + res + "p, motion blur " + (blur ? "on" : "off"));

            List<String> separateIds = new ArrayList<>();
            List<Mod> with = new ArrayList<>();
            List<Mod> all = room ? new ArrayList<>() : list(c);
            List<ModJoin.Member> members = members(c, all);
            if (wantsShared(c, all) && !sharedFile(c).isFile()) log.accept("A| mods: the files shared by the USA game's levels could not be made here (room?): a track made for it may not load");
            boolean joined = ModJoin.needed(members), made = joined && ModJoin.ready(togetherDir(c), ModJoin.key(members, gameSha(c)));
            List<File> archives = new ArrayList<>();
            for (Mod m : all) {
                if (!m.enabled) continue;
                String why = m.problem;
                if (why == null && m.stale) why = "not made for this game and these options yet (PLAY makes it)";
                if (why == null) for (Mod other : with) if (why == null) why = clash(m, other);
                if (why == null && joined && !made && members.contains(m.brings)) why = "not put together with the other mods yet (PLAY makes it)";
                List<Write> mw = null;
                if (why == null && m.patch != null) {
                    mw = readPatch(m.patch);
                    if (writesBase >= 0 && base != writesBase) why = "different patch base";
                    for (Write w : mw) w.owner = m.id;
                    String hit = why == null ? overlap(writes, mw) : null;
                    if (hit != null) why = "changes the same bytes as " + hit;
                }
                if (why == null) for (Map.Entry<String, String> e : m.settings.entrySet())
                    if (ini.containsKey(e.getKey()) && !ini.get(e.getKey()).equals(e.getValue())) why = e.getKey() + " set otherwise by " + iniOwner.get(e.getKey());
                if (why != null && made && members.contains(m.brings)) throw new Exception("mod " + m.id + " cannot be left out by itself: " + why);
                if (why != null) { log.accept("A| mod " + m.id + " left out: " + why); continue; }
                if (mw != null) { writesBase = base; writes.addAll(mw); p.code.put("mod " + m.id, m.patch); }
                for (Map.Entry<String, String> e : m.settings.entrySet()) { ini.put(e.getKey(), e.getValue()); iniOwner.put(e.getKey(), m.id); }
                p.env.putAll(m.env);
                if (m.save.equals("separate")) separateIds.add(m.id);
                if (!joined) archives.addAll(m.brings.archives.values());
                for (String f : m.brings.files.keySet()) p.brought.put(f.toLowerCase(java.util.Locale.ROOT).replace("archives/", ""), name(m));
                ModCheck.Result lacks = m.pack == null ? null : ModCheck.kept(m.made);
                if (lacks != null && !lacks.missing.isEmpty()) log.accept("A| mod " + m.id + ": files it needs are in neither the mod nor the game, so a track of it may never finish loading: " + lacks.missing.keySet());
                with.add(m);
                p.applied.add("mod " + m.id + " " + m.version);
            }
            for (Mod m : with) if (m.pack != null && ModFill.badHandle(m.brings.files)) {
                File boot = GameInfo.locate(c).boot;
                Write w = boot == null ? null : ModFill.release(gameSha(c), new File(boot, "boot-linked.bin"));
                if (w == null || writesBase >= 0 && writesBase != ModBuild.BASE || overlap(writes, java.util.Collections.singletonList(w)) != null) {
                    log.accept("A| mods: the change that lets " + m.id + " be left was not made (the game's code is not the known one, or another mod changes it): leaving its track may stop the game");
                    break;
                }
                writesBase = ModBuild.BASE;
                writes.add(w);
                log.accept("A| mods: " + m.id + ": its track can be left (a handle that is none is passed over)");
                break;
            }
            if (!writes.isEmpty()) {
                p.patches = new File(c.getFilesDir(), "run-patches.bin");
                writePatch(p.patches, writesBase, writes);
            }
            if ("1".equals(ini.get("patch_60fps"))) p.fpsLimit = 60;
            if (fps == 45 && lifted) limit45(p);
            if (!ini.isEmpty()) {
                File f = new File(settingsDir(c), "bbport.ini");
                StringBuilder s = new StringBuilder("# written by the app at each start (Mods.java)\n");
                for (Map.Entry<String, String> e : ini.entrySet()) s.append(e.getKey()).append('=').append(e.getValue()).append('\n');
                Files.write(f.toPath(), s.toString().getBytes(StandardCharsets.UTF_8));
                p.env.put("BB_CONFIG", f.getPath());
            }
            if (made) {
                archives.addAll(ModJoin.patches(togetherDir(c)));
                File files = ModJoin.files(togetherDir(c));
                if (files != null) p.env.put("BB_MOD_FILE_MAP", files.getPath());
                for (ModJoin.Member m : members) for (File f : m.files.values()) if (!f.isFile()) throw new Exception("a file of the mod " + m.id + " is gone");
                for (String l : ModJoin.said(togetherDir(c))) log.accept("A| mods: " + l);
            }
            if (!archives.isEmpty()) {
                List<String> files = new ArrayList<>();
                for (File f : archives) files.add(f.getPath());
                p.env.put("BB_ARCHIVE_PATCHES", String.join("|", files));
            }
            if (!separateIds.isEmpty()) { // never the user's own save: these mods get their own progress folder
                String ids = String.join("+", separateIds);
                if (ids.length() > 160) ids = ModPackage.sha(ids.getBytes(StandardCharsets.UTF_8)).substring(0, 16); // a folder's name has a limit
                File dir = new File(root(c), "saves/mods-" + ids);
                dir.mkdirs();
                p.env.put("BB_PROGRESS_DIR", dir.getPath());
            }
        } catch (Exception e) {
            log.accept("A| mods and graphics settings failed (" + e + "): starting without them");
            Plan none = new Plan();
            none.applied.add("none (error)");
            return none;
        }
        log.accept("A| settings: " + String.join("; ", p.applied) + (p.env.isEmpty() ? "" : " | env " + p.env));
        return p;
    }
}

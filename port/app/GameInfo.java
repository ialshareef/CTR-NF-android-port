package dev.ctrnf.testapp;

import android.content.Context;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

/** What the user's game folder holds: its param.sfo (title id, so the region, and version), the executable and the
 *  three files OCTR's boot cache made of it on the PC. Read from the files themselves, never guessed.
 *
 *  Editions of CTR Nitro-Fueled (OCTR's scripts/game_check.py):
 *    CUSA13795  USA     the edition this port is made and tested on (1.21 merged)
 *    CUSA14876  Europe  the same game code built a minute earlier, up to 0x40 lower (analysis/EU_PARITY.md): it gets
 *                       its own boot files, resolutions and mod, made from its own executable. */
final class GameInfo {
    static final String USA = "CUSA13795", EUROPE = "CUSA14876";
    /** SHA-256 of the USA 1.21 executable (merged update) this port is made on: a second, independent sign of the region. */
    static final String USA_121_SHA = "a12aefe380e8607e6c85f1c8bb72da184107d2c0d7b19a16e99f962d80b201de";
    /** SHA-256 of the European 1.21 executable (CUSA14876, update merged), from the user's own copy (2026-12-16). */
    static final String EU_121_SHA = "39d716b70a299b2546bd39996c8592f9375d3f18f9bb8bf11f9139e9af1eb3f5";

    /** The user's region choice (settings/app.properties "region"): auto, usa or eu. Used only when the files do not
     *  say which edition they are; when param.sfo names a known edition, that wins (its saves and patches must match). */
    final String choice;
    /** How the region is known: "sfo" (param.sfo), "sfo+exe" (and the executable's fingerprint agrees), "manual"
     *  (the files do not say: the user chose), "conflict" (the user chose otherwise than the files: the files win),
     *  or "" (not known). */
    final String source;
    /** The region in effect (USA, EUROPE or ""). */
    final String region;

    final boolean folder, eboot, sfo;
    final String title, version, name, problem;
    final long ebootSize;
    final Map<String, Boolean> boot = new LinkedHashMap<>();

    static String regionName(String title) {
        return USA.equals(title) ? "USA" : EUROPE.equals(title) ? "Europe" : "Unknown";
    }
    static String regionArabic(String title) {
        return USA.equals(title) ? L.t("الأمريكية", "USA") : EUROPE.equals(title) ? L.t("الأوروبية", "Europe") : L.t("غير معروفة", "Unknown");
    }

    /** Where the game and its boot files are (GameLocator): files/game/ if it is a game, else the folder found or
     *  chosen under files/ (game/ctrnf/, game-CUSA14876/...). */
    static GameLocator.Result locate(Context c) {
        File root = c.getExternalFilesDir(null);
        java.util.Properties app = Mods.load(Launcher.appState(c));
        GameFolder.Reg f = GameFolder.get(app);
        if (f != null) { // played from the folder the player picked, read in place (GameFolder, Broker)
            GameLocator.Result r = new GameLocator.Result();
            r.game = new GameLocator.Candidate(new File(FOLDER_APP0), "folder", f.title, f.version);
            r.found.add(r.game);
            GameLocator.boot(root, r, f.sha);
            return r;
        }
        String chosen = GameLocator.chosen(app);
        GameLocator.Result r = GameLocator.locate(root, chosen, "");
        if (r.game != null) GameLocator.boot(root, r, cachedSha(c, new File(r.game.dir, "eboot.bin")));
        return r;
    }
    static File gameDir(Context c) { GameLocator.Result r = locate(c); return r.game != null ? r.game.dir : new File(c.getExternalFilesDir(null), "game"); }
    static File bootDir(Context c) { GameLocator.Result r = locate(c); return r.boot != null ? r.boot : new File(c.getExternalFilesDir(null), "boot"); }

    /** Where things were found; "" state when a game is in use. */
    final GameLocator.Result where;
    /** The loader's /app0 for a game read in place: served by the app (runtime_broker.h BROKER_ROOT). */
    static final String FOLDER_APP0 = "/@app0";
    /** The picked folder in use (null: a folder in the app's own storage), and why it cannot be read ("": it can). */
    final GameFolder.Reg reg;
    final String folderProblem;
    /** The executable's fingerprint as known now ("" if not computed). */
    private String cachedSha = "";
    /** Whether the game is read where the player keeps it (not a copy in the app's storage). */
    boolean inPlace() { return reg != null; }

    private GameInfo(Context c) {
        where = locate(c);
        reg = GameFolder.get(c);
        folderProblem = reg != null ? GameFolder.problemCached(c, reg) : "";
        File g = where.game != null ? where.game.dir : new File(c.getExternalFilesDir(null), "game");
        File e = new File(g, "eboot.bin"), s = new File(g, "sce_sys/param.sfo");
        File bootDir = where.boot != null ? where.boot : new File(c.getExternalFilesDir(null), "boot");
        Map<String, Object> p = null;
        if (reg != null) { // read from its param.sfo when it was added (Importer.inspect); the folder is checked by folderProblem
            folder = true;
            eboot = folderProblem.isEmpty();
            ebootSize = 0;
            sfo = !reg.title.isEmpty() || !reg.version.isEmpty();
            title = reg.title; version = reg.version; name = reg.name;
        } else {
            folder = where.game != null || g.isDirectory();
            eboot = e.isFile();
            ebootSize = eboot ? e.length() : 0;
            try { if (s.isFile()) p = readSfo(Files.readAllBytes(s.toPath())); } catch (Exception ignored) { }
            sfo = p != null;
            title = p == null ? "" : String.valueOf(p.getOrDefault("TITLE_ID", ""));
            version = p == null ? "" : String.valueOf(p.getOrDefault("APP_VER", ""));
            name = p == null ? "" : String.valueOf(p.getOrDefault("TITLE", ""));
        }
        for (String f : new String[] {"boot-linked.bin", "import_names.txt", "content.bin"}) boot.put(f, new File(bootDir, f).isFile());
        choice = Mods.load(Launcher.appState(c)).getProperty("region", "auto");
        String chosen = choice.equals("usa") ? USA : choice.equals("eu") ? EUROPE : "";
        boolean known = USA.equals(title) || EUROPE.equals(title);
        if (known) {
            region = title;
            String sha = reg != null ? reg.sha : cachedSha(c, e);
            cachedSha = sha;
            if (!chosen.isEmpty() && !chosen.equals(title)) source = "conflict";
            else source = (USA.equals(title) && USA_121_SHA.equals(sha)) || (EUROPE.equals(title) && EU_121_SHA.equals(sha)) ? "sfo+exe" : "sfo";
        } else if (!chosen.isEmpty()) { region = chosen; source = "manual"; }
        else { region = ""; source = ""; }
        problem = findProblem();
    }
    static GameInfo read(Context c) { return new GameInfo(c); }

    /** The executable's SHA-256 if it was already computed for its present size and time (never computed here: slow). */
    static String cachedSha(Context c, File e) {
        java.util.Properties p = Mods.load(new File(Mods.settingsDir(c), "eboot.sha256"));
        String path = p.getProperty("path", "");
        if (!path.isEmpty() && !path.equals(e.getPath())) return "";
        return e.isFile() && (e.length() + " " + e.lastModified()).equals(p.getProperty("key")) ? p.getProperty("sha256", "") : "";
    }

    /** The region line for the start screen. */
    String regionLine() {
        switch (source) {
            case "sfo+exe": return regionArabic(region) + L.t(" · مكتشفة من param.sfo وبصمة الملف التنفيذي", " · detected from param.sfo and the executable's fingerprint");
            case "sfo": return regionArabic(region) + L.t(" · مكتشفة من param.sfo", " · detected from param.sfo");
            case "conflict": return regionArabic(region) + L.t(" · من الملفات (اختيارك ", " · from the files (your choice ") + regionArabic(choice.equals("usa") ? USA : EUROPE) + L.t(" لا يُطبَّق: الملفات تحدد الحفظ والرقع)", " is not applied: the files decide saves and patches)");
            case "manual": return regionArabic(region) + L.t(" · اختيار يدوي (الملفات لا تحدد المنطقة)", " · chosen manually (the files do not say)");
            default: return L.t("غير مكتشفة — اختر المنطقة", "Not detected — choose the region");
        }
    }

    boolean usa() { return USA.equals(title); }
    boolean bootReady() { return !boot.containsValue(false); }
    boolean ready() { return problem == null; }
    /** The files are read, but this game cannot run here whatever is added: another title, or not version 1.21. */
    boolean unsupported() {
        if (!sfo) return false;
        boolean known = USA.equals(title) || EUROPE.equals(title);
        return (!known && region.isEmpty()) || !"01.21".equals(version);
    }
    /** "ready", "setup" (something can still be added or chosen) or "unsupported". */
    String overall() { return ready() ? "ready" : unsupported() ? "unsupported" : "setup"; }

    /** Why the game cannot start as it is, or null. */
    private String findProblem() {
        if (reg != null && !folderProblem.isEmpty()) return folderProblem + L.t(": اختر المجلد من جديد في «إعداد اللعبة»", ": pick the folder again in Game setup");
        if ("choose".equals(where.state)) return L.t("وُجدت أكثر من نسخة: اختر النسخة في «إعداد اللعبة»", "More than one copy found: choose one in Game setup");
        if (!folder) return L.t("لم تُضَف لعبة بعد: افتح «إعداد اللعبة»", "No game added yet: open Game setup");
        if (!eboot) return L.t("ملف التشغيل eboot.bin غير موجود في مجلد اللعبة", "The game's eboot.bin is not in the game folder");
        if (!sfo) return L.t("ملف sce_sys/param.sfo غير موجود أو لا يُقرأ", "sce_sys/param.sfo is missing or unreadable");
        if (!USA.equals(title) && !EUROPE.equals(title) && region.isEmpty())
            return L.t("المنطقة غير مكتشفة (", "Region not detected (") + (title.isEmpty() ? "TITLE_ID ?" : title) + L.t("): اختر المنطقة يدويًا", "): choose the region manually");
        if (!"01.21".equals(version)) return L.t("الإصدار ", "Version ") + version + L.t(" — المطلوب 01.21 (دمج التحديث 1.21)", " — 01.21 is needed (merge update 1.21)");
        if (editionMismatch(title, reg != null ? reg.sha : cachedSha)) return L.t("ملف التشغيل لنسخة أخرى غير التي يذكرها param.sfo: الملفات مختلطة بين الأمريكية والأوروبية", "The executable belongs to another edition than param.sfo says: USA and Europe files are mixed") + ". " + L.t("اختر مجلدًا يحوي نسخة واحدة كاملة.", "Choose a folder that holds one complete edition.");
        if ("other".equals(where.bootState)) return L.t("ملفات الإقلاع صُنعت لنسخة أخرى من اللعبة", "The boot files were made for another copy of the game");
        for (Map.Entry<String, Boolean> b : boot.entrySet()) if (!b.getValue()) return L.t("ملفات الإقلاع لم تُجهَّز بعد: «جهّز ملفات اللعبة» في «إعداد اللعبة»", "The boot files are not prepared yet: \"Prepare game files\" in Game setup");
        return null;
    }

    /** An executable known to be one edition's, in a folder whose param.sfo names the other (files mixed). */
    static boolean editionMismatch(String title, String sha) {
        return (USA_121_SHA.equals(sha) && EUROPE.equals(title)) || (EU_121_SHA.equals(sha) && USA.equals(title));
    }

    /** The values of a PS4 param.sfo (little-endian PSF: key table, data table, 16-byte entries). */
    static Map<String, Object> readSfo(byte[] b) {
        ByteBuffer x = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        if (b.length < 20 || x.getInt(0) != 0x46535000) throw new IllegalArgumentException("not a param.sfo");
        int keys = x.getInt(8), data = x.getInt(12), n = x.getInt(16);
        Map<String, Object> out = new LinkedHashMap<>();
        for (int i = 0; i < n && i < 256; ++i) {
            int at = 20 + i * 16;
            int keyOff = x.getShort(at) & 0xffff, fmt = x.getShort(at + 2) & 0xffff, len = x.getInt(at + 4), off = x.getInt(at + 12);
            int k = keys + keyOff, end = k;
            while (end < b.length && b[end] != 0) ++end;
            String key = new String(b, k, end - k, StandardCharsets.US_ASCII);
            int d = data + off;
            if (fmt == 0x0404 && len >= 4) out.put(key, x.getInt(d));
            else {
                int l = len;
                while (l > 0 && b[d + l - 1] == 0) --l;
                out.put(key, new String(b, d, Math.max(0, l), StandardCharsets.UTF_8));
            }
        }
        return out;
    }
}

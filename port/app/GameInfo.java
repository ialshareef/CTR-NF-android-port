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
 *    CUSA14876  Europe  accepted by OCTR as experimental: its own executable, so the patches written for the USA
 *                       addresses (render resolutions, motion blur, mods) are never applied to it here. */
final class GameInfo {
    static final String USA = "CUSA13795", EUROPE = "CUSA14876";
    /** SHA-256 of the USA 1.21 executable (merged update) this port is made on: a second, independent sign of the region. */
    static final String USA_121_SHA = "a12aefe380e8607e6c85f1c8bb72da184107d2c0d7b19a16e99f962d80b201de";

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
        return USA.equals(title) ? L.t("الأمريكية (USA)", "USA") : EUROPE.equals(title) ? L.t("الأوروبية (Europe)", "Europe") : L.t("غير معروفة", "Unknown");
    }

    static File gameDir(Context c) { return new File(c.getExternalFilesDir(null), "game"); }
    static File bootDir(Context c) { return new File(c.getExternalFilesDir(null), "boot"); }

    private GameInfo(Context c) {
        File g = gameDir(c), e = new File(g, "eboot.bin"), s = new File(g, "sce_sys/param.sfo");
        folder = g.isDirectory();
        eboot = e.isFile();
        ebootSize = eboot ? e.length() : 0;
        Map<String, Object> p = null;
        try { if (s.isFile()) p = readSfo(Files.readAllBytes(s.toPath())); } catch (Exception ignored) { }
        sfo = p != null;
        title = p == null ? "" : String.valueOf(p.getOrDefault("TITLE_ID", ""));
        version = p == null ? "" : String.valueOf(p.getOrDefault("APP_VER", ""));
        name = p == null ? "" : String.valueOf(p.getOrDefault("TITLE", ""));
        for (String f : new String[] {"boot-linked.bin", "import_names.txt", "content.bin"}) boot.put(f, new File(bootDir(c), f).isFile());
        choice = Mods.load(Launcher.appState(c)).getProperty("region", "auto");
        String chosen = choice.equals("usa") ? USA : choice.equals("eu") ? EUROPE : "";
        boolean known = USA.equals(title) || EUROPE.equals(title);
        if (known) {
            region = title;
            String sha = cachedSha(c);
            if (!chosen.isEmpty() && !chosen.equals(title)) source = "conflict";
            else source = USA.equals(title) && USA_121_SHA.equals(sha) ? "sfo+exe" : "sfo";
        } else if (!chosen.isEmpty()) { region = chosen; source = "manual"; }
        else { region = ""; source = ""; }
        problem = findProblem();
    }
    static GameInfo read(Context c) { return new GameInfo(c); }

    /** The executable's SHA-256 if it was already computed for its present size and time (never computed here: slow). */
    private static String cachedSha(Context c) {
        File e = new File(gameDir(c), "eboot.bin");
        java.util.Properties p = Mods.load(new File(Mods.settingsDir(c), "eboot.sha256"));
        return (e.length() + " " + e.lastModified()).equals(p.getProperty("key")) ? p.getProperty("sha256", "") : "";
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

    /** Why the game cannot start as it is, or null. */
    private String findProblem() {
        if (!folder) return L.t("مجلد اللعبة غير موجود (files/game)", "The game folder is missing (files/game)");
        if (!eboot) return L.t("لا يوجد game/eboot.bin", "game/eboot.bin is missing");
        if (!sfo) return L.t("لا يوجد game/sce_sys/param.sfo أو لا يُقرأ", "game/sce_sys/param.sfo is missing or unreadable");
        if (!USA.equals(title) && !EUROPE.equals(title) && region.isEmpty())
            return L.t("المنطقة غير مكتشفة (", "Region not detected (") + (title.isEmpty() ? "TITLE_ID ?" : title) + L.t("): اختر المنطقة يدويًا", "): choose the region manually");
        if (!"01.21".equals(version)) return L.t("الإصدار ", "Version ") + version + L.t(" — المطلوب 01.21 (دمج التحديث 1.21)", " — 01.21 is needed (merge update 1.21)");
        for (Map.Entry<String, Boolean> b : boot.entrySet()) if (!b.getValue()) return L.t("ملف الإقلاع ناقص: boot/", "Boot file missing: boot/") + b.getKey();
        return null;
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

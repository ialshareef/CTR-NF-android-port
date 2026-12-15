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

    final boolean folder, eboot, sfo;
    final String title, version, name, problem;
    final long ebootSize;
    final Map<String, Boolean> boot = new LinkedHashMap<>();

    static String regionName(String title) {
        return USA.equals(title) ? "USA" : EUROPE.equals(title) ? "Europe" : "Unknown";
    }
    static String regionArabic(String title) {
        return USA.equals(title) ? "الأمريكية (USA)" : EUROPE.equals(title) ? "الأوروبية (Europe)" : "غير معروفة";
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
        problem = findProblem();
    }
    static GameInfo read(Context c) { return new GameInfo(c); }

    boolean usa() { return USA.equals(title); }
    boolean bootReady() { return !boot.containsValue(false); }
    boolean ready() { return problem == null; }

    /** Why the game cannot start as it is, or null. */
    private String findProblem() {
        if (!folder) return "مجلد اللعبة غير موجود (files/game)";
        if (!eboot) return "لا يوجد game/eboot.bin";
        if (!sfo) return "لا يوجد game/sce_sys/param.sfo أو لا يُقرأ";
        if (!USA.equals(title) && !EUROPE.equals(title)) return "ليست CTR Nitro-Fueled المعروفة: " + title;
        if (!"01.21".equals(version)) return "الإصدار " + version + " — المطلوب 01.21 (دمج التحديث 1.21)";
        for (Map.Entry<String, Boolean> b : boot.entrySet()) if (!b.getValue()) return "ملف الإقلاع ناقص: boot/" + b.getKey();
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

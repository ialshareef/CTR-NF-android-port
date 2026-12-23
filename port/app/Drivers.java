package dev.ctrnf.testapp;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONObject;

/** GPU drivers the user adds (Mesa Turnip builds), beside the Turnip the APK carries. The GPU library loads the
 *  driver named by BB_VULKAN_DRIVER itself (gpu/shim/vk_driver_loader.cpp: a Vulkan ICD, or an adrenotools-style
 *  HAL pack exporting HMI), straight from the file: nothing of the system is replaced and no root is needed.
 *
 *  Added drivers are copied into the app's private folder (files/drivers/<id>/), the only kind of place an app may
 *  load code from that it did not install; the shared folder (Android/data/.../files/drivers) is only where the user
 *  may drop files to import. Before a driver is accepted it must be a 64-bit ARM shared library exporting a Vulkan
 *  driver entry point, and the phone must have a Qualcomm GPU (Turnip drives Adreno only). Whether it really works
 *  is known only when the game runs with it: Game.java marks it ok when frames arrive, and failed (with the reason
 *  from the log) when the game ends or stalls before its first frame, and then goes back to the bundled driver for
 *  the next start. The choice is in settings/driver.properties (active = bundled or an id). */
final class Drivers {
    static final String BUNDLED = "bundled";
    static final class Driver {
        String id, name, version, source, sha, status, error, gpu, entry, mesa;
        File lib;
        boolean ok() { return "ok".equals(status); }
        /** The status in the interface's language (the stored word stays as it is). */
        String state() { return ok() ? L.t("يعمل", "works") : "failed".equals(status) ? L.t("فشل", "failed") : L.t("لم يُجرَّب بعد", "Not tried yet"); }
    }

    static File dir(Context c) { File d = new File(c.getFilesDir(), "drivers"); d.mkdirs(); return d; }
    static File dropFolder(Context c) { File d = new File(Mods.root(c), "drivers"); d.mkdirs(); return d; }
    static File state(Context c) { return new File(Mods.settingsDir(c), "driver.properties"); }
    static File bundled(Context c) { return new File(c.getApplicationInfo().nativeLibraryDir, "libvulkan_freedreno.so"); }
    private static String bundledVersion;
    static synchronized String bundledVersion(Context c) { // read once: the file is 17 MB
        if (bundledVersion == null) { String v = mesaVersion(bundled(c)); bundledVersion = v == null ? "?" : v; }
        return bundledVersion;
    }

    static String active(Context c) {
        String a = Mods.load(state(c)).getProperty("active", BUNDLED);
        if (a.equals(BUNDLED)) return a;
        Driver d = get(c, a);
        return d == null ? BUNDLED : a;
    }
    static void setActive(Context c, String id) throws Exception {
        Properties p = Mods.load(state(c));
        p.setProperty("active", id);
        Mods.store(state(c), p);
    }

    static List<Driver> list(Context c) {
        List<Driver> out = new ArrayList<>();
        File[] ds = dir(c).listFiles();
        if (ds == null) return out;
        java.util.Arrays.sort(ds);
        for (File d : ds) { Driver x = get(c, d.getName()); if (x != null) out.add(x); }
        return out;
    }
    static Driver get(Context c, String id) {
        if (!id.matches("[a-z0-9_.-]+")) return null;
        File d = new File(dir(c), id), meta = new File(d, "driver.properties");
        if (!meta.isFile()) return null;
        Properties p = Mods.load(meta);
        Driver x = new Driver();
        x.id = id; x.name = p.getProperty("name", id); x.version = p.getProperty("version", "?");
        x.source = p.getProperty("source", ""); x.sha = p.getProperty("sha256", ""); x.status = p.getProperty("status", "untested");
        x.error = p.getProperty("error", ""); x.gpu = p.getProperty("gpu", ""); x.entry = p.getProperty("entry", "");
        x.mesa = p.getProperty("mesa", "");
        x.lib = new File(d, p.getProperty("library", "driver.so"));
        return x.lib.isFile() ? x : null;
    }
    static void mark(Context c, String id, String status, String error, String gpu) {
        File meta = new File(new File(dir(c), id), "driver.properties");
        if (!meta.isFile()) return;
        Properties p = Mods.load(meta);
        p.setProperty("status", status);
        if (error != null) p.setProperty("error", error); else p.remove("error");
        if (gpu != null) p.setProperty("gpu", gpu);
        try { Mods.store(meta, p); } catch (Exception ignored) { }
    }
    static void remove(Context c, String id) throws Exception {
        if (id.equals(active(c))) setActive(c, BUNDLED);
        File d = new File(dir(c), id);
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) f.delete();
        d.delete();
    }

    /** Why this phone cannot use Turnip at all, or null. */
    static String deviceProblem() {
        String maker = Build.SOC_MANUFACTURER == null ? "" : Build.SOC_MANUFACTURER;
        if (!maker.equalsIgnoreCase("QTI") && !maker.toLowerCase().contains("qualcomm"))
            return L.t("يعمل Turnip مع معالجات Qualcomm Adreno فقط، وصانع شريحة هذا الهاتف: ", "Turnip drives Qualcomm Adreno GPUs only; this phone's chip is by ")
                 + (maker.isEmpty() ? L.t("غير معروف", "an unknown maker") : maker);
        return null;
    }
    /** Why an added driver failed, in the interface's language. Game stores its own reasons as these English words, so
     *  they follow a later change of language; anything else is the graphics library's own line, shown as it is. */
    static final String NO_PICTURE = "no picture after 60 s", ENDED = "the game ended before its first picture, code ";
    static String reason(String s) {
        if (s.equals(NO_PICTURE)) return L.t("لا صورة بعد 60 ثانية", "no picture after 60 s");
        if (s.startsWith(ENDED)) return L.t("انتهت اللعبة قبل أول صورة، الرمز ", "the game ended before its first picture, code ") + s.substring(ENDED.length());
        return s;
    }
    static String device() { return Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL + ", Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"; }

    /** Adds a driver from a .so or a .zip (adrenotools pack: meta.json names the library). Returns the new driver;
     *  throws with a reason the user can read. */
    static Driver add(Context c, String sourceName, InputStream in) throws Exception {
        String device = deviceProblem();
        if (device != null) throw new Exception(device);
        byte[] data = readAll(in, 256 << 20);
        String name = sourceName, version = null, library = "libvulkan_custom.so";
        byte[] lib = data;
        if (data.length > 4 && data[0] == 'P' && data[1] == 'K') {
            JSONObject meta = null;
            List<String> sos = new ArrayList<>();
            java.util.Map<String, byte[]> files = new java.util.HashMap<>();
            try (ZipInputStream z = new ZipInputStream(new java.io.ByteArrayInputStream(data))) {
                for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                    if (e.isDirectory()) continue;
                    String n = e.getName().substring(e.getName().lastIndexOf('/') + 1);
                    if (n.equals("meta.json")) meta = new JSONObject(new String(readAll(z, 1 << 20), StandardCharsets.UTF_8));
                    else if (n.endsWith(".so")) { sos.add(n); files.put(n, readAll(z, 256 << 20)); }
                }
            }
            String wanted = meta != null ? meta.optString("libraryName", "") : "";
            if (wanted.isEmpty() && sos.size() == 1) wanted = sos.get(0);
            if (!files.containsKey(wanted)) throw new Exception(L.t("لا مكتبة تعريف في ملف zip", "the zip has no driver library") + (wanted.isEmpty() ? L.t(" (لا meta.json، وليس فيه ملف ‎.so واحد بالضبط)", " (no meta.json, and not exactly one .so file)") : ": " + wanted));
            lib = files.get(wanted);
            library = wanted;
            if (meta != null) {
                if (!meta.optString("name").isEmpty()) name = meta.optString("name");
                if (!meta.optString("driverVersion").isEmpty()) version = meta.optString("driverVersion");
                int minApi = meta.optInt("minApi", 0);
                if (minApi > Build.VERSION.SDK_INT) throw new Exception(L.t("يحتاج Android API ", "needs Android API ") + minApi + L.t("، وهذا الهاتف ", ", this phone has ") + Build.VERSION.SDK_INT);
            }
        } else if (sourceName.endsWith(".so")) {
            library = sourceName.substring(sourceName.lastIndexOf('/') + 1);
        }
        if (!library.matches("[A-Za-z0-9_.+-]+\\.so")) library = "libvulkan_custom.so";
        String entry = checkElf(lib);
        String mesa = mesaVersion(lib);
        if (version == null) version = mesa != null ? mesa : "unknown";
        String sha = hex(MessageDigest.getInstance("SHA-256").digest(lib));
        for (Driver d : list(c)) if (d.sha.equals(sha)) throw new Exception(L.t("مضاف من قبل باسم \"", "already added as \"") + d.name + "\"");
        String id = (name.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "") + "-" + sha.substring(0, 8));
        if (id.length() > 60) id = id.substring(id.length() - 60);
        File d = new File(dir(c), id);
        d.mkdirs();
        File out = new File(d, library);
        Files.write(out.toPath(), lib);
        out.setReadOnly();
        Properties p = new Properties();
        p.setProperty("name", name); p.setProperty("version", version); p.setProperty("source", sourceName);
        p.setProperty("sha256", sha); p.setProperty("library", library); p.setProperty("status", "untested");
        p.setProperty("entry", entry); p.setProperty("mesa", mesa == null ? "" : mesa);
        p.setProperty("added", new java.util.Date().toString());
        Mods.store(new File(d, "driver.properties"), p);
        return get(c, id);
    }

    static Driver add(Context c, Uri uri) throws Exception {
        String name = "driver";
        try (android.database.Cursor q = c.getContentResolver().query(uri, new String[] {android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst()) name = q.getString(0);
        }
        try (InputStream in = c.getContentResolver().openInputStream(uri)) { return add(c, name, in); }
    }

    /** Imports every .so and .zip in the drop folder; a line per file. */
    static List<String> importFolder(Context c) {
        List<String> out = new ArrayList<>();
        File[] fs = dropFolder(c).listFiles();
        if (fs == null || fs.length == 0) { out.add(L.t("لا يوجد ملف \u2066.zip\u2069 أو \u2066.so\u2069 في ", "no .zip or .so in ") + L.ltr(dropFolder(c).toString())); return out; }
        for (File f : fs) {
            if (!f.getName().endsWith(".zip") && !f.getName().endsWith(".so")) continue;
            try (InputStream in = new java.io.FileInputStream(f)) {
                Driver d = add(c, f.getName(), in);
                out.add(f.getName() + L.t(": أُضيف «", ": added \"") + d.name + L.t("» ", "\" ") + d.version);
            } catch (Exception e) { out.add(f.getName() + L.t(": لم يُضف، ", ": not added, ") + e.getMessage()); }
        }
        return out;
    }

    // ---- checks on the file ----
    private static final Set<String> ENTRIES = new HashSet<>(java.util.Arrays.asList("vk_icdGetInstanceProcAddr", "vkGetInstanceProcAddr", "HMI"));

    /** A 64-bit little-endian ARM shared library that exports one of the entry points the GPU library looks for
     *  (in its order); returns that entry point. */
    static String checkElf(byte[] f) throws Exception {
        if (f.length < 64 || f[0] != 0x7f || f[1] != 'E' || f[2] != 'L' || f[3] != 'F') throw new Exception(L.t("ليس مكتبة (لا ترويسة ELF)", "not a library (no ELF header)"));
        ByteBuffer b = ByteBuffer.wrap(f).order(ByteOrder.LITTLE_ENDIAN);
        if (f[4] != 2 || f[5] != 1) throw new Exception(L.t("ليست مكتبة 64-بت little-endian", "not a 64-bit little-endian library"));
        if (b.getShort(16) != 3) throw new Exception(L.t("ليست مكتبة مشتركة", "not a shared library"));
        if ((b.getShort(18) & 0xffff) != 183) throw new Exception(L.t("ليست لمعالج ARM 64-بت (machine ", "not for 64-bit ARM (machine ") + (b.getShort(18) & 0xffff) + ")");
        long shoff = b.getLong(0x28);
        int shentsize = b.getShort(0x3a) & 0xffff, shnum = b.getShort(0x3c) & 0xffff;
        if (shoff <= 0 || shnum == 0 || shoff + (long) shentsize * shnum > f.length) throw new Exception(L.t("تعذرت قراءة جدول رموزها (لا ترويسات أقسام)", "its symbol table cannot be read (no section headers)"));
        Set<String> found = new HashSet<>();
        for (int i = 0; i < shnum; ++i) {
            int sh = (int) (shoff + (long) i * shentsize);
            if (b.getInt(sh + 4) != 11) continue; // SHT_DYNSYM
            long off = b.getLong(sh + 0x18), size = b.getLong(sh + 0x20);
            int link = b.getInt(sh + 0x28);
            int str = (int) (shoff + (long) link * shentsize);
            long stroff = b.getLong(str + 0x18), strsize = b.getLong(str + 0x20);
            if (off + size > f.length || stroff + strsize > f.length) throw new Exception(L.t("جدول الرموز تالف", "damaged symbol table"));
            for (long s = off; s + 24 <= off + size; s += 24) {
                int nameOff = b.getInt((int) s), shndx = b.getShort((int) s + 6) & 0xffff;
                if (shndx == 0 || nameOff <= 0 || nameOff >= strsize) continue; // undefined: imported, not exported
                int start = (int) (stroff + nameOff), end = start;
                while (end < stroff + strsize && f[end] != 0) ++end;
                String n = new String(f, start, end - start, StandardCharsets.US_ASCII);
                if (ENTRIES.contains(n)) found.add(n);
            }
        }
        for (String e : new String[] {"vk_icdGetInstanceProcAddr", "vkGetInstanceProcAddr", "HMI"}) if (found.contains(e)) return e;
        throw new Exception(L.t("ليس تعريف Vulkan: لا يصدّر vk_icdGetInstanceProcAddr ولا vkGetInstanceProcAddr ولا HMI", "not a Vulkan driver: exports none of vk_icdGetInstanceProcAddr, vkGetInstanceProcAddr, HMI"));
    }

    private static final Pattern MESA = Pattern.compile("Mesa (\\d+\\.\\d+(?:\\.\\d+)?(?:-devel)?)");
    static String mesaVersion(byte[] f) {
        Matcher m = MESA.matcher(new String(f, StandardCharsets.ISO_8859_1));
        return m.find() ? m.group(1) : null;
    }
    static String mesaVersion(File f) {
        try { return f.isFile() ? mesaVersion(Files.readAllBytes(f.toPath())) : null; } catch (Exception e) { return null; }
    }

    /** Whether Mesa version a ("25.2.0", "26.4.0-devel") is older than b; false when either is unknown. */
    static boolean older(String a, String b) {
        int[] x = numbers(a), y = numbers(b);
        if (x == null || y == null) return false;
        for (int i = 0; i < 3; ++i) if (x[i] != y[i]) return x[i] < y[i];
        return false;
    }
    private static int[] numbers(String v) {
        Matcher m = Pattern.compile("(\\d{1,6})\\.(\\d{1,6})(?:\\.(\\d{1,6}))?(?:-devel)?").matcher(v == null ? "" : v);
        return m.matches() ? new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), m.group(3) == null ? 0 : Integer.parseInt(m.group(3))} : null;
    }

    private static byte[] readAll(InputStream in, int limit) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) > 0; ) {
            out.write(buf, 0, n);
            if (out.size() > limit) throw new Exception(L.t("كبير جدًا", "too large"));
        }
        return out.toByteArray();
    }
    private static String hex(byte[] h) { StringBuilder s = new StringBuilder(); for (byte x : h) s.append(String.format("%02x", x)); return s.toString(); }
}

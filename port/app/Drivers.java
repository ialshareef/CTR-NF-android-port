package dev.ctrnf.testapp;

import android.content.Context;
import android.net.Uri;
import android.os.Build;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The GPU drivers of the app: the Turnip the APK carries, the phone's own, and those the player adds. This is the Android side; the
 *  rules are in plain classes: DriverStore (checking and installing a package), DriverChoice (which one is used, and falling back),
 *  DriverMatch (which GPU a driver fits), DriverSources (GitHub), DriverCache (shader caches), DriverRuns (comparing).
 *
 *  The GPU library loads the driver named by BB_VULKAN_DRIVER itself (gpu/shim/vk_driver_loader.cpp: a Vulkan ICD, or an adrenotools-style
 *  HAL pack exporting HMI), straight from the file, and with an empty name the phone's own: nothing of the system is replaced
 *  and no root is needed. Added drivers live in the app's private folder (files/drivers/ID/), the only kind of place an app may
 *  load code from that it did not install; the shared folder (Android/data/.../files/drivers) is only where the player may drop files
 *  to import. Whether a driver really works is known only when the game runs with it (Game.java). */
final class Drivers {
    static final String BUNDLED = DriverChoice.BUNDLED, SYSTEM = DriverChoice.SYSTEM;
    static final class Driver {
        String id, name, version, source, sha, status, error, gpu, entry, mesa, author, description, page, notes, date, packageSha;
        File lib;
        DriverMatch.Facts facts;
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

    static DriverChoice choice(Context c) { return new DriverChoice(state(c), dir(c)); }
    static String active(Context c) { return choice(c).active(bundledFits(c)); }
    static void setActive(Context c, String id) throws Exception { choice(c).set(id); }

    static List<Driver> list(Context c) {
        List<Driver> out = new ArrayList<>();
        for (String id : DriverStore.ids(dir(c))) { Driver x = get(c, id); if (x != null) out.add(x); }
        return out;
    }
    static Driver get(Context c, String id) {
        File lib = DriverStore.library(dir(c), id);
        if (lib == null) return null;
        Properties p = Mods.load(new File(lib.getParentFile(), DriverStore.META));
        Driver x = new Driver();
        x.id = id; x.name = p.getProperty("name", id); x.version = p.getProperty("version", "?");
        x.source = p.getProperty("source", ""); x.sha = p.getProperty("sha256", ""); x.status = p.getProperty("status", "untested");
        x.error = p.getProperty("error", ""); x.gpu = p.getProperty("gpu", ""); x.entry = p.getProperty("entry", "");
        x.mesa = p.getProperty("mesa", ""); x.author = p.getProperty("author", ""); x.description = p.getProperty("description", "");
        x.page = p.getProperty("page", ""); x.notes = p.getProperty("notes", ""); x.date = p.getProperty("released", ""); x.packageSha = p.getProperty("package_sha256", "");
        x.facts = DriverStore.facts(p);
        x.lib = lib;
        return x;
    }
    static void remove(Context c, String id) throws Exception {
        choice(c).remove(id);
        sweep(c);
    }
    /** The shader caches of removed drivers. Not on the main thread, and not while the game runs. */
    static void sweep(Context c) { DriverCache.sweep(new File(c.getFilesDir(), "user"), choice(c).all()); }

    /** The active driver in words: name, and what is known about it. */
    static String title(Context c, String id) {
        if (id.equals(BUNDLED)) return L.t("Turnip المدمج (Mesa ", "Bundled Turnip (Mesa ") + bundledVersion(c) + ")";
        if (id.equals(SYSTEM)) return L.t("تعريف الهاتف الأصلي", "The phone's own driver");
        Driver d = get(c, id);
        return d == null ? id : d.name + " " + d.version;
    }
    /** Whether the active driver gives no reason for a look: the bundled one unless it failed, another once it has worked. */
    static boolean fine(Context c, String id) { String s = choice(c).status(id); return id.equals(BUNDLED) ? !s.equals("failed") : s.equals("ok"); }
    /** Its state in words; "" for the bundled driver that never failed. */
    static String state(Context c, String id) {
        Properties p = choice(c).facts(id);
        Driver d = new Driver();
        d.status = p.getProperty("status", "untested");
        if (d.status.equals("failed")) return d.state() + ": " + reason(p.getProperty("error", ""));
        return id.equals(BUNDLED) ? "" : d.state();
    }
    /** ... without the interface's language, for logs and reports. */
    static String plain(Context c, String id) {
        if (id.equals(BUNDLED)) return "bundled Turnip " + bundledVersion(c);
        if (id.equals(SYSTEM)) return "the phone's own";
        Driver d = get(c, id);
        return d == null ? id : "added \"" + d.name + "\" " + d.version + " (" + d.status + ")";
    }

    // ---- what fits this phone ----
    private static List<DriverMatch.Source> sources;
    private static java.util.Map<String, DriverMatch.Facts> catalog;
    private static java.util.Map<String, DriverMatch.Level> tested;
    private static List<DriverMatch.Pick> picks;
    private static synchronized void lists(Context c) throws Exception {
        if (tested != null) return;
        try (InputStream a = c.getAssets().open("drivers/sources.txt"); InputStream b = c.getAssets().open("drivers/catalog.txt"); InputStream t = c.getAssets().open("drivers/tested.txt");
             InputStream r = c.getAssets().open("drivers/recommended.txt")) {
            picks = DriverMatch.picks(r); sources = DriverMatch.sources(a); catalog = DriverMatch.catalog(b); tested = DriverMatch.tested(t);
        }
    }
    static List<DriverMatch.Source> sources(Context c) throws Exception { lists(c); return sources; }

    /** What was found out about this phone, or null while nobody asked (learn). */
    static final class Phone {
        DriverMatch.Gpu gpu = new DriverMatch.Gpu();
        DriverMatch.Facts bundled; // null: no bundled driver
        String bundledProblem;     // the bundled driver was asked on this phone and cannot be used
    }
    private static volatile Phone phone;
    private static File known(Context c) { return new File(dir(c), "phone.properties"); }
    /** The same phone, system version and app as when it was asked. */
    private static String now(Context c) {
        File b = bundled(c);
        return Build.FINGERPRINT + " " + b.length() + " " + Updater.installedCode(c);
    }
    static Phone phone(Context c) {
        if (phone != null) return phone;
        Properties p = Mods.load(known(c));
        if (!now(c).equals(p.getProperty("asked"))) return null;
        Phone x = new Phone();
        GpuProbe.Result g = GpuProbe.kept(p, "phone."), b = GpuProbe.kept(p, "bundled.");
        x.gpu = g.gpu();
        if (!x.gpu.known() && b.ok()) x.gpu = b.gpu();
        x.bundled = DriverStore.facts(p);
        x.bundledProblem = x.bundled == null ? L.t("التطبيق بلا تعريف مدمج", "The app has no bundled driver") : b.problem();
        return phone = x;
    }
    /** Asks the phone's driver and the bundled one about the GPU, each in a program of its own, once per system and app version. Takes
     *  about a second: not on the main thread. */
    static synchronized Phone learn(Context c) {
        Phone x = phone(c);
        if (x != null) return x;
        Properties p = new Properties();
        GpuProbe.Result own = GpuProbe.run(c, null);
        GpuProbe.keep(p, "phone.", own);
        File b = bundled(c);
        if (b.isFile()) {
            GpuProbe.keep(p, "bundled.", GpuProbe.run(c, b));
            try { DriverStore.facts(p, DriverMatch.read(Files.readAllBytes(b.toPath()))); } catch (Exception | OutOfMemoryError ignored) { }
        }
        if (own.ran) p.setProperty("asked", now(c)); // the program could not be started at all: ask again next time
        try { Mods.store(known(c), p); } catch (Exception ignored) { }
        for (Driver d : list(c)) if (d.facts == null) try { // added by an earlier version of the app
            File meta = new File(d.lib.getParentFile(), DriverStore.META);
            Properties q = Mods.load(meta);
            DriverStore.facts(q, DriverMatch.read(Files.readAllBytes(d.lib.toPath())));
            Mods.store(meta, q);
        } catch (Exception | OutOfMemoryError ignored) { }
        return phone(c);
    }
    /** Whether the bundled driver can drive this GPU; true while it is not known. */
    static boolean bundledFits(Context c) {
        Phone x = phone(c);
        return x == null || judge(c, BUNDLED, null, null).level != DriverMatch.Level.UNSUPPORTED;
    }

    /** id: bundled, system, or anything else for a driver file with these facts and SHA-256 (null: not known yet). */
    static DriverMatch.Verdict judge(Context c, String id, DriverMatch.Facts f, String sha) {
        try { lists(c); } catch (Exception e) { return new DriverMatch.Verdict(DriverMatch.Level.EXPERIMENTAL, String.valueOf(e.getMessage())); }
        Phone x = phone(c);
        DriverMatch.Gpu g = x == null ? new DriverMatch.Gpu() : x.gpu;
        if (id.equals(SYSTEM)) return DriverMatch.judge(g, null, DriverMatch.SYSTEM, Build.VERSION.SDK_INT, tested);
        if (id.equals(BUNDLED)) {
            if (x != null && x.bundledProblem != null) return new DriverMatch.Verdict(DriverMatch.Level.UNSUPPORTED, x.bundledProblem);
            return DriverMatch.judge(g, x == null ? null : x.bundled, "bundled " + bundledVersion(c), Build.VERSION.SDK_INT, tested);
        }
        return DriverMatch.judge(g, f, sha == null ? "" : sha, Build.VERSION.SDK_INT, tested);
    }
    static DriverMatch.Verdict judge(Context c, Driver d) { // a measured one is known by its library or by the package it came in
        DriverMatch.Verdict v = judge(c, d.id, d.facts, d.packageSha);
        return v.level == DriverMatch.Level.SLOWER ? v : judge(c, d.id, d.facts, d.sha);
    }
    static DriverMatch.Verdict judge(Context c, String id) {
        Driver d = id.equals(BUNDLED) || id.equals(SYSTEM) ? null : get(c, id);
        return d == null ? judge(c, id, null, null) : judge(c, d);
    }
    /** Whether another driver is in use although the bundled one was tried in races on this very GPU and has not failed here. */
    static boolean betterBundled(Context c) {
        return !active(c).equals(BUNDLED) && phone(c) != null && fine(c, BUNDLED) && judge(c, BUNDLED, null, null).level == DriverMatch.Level.RECOMMENDED;
    }
    static DriverMatch.Verdict judge(Context c, DriverSources.Offer o) {
        DriverMatch.Facts f = facts(c, o);
        return judge(c, "", f, o.sha);
    }
    /** The package to download that is suggested for this phone's GPU, or null: not an Adreno, not known, it does not fit, or it was measured slower than the bundled one. */
    static DriverSources.Offer pick(Context c) {
        try { lists(c); } catch (Exception e) { return null; }
        Phone x = phone(c);
        DriverMatch.Pick p = x == null || !x.gpu.qualcomm() ? null : DriverMatch.pick(picks, x.gpu.adreno());
        DriverSources.Offer o = p == null ? null : DriverSources.of(p, sources);
        return o == null || judge(c, o).level.compareTo(DriverMatch.Level.SLOWER) >= 0 ? null : o;
    }
    /** What the catalogue holds about a package, or null. */
    static DriverMatch.Facts facts(Context c, DriverSources.Offer o) { try { lists(c); } catch (Exception e) { return null; } return catalog.get(o.sha); }

    /** Why this phone cannot use Turnip at all, or null. */
    static String deviceProblem(Context c) {
        Phone x = phone(c);
        if (x != null && x.gpu.known()) return x.gpu.qualcomm() ? null : L.t("لمعالجات Adreno فقط، ومعالج هاتفك ", "For Adreno GPUs only; your phone has ") + x.gpu.name;
        if (Build.VERSION.SDK_INT < 31) return null; // Android 11 does not name the chip's maker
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
        if (s.equals(DriverChoice.INTERRUPTED)) return L.t("توقفت آخر تجربة قبل أول صورة", "the last try stopped before its first picture");
        if (s.equals(DriverChoice.LOST)) return L.t("توقف معالج الرسوم مرتين متتاليتين أثناء اللعب", "the GPU stopped twice in a row while playing");
        if (s.startsWith(ENDED)) return L.t("انتهت اللعبة قبل أول صورة، الرمز ", "the game ended before its first picture, code ") + s.substring(ENDED.length());
        return s;
    }
    /** What the player reads after a driver was left. */
    static String fallen(Context c, DriverChoice.Fall f) {
        return L.t("التعريف \"", "Driver \"") + title(c, f.from) + L.t("\" لم يعمل (", "\" did not work (") + reason(f.why) + ")."
            + (f.to == null ? "" : " " + L.t("التشغيل التالي يستعمل: ", "The next start uses: ") + title(c, f.to) + ".");
    }
    static String device() { return (Build.VERSION.SDK_INT >= 31 ? Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL : Build.HARDWARE) + ", Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")"; }

    /** Installs a driver from a .so or a .zip (adrenotools pack: meta.json names the library) after every check there is: the archive, the
     *  library, its list of GPUs, and the driver itself, asked on this phone in a program of its own. It is not chosen by this.
     *  Throws with a reason the player can read; then nothing was installed. Not on the main thread. */
    static Driver add(Context c, String sourceName, byte[] data, Properties more) throws Exception {
        String device = deviceProblem(c);
        if (device != null) throw new Exception(device);
        learn(c);
        DriverStore.Package p = DriverStore.open(sourceName, data);
        DriverMatch.Verdict v = judge(c, "", p.facts, p.sha);
        if (v.level == DriverMatch.Level.UNSUPPORTED) throw new Exception(v.why);
        more.setProperty("source", sourceName);
        return get(c, DriverStore.install(dir(c), p, more, lib -> GpuProbe.run(c, lib).problem()));
    }
    static Driver add(Context c, String sourceName, InputStream in) throws Exception { return add(c, sourceName, DriverStore.read(in, DriverStore.MAX_PACKAGE), new Properties()); }
    /** Downloads one package from its repository, checks it and installs it. */
    static Driver add(Context c, DriverSources.Offer o, DriverSources.Progress p, java.util.concurrent.atomic.AtomicBoolean cancel) throws Exception {
        DriverMatch.Verdict v = judge(c, o);
        if (v.level == DriverMatch.Level.UNSUPPORTED) throw new Exception(v.why);
        if (!Updater.online(c)) throw new Exception(L.t("لا اتصال بالإنترنت.", "No internet connection."));
        byte[] data = DriverSources.download(o, DriverSources.GITHUB, p, cancel);
        Properties more = new Properties();
        more.setProperty("page", o.page()); more.setProperty("notes", o.notes); more.setProperty("released", o.date); more.setProperty("package_sha256", o.sha); more.setProperty("repository", o.source.repo);
        return add(c, o.file, data, more);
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
}

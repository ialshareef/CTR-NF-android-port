package dev.ctrnf.testapp;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Which GPU drivers fit which GPU. Plain Java over facts (tests/launcher/DriverMatchTest.java); no guess from a name or a date.
 *
 *  The facts come from the driver file: Mesa's Turnip carries the table of every GPU it drives ("FD750", "Adreno (TM) 830")
 *  and refuses the others, so a GPU missing there is a certain no. A GPU found there means only that the driver knows it; whether
 *  this game runs is known where it was run (drivers/tested.txt). Before a download the facts come from drivers/catalog.txt, which
 *  tools/drivers/scan.py read out of the same files, by SHA-256; a package that is not there has none, and is examined after the
 *  download. See analysis/GPU_DRIVER_MANAGER_AUDIT.md. */
final class DriverMatch {
    private DriverMatch() { }

    /** The phone's GPU as its own Vulkan driver names it (GpuProbe). */
    static final class Gpu {
        String name = "", api = "", driver = "", version = "";
        int vendor;
        long id;
        int adreno() { return GpuAdvice.adreno(name); }
        boolean known() { return !name.isEmpty(); }
        boolean qualcomm() { return vendor == QUALCOMM || name.contains("Adreno"); }
        String maker() {
            if (qualcomm()) return "Qualcomm";
            switch (vendor) {
                case 0x13b5: return "Arm";
                case 0x144d: return "Samsung";
                case 0x1010: return "Imagination";
                case 0x10de: return "NVIDIA";
                case 0x8086: return "Intel";
                case 0x1002: return "AMD";
                default: return name.startsWith("Mali") || name.startsWith("Immortalis") ? "Arm" : name.startsWith("Xclipse") ? "Samsung" : name.startsWith("PowerVR") ? "Imagination"
                    : vendor == 0 ? "" : String.format("0x%04x", vendor);
            }
        }
    }
    static final int QUALCOMM = 0x5143;

    /** What a driver file says about itself. gpus empty: it names none (then nothing is claimed). */
    static final class Facts {
        String kind = OTHER, mesa = "", sha = "";
        int minApi;
        final Set<Integer> gpus = new TreeSet<>();
        final List<String> needs = new ArrayList<>(); // libraries that are neither public nor in the package
        /** A Mesa release (26.3.2), not a state between releases (27.0.0-devel). A builder may still have changed it. */
        boolean release() { return mesa.matches("\\d+\\.\\d+\\.\\d+"); }
    }
    static final String TURNIP = "turnip", QUALCOMM_OWN = "qualcomm", OTHER = "other";

    /** What the game's program can load beside the driver: the libraries every Android has in /system/lib64 and that the bundled
     *  driver or the packages in use need, and the app's own C++ library. */
    static final Set<String> PUBLIC = new HashSet<>(Arrays.asList("libc.so", "libm.so", "libdl.so", "liblog.so", "libz.so", "libnativewindow.so", "libandroid.so",
        "libhardware.so", "libsync.so", "libcutils.so", "libc++_shared.so"));

    private static final Pattern GPU = Pattern.compile("(?:FD|Adreno \\(TM\\) |Adreno ?)([678]\\d\\d)(?:v\\d)?\0"),
        MESA = Pattern.compile("Mesa (\\d+\\.\\d+(?:\\.\\d+)?(?:-(?:devel|rc\\d+))?)");
    static Facts read(byte[] lib) throws IOException {
        Facts f = new Facts();
        String s = new String(lib, StandardCharsets.ISO_8859_1);
        for (Matcher m = GPU.matcher(s); m.find(); ) f.gpus.add(Integer.parseInt(m.group(1)));
        Matcher m = MESA.matcher(s);
        if (m.find()) f.mesa = m.group(1);
        for (String n : needed(lib)) if (!PUBLIC.contains(n)) f.needs.add(n);
        f.kind = s.contains("turnip") && !f.gpus.isEmpty() ? TURNIP : f.gpus.isEmpty() && (s.contains("Qualcomm") || s.contains("libgsl") || s.contains("notgsl")) ? QUALCOMM_OWN : OTHER;
        return f;
    }

    /** The libraries a 64-bit little-endian ELF library asks for (DT_NEEDED), read from its section table. */
    static List<String> needed(byte[] f) throws IOException {
        List<String> out = new ArrayList<>();
        try {
            ByteBuffer b = ByteBuffer.wrap(f).order(ByteOrder.LITTLE_ENDIAN);
            int shoff = Math.toIntExact(b.getLong(0x28)), size = b.getShort(0x3a) & 0xffff, n = b.getShort(0x3c) & 0xffff;
            for (int i = 0; i < n; ++i) {
                int sh = shoff + i * size;
                if (b.getInt(sh + 4) != 6) continue; // SHT_DYNAMIC
                int at = Math.toIntExact(b.getLong(sh + 0x18)), end = Math.addExact(at, Math.toIntExact(b.getLong(sh + 0x20)));
                int strings = Math.toIntExact(b.getLong(shoff + b.getInt(sh + 0x28) * size + 0x18));
                for (; at + 16 <= end; at += 16) {
                    long tag = b.getLong(at);
                    if (tag == 0) break;
                    if (tag != 1) continue;
                    int from = Math.addExact(strings, Math.toIntExact(b.getLong(at + 8))), to = from;
                    while (f[to] != 0) ++to;
                    out.add(new String(f, from, to - from, StandardCharsets.US_ASCII));
                }
            }
        } catch (ArithmeticException | IndexOutOfBoundsException e) { throw new IOException(L.t("جدول الرموز تالف", "damaged symbol table")); }
        return out;
    }

    // ---- the lists in the app (assets/drivers) ----
    /** A repository that may be asked for drivers (drivers/sources.txt), and which of its files are for this use. */
    static final class Source {
        String id, repo, author;
        Pattern take, leave;
        boolean takes(String file) { return take.matcher(file).matches() && !leave.matcher(file).matches(); }
        String page() { return "https://github.com/" + repo + "/releases"; }
    }
    private static List<String[]> rows(InputStream in, int fields) throws IOException {
        List<String[]> out = new ArrayList<>();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        for (String l; (l = r.readLine()) != null; ) {
            if (l.trim().isEmpty() || l.startsWith("#")) continue;
            String[] f = l.split("\t", -1);
            if (f.length != fields) throw new IOException("row: " + l);
            for (int i = 0; i < f.length; ++i) f[i] = f[i].trim();
            out.add(f);
        }
        return out;
    }
    static List<Source> sources(InputStream in) throws IOException {
        List<Source> out = new ArrayList<>();
        for (String[] f : rows(in, 5)) {
            Source s = new Source();
            s.id = f[0]; s.repo = f[1]; s.author = f[2]; s.take = Pattern.compile(f[3]); s.leave = Pattern.compile(f[4]);
            if (!s.id.matches("[a-z0-9]+") || !s.repo.matches("[A-Za-z0-9_-]+/[A-Za-z0-9_.-]+")) throw new IOException("source " + f[0]);
            out.add(s);
        }
        return out;
    }
    /** Facts by the SHA-256 of the package. */
    static Map<String, Facts> catalog(InputStream in) throws IOException {
        Map<String, Facts> out = new LinkedHashMap<>();
        for (String[] f : rows(in, 9)) { // package sha, repository, tag, file, kind, mesa, min API, GPUs, needs
            Facts x = new Facts();
            x.kind = f[4]; x.mesa = f[5]; x.minApi = Integer.parseInt(f[6]);
            if (!f[7].isEmpty()) for (String g : f[7].split(",")) x.gpus.add(Integer.parseInt(g));
            if (!f[8].isEmpty()) x.needs.addAll(Arrays.asList(f[8].split(",")));
            if (!f[0].matches("[0-9a-f]{64}")) throw new IOException("sha " + f[0]);
            out.put(f[0], x);
        }
        return out;
    }
    /** Where the game was really run: driver ("bundled 26.3.2", "system", or the SHA-256 of a library or its package), GPU, and what came of it. */
    static Map<String, Level> tested(InputStream in) throws IOException {
        Map<String, Level> out = new LinkedHashMap<>();
        for (String[] f : rows(in, 4)) {
            Level l = f[2].equals("works") ? Level.RECOMMENDED : f[2].equals("slow") ? Level.SLOWER : f[2].equals("fails") ? Level.UNSUPPORTED : null;
            if (l == null) throw new IOException("row " + f[0]);
            out.put(f[0] + "/" + Integer.parseInt(f[1]), l);
        }
        return out;
    }

    /** A package to download that is suggested for the GPUs from..to (drivers/recommended.txt says by whom). */
    static final class Pick {
        int from, to;
        long size;
        String source, tag, file, sha, date;
    }
    static List<Pick> picks(InputStream in) throws IOException {
        List<Pick> out = new ArrayList<>();
        for (String[] f : rows(in, 8)) {
            Pick p = new Pick();
            p.from = Integer.parseInt(f[0]); p.to = Integer.parseInt(f[1]); p.source = f[2]; p.tag = f[3]; p.file = f[4]; p.sha = f[5]; p.size = Long.parseLong(f[6]); p.date = f[7];
            if (p.from > p.to || !p.sha.matches("[0-9a-f]{64}") || !(p.tag + p.file).matches("[A-Za-z0-9_.-]+")) throw new IOException("row " + p.file);
            out.add(p);
        }
        return out;
    }
    /** The one for this GPU, or null (0: no Adreno, or not known). */
    static Pick pick(List<Pick> all, int adreno) {
        for (Pick p : all) if (adreno >= p.from && adreno <= p.to) return p;
        return null;
    }

    // ---- the verdict ----
    enum Level { RECOMMENDED, COMPATIBLE, EXPERIMENTAL, SLOWER, UNSUPPORTED }
    static final class Verdict {
        final Level level;
        final String why;
        Verdict(Level level, String why) { this.level = level; this.why = why; }
        String label() {
            switch (level) {
                case RECOMMENDED: return L.t("موصى به", "Recommended");
                case COMPATIBLE: return L.t("متوافق، ولم يُختبر", "Compatible, not tested");
                case EXPERIMENTAL: return L.t("تجريبي", "Experimental");
                case SLOWER: return L.t("أبطأ", "Slower");
                default: return L.t("غير مدعوم", "Not supported");
            }
        }
    }

    /** key: as in tested(); f null: nothing is known about the file yet. The first thing that speaks against it decides. */
    static Verdict judge(Gpu g, Facts f, String key, int androidApi, Map<String, Level> tested) {
        int adreno = g.adreno();
        Level seen = adreno == 0 ? null : tested.get(key + "/" + adreno);
        if (key.equals(SYSTEM)) {
            if (seen != null) return seen(seen, adreno);
            return new Verdict(Level.EXPERIMENTAL, L.t("تعريف هاتفك نفسه، ولم تُجرَّب اللعبة معه على هذا المعالج", "Your phone's own driver; the game was not tried with it on this GPU"));
        }
        if (f != null && (f.kind.equals(QUALCOMM_OWN) || !f.needs.isEmpty()))
            return new Verdict(Level.UNSUPPORTED, L.t("يحتاج ملفات من هاتف آخر لا تستطيع اللعبة تحميلها", "It needs files of another phone that the game cannot load"));
        if (f != null && f.minApi > androidApi) return new Verdict(Level.UNSUPPORTED, L.t("يحتاج Android API ", "needs Android API ") + f.minApi + L.t("، وهذا الهاتف ", ", this phone has ") + androidApi);
        if (!g.known()) return new Verdict(Level.EXPERIMENTAL, L.t("لم يُعرف معالج الرسوم في هاتفك", "Your phone's GPU could not be identified"));
        if (!g.qualcomm()) return new Verdict(Level.UNSUPPORTED, L.t("لمعالجات Adreno فقط، ومعالج هاتفك ", "For Adreno GPUs only; your phone has ") + g.name);
        if (seen != null) return seen(seen, adreno);
        if (f == null) return new Verdict(Level.EXPERIMENTAL, L.t("لم نفحص هذا الملف. يُفحص بعد التنزيل وقبل التثبيت", "We have not examined this file. It is examined after the download, before it is installed"));
        if (f.gpus.isEmpty() || adreno == 0) return new Verdict(Level.EXPERIMENTAL, L.t("لا يذكر المعالجات التي يدعمها", "It does not say which GPUs it supports"));
        if (!f.gpus.contains(adreno)) return new Verdict(Level.UNSUPPORTED, L.t("ليس في قائمة معالجاته Adreno ", "Its list of GPUs has no Adreno ") + adreno);
        String lists = L.t("يذكر معالجك Adreno ", "It lists your Adreno ") + adreno + L.t("، ولم تُجرَّب اللعبة معه", "; the game was not tried with it");
        return f.release() ? new Verdict(Level.COMPATIBLE, lists) : new Verdict(Level.EXPERIMENTAL, lists + L.t("، وهو من نسخة Mesa غير نهائية", ", and it is from an unfinished Mesa version"));
    }
    static final String SYSTEM = "system";
    private static Verdict seen(Level l, int adreno) {
        return new Verdict(l, (l == Level.RECOMMENDED ? L.t("اختُبر في سباقات على Adreno ", "Tested in races on Adreno ")
            : l == Level.SLOWER ? L.t("أبطأ من التعريف المدمج في الأماكن المزدحمة، قيس على Adreno ", "Slower than the bundled driver in crowded places, measured on Adreno ")
            : L.t("توقفت اللعبة معه في كل اختباراتنا على Adreno ", "The game stopped with it in all our tests on Adreno ")) + adreno);
    }

    /** The driver to begin with: what the app carries wherever it knows the GPU; else the best-placed package for it, else (-1) the
     *  phone's own. Among equals the order of the list decides (the registry's), never the date or the version number.
     *  Returns BUNDLED_FITS, OWN_DRIVER or an index into `others`. */
    static final int BUNDLED_FITS = -2, OWN_DRIVER = -1;
    static int recommend(Verdict bundled, List<Verdict> others) {
        if (bundled.level.compareTo(Level.COMPATIBLE) <= 0) return BUNDLED_FITS;
        int best = -1;
        for (int i = 0; i < others.size(); ++i) {
            Level l = others.get(i).level;
            if (l == Level.UNSUPPORTED || best >= 0 && l.compareTo(others.get(best).level) >= 0) continue;
            best = i;
        }
        return best >= 0 ? best : bundled.level != Level.UNSUPPORTED ? BUNDLED_FITS : OWN_DRIVER;
    }

    /** "25.3.0" from a name such as Turnip_v25.3.0_R11.zip or 27.0.0-T31v2-1.4.368; "" when there is none. */
    static String versionIn(String s) {
        Matcher m = Pattern.compile("(?<![\\d.])(2\\d\\.\\d{1,2}\\.\\d{1,2})(?![\\d.])").matcher(s);
        return m.find() ? m.group(1) : "";
    }
}

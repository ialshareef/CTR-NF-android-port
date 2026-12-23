package dev.ctrnf.testapp;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

/** Asks a Vulkan driver about the GPU through a small program of its own (probe/gpuprobe.c, libgpuprobe.so): the phone's driver, to
 *  know the GPU; and a driver to be installed, to see that it opens, knows this GPU and has what the renderer cannot start without.
 *  No picture and no work for the GPU, so "it answered" is not yet "the game runs". A driver that crashes ends only that program. */
final class GpuProbe {
    private GpuProbe() { }
    static long limitMs = 10_000;

    static final class Result {
        final Map<String, String> v = new HashMap<>();
        /** The probe program itself ran; false: nothing is known about the driver. */
        boolean ran;
        String get(String k) { String s = v.get(k); return s == null ? "" : s; }
        boolean ok() { return ran && get("ok").equals("1") && get("error").isEmpty(); }
        DriverMatch.Gpu gpu() {
            DriverMatch.Gpu g = new DriverMatch.Gpu();
            g.name = get("device"); g.api = get("api"); g.version = get("version");
            g.driver = get("driver").isEmpty() ? "" : get("driver") + (get("info").isEmpty() ? "" : " (" + get("info") + ")");
            try { g.vendor = Integer.decode(get("vendor")); } catch (NumberFormatException ignored) { }
            try { g.id = Long.decode(get("id")); } catch (NumberFormatException ignored) { }
            return g;
        }
        /** Why the game cannot start with this driver, or null (also when the probe could not run). */
        String problem() {
            if (!ran) return null;
            String e = get("error");
            if (e.startsWith("devices") || e.startsWith("instance")) return L.t("لا يدعم معالج الرسوم في هذا الهاتف", "It does not support this phone's GPU");
            if (!e.isEmpty()) return L.t("لا يمكن فتحه على هذا الهاتف", "It cannot be opened on this phone") + " (" + e + ")";
            if (!ok()) return L.t("تعطّل عند سؤاله عن معالج الرسوم", "It crashed when asked about the GPU");
            if (!atLeast13(get("api"))) return L.t("تحتاج اللعبة Vulkan 1.3، ولديه ", "The game needs Vulkan 1.3; it has ") + get("api");
            if (!get("missing").isEmpty()) return L.t("تنقصه ميزات تحتاجها اللعبة: ", "It lacks features the game needs: ") + get("missing");
            return null;
        }
    }
    static boolean atLeast13(String api) {
        String[] p = api.split("\\.");
        try { int major = Integer.parseInt(p[0]), minor = Integer.parseInt(p[1]); return major > 1 || major == 1 && minor >= 3; } catch (RuntimeException e) { return false; }
    }

    private static final String KEYS = " probe entry device vendor id api version missing driver info ok error ";
    static Result parse(Reader in) throws java.io.IOException {
        Result r = new Result();
        BufferedReader b = new BufferedReader(in);
        for (String l; (l = b.readLine()) != null; ) { // a driver may print lines of its own
            int e = l.indexOf('=');
            if (e <= 0 || !KEYS.contains(" " + l.substring(0, e) + " ") || r.v.containsKey(l.substring(0, e))) continue;
            r.v.put(l.substring(0, e), l.length() - e > 600 ? l.substring(e + 1, e + 600) : l.substring(e + 1));
        }
        r.ran = r.get("probe").equals("1");
        return r;
    }

    /** driver null: the phone's own. Blocks for up to limitMs: not on the main thread. */
    static Result run(File program, File driver, File temp) {
        Process p = null;
        File out = null;
        try {
            out = File.createTempFile("probe", ".txt", temp); // a file, not a pipe: a driver that hangs cannot hold the reader
            ProcessBuilder b = driver == null ? new ProcessBuilder(program.getPath()) : new ProcessBuilder(program.getPath(), driver.getPath());
            b.environment().clear();
            b.environment().put("PATH", "/system/bin");
            b.environment().put("LD_LIBRARY_PATH", program.getParent());
            b.redirectErrorStream(true).redirectOutput(out);
            p = b.start();
            p.getOutputStream().close();
            boolean ended = p.waitFor(limitMs, TimeUnit.MILLISECONDS);
            if (!ended) { p.destroyForcibly(); p.waitFor(2, TimeUnit.SECONDS); }
            try (Reader in = new InputStreamReader(new java.io.FileInputStream(out), StandardCharsets.UTF_8)) {
                Result r = parse(in);
                if (!ended) { r.v.remove("ok"); r.v.put("error", "no answer in " + limitMs / 1000 + " s"); }
                return r;
            }
        } catch (Exception e) {
            if (p != null) p.destroyForcibly();
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            return new Result();
        } finally { if (out != null) out.delete(); }
    }
    static Result run(Context c, File driver) { return run(new File(c.getApplicationInfo().nativeLibraryDir, "libgpuprobe.so"), driver, c.getCacheDir()); }

    static void keep(Properties to, String at, Result r) {
        to.setProperty(at + "ran", r.ran ? "1" : "0");
        for (Map.Entry<String, String> e : r.v.entrySet()) to.setProperty(at + e.getKey(), e.getValue());
    }
    static Result kept(Properties p, String at) {
        Result r = new Result();
        for (String k : KEYS.trim().split(" ")) if (p.getProperty(at + k) != null) r.v.put(k, p.getProperty(at + k));
        r.ran = "1".equals(p.getProperty(at + "ran"));
        return r;
    }
}

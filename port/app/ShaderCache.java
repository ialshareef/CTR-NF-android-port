package dev.ctrnf.testapp;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** One edition's Vulkan shader cache (user/cache/TITLE) as one .zip the player keeps, and the way back.
 *  Plain Java over files and streams (tests/launcher/ShaderCacheTest.java); Launcher connects it to Android's file picker.
 *
 *  The cache is a flat folder written by the graphics library (cache_storage.cpp, vk_pipeline_serialization.cpp):
 *    profile.bin        what the GPU and driver can do, then the three format versions (shader info, SPIR-V, pipeline)
 *    0xHASH.meta        a shader's description, 0xHASH_N.spv its SPIR-V, g_/c_0xHASH.key a graphics/compute pipeline
 *  The .zip holds profile.bin first, then the others, and CTR-port-shader-cache.txt LAST: edition, date, app version and
 *  per file its SHA-256, size and name. An export that stopped has no such list and is refused.
 *
 *  Import reads everything into a folder beside the cache and checks it there: names, sizes, SHA-256, each file's own
 *  header, and profile.bin against the present one. Only then is it swapped in by renames. It replaces and never merges:
 *  a shader's number N is given in the order the game met its variants, so files of two caches with the same name can be
 *  different shaders. The graphics library checks profile.bin again at the start and rebuilds a cache that does not fit. */
final class ShaderCache {
    static final String LIST = "CTR-port-shader-cache.txt", HEADER = "CTR port shader cache", PROFILE = "profile.bin";
    static final int MAX_FILES = 200_000;
    static final long MAX_FILE = 32L << 20, MAX_BYTES = 1L << 30, MAX_LIST = 32L << 20;

    interface Progress { void at(int files); }

    static final class Info {
        String title = "", exported = "", app = "";
        int files;
        long bytes;
    }

    static File folder(File user, String title) { return new File(user, "cache/" + title); }
    private static File staging(File live) { return new File(live.getPath() + ".importing"); }
    private static File old(File live) { return new File(live.getPath() + ".old"); }

    static String fileName(String title, Date d) {
        return "CTR-port-shader-cache-" + SaveBackup.regionCode(title) + "-" + new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(d) + ".zip";
    }

    // ---- what a cache file must look like ----

    private static boolean named(String n) {
        return n.equals(PROFILE) || n.matches("0x[0-9a-f]{16}\\.meta|0x[0-9a-f]{16}_[0-9]{1,6}\\.spv|[cg]_0x[0-9a-f]{16}\\.key");
    }
    private static int u32(byte[] b, int at) {
        return b[at] & 255 | (b[at + 1] & 255) << 8 | (b[at + 2] & 255) << 16 | (b[at + 3] & 255) << 24;
    }
    /** The start of a file (up to 8 bytes) and its size against its kind and the versions at the end of profile.bin. */
    private static boolean fits(String n, byte[] head, long size, byte[] profile) {
        if (size < 8) return false;
        int v = profile.length - 12, a = u32(head, 0), b = u32(head, 4);
        if (n.endsWith(".spv")) return a == 0x07230203 && size >= 20 && size % 4 == 0;
        if (n.endsWith(".meta")) return a == u32(profile, v) && b == u32(profile, v + 4);
        return a == u32(profile, v + 8) && b == (n.startsWith("c") ? 1 : 0);
    }
    private static boolean profile(byte[] p) { return p.length >= 40 && p.length <= 4096 && p.length % 4 == 0; }
    /** The same GPU abilities and formats. The byte before the versions is padding of the C++ structure: any value. */
    static boolean same(byte[] a, byte[] b) {
        if (a.length != b.length) return false;
        for (int i = 0; i < a.length; ++i) if (a[i] != b[i] && i != a.length - 13) return false;
        return true;
    }

    // ---- export ----

    /** Writes the cache to out (closed here). The cache is only read; a file that is not one of its own is left out. */
    static Info export(File live, String title, String app, Date when, OutputStream out, Progress progress) throws Exception {
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(out, 1 << 16))) {
            File p = new File(live, PROFILE);
            String[] names = live.list();
            byte[] profile = p.isFile() ? Files.readAllBytes(p.toPath()) : new byte[0];
            if (names == null || !profile(profile)) throw new IOException(L.t("لا توجد ذاكرة لتصديرها", "There is no shader cache to export"));
            Arrays.sort(names);
            zip.setLevel(Deflater.BEST_SPEED);
            Info m = new Info();
            StringBuilder list = new StringBuilder();
            add(zip, PROFILE, profile, when, list, m);
            for (String n : names) {
                if (n.equals(PROFILE) || !named(n)) continue;
                byte[] b = Files.readAllBytes(new File(live, n).toPath());
                if (b.length > MAX_FILE || !fits(n, b, b.length, profile)) continue;
                add(zip, n, b, when, list, m);
                if (progress != null) progress.at(m.files);
            }
            if (m.files == 1) throw new IOException(L.t("لا توجد ذاكرة لتصديرها", "There is no shader cache to export"));
            m.title = title;
            m.app = app == null ? "" : app;
            m.exported = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(when);
            zip.putNextEntry(entry(LIST, when));
            zip.write((HEADER + "\nformat=1\ntitle=" + title + "\nexported=" + m.exported + "\napp_version=" + m.app + "\nfiles=" + m.files + "\n" + list).getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            return m;
        }
    }
    private static void add(ZipOutputStream zip, String n, byte[] b, Date when, StringBuilder list, Info m) throws Exception {
        zip.putNextEntry(entry(n, when));
        zip.write(b);
        zip.closeEntry();
        list.append(SaveBackup.hex(MessageDigest.getInstance("SHA-256").digest(b))).append(' ').append(b.length).append(' ').append(n).append('\n');
        ++m.files;
        m.bytes += b.length;
    }

    private static ZipEntry entry(String n, Date when) { ZipEntry e = new ZipEntry(n); e.setTime(when.getTime()); return e; }

    // ---- import ----

    /** Reads and checks a file made by export() into the folder beside live, which put() then swaps in. Changes nothing
     *  else; when it throws, that folder is gone. */
    static Info stage(InputStream in, String title, File live, Progress progress) throws Exception {
        recover(live);
        File to = staging(live), p = new File(live, PROFILE);
        boolean done = false;
        try {
            if (!to.mkdirs()) throw new IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + to);
            Info m = read(in, title, p.isFile() ? Files.readAllBytes(p.toPath()) : null, to, progress);
            done = true;
            return m;
        } finally { if (!done) Saves.deleteTree(to); }
    }

    /** Checks a file (closed here) and, with `to`, writes what it holds there. present: the present profile.bin, or null. */
    static Info read(InputStream in, String title, byte[] present, File to, Progress progress) throws Exception {
        Map<String, String> got = new LinkedHashMap<>(); // name -> "sha size"
        byte[] profile = null, buf = new byte[1 << 16];
        long bytes = 0;
        String list = null, reading = "";
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(in, 1 << 16))) {
            for (ZipEntry e; list == null && (e = zip.getNextEntry()) != null; ) {
                String n = reading = e.getName();
                boolean last = n.equals(LIST);
                if (!last && (!named(n) || got.isEmpty() != n.equals(PROFILE) || got.containsKey(n)))
                    throw new IOException(got.isEmpty() ? notOurs() : damaged(n));
                if (got.size() >= MAX_FILES) throw new IOException(tooLarge());
                boolean keep = last || n.equals(PROFILE);
                long limit = last ? MAX_LIST : n.equals(PROFILE) ? 4096 : MAX_FILE, size = 0;
                ByteArrayOutputStream mem = keep ? new ByteArrayOutputStream() : null;
                MessageDigest d = MessageDigest.getInstance("SHA-256");
                byte[] head = new byte[8];
                try (OutputStream os = to == null || last ? null : new FileOutputStream(new File(to, n))) {
                    for (int r; (r = zip.read(buf)) > 0; ) {
                        for (int i = 0; i < r && size + i < 8; ++i) head[(int) size + i] = buf[i];
                        size += r;
                        bytes += r;
                        if (size > limit || bytes > MAX_BYTES) throw new IOException(tooLarge());
                        d.update(buf, 0, r);
                        if (keep) mem.write(buf, 0, r);
                        if (os != null) os.write(buf, 0, r);
                    }
                }
                if (last) { list = mem.toString("UTF-8"); bytes -= size; continue; }
                if (keep) {
                    profile = mem.toByteArray();
                    if (!profile(profile)) throw new IOException(damaged(n));
                    if (present != null && !same(profile, present)) throw new IOException(L.t("صُنعت لمعالج رسوم أو تعريف أو إصدار تطبيق آخر", "Made for another GPU, driver or app version"));
                } else if (!fits(n, head, size, profile)) throw new IOException(damaged(n));
                got.put(n, SaveBackup.hex(d.digest()) + " " + size);
                if (progress != null) progress.at(got.size());
            }
        } catch (ZipException | IllegalArgumentException e) { // a broken entry or name
            throw new IOException(got.isEmpty() ? notOurs() : damaged(reading));
        } catch (java.io.EOFException e) { throw new IOException(incomplete()); }
        if (list == null) throw new IOException(got.isEmpty() ? notOurs() : incomplete());

        Info m = new Info();
        String[] lines = list.split("\n");
        if (!lines[0].equals(HEADER)) throw new IOException(notOurs());
        int listed = 0, files = -1;
        for (int i = 1; i < lines.length; ++i) {
            String l = lines[i];
            if (l.startsWith("title=")) m.title = l.substring(6);
            else if (l.startsWith("exported=")) m.exported = l.substring(9);
            else if (l.startsWith("app_version=")) m.app = l.substring(12);
            else if (l.startsWith("files=")) files = l.substring(6).matches("[0-9]{1,7}") ? Integer.parseInt(l.substring(6)) : -1;
            else if (l.startsWith("format=")) { if (!l.equals("format=1")) throw new IOException(L.t("صُنعت لمعالج رسوم أو تعريف أو إصدار تطبيق آخر", "Made for another GPU, driver or app version")); }
            else {
                int cut = l.lastIndexOf(' ');
                String n = l.substring(cut + 1);
                if (cut < 0 || !l.substring(0, cut).equals(got.get(n))) throw new IOException(damaged(n));
                ++listed;
            }
        }
        if (files != got.size() || listed != files || files < 2) throw new IOException(incomplete());
        if (!m.title.equals(title)) throw new IOException(L.t("الملف للنسخة الأخرى من اللعبة", "The file is for the other edition of the game"));
        m.files = files;
        m.bytes = bytes;
        return m;
    }
    private static String notOurs() { return L.t("ليس ملف ذاكرة Shaders من CTR port", "Not a CTR port shader cache file"); }
    private static String damaged(String n) { return L.t("الملف تالف: ", "The file is damaged: ") + n; }
    private static String incomplete() { return L.t("الملف ناقص", "The file is incomplete"); }
    private static String tooLarge() { return L.t("الملف أكبر من المتوقع", "The file is larger than expected"); }

    /** The checked files become the cache; if the renames fail, the previous cache is back. Not while the game runs. */
    static void put(File live) throws IOException {
        File from = staging(live), old = old(live);
        Saves.deleteTree(old);
        boolean had = live.exists();
        if (!from.isDirectory() || had && !live.renameTo(old)) throw new IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + live);
        if (!from.renameTo(live)) {
            if (had) old.renameTo(live);
            throw new IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + live);
        }
        Saves.deleteTree(old);
    }
    /** Before an import, and when one is given up: what an earlier one left behind. */
    static void recover(File live) {
        File old = old(live);
        if (!live.exists() && old.isDirectory()) old.renameTo(live);
        Saves.deleteTree(old);
        Saves.deleteTree(staging(live));
    }
}

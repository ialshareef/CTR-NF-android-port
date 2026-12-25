package dev.ctrnf.testapp;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** The added drivers on disk: HOME/ID/{LIBRARY, driver.properties}. Plain Java (tests/launcher/DriverStoreTest.java).
 *
 *  A package is read in memory and checked whole (open) before anything is written. Then its library and its facts go into a folder
 *  whose name starts with a dot, which no reader looks at, and one rename makes it an installed driver. Only the one library is
 *  ever written, under a name checked here: a path inside the archive is never used as a path. A driver being removed is
 *  renamed away first, so half a driver is never seen; recover() clears what a stopped install or removal left. */
final class DriverStore {
    private DriverStore() { }
    static final int MAX_PACKAGE = 64 << 20, MAX_LIBRARY = 96 << 20, MAX_UNPACKED = 160 << 20, MAX_ENTRIES = 64, MAX_META = 1 << 20;
    static final String ID = "[a-z0-9_-][a-z0-9_.-]*", META = "driver.properties";

    /** A checked package, not installed yet. */
    static final class Package {
        String name, version, author = "", description = "", library, sha, entry;
        byte[] lib;
        DriverMatch.Facts facts;
        String id() {
            String id = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "") + "-" + sha.substring(0, 8);
            return id.length() > 60 ? id.substring(id.length() - 60) : id;
        }
    }

    /** Reads a .so, or a .zip with one driver (adrenotools: meta.json names the library). Writes nothing. */
    static Package open(String source, byte[] data) throws IOException {
        Package p = new Package();
        p.name = source;
        p.library = source.substring(source.lastIndexOf('/') + 1);
        p.lib = data;
        int minApi = 0;
        if (data.length > MAX_PACKAGE) throw new IOException(L.t("كبير جدًا", "too large"));
        if (data.length > 4 && data[0] == 'P' && data[1] == 'K') {
            Map<String, byte[]> files = unzip(data);
            Map<String, Object> meta = new HashMap<>();
            if (files.containsKey("meta.json")) try { meta = MiniJson.object(MiniJson.parse(new String(files.get("meta.json"), StandardCharsets.UTF_8))); }
                catch (IllegalArgumentException e) { throw new IOException(L.t("الملف تالف: ", "The file is damaged: ") + "meta.json"); }
            files.remove("meta.json");
            String wanted = MiniJson.text(meta, "libraryName");
            if (wanted.isEmpty() && files.size() == 1) wanted = files.keySet().iterator().next();
            if (!files.containsKey(wanted)) throw new IOException(L.t("لا مكتبة تعريف في ملف zip", "the zip has no driver library") + (wanted.isEmpty() ? L.t(" (لا meta.json، وليس فيه ملف ‎.so واحد بالضبط)", " (no meta.json, and not exactly one .so file)") : ": " + wanted));
            p.lib = files.get(wanted);
            p.library = wanted;
            if (!MiniJson.text(meta, "name").isEmpty()) p.name = MiniJson.text(meta, "name");
            if (!MiniJson.text(meta, "driverVersion").isEmpty()) p.version = MiniJson.text(meta, "driverVersion");
            p.author = MiniJson.text(meta, "author");
            p.description = MiniJson.text(meta, "description");
            minApi = (int) Math.max(0, Math.min(1000, MiniJson.number(meta, "minApi", 0)));
            for (String other : files.keySet()) if (DriverMatch.PUBLIC.contains(other)) throw new IOException(L.t("في الملف ما لا يخص تعريفًا: ", "The file holds something that is not a driver's: ") + other);
        }
        p.name = oneLine(p.name, 80);
        if (p.name.isEmpty()) p.name = "driver";
        if (!p.library.matches("[A-Za-z0-9_+-][A-Za-z0-9_.+-]{0,99}\\.so")) p.library = "libvulkan_custom.so";
        try {
            p.entry = Drivers.checkElf(p.lib);
            p.facts = DriverMatch.read(p.lib);
        } catch (RuntimeException e) { throw new IOException(L.t("جدول الرموز تالف", "damaged symbol table")); } // numbers in it that point outside the file
        catch (IOException e) { throw e; }
        catch (Exception e) { throw new IOException(e.getMessage()); }
        p.facts.minApi = minApi;
        if (p.version == null) p.version = p.facts.mesa.isEmpty() ? "unknown" : p.facts.mesa;
        p.version = oneLine(p.version, 60);
        p.sha = p.facts.sha = sha(p.lib);
        return p;
    }
    static String oneLine(String s, int max) { s = s.replaceAll("[\\p{Cntrl}\\u200e\\u200f\\u202a-\\u202e\\u2066-\\u2069]+", " ").trim(); return s.length() > max ? s.substring(0, max) : s; }

    /** meta.json and the .so files by their plain names. Refuses the archive for any entry that no honest package has. */
    private static Map<String, byte[]> unzip(byte[] data) throws IOException {
        if (!ends(data)) throw new IOException(L.t("الملف ناقص", "The file is incomplete"));
        Map<String, byte[]> out = new HashMap<>();
        byte[] buf = new byte[1 << 16];
        long total = 0;
        int count = 0;
        String at = "zip";
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                at = oneLine(e.getName(), 80);
                if (++count > MAX_ENTRIES) throw new IOException(L.t("كبير جدًا", "too large"));
                if (!plainPath(e.getName())) throw new IOException(L.t("في الملف مسار غير آمن: ", "The file holds an unsafe path: ") + at);
                String n = e.getName().substring(e.getName().lastIndexOf('/') + 1);
                boolean keep = !e.isDirectory() && (n.equals("meta.json") || n.endsWith(".so"));
                int limit = n.equals("meta.json") ? MAX_META : MAX_LIBRARY;
                long size = 0;
                java.io.ByteArrayOutputStream file = new java.io.ByteArrayOutputStream();
                for (int r; (r = z.read(buf)) > 0; ) { // read to its end even when not kept: the size counts, and its checksum is compared
                    total += r;
                    if (total > MAX_UNPACKED || (size += r) > limit) throw new IOException(L.t("كبير جدًا", "too large"));
                    if (keep) file.write(buf, 0, r);
                }
                if (keep && out.put(n, file.toByteArray()) != null) throw new IOException(L.t("في الملف اسم مكرر: ", "The file holds a name twice: ") + at);
            }
        } catch (java.util.zip.ZipException | java.io.EOFException | IllegalArgumentException e) { throw new IOException(L.t("الملف تالف: ", "The file is damaged: ") + at); }
        return out;
    }
    /** The end-of-archive record is there: without it the file was cut off, even when the entries before the cut read well. */
    private static boolean ends(byte[] d) {
        for (int i = d.length - 22, stop = Math.max(0, d.length - 22 - 65535); i >= stop; --i)
            if (d[i] == 'P' && d[i + 1] == 'K' && d[i + 2] == 5 && d[i + 3] == 6) return i + 22 + (d[i + 20] & 255 | (d[i + 21] & 255) << 8) == d.length;
        return false;
    }
    private static boolean plainPath(String n) {
        if (n.isEmpty() || n.length() > 300 || n.startsWith("/") || n.contains("\\") || n.contains(":") || n.indexOf('\0') >= 0) return false;
        for (String part : n.split("/")) if (part.equals("..") || part.equals(".") || part.isEmpty()) return false;
        return true;
    }

    /** The last check before a package is installed, on its library where it will be loaded from: null, or why not. */
    interface Check { String problem(File library); }

    /** Installs a checked package and returns its id. more: what else to keep with it (where it came from). */
    static String install(File home, Package p, Properties more, Check check) throws IOException {
        recover(home);
        for (String id : ids(home)) { Properties q = Mods.load(new File(new File(home, id), META)); if (p.sha.equals(q.getProperty("sha256"))) throw new IOException(L.t("مضاف من قبل باسم \"", "already added as \"") + q.getProperty("name", id) + "\""); }
        if (!home.isDirectory() && !home.mkdirs() || home.getUsableSpace() < p.lib.length + (16L << 20)) throw new IOException(L.t("المساحة غير كافية", "Not enough storage"));
        String id = p.id();
        File staging = new File(home, ".new-" + id), to = new File(home, id);
        if (!staging.mkdir()) throw new IOException(L.t("لا يمكن إنشاء ", "Cannot create ") + staging);
        boolean done = false;
        try {
            File lib = new File(staging, p.library);
            try (FileOutputStream out = new FileOutputStream(lib)) { out.write(p.lib); out.getFD().sync(); }
            if (!p.sha.equals(sha(Files.readAllBytes(lib.toPath())))) throw new IOException(L.t("الملف تالف: ", "The file is damaged: ") + p.library);
            lib.setReadOnly(); // Android 14: code is loaded only from files the app cannot write
            String problem = check == null ? null : check.problem(lib);
            if (problem != null) throw new IOException(problem);
            Properties q = new Properties();
            q.putAll(more);
            q.setProperty("name", p.name); q.setProperty("version", p.version); q.setProperty("author", oneLine(p.author, 80)); q.setProperty("description", oneLine(p.description, 500));
            q.setProperty("sha256", p.sha); q.setProperty("library", p.library); q.setProperty("entry", p.entry); q.setProperty("status", "untested");
            facts(q, p.facts);
            q.setProperty("added", new java.util.Date().toString());
            try { Mods.store(new File(staging, META), q); } catch (Exception e) { throw new IOException(e.getMessage()); }
            if (to.exists()) DriverCache.delete(to); // a folder without a readable driver.properties: ids() does not list it
            Files.move(staging.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE);
            done = true;
            return id;
        } finally { if (!done) DriverCache.delete(staging); }
    }
    static void facts(Properties q, DriverMatch.Facts f) {
        StringBuilder g = new StringBuilder();
        for (int n : f.gpus) g.append(g.length() == 0 ? "" : ",").append(n);
        q.setProperty("kind", f.kind); q.setProperty("mesa", f.mesa); q.setProperty("min_api", String.valueOf(f.minApi));
        q.setProperty("gpus", g.toString()); q.setProperty("needs", String.join(",", f.needs));
    }
    private static final java.util.regex.Pattern GPU = java.util.regex.Pattern.compile("\\d{3}");
    /** null when they were never read (a driver added by an earlier version of the app). */
    static DriverMatch.Facts facts(Properties q) {
        if (q.getProperty("kind") == null) return null;
        DriverMatch.Facts f = new DriverMatch.Facts();
        f.kind = q.getProperty("kind"); f.mesa = q.getProperty("mesa", ""); f.sha = q.getProperty("sha256", "");
        try { f.minApi = Integer.parseInt(q.getProperty("min_api", "0")); } catch (NumberFormatException ignored) { }
        for (String g : q.getProperty("gpus", "").split(",")) if (GPU.matcher(g).matches()) f.gpus.add(Integer.parseInt(g));
        for (String n : q.getProperty("needs", "").split(",")) if (!n.isEmpty()) f.needs.add(n);
        return f;
    }

    /** The installed drivers: a folder with a proper name, its properties and its library. */
    static Set<String> ids(File home) {
        Set<String> out = new TreeSet<>();
        File[] ds = home.listFiles();
        if (ds != null) for (File d : ds) if (library(home, d.getName()) != null) out.add(d.getName());
        return out;
    }
    static File library(File home, String id) {
        if (!id.matches(ID)) return null;
        File d = new File(home, id), meta = new File(d, META);
        if (!meta.isFile()) return null;
        String n = Mods.load(meta).getProperty("library", "driver.so");
        File lib = new File(d, n);
        return !n.contains("/") && lib.isFile() ? lib : null;
    }
    static void remove(File home, String id) throws IOException {
        if (!id.matches(ID)) throw new IOException(id);
        File d = new File(home, id), gone = new File(home, ".old-" + id);
        DriverCache.delete(gone);
        if (d.exists()) Files.move(d.toPath(), gone.toPath(), StandardCopyOption.ATOMIC_MOVE);
        DriverCache.delete(gone);
    }
    static void recover(File home) {
        File[] ds = home.listFiles();
        if (ds != null) for (File d : ds) if (d.getName().startsWith(".new-") || d.getName().startsWith(".old-")) DriverCache.delete(d);
    }

    static byte[] read(InputStream in, int limit) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) > 0; ) {
            if (out.size() + n > limit) throw new IOException(L.t("كبير جدًا", "too large"));
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
    static String sha(byte[] b) {
        try { return SaveBackup.hex(MessageDigest.getInstance("SHA-256").digest(b)); } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}

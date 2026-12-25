package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Mods added from a ZIP file (Json, ModPackage, ModArchive, ModBuild and their part of Mods), with a made-up package, a
 *  made-up archive in each way the game packs its entries, and a made-up executable. No game data and no one's mod; the
 *  real thing is compared with OCTR's own tools by mod-compare.sh. Run: tests/launcher/run.sh */
public class ModPackageTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    interface Try { void run() throws Exception; }
    /** Refused with an IOException that says this. */
    static void refused(String what, String says, Try t) {
        try { t.run(); check(false, what + ": not refused"); }
        catch (IOException e) { check(String.valueOf(e.getMessage()).contains(says), what + ": says " + e.getMessage()); }
        catch (Exception e) { check(false, what + ": " + e); }
    }
    static byte[] ascii(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    static ByteBuffer le(int n) { return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN); }
    static String hex(byte[] b) { return BootMaker.hex(b); }

    // ---- made-up LZMA blocks: "kart N of M; " repeated, 40000 bytes in two blocks, with two settings of the packer ----
    static final String[][] LZMA = {{
        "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"}, {
        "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"}};
    static byte[] karts() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 4000; ++i) b.append("kart ").append(i * 7 % 97).append(" of ").append(i % 13).append("; ");
        return ascii(b.substring(0, 40000));
    }

    // ---- a made-up archive ----
    static final int SECTOR = 2048;
    static final String[] NAMES = {"ui/plain.igz", "ui/deflated.igz", "ui/lzma.igz", "textures/a,b@!c`tga.igz", "ui/lzma2.igz"};
    static byte[][] contents() {
        byte[] noise = new byte[70000];
        new java.util.Random(5).nextBytes(noise);
        System.arraycopy(new byte[33000], 0, noise, 0, 33000); // the first block packs well, the last does not and is stored
        return new byte[][] {ascii("plain content"), noise, karts(), ascii("small"), karts()};
    }
    static void block(ByteArrayOutputStream data, List<Integer> table, byte[] body, boolean packed, int packedLength) throws IOException {
        table.add(data.size() / SECTOR | (packed ? 0x100000 : 0));
        if (packed) data.write(le(4).putInt(packedLength).array());
        data.write(body);
        while (data.size() % SECTOR != 0) data.write(0);
    }
    static byte[] archive() throws IOException {
        byte[][] c = contents();
        int n = NAMES.length, first = 4 * SECTOR;
        ByteArrayOutputStream all = new ByteArrayOutputStream(), names = new ByteArrayOutputStream(), t8 = new ByteArrayOutputStream();
        ByteBuffer records = le(16 * n), offsets = le(4 * n);
        for (int i = 0; i < n; ++i) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            int how = -1;
            if (i == 0 || i == 3) data.write(c[i]);
            else {
                List<Integer> table = new ArrayList<>();
                for (int at = 0; at < c[i].length; at += 32768) {
                    byte[] part = Arrays.copyOfRange(c[i], at, Math.min(c[i].length, at + 32768));
                    if (i == 1) {
                        Deflater d = new Deflater(9, true);
                        d.setInput(part); d.finish();
                        byte[] z = new byte[40000];
                        int k = d.deflate(z);
                        if (k < part.length) block(data, table, Arrays.copyOf(z, k), true, k); else block(data, table, part, false, 0);
                    } else { byte[] z = Base64.getDecoder().decode(LZMA[i == 2 ? 0 : 1][at / 32768]); block(data, table, z, true, z.length - 5); }
                }
                how = (i == 1 ? 1 : 2) << 28 | t8.size();
                for (int e : table) t8.write((e & 0x7f) | (e >= 0x100000 ? 0x80 : 0));
            }
            records.putInt(first + all.size()).putInt(i << 8).putInt(c[i].length).putInt(how);
            all.write(data.toByteArray());
            while (all.size() % SECTOR != 0) all.write(0);
            offsets.putInt(4 * n + names.size());
            names.write(ascii("temporary/" + NAMES[i] + "\0" + NAMES[i] + "\0")); names.write(new byte[4]);
        }
        ByteBuffer out = le(first + all.size() + 4 * n + names.size());
        out.putInt(0x1a414749).putInt(13).putInt(20 * n + t8.size()).putInt(n).putInt(SECTOR).putInt(0).putInt(0);
        out.putInt(0).putInt(0).putInt(t8.size()); // the three tables: only the narrow one
        out.putLong(first + all.size()).putInt(4 * n + names.size()).putInt(0);
        for (int i = 0; i < n; ++i) out.putInt(1000 * i);
        out.put(records.array()).put(t8.toByteArray());
        out.position(first);
        out.put(all.toByteArray()).put(offsets.array()).put(names.toByteArray());
        return out.array();
    }
    /** What the game sees with a patch over the archive, as the loader does it. */
    static byte[] seen(byte[] archive, byte[] patch, String guest) {
        ByteBuffer p = ByteBuffer.wrap(patch).order(ByteOrder.LITTLE_ENDIAN);
        byte[] magic = new byte[8];
        p.get(magic);
        check(new String(magic, StandardCharsets.US_ASCII).equals("BBPAK001") && p.getLong() == archive.length, "patch: for this archive");
        byte[] name = new byte[p.getInt()];
        p.get(name);
        check(new String(name, StandardCharsets.UTF_8).equals(guest), "patch: the archive's name in the game");
        byte[] out = archive;
        long before = -1;
        for (int n = p.getInt(); n > 0; --n) {
            long at = p.getLong();
            byte[] b = new byte[p.getInt()];
            p.get(b);
            check(at > before, "patch: in order");
            before = at;
            if (at + b.length > out.length) out = Arrays.copyOf(out, (int) at + b.length); else if (out == archive) out = archive.clone();
            System.arraycopy(b, 0, out, (int) at, b.length);
        }
        check(!p.hasRemaining(), "patch: nothing after its end");
        return out;
    }
    static File write(File f, byte[] b) throws IOException { f.getParentFile().mkdirs(); Files.write(f.toPath(), b); return f; }
    static ModArchive open(File f) throws IOException { return new ModArchive(new RandomAccessFile(f, "r").getChannel()); }

    // ---- a made-up executable: 0x3000 bytes of code, room for mods' code up to 0x4000, then data ----
    static byte[] code() { byte[] c = new byte[0x3000]; for (int i = 0; i < c.length; ++i) c[i] = (byte) (i * 31 + (i >> 8)); return c; }
    static byte[] eboot() {
        GamePrepTest.Maker m = new GamePrepTest.Maker();
        byte[] data = new byte[0x100];
        Arrays.fill(data, (byte) 7);
        m.segment(1, 5, 0, 0x3000, code());
        m.segment(1, 6, 0x4000, 0x200, data);
        return m.build(false);
    }
    static String xml(String title, String lines) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<Patch>\n<TitleID>\n<ID>" + title + "</ID>\n</TitleID>\n<Metadata Title=\"x\" AppVer=\"01.21\" AppElf=\"eboot.bin\">\n<PatchList>\n" + lines + "\n</PatchList>\n</Metadata>\n</Patch>\n";
    }
    static String line(long at, String value, String more) { return String.format("<Line Type=\"bytes\" Address=\"0x%x\" Value=\"%s\" %s/>", at, value, more); }
    static String was(byte[] b, int at, int n) { return "ExpectedSHA256=\"" + ModPackage.sha(Arrays.copyOfRange(b, at, at + n)) + "\""; }
    static String signature(int at, int n, int shift) { return "Signature=\"" + hex(Arrays.copyOfRange(code(), at - shift, at - shift + n)).replaceAll("(..)", "$1 ").trim() + "\" SignatureOffset=\"0x" + Integer.toHexString(shift) + "\""; }

    // ---- a made-up package ----
    static final class Pack {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        String options = "\"place\":{\"type\":\"choice\",\"label\":\"Place\",\"description\":\"Where\",\"default\":\"left\",\"choices\":{\"left\":\"Left\",\"right\":\"Right\"}},"
            + "\"big\":{\"type\":\"boolean\",\"label\":\"Big\",\"default\":false,\"row\":\"Meter\",\"column\":\"Size\",\"patches\":{\"false\":[],\"true\":[\"p/big.xml\"]}}";
        String caps = "\"archive-assets\",\"xml-patches\",\"code-signatures\",\"variants\",\"mod-options\"", more = "", id = "test-meter", version = "1.2.0";
        String variants = "{\"id\":\"l\",\"whenOptions\":{\"place\":[\"left\"]},\"patches\":[\"p/left.xml\"]},{\"id\":\"r\",\"whenOptions\":{\"place\":[\"right\"]},\"patches\":[\"p/right.xml\"],\"useOperations\":[\"art\"]}";
        String wrapper = "", listMore = "";
        final Map<String, byte[]> extra = new LinkedHashMap<>();
        byte[] original0 = contents()[1], original1 = contents()[2];
        int index = 1;
        Pack() {
            files.put("octr-mod.required", ascii("OCTR Mod Package 2\n"));
            files.put("new/one.igz", ascii("the new picture")); files.put("new/two.igz", new byte[5000]);
            files.put("p/left.xml", ascii(xml(GameInfo.USA, line(0x400100, "9090", signature(0x100, 12, 4) + " " + was(code(), 0x100, 2)))));
            files.put("p/right.xml", ascii(xml(GameInfo.USA, line(0x400200, "cc", was(code(), 0x200, 1)) + line(0x403000, "0102030405", was(new byte[5], 0, 5)))));
            files.put("p/big.xml", ascii(xml(GameInfo.USA, line(0x400300, "aabbccdd", signature(0x300, 16, 0)))));
        }
        String op(int index, String payload, byte[] original) {
            return "{\"kind\":\"archive_asset\",\"archive\":\"meter.pak\",\"asset\":\"" + NAMES[index] + "\",\"index\":" + index + ",\"original_sha256\":\"" + ModPackage.sha(original)
                + "\",\"patched_sha256\":\"" + ModPackage.sha(files.get(payload)) + "\",\"payload\":\"" + payload + "\"}";
        }
        String manifest() {
            StringBuilder l = new StringBuilder();
            for (Map.Entry<String, byte[]> f : files.entrySet()) l.append(l.length() == 0 ? "" : ",").append("{\"file\":\"" + f.getKey() + "\",\"sha256\":\"" + ModPackage.sha(f.getValue()) + "\",\"bytes\":" + f.getValue().length + "}");
            return "{\"schemaVersion\":2,\"id\":\"" + id + "\",\"name\":\"Test Meter\",\"version\":\"" + version + "\",\"author\":\"nobody\",\"description\":\"Made up.\\nTwo lines.\",\"requiresCapabilities\":[" + caps
                + "],\"compatibility\":{\"online\":\"allowed\"},\"conflicts\":[\"other-meter\"],\"operations\":[" + op(index, "new/one.igz", original0) + "],\"operationSets\":{\"art\":[" + op(2, "new/two.igz", original1) + "]},\"patches\":[],\"files\":["
                + l + listMore + "],\"configuration\":{" + options + "},\"variants\":[" + variants + "]" + more + "}";
        }
        File zip(File to) throws IOException {
            to.getParentFile().mkdirs();
            try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(to))) {
                put(z, wrapper + "mod.json", ascii(manifest()));
                for (Map.Entry<String, byte[]> f : files.entrySet()) put(z, wrapper + f.getKey(), f.getValue());
                for (Map.Entry<String, byte[]> f : extra.entrySet()) put(z, f.getKey(), f.getValue());
            }
            return to;
        }
        private static void put(ZipOutputStream z, String n, byte[] b) throws IOException { z.putNextEntry(new ZipEntry(n)); z.write(b); z.closeEntry(); }
    }
    static Map<String, String> set(String... kv) { Map<String, String> m = new HashMap<>(); for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]); return m; }

    public static void main(String[] args) throws Exception {
        File t = Files.createTempDirectory("mods").toFile();
        try { json(); archives(t); packages(t); building(t); places(t); } finally { Saves.deleteTree(t); }
        System.out.println("ModPackageTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    static void json() throws Exception {
        Object o = Json.read(" {\"a\":[1,-2.5,true,null,\"\\u0041\\n\\\"\"],\"b\":{}} ");
        check(o.toString().equals("{a=[1, -2.5, true, null, A\n\"], b={}}"), "JSON: " + o);
        for (String bad : new String[] {"", "{", "{\"a\":1,}", "[1,]", "{a:1}", "{'a':1}", "[01]", "[1] x", "{\"a\":1,\"a\":2}", "\"\\x\"", "[\"\n\"]", "tru", "[1e]", "/*x*/1", "\"\\u12\""})
            refused("JSON " + bad.replace("\n", "\\n"), "JSON", () -> Json.read(bad));
        refused("JSON too deep", "JSON", () -> Json.read(new String(new char[40]).replace("\0", "[")));
    }

    static void archives(File t) throws Exception {
        byte[] raw = archive();
        File f = write(new File(t, "a/meter.pak"), raw);
        ModArchive a = open(f);
        byte[][] c = contents();
        for (int i = 0; i < NAMES.length; ++i) {
            check(a.path(i).equals(NAMES[i]), "archive: name " + i);
            check(Arrays.equals(a.extract(i), c[i]), "archive: content " + i + " (" + NAMES[i] + ")");
        }
        refused("archive: no such entry", "no entry", () -> a.path(5));
        for (String[] w : LZMA) { // a damaged block never writes outside, never hangs
            byte[] z = Base64.getDecoder().decode(w[0]);
            java.util.Random r = new java.util.Random(3);
            for (int k = 0; k < 200; ++k) {
                byte[] d = Arrays.copyOfRange(z, 5, z.length - (k % 3 == 0 ? 700 : 0));
                d[1 + r.nextInt(d.length - 1)] ^= 1 << r.nextInt(8);
                byte[] out = new byte[32768 + 20];
                try { new ModArchive.Lzma(z[0] & 0xff, d).decode(out, 10, 32768); } catch (IOException expected) { }
                for (int e = 0; e < 10; ++e) if (out[e] != 0 || out[out.length - 1 - e] != 0) { check(false, "damaged LZMA wrote outside its block"); return; }
            }
        }
        refused("archive: not one", "archive", () -> open(write(new File(t, "a/x"), new byte[100])));
        refused("archive: cut short", "archive", () -> open(write(new File(t, "a/x"), Arrays.copyOf(raw, raw.length / 2))));

        byte[] one = ascii("one"), two = new byte[3000];
        Arrays.fill(two, (byte) 2);
        TreeMap<Integer, ModArchive.Replacement> r = new TreeMap<>();
        r.put(3, new ModArchive.Replacement(() -> new java.io.ByteArrayInputStream(one), one.length, ModPackage.sha(one)));
        r.put(1, new ModArchive.Replacement(() -> new java.io.ByteArrayInputStream(two), two.length, ModPackage.sha(two)));
        File p = new File(t, "a/p");
        a.patch(p, "/app0/archives/meter.pak", r);
        File s = write(new File(t, "a/seen"), seen(raw, Files.readAllBytes(p.toPath()), "/app0/archives/meter.pak"));
        ModArchive b = open(s);
        byte[][] want = {c[0], two, c[2], one, c[4]};
        for (int i = 0; i < want.length; ++i) check(Arrays.equals(b.extract(i), want[i]) && b.path(i).equals(NAMES[i]), "patched archive: entry " + i);
        check(Arrays.equals(raw, Files.readAllBytes(f.toPath())), "the archive itself is unchanged");
        r.put(1, new ModArchive.Replacement(() -> new java.io.ByteArrayInputStream(one), two.length, ModPackage.sha(two)));
        refused("patch: a content that changed", "changed", () -> a.patch(p, "/app0/archives/meter.pak", r));
    }

    static void packages(File t) throws Exception {
        File zip = new File(t, "p/m.zip"), dir = new File(t, "p/out");
        Pack ok = new Pack();
        ModPackage.Added a = ModPackage.unpack(ok.zip(zip), dir);
        check(a.pack.id.equals("test-meter") && a.pack.name.equals("Test Meter") && a.pack.version.equals("1.2.0") && a.pack.conflicts.equals(List.of("other-meter")), "package: read");
        check(a.titles.equals(java.util.Set.of(GameInfo.USA)) && a.pack.title(dir).equals(GameInfo.USA), "package: its edition");
        check(new File(dir, "data").list().length == ok.files.size() && new File(dir, "mod.json").isFile(), "package: every file kept, by its SHA-256");
        check(ModPackage.isFormat2(Files.readAllBytes(new File(dir, "mod.json").toPath())) && !ModPackage.isFormat2(ascii("{\"format\":1}")) && !ModPackage.isFormat2(ascii("x")), "package: told from this project's own");
        check(a.pack.chosen(set()).toString().equals("{place=left, big=false}"), "options: the author's choice at first");
        check(a.pack.chosen(set("place", "right", "big", "maybe", "gone", "1")).toString().equals("{place=right, big=false}"), "options: a saved choice that no longer exists is passed over");
        ModPackage.Resolved r = a.pack.resolve(a.pack.chosen(set("place", "right", "big", "true")));
        check(r.patches.equals(List.of("p/right.xml", "p/big.xml")) && r.ops.size() == 2, "options: what they come to");
        check(a.pack.resolve(a.pack.chosen(set())).ops.size() == 1, "options: without the second picture");

        Pack w = new Pack();
        w.wrapper = "Test Meter 1.2/";
        check(ModPackage.unpack(w.zip(zip), dir).pack.id.equals("test-meter"), "package: inside a folder");

        Object[][] bad = {
            {"a file not listed", "not in the list", (java.util.function.Consumer<Pack>) p -> p.extra.put("evil.sh", ascii("x"))},
            {"a file missing", "missing", (java.util.function.Consumer<Pack>) p -> p.listMore = ",{\"file\":\"gone\",\"sha256\":\"" + ModPackage.sha(ascii("")) + "\",\"bytes\":0}"},
            {"a path out of the folder", "unsafe", (java.util.function.Consumer<Pack>) p -> p.extra.put("../evil", ascii("x"))},
            {"an absolute path", "unsafe", (java.util.function.Consumer<Pack>) p -> p.extra.put("/evil", ascii("x"))},
            {"a path with a backslash", "unsafe", (java.util.function.Consumer<Pack>) p -> p.extra.put("..\\evil", ascii("x"))},
            {"a name twice but for its case", "twice", (java.util.function.Consumer<Pack>) p -> p.extra.put("P/LEFT.xml", ascii("x"))},
            {"two manifests", "more than one", (java.util.function.Consumer<Pack>) p -> p.extra.put("b/mod.json", ascii("{}"))},
            {"a file outside the folder", "outside", (java.util.function.Consumer<Pack>) p -> { p.wrapper = "in/"; p.extra.put("evil", ascii("x")); }},
            {"an unknown field", "unknown field", (java.util.function.Consumer<Pack>) p -> p.more = ",\"run\":\"x\""},
            {"shaders", "shaders", (java.util.function.Consumer<Pack>) p -> p.caps += ",\"shaders\""},
            {"settings of the game", "settings", (java.util.function.Consumer<Pack>) p -> p.more = ",\"settings\":{\"fps_limit\":\"60\"}"},
            {"another mod needed", "requires", (java.util.function.Consumer<Pack>) p -> p.more = ",\"requires\":[{\"id\":\"x\",\"version\":\"1.0.0\"}]"},
            {"no marker", "octr-mod.required", (java.util.function.Consumer<Pack>) p -> p.files.remove("octr-mod.required")},
            {"a whole archive that is none", "archives/update3.pak", (java.util.function.Consumer<Pack>) p -> p.files.put("archives/update3.pak", ascii("x"))},
            {"an id that is a path", "id", (java.util.function.Consumer<Pack>) p -> p.id = "../x"},
            {"options without a variant", "variant", (java.util.function.Consumer<Pack>) p -> p.variants = p.variants.substring(0, p.variants.indexOf(",{\"id\":\"r\""))},
            {"options with two variants", "variant", (java.util.function.Consumer<Pack>) p -> p.variants = p.variants.replace("\"place\":[\"left\"]", "\"place\":[\"left\",\"right\"]")},
            {"a condition on no option", "condition", (java.util.function.Consumer<Pack>) p -> p.variants = p.variants.replace("\"place\":[\"left\"]", "\"size\":[\"left\"]")},
            {"a variant that depends on settings", "when", (java.util.function.Consumer<Pack>) p -> p.variants = p.variants.replace("\"id\":\"l\",", "\"id\":\"l\",\"when\":{\"render_res\":[\"1080\"]},")},
            {"an archive that is a path", "archive", (java.util.function.Consumer<Pack>) p -> p.more = ",\"x\":0".replace("x", "source") /* allowed */ + ",\"operations2\":0"},
            {"a write that says nothing of what it replaces", "0x400100", (java.util.function.Consumer<Pack>) p -> p.files.put("p/left.xml", ascii(xml(GameInfo.USA, line(0x400100, "90", ""))))},
            {"a patch for another version", "another version", (java.util.function.Consumer<Pack>) p -> p.files.put("p/left.xml", ascii(new String(p.files.get("p/left.xml"), StandardCharsets.UTF_8).replace("01.21", "01.20")))},
            {"a patch for another game", "known edition", (java.util.function.Consumer<Pack>) p -> p.files.put("p/left.xml", ascii(xml("CUSA00001", line(0x400100, "90", was(code(), 0x100, 1)))))},
            {"patches for two editions", "more than one edition", (java.util.function.Consumer<Pack>) p -> p.files.put("p/left.xml", ascii(xml(GameInfo.EUROPE, line(0x400100, "90", was(code(), 0x100, 1)))))},
            {"a patch with an entity", "declarations", (java.util.function.Consumer<Pack>) p -> p.files.put("p/left.xml", ascii("<!DOCTYPE x [<!ENTITY a \"b\">]>" + new String(p.files.get("p/left.xml"), StandardCharsets.UTF_8)))},
            {"a patch that is no XML", "XML", (java.util.function.Consumer<Pack>) p -> p.files.put("p/left.xml", ascii("<Patch>"))},
            {"a patch in another encoding", "UTF-8", (java.util.function.Consumer<Pack>) p -> p.files.put("p/left.xml", new String(p.files.get("p/left.xml"), StandardCharsets.UTF_8).getBytes(StandardCharsets.UTF_16))},
        };
        bad[19] = new Object[] {"an unknown field after an allowed one", "unknown field", bad[19][2]};
        for (Object[] b : bad) {
            Pack p = new Pack();
            @SuppressWarnings("unchecked") java.util.function.Consumer<Pack> change = (java.util.function.Consumer<Pack>) b[2];
            change.accept(p);
            refused("package with " + b[0], (String) b[1], () -> ModPackage.unpack(p.zip(zip), dir));
            check(!dir.exists(), "package with " + b[0] + ": nothing left behind");
        }
        Pack swapped = new Pack();
        swapped.zip(zip);
        String said = swapped.manifest();
        swapped.files.put("new/two.igz", new byte[5001]);
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) { Pack.put(z, "mod.json", ascii(said)); for (Map.Entry<String, byte[]> f : swapped.files.entrySet()) Pack.put(z, f.getKey(), f.getValue()); }
        refused("package with another content", "wrong content", () -> ModPackage.unpack(zip, dir));
        refused("a ZIP without a mod", "no mod.json", () -> { try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) { Pack.put(z, "a.txt", ascii("a")); } ModPackage.unpack(zip, dir); });
        refused("no ZIP at all", "ZIP", () -> ModPackage.unpack(write(zip, ascii("hello")), dir));
        refused("a mod of another format", "OCTR Mod Package 2", () -> { try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(zip))) { Pack.put(z, "mod.json", ascii("{\"format\":1}")); } ModPackage.unpack(zip, dir); });

        Properties p = new Properties();
        ModPackage.save(p, "a", "x", "1"); ModPackage.save(p, "a-b", "x", "2");
        check(ModPackage.saved(p, "a").equals(Map.of("x", "1")), "saved options: each mod's own");
        ModPackage.forget(p, "a");
        check(p.size() == 1 && ModPackage.saved(p, "a-b").equals(Map.of("x", "2")), "saved options: forgotten with their mod only");
    }

    static void building(File t) throws Exception {
        File game = new File(t, "g/game"), dir = new File(t, "g/mod"), made = new File(t, "g/made"), work = new File(t, "g/work");
        byte[] elf = eboot(), pak = archive();
        write(new File(game, "eboot.bin"), elf); write(new File(game, "archives/meter.pak"), pak);
        String sha = ModPackage.sha(elf);
        ModBuild.Game files = p -> { File f = new File(game, p); return f.isFile() ? new FileInputStream(f) : null; };
        ModPackage m = ModPackage.unpack(new Pack().zip(new File(t, "g/m.zip")), dir).pack;

        Map<String, String> v = m.chosen(set());
        String key = ModBuild.key(m, v, sha);
        check(!ModBuild.ready(made, key), "made: not before");
        ModBuild.make(m, dir, v, GameInfo.USA, sha, files, made, work);
        check(ModBuild.ready(made, key) && !work.exists() && !new File(made.getPath() + ".new").exists(), "made: and nothing left over");
        List<Mods.Write> w = Mods.readPatch(ModBuild.writes(made));
        check(w.size() == 1 && w.get(0).offset == 0x100 && hex(w.get(0).data).equals("9090") && Mods.base == 0x400000L, "made: the write, from the image's start");
        Map<String, File> ar = ModBuild.archives(made);
        check(ar.keySet().equals(java.util.Set.of("meter.pak")) && ar.get("meter.pak").getName().equals(ModPackage.sha(ascii("/app0/archives/meter.pak")) + ".bbpatch"), "made: the archive's patch, named as OCTR names it");
        ModArchive a = open(write(new File(t, "g/seen"), seen(pak, Files.readAllBytes(ar.get("meter.pak").toPath()), "/app0/archives/meter.pak")));
        check(new String(a.extract(1), StandardCharsets.UTF_8).equals("the new picture") && Arrays.equals(a.extract(2), karts()), "made: the picture the options ask for, alone");

        Map<String, String> v2 = m.chosen(set("place", "right", "big", "true"));
        check(!ModBuild.ready(made, ModBuild.key(m, v2, sha)) && !ModBuild.ready(made, ModBuild.key(m, v, ModPackage.sha(pak))), "made again for other options, or another game");
        ModBuild.make(m, dir, v2, GameInfo.USA, sha, files, made, work);
        w = Mods.readPatch(ModBuild.writes(made));
        check(w.size() == 3 && w.get(1).offset == 0x3000 && hex(w.get(1).data).equals("0102030405") && w.get(2).offset == 0x300, "other options: also in the room after the code");
        a = open(write(new File(t, "g/seen"), seen(pak, Files.readAllBytes(ModBuild.archives(made).get("meter.pak").toPath()), "/app0/archives/meter.pak")));
        check(new String(a.extract(1), StandardCharsets.UTF_8).equals("the new picture") && Arrays.equals(a.extract(2), new byte[5000]), "other options: both pictures");
        check(Arrays.equals(elf, Files.readAllBytes(new File(game, "eboot.bin").toPath())) && Arrays.equals(pak, Files.readAllBytes(new File(game, "archives/meter.pak").toPath())), "the game's files are unchanged");

        // What does not match is refused, and what was made before stays.
        String kept = ModBuild.key(m, v2, sha);
        refused("the other edition", GameInfo.USA, () -> ModBuild.make(m, dir, v, GameInfo.EUROPE, sha, files, made, work));
        refused("an executable that changed", "eboot.bin", () -> ModBuild.make(m, dir, v, GameInfo.USA, ModPackage.sha(pak), files, made, work));
        byte[] other = elf.clone();
        int at = find(other, Arrays.copyOfRange(code(), 0xf0, 0x130)) + 0x10;
        other[at] ^= 1;
        write(new File(game, "eboot.bin"), other);
        refused("other code at the place", "0x400100", () -> ModBuild.make(m, dir, v, GameInfo.USA, ModPackage.sha(other), files, made, work));
        write(new File(game, "eboot.bin"), elf);
        write(new File(game, "archives/meter.pak"), changed(pak));
        refused("another picture in the archive", NAMES[1], () -> ModBuild.make(m, dir, v, GameInfo.USA, sha, files, made, work));
        new File(game, "archives/meter.pak").delete();
        refused("no such archive", "meter.pak", () -> ModBuild.make(m, dir, v, GameInfo.USA, sha, files, made, work));
        write(new File(game, "archives/meter.pak"), pak);
        Pack wrongName = new Pack();
        wrongName.index = 4;
        File dir2 = new File(t, "g/mod2");
        ModPackage m2 = ModPackage.unpack(wrongName.zip(new File(t, "g/m.zip")), dir2).pack;
        refused("another picture at that number", NAMES[4], () -> ModBuild.make(m2, dir2, m2.chosen(set()), GameInfo.USA, sha, files, made, work));
        Files.write(m.file(dir, "new/one.igz").toPath(), ascii("the bad picture"));
        refused("a file of the mod changed after it was added", "changed", () -> ModBuild.make(m, dir, v, GameInfo.USA, sha, files, made, work));
        Files.write(m.file(dir, "p/left.xml").toPath(), ascii("x"));
        refused("a patch of the mod changed after it was added", "wrong content", () -> ModBuild.make(m, dir, v, GameInfo.USA, sha, files, made, work));
        check(ModBuild.ready(made, kept) && !new File(made.getPath() + ".new").exists() && !work.exists(), "after all of these: the last good one is still there, nothing else");

        // Long writes are cut for the loader, never through a pointer.
        byte[] big = new byte[10000];
        new java.util.Random(1).nextBytes(big);
        List<Mods.Write> cut = ModBuild.split(0x1003, big, "x");
        long next = 0x1003;
        ByteArrayOutputStream back = new ByteArrayOutputStream();
        boolean fits = true;
        for (Mods.Write x : cut) { fits &= x.offset == next && x.data.length <= 4096 && (x.offset == 0x1003 || x.offset % 8 == 0); next += x.data.length; back.write(x.data); }
        check(fits && cut.size() == 3 && Arrays.equals(back.toByteArray(), big), "a long write in pieces");

        // Every kind of value.
        String[][] kinds = {{"bytes16", "0x1234", "3412"}, {"bytes32", "305419896", "78563412"}, {"bytes64", "0xffffffffffffffff", "ffffffffffffffff"}, {"float32", "1.5", "0000c03f"}, {"float64", "-2", "00000000000000c0"}, {"utf8", "ab", "616200"}, {"utf16", "a", "61000000"}};
        for (String[] k : kinds) {
            List<ModPackage.Change> c = ModPackage.changes(ascii(xml(GameInfo.USA, "<Line Type=\"" + k[0] + "\" Address=\"0x400000\" Value=\"" + k[1] + "\" Signature=\"??\"/>")));
            check(hex(c.get(0).value).equals(k[2]), "value " + k[0] + ": " + hex(c.get(0).value));
        }
        for (String[] k : new String[][] {{"bytes16", "0x12345"}, {"bytes", "123"}, {"bytes", "zz"}, {"bytes", ""}, {"mask", "1"}})
            refused("value " + k[0] + " " + k[1], "0x400000", () -> ModPackage.changes(ascii(xml(GameInfo.USA, "<Line Type=\"" + k[0] + "\" Address=\"0x400000\" Value=\"" + k[1] + "\" Signature=\"??\"/>"))));
    }
    static int find(byte[] in, byte[] what) { for (int i = 0; ; ++i) if (Arrays.equals(Arrays.copyOfRange(in, i, i + what.length), what)) return i; }
    static byte[] changed(byte[] pak) { byte[] b = pak.clone(); b[find(b, Arrays.copyOfRange(contents()[1], 65536 + 100, 65536 + 200))] ^= 1; return b; }

    static Mods.Mod mod(String id, String... archives) { Mods.Mod m = new Mods.Mod(); m.id = id; for (String a : archives) m.brings.edits.put(a + "/1", "x"); return m; }
    static File patch(File f, long at) throws Exception { Mods.Write w = new Mods.Write(); w.offset = at; w.data = new byte[4]; Mods.writePatch(f, 0x400000, List.of(w)); return f; }
    static void places(File t) throws Exception {
        File root = new File(t, "root"), zip = new File(t, "z.zip"), adding = new File(root, Mods.ADDING);
        check(GameLocator.APP_FOLDERS.contains(Mods.ADDING) && GameLocator.APP_FOLDERS.contains(Mods.ADDING + ".old"), "game search: the folder for adding is the app's");
        ModPackage.Added a = ModPackage.unpack(new Pack().zip(zip), adding);
        File place = Mods.place(root, a, GameInfo.EUROPE);
        check(place.equals(new File(root, "mods/test-meter")), "place: by the edition of its patches, not the game in use");
        check(Mods.installed(place) == null, "place: free");
        Mods.add(root, a, place);
        check("1.2.0".equals(Mods.installed(place)) && !adding.exists(), "added");
        Pack p = new Pack();
        p.version = "1.3.0";
        Mods.add(root, ModPackage.unpack(p.zip(zip), adding), place);
        check("1.3.0".equals(Mods.installed(place)) && !adding.exists() && !new File(root, Mods.ADDING + ".old").exists(), "replaced by another version, nothing left over");
        File own = write(new File(root, "mods/unlock-everything/mod.json"), ascii("{\"format\":1}"));
        p.id = "unlock-everything";
        ModPackage.Added b = ModPackage.unpack(p.zip(zip), adding);
        try { Mods.add(root, b, Mods.place(root, b, GameInfo.USA)); check(false, "a mod of this project replaced"); } catch (Exception e) { check(Files.readAllBytes(own.toPath()).length == 12, "a mod of this project is never replaced"); }
        new File(root, "mods/.hidden").mkdirs();
        check(Mods.modDirs(root, GameInfo.USA).size() == 2, "list: no hidden folders");

        Mods.Mod x = mod("x", "race.pak"), y = mod("y", "race.pak", "hub.pak"), z = mod("z", "hub.pak");
        check(Mods.clash(x, y) != null && Mods.clash(y, z) != null && Mods.clash(x, z) == null, "together: not two that change the same part of an archive");
        z.conflicts.add("x");
        check(Mods.clash(x, z) != null && Mods.clash(z, x) != null, "together: not where either names the other");
        Mods.Mod f = mod("f"), g = mod("g"), h = mod("h");
        f.patch = patch(new File(t, "f"), 0x100); g.patch = patch(new File(t, "g1"), 0x102); h.patch = patch(new File(t, "h"), 0x104);
        check(Mods.clash(f, g) != null && Mods.clash(f, h) == null, "together: not two that change the same bytes");
    }
}

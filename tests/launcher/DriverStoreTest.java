package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Properties;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Checking and installing a driver package (DriverStore.java): what is accepted, every kind of damaged or hostile archive refused
 *  with nothing left on disk, installing all or nothing, removing, clearing up after a stop. Synthetic libraries only.
 *  Run: tests/launcher/run.sh */
public class DriverStoreTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    /** A 64-bit ELF library with one exported symbol, its needed libraries and some text, as small as the readers accept. */
    static byte[] elf(int machine, String export, String text, String... needed) {
        StringBuilder names = new StringBuilder("\0" + export + "\0");
        int[] at = new int[needed.length];
        for (int i = 0; i < needed.length; ++i) { at[i] = names.length(); names.append(needed[i]).append('\0'); }
        byte[] str = names.toString().getBytes(StandardCharsets.ISO_8859_1), body = ("\0" + text + "\0").getBytes(StandardCharsets.ISO_8859_1);
        int sym = 64, dyn = sym + 48, strAt = dyn + 16 * (needed.length + 1), textAt = strAt + str.length, sh = (textAt + body.length + 7) & ~7;
        ByteBuffer b = ByteBuffer.allocate(sh + 4 * 64).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[] {0x7f, 'E', 'L', 'F', 2, 1, 1});
        b.putShort(16, (short) 3).putShort(18, (short) machine).putLong(0x28, sh).putShort(0x3a, (short) 64).putShort(0x3c, (short) 4);
        b.putInt(sym + 24, 1).putShort(sym + 24 + 6, (short) 1);
        for (int i = 0; i < needed.length; ++i) b.putLong(dyn + 16 * i, 1).putLong(dyn + 16 * i + 8, at[i]);
        System.arraycopy(str, 0, b.array(), strAt, str.length);
        System.arraycopy(body, 0, b.array(), textAt, body.length);
        section(b, sh + 64, 11, sym, 48, 3); section(b, sh + 128, 6, dyn, 16 * (needed.length + 1), 3); section(b, sh + 192, 3, strAt, str.length, 0);
        return b.array();
    }
    private static void section(ByteBuffer b, int at, int type, int off, int size, int link) { b.putInt(at + 4, type).putLong(at + 0x18, off).putLong(at + 0x20, size).putInt(at + 0x28, link); }
    static byte[] turnip(String mesa, String... gpus) {
        StringBuilder s = new StringBuilder("turnip Mesa driver\0Mesa " + mesa + "\0");
        for (String g : gpus) s.append(g).append('\0');
        return elf(183, "HMI", s.toString(), "libc.so", "liblog.so", "libhardware.so");
    }
    static byte[] zip(Object... nameAndBytes) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(o)) {
            for (int i = 0; i < nameAndBytes.length; i += 2) {
                z.putNextEntry(new ZipEntry((String) nameAndBytes[i]));
                Object b = nameAndBytes[i + 1];
                z.write(b instanceof String ? ((String) b).getBytes(StandardCharsets.UTF_8) : (byte[]) b);
                z.closeEntry();
            }
        }
        return o.toByteArray();
    }
    static final String META = "{\"schemaVersion\":1,\"name\":\"Turnip R9\",\"description\":\"d\",\"author\":\"someone\",\"packageVersion\":\"1\",\"vendor\":\"Mesa\",\"driverVersion\":\"Vulkan 1.4.1\",\"minApi\":27,\"libraryName\":\"vulkan.ad07XX.so\"}";

    static void refused(String what, String name, byte[] data, String why) {
        try { DriverStore.open(name, data); check(false, what + ": accepted"); }
        catch (IOException e) { check(e.getMessage() != null && e.getMessage().contains(why), what + ": " + e.getMessage()); }
    }
    static int count(File f) { File[] in = f.listFiles(); int n = 0; if (in != null) for (File x : in) n += 1 + count(x); return n; }

    public static void main(String[] args) throws Exception {
        L.useForTest("en", null);
        byte[] lib = turnip("26.2.3", "FD740", "FD750", "Adreno (TM) 830"), good = zip("meta.json", META, "vulkan.ad07XX.so", lib, "notes.txt", "hello");

        // ---- what is accepted
        DriverStore.Package p = DriverStore.open("x.zip", good);
        check(p.name.equals("Turnip R9") && p.version.equals("Vulkan 1.4.1") && p.author.equals("someone") && p.library.equals("vulkan.ad07XX.so") && p.entry.equals("HMI"), "facts from meta.json");
        check(p.facts.gpus.toString().equals("[740, 750, 830]") && p.facts.mesa.equals("26.2.3") && p.facts.kind.equals("turnip") && p.facts.minApi == 27 && p.facts.needs.isEmpty(), "facts from the library: " + p.facts.gpus + p.facts.mesa);
        check(Arrays.equals(p.lib, lib) && p.sha.equals(DriverStore.sha(lib)), "the library byte for byte");
        check(DriverStore.open("a.zip", zip("dir/only.so", lib)).library.equals("only.so"), "one library, no meta.json, in a folder");
        check(DriverStore.open("a.zip", zip("meta.json", "\uFEFF" + META, "vulkan.ad07XX.so", lib)).name.equals("Turnip R9"), "meta.json with a byte order mark");
        p = DriverStore.open("libvulkan_freedreno.so", lib);
        check(p.name.equals("libvulkan_freedreno.so") && p.version.equals("26.2.3"), "a bare library");
        check(DriverStore.open("تعريف.so", lib).library.equals("libvulkan_custom.so"), "a name that is not plain is not used for the file");
        check(DriverStore.open("a.zip", zip("meta.json", META.replace("Turnip R9", "a\\nb\\u202ec"), "vulkan.ad07XX.so", lib)).name.equals("a b c"), "no line ends or direction marks in a name");

        // ---- paths
        for (String bad : new String[] {"../evil.so", "a/../../evil.so", "/data/evil.so", "a\\..\\evil.so", "C:/evil.so", "./evil.so", "a//evil.so"})
            refused("path " + bad, "a.zip", zip("meta.json", META, "vulkan.ad07XX.so", lib, bad, lib), "unsafe path");
        refused("unsafe path of a file that is not used", "a.zip", zip("vulkan.ad07XX.so", lib, "../readme.txt", "x"), "unsafe path");
        refused("libraryName that is a path", "a.zip", zip("meta.json", META.replace("vulkan.ad07XX.so", "../../x.so"), "x.so", lib), "no driver library");

        // ---- archives that are broken or too much
        refused("the same name twice", "a.zip", zip("meta.json", META, "vulkan.ad07XX.so", lib, "x/vulkan.ad07XX.so", lib), "twice");
        refused("cut off at the end", "a.zip", Arrays.copyOf(good, good.length - 30), "incomplete");
        refused("cut off in the middle", "a.zip", Arrays.copyOf(good, good.length / 2), "incomplete");
        byte[] flipped = good.clone();
        int in = -1;
        for (int i = 0; i + 16 < flipped.length && in < 0; ++i) if (new String(flipped, i, 16, StandardCharsets.ISO_8859_1).equals("vulkan.ad07XX.so")) in = i + 16;
        for (int i = in + 20; i < in + 30; ++i) flipped[i] ^= 0x55;
        refused("damaged data", "a.zip", flipped, "damaged");
        refused("meta.json that is not JSON", "a.zip", zip("meta.json", "{name:1", "vulkan.ad07XX.so", lib), "damaged");
        refused("two libraries and no meta.json", "a.zip", zip("a.so", lib, "b.so", lib), "no driver library");
        refused("no library", "a.zip", zip("meta.json", META), "no driver library");
        refused("an own C library", "a.zip", zip("meta.json", META, "vulkan.ad07XX.so", lib, "libc.so", lib), "not a driver");
        Object[] many = new Object[2 * (DriverStore.MAX_ENTRIES + 1)];
        for (int i = 0; i < many.length; i += 2) { many[i] = "f" + i; many[i + 1] = "x"; }
        refused("too many files", "a.zip", zip(many), "too large");
        refused("a file that unpacks without end", "a.zip", zip("bomb.txt", new byte[DriverStore.MAX_LIBRARY + 1], "a.so", lib), "too large");
        refused("a huge meta.json", "a.zip", zip("meta.json", new byte[DriverStore.MAX_META + 1], "a.so", lib), "too large");
        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 100000; ++i) deep.append('[');
        refused("JSON nested without end", "a.zip", zip("meta.json", deep.toString(), "a.so", lib), "damaged");

        // ---- libraries
        refused("not a library", "a.so", "hello, this is only text, long enough to hold a header of sixty-four bytes".getBytes(), "no ELF header");
        refused("another processor", "a.so", elf(62, "HMI", "turnip"), "not for 64-bit ARM");
        refused("not a driver", "a.so", elf(183, "JNI_OnLoad", "turnip"), "not a Vulkan driver");
        refused("empty", "a.so", new byte[0], "no ELF header");
        java.util.Random random = new java.util.Random(7);
        int odd = 0;
        for (int i = 0; i < 4000; ++i) { // damaged tables: a reason or a result, never another exception
            byte[] f = lib.clone();
            for (int k = 0; k < 6; ++k) f[(random.nextBoolean() ? 32 : f.length - 256) + random.nextInt(random.nextBoolean() ? 32 : 255)] = (byte) random.nextInt();
            try { DriverStore.open("a.so", f); } catch (IOException e) { if (e.getMessage() == null) ++odd; } catch (Throwable e) { ++odd; if (odd == 1) e.printStackTrace(System.out); }
        }
        check(odd == 0, "4000 damaged libraries: " + odd + " ended badly");

        // ---- installing
        File home = Files.createTempDirectory("drivers").toFile();
        try {
            p = DriverStore.open("x.zip", good);
            Properties more = new Properties();
            more.setProperty("page", "https://github.com/a/b");
            File[] seen = new File[1];
            String id = DriverStore.install(home, p, more, l -> { seen[0] = l; return l.isFile() && !DriverStore.ids(home).iterator().hasNext() ? null : "seen too early"; });
            check(id.equals("turnip-r9-" + p.sha.substring(0, 8)) && DriverStore.ids(home).toString().equals("[" + id + "]"), "installed as " + id);
            check(seen[0].getParentFile().getName().startsWith(".new-") && !seen[0].exists(), "the driver was asked before it became visible");
            File l = DriverStore.library(home, id);
            check(l != null && Arrays.equals(Files.readAllBytes(l.toPath()), lib) && count(home) == 3, "one library and its facts, nothing else (" + count(home) + ")");
            Properties q = Mods.load(new File(l.getParentFile(), DriverStore.META));
            check(q.getProperty("status").equals("untested") && q.getProperty("page").equals("https://github.com/a/b") && q.getProperty("sha256").equals(p.sha), "its facts are kept");
            check(DriverStore.facts(q).gpus.equals(p.facts.gpus) && DriverStore.facts(q).mesa.equals("26.2.3") && DriverStore.facts(new Properties()) == null, "facts read back");
            try { DriverStore.install(home, p, more, null); check(false, "installed twice"); } catch (IOException e) { check(e.getMessage().contains("already added"), "the same library again: " + e.getMessage()); }

            DriverStore.Package other = DriverStore.open("y.so", turnip("27.0.0-devel", "FD750"));
            int before = count(home);
            try { DriverStore.install(home, other, more, x -> "does not know this GPU"); check(false, "installed though refused"); } catch (IOException e) { check(e.getMessage().equals("does not know this GPU"), "the driver's own answer refuses it"); }
            check(count(home) == before, "nothing is left of a refused one");
            try { DriverStore.install(home, other, more, x -> { throw new IllegalStateException("stop"); }); check(false, "?"); } catch (IllegalStateException e) { check(count(home) == before, "nothing is left after a crash of the check"); }

            // a stop in the middle of an install, and of a removal
            new File(home, ".new-half").mkdir(); Files.write(new File(home, ".new-half/driver.so").toPath(), lib);
            Files.write(new File(home, ".new-half/" + DriverStore.META).toPath(), "library=driver.so".getBytes());
            new File(home, ".old-gone").mkdir();
            check(DriverStore.ids(home).size() == 1 && DriverStore.library(home, ".new-half") == null, "half an install is not a driver");
            String second = DriverStore.install(home, other, more, null);
            check(DriverStore.ids(home).size() == 2 && !new File(home, ".new-half").exists() && !new File(home, ".old-gone").exists(), "cleared at the next install");
            new File(home, "empty").mkdir();
            check(DriverStore.ids(home).size() == 2, "a folder without facts is not a driver");
            DriverStore.remove(home, id);
            check(DriverStore.ids(home).toString().equals("[" + second + "]") && !new File(home, id).exists(), "removed, the other stays");
            for (String bad : new String[] {"..", "../x", "", "a/b"}) try { DriverStore.remove(home, bad); check(false, "removed '" + bad + "'"); } catch (IOException e) { ++passed; }
            check(home.isDirectory() && DriverStore.ids(home).size() == 1, "no other folder touched");
            Files.write(new File(new File(home, second), DriverStore.META).toPath(), "library=../../x.so".getBytes());
            check(DriverStore.library(home, second) == null, "facts that point outside the folder are not followed");
        } finally { DriverCache.delete(home); }
        System.out.println("DriverStoreTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

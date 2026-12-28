package dev.ctrnf.testapp;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Makes the three boot files from the player's own executable, on the phone: what OCTR Nitro-Fueled's Python tools
 *  (scripts/prepare.py, link_modules.py, content_profile.py, tools/gen_import_names.py) do on a computer, byte for byte.
 *
 *  It is a linker: it reads eboot.bin and three of the game's own modules, lays their segments out in one image, notes
 *  where addresses are to be filled in, and joins imports with exports. None of the game's code is run, so the phone's
 *  processor does not matter. Nothing is decrypted: an encrypted dump is refused.
 *
 *  Plain Java over files, no Android classes: tests/launcher/BootMakerTest.java compares the result with OCTR's own. The
 *  executable and the image are mapped files, not arrays, to stay far below an app's memory limit. */
final class BootMaker {
    static final String[] MODULES = {"libc.prx", "libSceFios2.prx", "libSceNpToolkit2.prx"};
    /** Loaded images of the game without update 1.21 (OCTR scripts/game_check.py). */
    private static final List<String> OLD_IMAGES = Arrays.asList(
        "a9cdc80f2170624e08bdddab128fc9cdaf5c71aa90c00fc669d830e366ba6833", "da391ad520838261ec4421636afd4bd1d178ee63623333b035e42fc219f1f855");
    /** The one import of 1.21 that no list names (libSceDiscMap); OCTR writes it as "?" too. */
    private static final String UNNAMED = "fJgP+wqifno";
    private static final long MAX_IMAGE = 512L << 20;
    private static final long LOAD = 1, DYNAMIC = 2, TLS = 7, SCE_DYNLIB = 0x61000000L, SCE_PROCPARAM = 0x61000001L, SCE_RELRO = 0x61000010L;

    /** The game's files are not what the maker can work with; the message is technical and in English. */
    static final class BadGame extends IOException {
        /** "damaged" (or encrypted), "old" (without update 1.21) or "unknown" (another build: some imports have no name). */
        final String kind;
        BadGame(String kind, String why) { super(why); this.kind = kind; }
    }
    private static BadGame bad(String why) { return new BadGame("damaged", why); }

    // ---- reading a SELF or an ELF ----

    static final class Segment { long type, flags, offset, vaddr, filesz, memsz, align; }

    /** An executable or module: its program headers, and its bytes at ELF file offsets, whatever the wrapper. */
    static final class Elf {
        final String name;
        final long entry;
        final List<Segment> segments = new ArrayList<>();
        private final ByteBuffer raw;
        private final List<long[]> covered = new ArrayList<>(); // ELF offset, offset in the file, size

        Elf(String name, ByteBuffer raw) throws BadGame {
            this.name = name;
            this.raw = raw.order(ByteOrder.LITTLE_ENDIAN);
            if (raw.limit() == 0) throw bad(name + " is empty");
            if (raw.limit() < 64) throw bad(name + " is too short");
            int magic = raw.getInt(0), count = 0;
            long base = 0;
            if (magic == 0x1d3d154f) { count = raw.getShort(24) & 0xffff; base = 32 + count * 32L; }
            else if (magic != 0x464c457f) throw bad(name + " is neither a SELF nor an ELF (encrypted or damaged)");
            check(base, 64);
            int b = (int) base;
            if (raw.getInt(b) != 0x464c457f || raw.getShort(b + 4) != 0x0102 || raw.get(b + 6) != 1 || raw.getShort(b + 18) != 62) throw bad(name + " is not an x86-64 ELF");
            entry = raw.getLong(b + 24);
            long phoff = raw.getLong(b + 32);
            int size = raw.getShort(b + 54) & 0xffff, n = raw.getShort(b + 56) & 0xffff;
            if (size != 56 || n == 0 || n >= 256 || phoff < 0 || phoff > MAX_IMAGE) throw bad(name + ": unsupported program headers");
            check(base + phoff, n * 56L);
            for (int i = 0; i < n; ++i) {
                int at = (int) (base + phoff) + i * 56;
                Segment s = new Segment();
                s.type = raw.getInt(at) & 0xffffffffL; s.flags = raw.getInt(at + 4) & 0xffffffffL;
                s.offset = raw.getLong(at + 8); s.vaddr = raw.getLong(at + 16);
                s.filesz = raw.getLong(at + 32); s.memsz = raw.getLong(at + 40); s.align = raw.getLong(at + 48);
                for (long v : new long[] {s.offset, s.vaddr, s.filesz, s.memsz}) if (v < 0 || v > (1L << 40)) throw bad(name + ": bad program header");
                segments.add(s);
            }
            if (magic == 0x464c457f) { covered.add(new long[] {0, 0, raw.limit()}); return; }
            covered.add(new long[] {0, base, phoff + n * 56L});
            for (int i = 0; i < count; ++i) {
                int at = 32 + i * 32;
                long flags = raw.getLong(at), off = raw.getLong(at + 8), len = raw.getLong(at + 16), mem = raw.getLong(at + 24);
                if ((flags & 0x800) == 0) continue;
                if ((flags & 10) != 0) throw bad(name + ": encrypted or compressed segment");
                int k = (int) (flags >> 20) & 4095;
                if (k >= n) throw bad(name + ": invalid segment index");
                Segment s = segments.get(k);
                if (len != s.filesz || len != mem) throw bad(name + ": unsupported segment layout");
                check(off, len);
                covered.add(new long[] {s.offset, off, len});
            }
            for (Segment s : segments)
                if (s.filesz > 0 && (s.type == LOAD || s.type == DYNAMIC || s.type == SCE_DYNLIB || s.type == SCE_RELRO)) where(s.offset, s.filesz);
        }
        private void check(long at, long n) throws BadGame {
            if (at < 0 || n < 0 || at + n > raw.limit()) throw bad(name + " is cut short");
        }
        /** Where n bytes at an ELF offset are in the file. */
        private int where(long offset, long n) throws BadGame {
            if (offset >= 0 && n >= 0) for (long[] c : covered) if (c[0] <= offset && offset + n <= c[0] + c[2]) { check(c[1] + offset - c[0], n); return (int) (c[1] + offset - c[0]); }
            throw bad(name + ": a needed part is missing");
        }
        /** The plain ELF inside the wrapper, as OCTR's prepare.py writes it (eboot.elf): gaps are zeros. */
        void write(File to) throws IOException {
            long end = 0;
            for (Segment s : segments) end = Math.max(end, s.offset + s.filesz);
            if (end > MAX_IMAGE) throw bad(name + " is too large");
            try (RandomAccessFile o = new RandomAccessFile(to, "rw")) {
                o.setLength(0);
                o.setLength(end);
                for (long[] c : covered) {
                    ByteBuffer v = view(c[0], Math.min(c[2], end - c[0]));
                    o.getChannel().position(c[0]);
                    while (v.hasRemaining()) o.getChannel().write(v);
                }
                o.getFD().sync();
            }
        }
        /** n bytes at an ELF offset, as a little-endian view. */
        ByteBuffer view(long offset, long n) throws BadGame {
            ByteBuffer v = raw.duplicate();
            int at = where(offset, n);
            v.limit(at + (int) n).position(at);
            return v.slice().order(ByteOrder.LITTLE_ENDIAN);
        }
        Segment first(long type) {
            for (Segment s : segments) if (s.type == type) return s;
            return null;
        }
        List<Segment> loads() {
            List<Segment> out = new ArrayList<>();
            for (Segment s : segments) if (s.type == LOAD || s.type == SCE_RELRO) out.add(s);
            return out;
        }
        long imageSize() throws BadGame {
            long size = 0;
            for (Segment s : loads()) {
                if (s.filesz > s.memsz) throw bad(name + ": segment larger in the file than in memory");
                size = Math.max(size, s.vaddr + s.memsz);
            }
            if (size == 0 || size > MAX_IMAGE) throw bad(name + ": invalid memory image");
            return size;
        }
        boolean mapped(long address, long n) {
            for (Segment s : loads()) if (s.vaddr <= address && address + n <= s.vaddr + s.memsz) return true;
            return false;
        }
    }

    private static final class Symbol { String name; int type, binding, section; long value, size; }

    /** The dynamic tables of an executable or module. */
    private static final class Dynamic {
        final Elf elf;
        final Map<Long, Long> tags = new HashMap<>();
        final Map<String, String> libraries = new HashMap<>(), modules = new HashMap<>(); // id in symbol names -> name and version
        final List<Symbol> symbols = new ArrayList<>();
        private final ByteBuffer strings;
        private final ByteBuffer blob;

        Dynamic(Elf elf) throws BadGame {
            this.elf = elf;
            Segment d = need(DYNAMIC), l = need(SCE_DYNLIB);
            ByteBuffer v = elf.view(d.offset, d.filesz);
            List<long[]> list = new ArrayList<>();
            for (int at = 0; at + 16 <= v.limit() && v.getLong(at) != 0; at += 16) { list.add(new long[] {v.getLong(at), v.getLong(at + 8)}); tags.put(v.getLong(at), v.getLong(at + 8)); }
            blob = elf.view(l.offset, l.filesz);
            strings = part(0x61000035L, 0x61000037L);
            for (long[] t : list) {
                boolean library = t[0] == 0x61000013L || t[0] == 0x61000015L;
                if (!library && t[0] != 0x6100000dL && t[0] != 0x6100000fL) continue;
                String id = encodeId(t[1] >>> 48), what = string(t[1] & 0xffffffffL) + "\0" + ((t[1] >>> 32) & 0xffff);
                String was = (library ? libraries : modules).put(id, what);
                if (was != null && !was.equals(what)) throw bad(elf.name + ": conflicting library ids");
            }
            ByteBuffer s = part(0x61000039L, 0x6100003fL);
            if (s.limit() % 24 != 0) throw bad(elf.name + ": bad symbol table size");
            for (int at = 0; at < s.limit(); at += 24) {
                Symbol x = new Symbol();
                x.name = string(s.getInt(at) & 0xffffffffL);
                int info = s.get(at + 4) & 0xff;
                x.type = info & 15; x.binding = info >> 4; x.section = s.getShort(at + 6) & 0xffff;
                x.value = s.getLong(at + 8); x.size = s.getLong(at + 16);
                symbols.add(x);
            }
        }
        private Segment need(long type) throws BadGame {
            Segment s = elf.first(type);
            if (s == null) throw bad(elf.name + ": no dynamic tables");
            return s;
        }
        private ByteBuffer part(long offsetTag, long sizeTag) throws BadGame {
            Long at = tags.get(offsetTag), n = tags.get(sizeTag);
            if (at == null || n == null || at < 0 || n < 0 || at + n > blob.limit()) throw bad(elf.name + ": bad dynamic table");
            ByteBuffer v = blob.duplicate();
            v.limit((int) (at + n)).position((int) (long) at);
            return v.slice().order(ByteOrder.LITTLE_ENDIAN);
        }
        private String string(long at) throws BadGame {
            int end = (int) Math.min(at, strings.limit());
            while (end < strings.limit() && strings.get(end) != 0) ++end;
            if (at >= strings.limit() || end == strings.limit()) throw bad(elf.name + ": bad string");
            byte[] b = new byte[end - (int) at];
            for (int i = 0; i < b.length; ++i) b[i] = strings.get((int) at + i);
            return new String(b, StandardCharsets.US_ASCII);
        }
        /** {NID, library and version, module and version} of a name like "NID#lib#module"; null for a plain name. */
        String[] identity(String name) throws BadGame {
            String[] p = name.split("#", -1);
            if (p.length != 3) return null;
            String lib = libraries.get(p[1]), mod = modules.get(p[2]);
            if (lib == null || mod == null) throw bad(elf.name + ": unknown library in " + name);
            return new String[] {p[0], lib, mod};
        }
        /** Calls back for each relocation: target, kind, symbol, addend. */
        void relocations(Relocation r) throws BadGame {
            for (long[] t : new long[][] {{0x61000029L, 0x6100002dL}, {0x6100002fL, 0x61000031L}}) {
                ByteBuffer v = part(t[0], t[1]);
                if (v.limit() % 24 != 0) throw bad(elf.name + ": bad relocation table size");
                for (int at = 0; at < v.limit(); at += 24) {
                    long target = v.getLong(at), info = v.getLong(at + 8), symbol = info >>> 32;
                    if (!elf.mapped(target, 8)) throw bad(elf.name + ": relocation outside the image");
                    if (symbol >= symbols.size()) throw bad(elf.name + ": bad relocation symbol");
                    r.at(target, (int) info, (int) symbol, v.getLong(at + 16));
                }
            }
        }
    }
    private interface Relocation { void at(long target, int kind, int symbol, long addend) throws BadGame; }

    private static String key(String[] identity) { return identity == null ? null : String.join("\0", identity); }
    private static String bare(String versioned) { return versioned.substring(0, versioned.indexOf('\0')); }

    static String encodeId(long v) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+-";
        StringBuilder s = new StringBuilder();
        do { s.insert(0, alphabet.charAt((int) (v & 63))); v >>>= 6; } while (v != 0);
        return s.toString();
    }
    /** The PS4's id of a function name. */
    static String nid(String name) {
        try {
            MessageDigest d = MessageDigest.getInstance("SHA-1");
            d.update(name.getBytes(StandardCharsets.US_ASCII));
            byte[] h = d.digest(new byte[] {0x51, (byte) 0x8d, 0x64, (byte) 0xa6, 0x35, (byte) 0xde, (byte) 0xd8, (byte) 0xc1, (byte) 0xe6, (byte) 0xb0, 0x39, (byte) 0xb1, (byte) 0xc3, (byte) 0xe5, 0x52, 0x30}), r = new byte[8];
            for (int i = 0; i < 8; ++i) r[i] = h[7 - i];
            return java.util.Base64.getEncoder().withoutPadding().encodeToString(r).replace('/', '-');
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    /** End of the executable segment once it reaches the next one (OCTR's area for mod code), or -1. */
    static long codeExtension(Elf elf) {
        for (Segment s : elf.loads()) {
            if (s.type != LOAD || (s.flags & 1) == 0) continue;
            long end = s.vaddr + s.memsz, next = Long.MAX_VALUE;
            for (Segment o : elf.loads()) if (o.vaddr >= end) next = Math.min(next, o.vaddr);
            return next == Long.MAX_VALUE || next - end > CODE_AREA_MAX || next % 0x4000 != 0 ? -1 : next;
        }
        return -1;
    }
    private static final long CODE_AREA_MAX = 1 << 20;

    // ---- making ----

    /** What was made. */
    static final class Result {
        final Map<String, String> sha = new LinkedHashMap<>(); // file name -> SHA-256
        int imports, named;
    }

    static ByteBuffer map(File f) throws IOException {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            if (r.length() > MAX_IMAGE) throw bad(f.getName() + " is too large");
            return r.length() == 0 ? ByteBuffer.allocate(0) : r.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, r.length());
        }
    }

    /** eboot and modules (in MODULES' order) are only read. sfo: the values of param.sfo. names: import-symbols.txt.
     *  addons: an earlier content.bin of this edition, whose add-on list is kept, or null. work: a scratch file, removed.
     *  Writes boot-linked.bin, import_names.txt and content.bin into out. */
    static Result make(File eboot, File[] modules, Map<String, Object> sfo, String names, byte[] addons, File work, File out) throws IOException {
        Result result = new Result();
        List<Elf> elves = new ArrayList<>();
        elves.add(new Elf("eboot.bin", map(eboot)));
        for (int i = 0; i < MODULES.length; ++i) elves.add(new Elf(MODULES[i], map(modules[i])));
        long[] base = new long[elves.size()], size = new long[elves.size()];
        long total = 0;
        for (int i = 0; i < base.length; ++i) {
            base[i] = (total + 65535) & ~65535L;
            size[i] = elves.get(i).imageSize();
            total = base[i] + size[i];
        }
        if (total > MAX_IMAGE) throw bad("the linked image is too large");
        try (RandomAccessFile scratch = new RandomAccessFile(work, "rw")) {
            scratch.setLength(0);
            scratch.setLength(total); // zeros
            ByteBuffer image = scratch.getChannel().map(FileChannel.MapMode.READ_WRITE, 0, total).order(ByteOrder.LITTLE_ENDIAN);
            link(elves, base, size, image, sfo, names, addons, out, result);
        } finally { work.delete(); }
        return result;
    }

    /** A growing list of numbers in blocks, so that growing never needs a second copy of it all (there are over a million). */
    private static final class Longs {
        final List<long[]> blocks = new ArrayList<>(); int n;
        void add(long... x) {
            for (long y : x) { if (n % 65536 == 0) blocks.add(new long[65536]); blocks.get(n / 65536)[n++ % 65536] = y; }
        }
    }

    private static void link(List<Elf> elves, long[] base, long[] size, ByteBuffer image, Map<String, Object> sfo, String nameList, byte[] addons, File out, Result result) throws IOException {
        Elf main = elves.get(0);
        if (!main.mapped(main.entry, 1)) throw bad("eboot.bin: the entry point is outside the image");
        for (int i = 0; i < elves.size(); ++i) for (Segment s : elves.get(i).loads()) {
            ByteBuffer to = image.duplicate();
            to.position((int) (base[i] + s.vaddr));
            to.put(elves.get(i).view(s.offset, s.filesz));
        }
        String loaded = sha(image, (int) size[0]);
        if (OLD_IMAGES.contains(loaded)) throw new BadGame("old", "eboot.bin is the game's without update 1.21");

        Longs relocs = new Longs(), table = new Longs(), segments = new Longs();
        Map<String, Integer> imports = new LinkedHashMap<>(); // identity -> number, in the order first met
        List<String> names = new ArrayList<>();
        long extended = codeExtension(main);
        Map<String, long[]> exports = new HashMap<>();
        Map<String, List<long[]>> byNid = new HashMap<>();
        List<Dynamic> all = new ArrayList<>();
        for (Elf e : elves) all.add(new Dynamic(e));
        long tlsModule = 2;
        for (int k = 0; k < elves.size(); ++k) {
            final Elf e = elves.get(k);
            final Dynamic d = all.get(k);
            final long at = base[k];
            final boolean program = k == 0;
            for (Segment s : e.loads()) {
                long mem = program && extended >= 0 && s.type == LOAD && (s.flags & 1) != 0 ? extended - s.vaddr : s.memsz;
                segments.add(at + s.vaddr, mem, (s.flags & 1) != 0 ? s.flags : s.flags | 2);
            }
            Segment tls = e.first(TLS);
            if (tls != null && (tls.filesz > tls.memsz || (program ? tls.memsz > (1 << 20) || tls.vaddr + tls.filesz > size[0] : !e.mapped(tls.vaddr, tls.memsz)))) throw bad(e.name + ": unsupported thread storage");
            final long module = program || tls == null ? 0 : tlsModule++;
            // The program's symbols are told apart by their number, as OCTR's prepare.py does; the modules' by identity.
            final Map<Integer, Integer> bySymbol = new HashMap<>();
            d.relocations((target, kind, number, addend) -> {
                Symbol s = d.symbols.get(number);
                if (kind == 8) { relocs.add(at + target, 0, at + addend, 0); return; }
                if (kind == 16 && !program) {
                    if (!s.name.isEmpty() || s.type != 3 || addend != 0 || module == 0) throw bad(e.name + ": unsupported thread storage relocation");
                    image.putLong((int) (at + target), module);
                    return;
                }
                if (kind != 1 && kind != 6 && kind != 7) throw bad(e.name + ": unsupported relocation " + kind);
                if (s.section == 0xfff1) { image.putLong((int) (at + target), s.value + addend); return; }
                if (s.section != 0) { relocs.add(at + target, 0, at + s.value + addend, 0); return; }
                String[] id = d.identity(s.name);
                if (!program && id == null && s.binding == 2) { image.putLong((int) (at + target), 0); return; } // weak and absent
                int as = s.type == 1 ? 2 : 1;
                if ((as == 1 && addend != 0) || addend < 0 || addend >= 4096) throw bad(e.name + ": unsupported import addend");
                Integer n = program ? bySymbol.get(number) : imports.get(key(id));
                if (n == null) {
                    if (!program && id == null) throw bad(e.name + ": unnamed import");
                    n = names.size();
                    names.add(id == null ? s.name : id[0] + "#" + bare(id[1]));
                    imports.put(key(id), n);
                    bySymbol.put(number, n);
                }
                relocs.add(at + target, as, n, addend);
            });
            if (!program) {
                for (Symbol s : d.symbols) {
                    if (s.section == 0 || (s.binding != 1 && s.binding != 2) || (s.type != 1 && s.type != 2) || s.name.isEmpty()) continue;
                    String[] id = d.identity(s.name);
                    if (id == null) continue;
                    if (!e.mapped(s.value, Math.max(1, s.size))) throw bad(e.name + ": export outside the image");
                    long[] x = {at + s.value, s.type == 1 ? 2 : 1};
                    if (exports.put(key(id), x) != null) throw bad(e.name + ": ambiguous export");
                    byNid.computeIfAbsent(id[0] + "\0" + bare(id[1]), q -> new ArrayList<>()).add(x);
                }
                Long init = d.tags.get(12L);
                table.add(at, size[k], at + (init == null ? 0 : init), tls == null ? 0 : at + tls.vaddr, tls == null ? 0 : tls.memsz, tls == null ? 0 : tls.filesz, module);
            }
            for (Segment s : e.segments) if (s.type == LOAD && (s.flags & 1) != 0) patchThreadLoads(image, (int) (at + s.vaddr), (int) (at + s.vaddr + s.filesz));
        }

        Longs bindings = new Longs();
        List<String> unresolved = new ArrayList<>();
        for (Map.Entry<String, Integer> i : imports.entrySet()) {
            long[] found = exports.get(i.getKey());
            if (found == null && i.getKey() != null) { // the console's internal C library: the game's own has the same functions
                String[] id = i.getKey().split("\0", -1);
                List<long[]> same = id[1].equals("libSceLibcInternal") ? byNid.get(id[0] + "\0libc") : null;
                if (same != null && same.size() == 1) found = same.get(0);
            }
            if (found != null) bindings.add(i.getValue(), found[0], found[1]); else unresolved.add(names.get(i.getValue()));
        }

        // names first: a build whose imports are not known is refused before anything is written
        Map<String, String> known = new HashMap<>();
        for (String line : nameList.split("\r?\n")) if (!line.isEmpty() && line.charAt(0) != '#') known.put(nid(line), line);
        StringBuilder text = new StringBuilder("# NID library symbol (generated by tools/gen_import_names.py)\n");
        for (String u : unresolved) {
            int hash = u.indexOf('#');
            String id = hash < 0 ? u : u.substring(0, hash), lib = hash < 0 || hash + 1 == u.length() ? "-" : u.substring(hash + 1), name = known.get(id);
            if (name == null && !id.equals(UNNAMED)) throw new BadGame("unknown", "no name for " + u);
            text.append(id).append(' ').append(lib).append(' ').append(name == null ? "?" : name).append('\n');
            ++result.imports;
            if (name != null) ++result.named;
        }

        Segment param = main.first(SCE_PROCPARAM), tls = main.first(TLS);
        if (param == null) throw bad("eboot.bin: no process parameters");
        try (Out o = new Out(new File(out, "boot-linked.bin"))) {
            o.ascii("BBPROBE5", 8);
            o.longs(image.limit(), main.entry, segments.n / 3, relocs.n / 4, names.size(), initEnvIsRet(all.get(1)) ? 1 : 0, param.vaddr);
            o.longs(tls == null ? 0 : tls.vaddr, tls == null ? 0 : tls.filesz, tls == null ? 0 : tls.memsz, tls == null ? 0 : tls.align);
            o.longs(table.n / 7); o.all(table);
            o.longs(bindings.n / 3); o.all(bindings);
            o.all(segments);
            for (String n : names) o.ascii(n, 128);
            o.all(relocs);
            byte[] b = new byte[1 << 20];
            ByteBuffer from = image.duplicate();
            from.position(0);
            while (from.hasRemaining()) { int n = Math.min(b.length, from.remaining()); from.get(b, 0, n); o.out.write(b, 0, n); }
            result.sha.put("boot-linked.bin", o.finish());
        }
        try (Out o = new Out(new File(out, "import_names.txt"))) { o.out.write(text.toString().getBytes(StandardCharsets.US_ASCII)); result.sha.put("import_names.txt", o.finish()); }
        try (Out o = new Out(new File(out, "content.bin"))) { o.out.write(content(sfo, addons)); result.sha.put("content.bin", o.finish()); }
    }

    /** A file written once, with its SHA-256. */
    private static final class Out implements java.io.Closeable {
        final FileOutputStream file; final DigestOutputStream digest; final OutputStream out;
        private final byte[] eight = new byte[8];
        Out(File f) throws IOException {
            file = new FileOutputStream(f);
            digest = new DigestOutputStream(file, sha256());
            out = new BufferedOutputStream(digest, 1 << 16);
        }
        void one(long v) throws IOException { for (int i = 0; i < 8; ++i) eight[i] = (byte) (v >>> (8 * i)); out.write(eight); }
        void longs(long... v) throws IOException { for (long x : v) one(x); }
        void all(Longs l) throws IOException { for (int i = 0; i < l.n; ++i) one(l.blocks.get(i / 65536)[i % 65536]); }
        void ascii(String s, int room) throws IOException {
            byte[] b = s.getBytes(StandardCharsets.US_ASCII);
            if (b.length > room || (room == 128 && b.length == room)) throw bad("name too long");
            out.write(Arrays.copyOf(b, room));
        }
        String finish() throws IOException { out.flush(); file.getFD().sync(); return hex(digest.getMessageDigest().digest()); }
        @Override public void close() throws IOException { out.close(); }
    }

    /** `mov rax, fs:[0]` becomes `mov rax, gs:[0]`: the host's C library owns FS (OCTR link_modules.py). */
    private static void patchThreadLoads(ByteBuffer image, int from, int to) {
        byte[] want = {0x64, 0x48, (byte) 0x8b, 0x04, 0x25, 0, 0, 0, 0}, b = new byte[1 << 20];
        for (int at = from; at < to; at += b.length - want.length + 1) { // blocks overlap by a pattern less one byte
            int n = Math.min(b.length, to - at);
            ByteBuffer v = image.duplicate();
            v.position(at);
            v.get(b, 0, n);
            next: for (int i = 0; i + want.length <= n; ++i) {
                if (b[i] != 0x64) continue;
                for (int j = 1; j < want.length; ++j) if (b[i + j] != want[j]) continue next;
                image.put(at + i, (byte) 0x65);
            }
            if (n < b.length) break;
        }
    }

    /** Whether libc.prx's _init_env is a bare RET (a flag of the boot file). */
    private static boolean initEnvIsRet(Dynamic libc) throws BadGame {
        String want = nid("_init_env");
        boolean ret = false;
        for (Symbol s : libc.symbols) {
            if (s.section == 0 || s.type != 2 || !s.name.split("#", 2)[0].equals(want)) continue;
            for (Segment p : libc.elf.segments)
                if (p.type == LOAD && (p.flags & 1) != 0 && p.vaddr <= s.value && s.value < p.vaddr + p.filesz) {
                    ret = s.size == 1 && (libc.elf.view(p.offset + s.value - p.vaddr, 1).get(0) & 0xff) == 0xc3;
                    break;
                }
        }
        return ret;
    }

    /** content.bin: the full game, param.sfo's four values, and the add-ons an earlier file of this edition lists. */
    static byte[] content(Map<String, Object> sfo, byte[] earlier) {
        ByteBuffer b = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
        b.put("BBCONT02".getBytes(StandardCharsets.US_ASCII)).putInt(3);
        for (int i = 1; i <= 4; ++i) { Object v = sfo.get("USER_DEFINED_PARAM_" + i); b.putInt(v instanceof Integer ? (Integer) v : 0); }
        b.putInt(0);
        if (earlier == null || earlier.length < 32) return b.array();
        int count = ByteBuffer.wrap(earlier).order(ByteOrder.LITTLE_ENDIAN).getInt(28);
        boolean same = count > 0 && count <= 64 && earlier.length == 32 + count * 20;
        for (int i = 0; same && i < 28; ++i) same = earlier[i] == b.array()[i];
        return same ? earlier.clone() : b.array();
    }

    static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    static String hex(byte[] h) {
        StringBuilder s = new StringBuilder();
        for (byte b : h) s.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        return s.toString();
    }
    private static String sha(ByteBuffer image, int n) {
        ByteBuffer v = image.duplicate();
        v.limit(n).position(0);
        MessageDigest d = sha256();
        d.update(v);
        return hex(d.digest());
    }
}

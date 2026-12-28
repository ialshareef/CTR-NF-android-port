package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The racers of added mods in one registration. A mod with a racer brings an update archive (archives/updateN.pak) with
 *  the game's whole list of racers; the game does not merge these, the last one read wins, and the other mods' racers
 *  are gone. So one list is made here: the player's own game's, and every racer the mods bring, copied object by object.
 *  The rules and the result, byte for byte, are those of OCTR's scripts/racer_registry.py and igz_file.py, with one
 *  difference: a racer whose own archive no enabled mod brings (a copy of another mod's racer that its author had
 *  installed) is left out, for choosing it would stop the game. Also changes texts (scripts/mod_strings.py).
 *  No Android classes: tested on a computer. */
final class ModRacers {
    static final String SYSTEM = "looseData/systemData.igz", LISTING = "characterlisting.igz";
    static boolean language(String path) { return path.matches("looseData/systemData_[a-z]+\\.lng"); }
    private static final int NAMED = 0x80000000;
    private static final long MASK = 0x7FFFFFF;

    private static IOException bad(String why) { return new IOException("IGZ: " + why); }

    /** An Alchemy IGZ file (version 10): fixups that say what its strings, types and references are, then the objects.
     *  A reference is the offset from the start of the objects. */
    static final class Igz {
        private static final class Fixup { String tag; int count, start; byte[] raw; int length; }
        private final byte[] head;
        private final List<Fixup> fixups = new ArrayList<>();
        private byte[] data; private int used;
        final List<String> strings, types;
        private final Map<String, Integer> stringAt = new HashMap<>(), typeAt = new HashMap<>();
        private final int[] sizes;
        private final Map<String, TreeSet<Integer>> sites = new LinkedHashMap<>();
        /** Offset to type name, in file order: the objects the file came with. */
        final Map<Integer, String> typed = new LinkedHashMap<>();
        // EXNM: names and their namespaces (the high bit of the second marks one of two kinds, each counted by itself), and TDEP
        private final List<int[]> named = new ArrayList<>(), marked = new ArrayList<>(), plain = new ArrayList<>();
        final List<String> depends = new ArrayList<>();
        private static final String[] SITES = {"RSTT", "ROFS", "RPID", "RHND", "RNEX", "REXT"};

        Igz(byte[] blob) throws IOException {
            try {
                ByteBuffer b = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN);
                if (b.getInt(0) != 0x49475A01 || b.getInt(4) != 10) throw bad("not a version 10 file");
                int n = 0;
                for (int at = 0x14; at + 16 <= 0x800 && (b.getInt(at + 4) != 0 || b.getInt(at + 8) != 0); at += 16) ++n;
                if (n != 2) throw bad("expected two sections");
                head = java.util.Arrays.copyOf(blob, 0x800);
                int p = b.getInt(0x18);
                for (int i = b.getInt(0x10); i > 0; --i) {
                    Fixup f = new Fixup();
                    f.tag = new String(blob, p, 4, StandardCharsets.US_ASCII);
                    f.count = b.getInt(p + 4); f.length = b.getInt(p + 8); f.start = b.getInt(p + 12);
                    if (f.count < 0 || f.start < 16 || f.length < f.start || f.length > blob.length - p) throw bad("damaged fixup " + f.tag);
                    f.raw = java.util.Arrays.copyOfRange(blob, p + f.start, p + f.length);
                    fixups.add(f);
                    p += f.length;
                }
                int from = b.getInt(0x28);
                used = b.getInt(0x2c);
                if (from < 0 || used < 0 || from > blob.length - used) throw bad("cut short");
                data = java.util.Arrays.copyOfRange(blob, from, from + used);
                strings = texts(fixup("TSTR"), fixup("TSTR").count, true); types = texts(fixup("TMET"), fixup("TMET").count, true);
                for (int i = 0; i < strings.size(); ++i) stringAt.putIfAbsent(strings.get(i), i);
                for (int i = 0; i < types.size(); ++i) typeAt.putIfAbsent(types.get(i), i);
                sizes = new int[types.size()];
                ByteBuffer.wrap(fixup("MTSZ").raw).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(sizes);
                for (String t : new String[] {"RVTB", "RSTT", "ROFS", "RPID", "RHND", "RNEX", "REXT"}) if (find(t) != null) sites.put(t, unpack(fixup(t)));
                for (int o : sites.get("RVTB")) typed.put(o, types.get((int) u64(o)));
                if (find("EXNM") != null) {
                    ByteBuffer e = ByteBuffer.wrap(fixup("EXNM").raw).order(ByteOrder.LITTLE_ENDIAN);
                    for (int i = 0; i < fixup("EXNM").count; ++i) name(new int[] {e.getInt(), e.getInt()});
                }
                if (find("TDEP") != null) depends.addAll(texts(fixup("TDEP"), 2 * fixup("TDEP").count, false));
            } catch (RuntimeException e) { throw bad("damaged (" + e + ")"); }
        }
        private void name(int[] e) { named.add(e); ((e[1] & NAMED) != 0 ? marked : plain).add(e); }
        private Fixup find(String tag) { for (Fixup f : fixups) if (f.tag.equals(tag)) return f; return null; }
        private Fixup fixup(String tag) throws IOException { Fixup f = find(tag); if (f == null) throw bad("no " + tag); return f; }
        private static List<String> texts(Fixup f, int count, boolean even) {
            List<String> out = new ArrayList<>();
            for (int i = 0, p = 0; i < count; ++i) {
                int end = p;
                while (f.raw[end] != 0) ++end;
                out.add(new String(f.raw, p, end - p, StandardCharsets.UTF_8));
                p = end + 1;
                if (even && (p & 1) != 0) ++p;
            }
            return out;
        }
        /** Offsets as the steps between them divided by four, in groups of three bits with a mark for "more". */
        private static TreeSet<Integer> unpack(Fixup f) {
            TreeSet<Integer> out = new TreeSet<>();
            for (int i = 0, at = 0, k = 0; k < f.count; ++k) {
                int v = 0, shift = 0, n;
                do { n = f.raw[i >> 1] >> ((i & 1) == 0 ? 0 : 4) & 15; ++i; v |= (n & 7) << shift; shift += 3; } while ((n & 8) != 0);
                at += 4 * v;
                out.add(at);
            }
            return out;
        }
        private static byte[] pack(Collection<Integer> offsets) throws IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int before = 0, half = -1;
            for (int o : offsets) {
                if ((o & 3) != 0) throw bad("offset " + o);
                int d = o - before >> 2;
                before = o;
                do {
                    int n = d & 7;
                    d >>>= 3;
                    if (d != 0) n |= 8;
                    if (half < 0) half = n; else { out.write(half | n << 4); half = -1; }
                } while (d != 0);
            }
            if (half >= 0) out.write(half);
            return out.toByteArray();
        }

        // ---- reading ----
        private ByteBuffer at() { return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN); }
        long u64(int o) { return at().getLong(o); }
        int u32(int o) { return at().getInt(o); }
        private void set64(int o, long v) { at().putLong(o, v); }
        private void set32(int o, int v) { at().putInt(o, v); }
        int ref(int o) { return (int) (u64(o) & MASK); }
        byte octet(int o) { return data[o]; }
        /** How long the objects' section is in the file. */
        int length() { return used; }
        /** Where the entries of a kind are; none when the file has no such list. */
        TreeSet<Integer> sites(String tag) { return sites.getOrDefault(tag, new TreeSet<>()); }
        int sizeOf(String type) { return sizes[types.lastIndexOf(type)]; }
        String stringAt(int o) { return strings.get((int) u64(o)); }
        private int size(int o) { return sizes[(int) u64(o)]; }
        List<Integer> items(int list) {
            List<Integer> out = new ArrayList<>();
            for (int i = 0, from = ref(list + 0x20), n = u32(list + 0xC); i < n; ++i) out.add(ref(from + 8 * i));
            return out;
        }
        int one(String kind) throws IOException {
            int found = -1;
            for (Map.Entry<Integer, String> e : typed.entrySet()) if (e.getValue().equals(kind)) { if (found >= 0) throw bad("more than one " + kind); found = e.getKey(); }
            if (found < 0) throw bad("no " + kind);
            return found;
        }
        int root() throws IOException { return ByteBuffer.wrap(fixup("ROOT").raw).order(ByteOrder.LITTLE_ENDIAN).getInt(); }
        int nameList() throws IOException { return ByteBuffer.wrap(fixup("ONAM").raw).order(ByteOrder.LITTLE_ENDIAN).getInt(); }
        List<String> names() throws IOException {
            List<String> out = new ArrayList<>();
            for (int i = 0, l = nameList(), from = ref(l + 0x20), n = u32(l + 0xC); i < n; ++i) out.add(strings.get((int) u64(from + 16 * i)));
            return out;
        }
        /** The game's list of racers; other lists of drivers have other names. */
        int drivers() throws IOException {
            int found = -1;
            List<String> n = names();
            List<Integer> o = items(root());
            for (int i = 0; i < Math.min(n.size(), o.size()); ++i) if (n.get(i).equals("SystemData_availableDrivers")) { if (found >= 0) throw bad("two racer lists"); found = o.get(i); }
            if (found < 0 || !"CRacerDriverDataList".equals(typed.get(found))) throw bad("no racer list");
            return found;
        }
        /** The name and the namespace a handle points to. */
        String[] handle(int v) {
            int[] e = ((v & NAMED) != 0 ? marked : plain).get(v & 0x7fffffff);
            return new String[] {strings.get(e[0]), strings.get(e[1] & 0x7fffffff)};
        }

        // ---- changing ----
        int stringIndex(String s) {
            Integer i = stringAt.get(s);
            if (i == null) { stringAt.put(s, i = strings.size()); strings.add(s); }
            return i;
        }
        private int append(byte[] raw, int align) {
            int o = (used + align - 1) / align * align;
            if (o + raw.length > data.length) data = java.util.Arrays.copyOf(data, Math.max(o + raw.length, data.length + (data.length >> 1)));
            System.arraycopy(raw, 0, data, o, raw.length);
            used = o + raw.length;
            return o;
        }
        private byte[] part(int from, int n) { if (from < 0 || n < 0 || from > used - n) throw new IndexOutOfBoundsException("offset " + from); return java.util.Arrays.copyOfRange(data, from, from + n); }
        private void site(String tag, int o) throws IOException { TreeSet<Integer> s = sites.get(tag); if (s == null) throw bad("no " + tag); s.add(o); }
        private List<Object[]> sitesIn(int from, int n) {
            List<Object[]> out = new ArrayList<>();
            for (String t : SITES) if (sites.containsKey(t)) for (int o : sites.get(t).subSet(from, from + n)) out.add(new Object[] {t, o});
            return out;
        }
        private int handleOf(String name, String space, boolean mark) {
            List<int[]> kind = mark ? marked : plain;
            for (int i = 0; i < kind.size(); ++i) if (strings.get(kind.get(i)[0]).equals(name) && strings.get(kind.get(i)[1] & 0x7fffffff).equals(space)) return i | (mark ? NAMED : 0);
            int i = kind.size();
            name(new int[] {stringIndex(name), stringIndex(space) | (mark ? NAMED : 0)});
            return i | (mark ? NAMED : 0);
        }
        private void length(int list, int n, int size, int at) {
            set32(list + 0xC, n); set32(list + 0x10, n);
            set64(list + 0x18, u64(list + 0x18) & ~0xffffffffL | (long) n * size);
            set64(list + 0x20, at);
        }
        /** Entries added to a list: its data moves to a new block at the end. Either objects or names. */
        private void grow(int list, List<Integer> objects, List<String> texts) throws IOException {
            int size = texts != null ? 16 : 8, count = u32(list + 0xC), from = ref(list + 0x20), at = append(part(from, count * size), 8);
            for (Object[] s : sitesIn(from, count * size)) site((String) s[0], at + (int) s[1] - from);
            int more = texts != null ? texts.size() : objects.size();
            for (int i = 0; i < more; ++i) {
                int o = append(new byte[size], 1);
                if (texts == null) { set64(o, objects.get(i)); site("ROFS", o); }
                else { set64(o, stringIndex(texts.get(i))); set32(o + 8, ModArchive.fnv1a(texts.get(i))); site("RSTT", o); }
            }
            length(list, count + more, size, at);
        }

        byte[] build() throws IOException {
            ByteArrayOutputStream fix = new ByteArrayOutputStream();
            for (Fixup f : fixups) {
                byte[] raw = f.raw;
                int count = f.count, length = f.length;
                boolean made = f.tag.equals("TSTR") || sites.containsKey(f.tag);
                if (f.tag.equals("TSTR")) {
                    ByteArrayOutputStream t = new ByteArrayOutputStream();
                    for (String s : strings) { t.write(s.getBytes(StandardCharsets.UTF_8)); t.write(0); if ((t.size() & 1) != 0) t.write(0); }
                    raw = t.toByteArray(); count = strings.size();
                } else if (made) { raw = pack(sites.get(f.tag)); count = sites.get(f.tag).size(); }
                else if (f.tag.equals("EXNM") && !named.isEmpty()) {
                    ByteBuffer e = ByteBuffer.allocate(8 * named.size()).order(ByteOrder.LITTLE_ENDIAN);
                    for (int[] n : named) e.putInt(n[0]).putInt(n[1]);
                    raw = padded(e.array(), f.start, false); count = named.size(); length = f.start + raw.length;
                } else if (f.tag.equals("TDEP") && !depends.isEmpty()) {
                    ByteArrayOutputStream t = new ByteArrayOutputStream();
                    for (String s : depends) { t.write(s.getBytes(StandardCharsets.UTF_8)); t.write(0); }
                    raw = padded(t.toByteArray(), f.start, true); count = depends.size() / 2; length = f.start + raw.length;
                }
                int now = f.start + raw.length, pad = -now & 3;
                if (!made && now + pad != length) pad = length - now; // an untouched block keeps its exact length
                if (pad < 0) throw bad("fixup " + f.tag);
                ByteBuffer h = ByteBuffer.allocate(f.start).order(ByteOrder.LITTLE_ENDIAN);
                h.put(f.tag.getBytes(StandardCharsets.US_ASCII)).putInt(count).putInt(now + pad).putInt(f.start);
                fix.write(h.array()); fix.write(raw); fix.write(new byte[pad]);
            }
            byte[] out = java.util.Arrays.copyOf(head, 0x800 + fix.size() + used);
            ByteBuffer b = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
            b.putInt(0x18, 0x800); b.putInt(0x1c, fix.size());
            b.putInt(0x28, 0x800 + fix.size()); b.putInt(0x2c, used);
            System.arraycopy(fix.toByteArray(), 0, out, 0x800, fix.size());
            System.arraycopy(data, 0, out, 0x800 + fix.size(), used);
            return out;
        }
        private static byte[] padded(byte[] raw, int start, boolean trailing) {
            int pad = -(start + raw.length) & 3;
            return java.util.Arrays.copyOf(raw, raw.length + (trailing && pad == 0 ? 4 : pad)); // TDEP ends with one to four zeros, as in the game's files
        }
    }

    /** Objects of one file copied into another with all they point to; an object the other file has by name is used, not copied. */
    private static final class Copier {
        final Igz s, t;
        final Map<Integer, Integer> copies = new HashMap<>();
        final Map<Integer, String> names = new HashMap<>();
        final Map<String, Integer> existing = new HashMap<>();
        Copier(Igz s, Igz t) throws IOException {
            this.s = s; this.t = t;
            if (s.find("ONAM") == null) return;
            List<String> n = s.names(); List<Integer> o = s.items(s.root());
            for (int i = 0; i < Math.min(n.size(), o.size()); ++i) names.put(o.get(i), n.get(i));
            n = t.names(); o = t.items(t.root());
            for (int i = 0; i < Math.min(n.size(), o.size()); ++i) existing.put(n.get(i), o.get(i));
        }
        int object(int from) throws IOException {
            Integer done = copies.get(from);
            if (done != null) return done;
            Integer there = names.containsKey(from) ? existing.get(names.get(from)) : null;
            if (there != null) { copies.put(from, there); return there; }
            String kind = s.types.get((int) s.u64(from));
            Integer type = t.typeAt.get(kind);
            if (type == null) throw bad("type " + kind + " is not in the merged file");
            int size = s.size(from), at = t.append(s.part(from, size), 8);
            t.set64(at, s.u64(from) & ~0xffffffffL | type);
            t.site("RVTB", at);
            copies.put(from, at);
            fix(from, at, size, kind);
            return at;
        }
        private void fix(int from, int to, int size, String kind) throws IOException {
            for (Object[] x : s.sitesIn(from, size)) {
                String tag = (String) x[0];
                int site = (int) x[1], at = to + site - from;
                if (site == from && !kind.isEmpty()) continue; // some mods mark an object's type as a reference too; it is written by object()
                if (tag.equals("RSTT")) t.set64(at, t.stringIndex(s.strings.get((int) s.u64(site))));
                else if (tag.equals("ROFS") || tag.equals("RPID")) {
                    long v = s.u64(site);
                    int ref = (int) (v & MASK);
                    if (s.typed.containsKey(ref)) ref = object(ref);
                    else if (kind.endsWith("List") && site - from == 0x20) { // a list's data
                        int length = (int) s.u64(from + 0x18), block = t.append(s.part(ref, length), 8);
                        fix(ref, block, length, "");
                        ref = block;
                    } else throw bad("unexpected reference in " + (kind.isEmpty() ? "a list" : kind));
                    t.set64(at, v & ~MASK | ref);
                } else {
                    int v = s.u32(site);
                    String[] h = s.handle(v);
                    t.set32(at, t.handleOf(h[0], h[1], (v & NAMED) != 0));
                    if ((v & NAMED) != 0) for (int i = 0; i < s.depends.size(); i += 2) if (s.depends.get(i).equals(h[1])) {
                        boolean has = false;
                        for (int k = 0; k < t.depends.size(); k += 2) has |= t.depends.get(k).equals(h[1]);
                        if (!has) { t.depends.add(h[1]); t.depends.add(s.depends.get(i + 1)); }
                        break;
                    }
                }
                t.site(tag, at);
            }
        }
    }

    /** The racers (Driver<Name>) of a systemData.igz, in its order. */
    static List<String> racers(byte[] system) throws IOException {
        Igz z = new Igz(system);
        List<String> out = new ArrayList<>();
        try { for (int o : z.items(z.drivers())) out.add(z.stringAt(o + 0x58)); } catch (RuntimeException e) { throw bad("damaged (" + e + ")"); }
        return out;
    }

    private static void add(Map<String, byte[]> merged, Map<String, byte[]> source, String racer) throws IOException {
        Igz s = new Igz(source.get(SYSTEM)), t = new Igz(merged.get(SYSTEM));
        int driver = -1;
        for (int o : s.items(s.drivers())) if (driver < 0 && s.stringAt(o + 0x58).equals(racer)) driver = o;
        if (driver < 0) throw bad(racer + " is not in this registration");
        Copier c = new Copier(s, t);
        t.grow(t.drivers(), java.util.Collections.singletonList(c.object(driver)), null);
        // Its named objects (the racer, skins, outfits) join the file's own lists under the same names.
        List<String> names = s.names(), added = new ArrayList<>();
        List<Integer> objects = s.items(s.root()), copied = new ArrayList<>();
        for (int i = 0; i < Math.min(names.size(), objects.size()); ++i) {
            Integer at = c.copies.get(objects.get(i));
            if (at != null && !at.equals(c.existing.get(names.get(i)))) { added.add(names.get(i)); copied.add(at); }
        }
        int root = t.root(), list = t.nameList();
        t.grow(root, copied, null);
        t.grow(list, null, added);
        merged.put(SYSTEM, t.build());
        Set<String> mine = new HashSet<>(added);
        for (String path : new TreeSet<>(source.keySet())) { // its texts, in each language both have
            if (!language(path) || !merged.containsKey(path)) continue;
            Igz from = new Igz(source.get(path)), to = new Igz(merged.get(path));
            Set<String> have = new HashSet<>();
            for (int o : to.items(to.one("igLocalizedStringDataList"))) have.add(key(to, o));
            Copier x = new Copier(from, to);
            List<Integer> texts = new ArrayList<>();
            for (int o : from.items(from.one("igLocalizedStringDataList")))
                if (mine.contains(from.handle(from.u32(o + 0x18))[0]) && !have.contains(key(from, o))) texts.add(x.object(o));
            if (texts.isEmpty()) continue;
            to.grow(to.one("igLocalizedStringDataList"), texts, null);
            merged.put(path, to.build());
        }
        if (merged.containsKey(LISTING)) {
            Igz z = new Igz(merged.get(LISTING));
            int l = z.one("igStringRefList"), count = z.u32(l + 0xC), data = z.ref(l + 0x20);
            for (int i = 0; i < count; ++i) if (z.stringAt(data + 8 * i).equals(racer)) return;
            byte[] block = java.util.Arrays.copyOf(z.part(data, 8 * count), 8 * count + 8);
            ByteBuffer.wrap(block).order(ByteOrder.LITTLE_ENDIAN).putLong(8 * count, z.stringIndex(racer));
            int at = z.append(block, 8);
            for (int i = 0; i <= count; ++i) z.site("RSTT", at + 8 * i);
            z.length(l, count + 1, 8, at);
            merged.put(LISTING, z.build());
        }
    }
    private static String key(Igz z, int o) { return String.join("\0", z.handle(z.u32(o + 0x18))) + "\0" + String.join("\0", z.handle(z.u32(o + 0x20))); }

    /** One mod's update archive with a registration: what it holds, and the archives (lower case, archives/x.pak) its mod brings. */
    static final class Source {
        final String mod; final Map<String, byte[]> entries; final Set<String> archives;
        Source(String mod, Map<String, byte[]> entries, Set<String> archives) { this.mod = mod; this.entries = entries; this.archives = archives; }
    }
    private static boolean owned(String racer, Set<String> archives) { return archives.contains("archives/" + racer.toLowerCase(Locale.ROOT) + ".pak"); }

    /** One registration of the game's own entries and the mods', in the order the game would read them. Racers in leaveOut
     *  are not taken. added (when not null) is told each racer and the mod it came from. */
    static Map<String, byte[]> merge(Map<String, byte[]> game, List<Source> sources, Set<String> leaveOut, Map<String, String> added) throws IOException {
        try {
            if (!game.containsKey(SYSTEM)) throw bad("the game has no " + SYSTEM);
            Set<String> own = new HashSet<>(racers(game.get(SYSTEM)));
            Map<String, Source> racers = new LinkedHashMap<>();
            for (Source s : sources) if (s.entries.containsKey(SYSTEM)) for (String r : racers(s.entries.get(SYSTEM))) {
                if (own.contains(r) || leaveOut.contains(r)) continue;
                Source now = racers.get(r);
                if (now == null || !owned(r, now.archives) || owned(r, s.archives)) racers.put(r, s);
            }
            Map<String, byte[]> merged = new LinkedHashMap<>();
            for (Map.Entry<String, byte[]> e : game.entrySet()) if (e.getKey().equals(SYSTEM) || e.getKey().equals(LISTING) || language(e.getKey())) merged.put(e.getKey(), e.getValue());
            for (Map.Entry<String, Source> r : racers.entrySet()) { add(merged, r.getValue().entries, r.getKey()); if (added != null) added.put(r.getKey(), r.getValue().mod); }
            // The rest (portraits, materials): from the mod that brings a racer named in it, else from the last that has it.
            Set<String> rest = new LinkedHashSet<>();
            for (Source s : sources) for (String p : s.entries.keySet()) if (!p.equals(SYSTEM) && !p.equals(LISTING) && !language(p)) rest.add(p);
            for (String p : rest) {
                byte[] last = null, mine = null;
                for (Source s : sources) {
                    byte[] d = s.entries.get(p);
                    if (d == null) continue;
                    last = d;
                    for (String r : racers.keySet()) if (owned(r, s.archives)) {
                        String shortly = r.toLowerCase(Locale.ROOT);
                        if (shortly.startsWith("driver")) shortly = shortly.substring(6);
                        byte[] w = shortly.getBytes(StandardCharsets.UTF_8);
                        if (holds(p.getBytes(StandardCharsets.UTF_8), w) || holds(d, w)) { mine = d; break; }
                    }
                }
                merged.put(p, mine != null ? mine : last);
            }
            return merged;
        } catch (RuntimeException e) { throw bad("damaged (" + e + ")"); }
    }
    private static boolean holds(byte[] in, byte[] what) {
        next:
        for (int i = 0; i <= in.length - what.length; ++i) {
            for (int k = 0; k < what.length; ++k) { int c = in[i + k]; if (c >= 'A' && c <= 'Z') c += 32; if (c != what[k]) continue next; }
            return true;
        }
        return false;
    }

    /** The file with these texts (object, field, text) in place of its own; each must be there already. */
    static byte[] texts(byte[] blob, Map<String, Map<String, String>> changes) throws IOException {
        Igz z = new Igz(blob);
        try {
            // Here each kind is counted by the namespace "metafield" alone, as OCTR reads these files.
            List<String> objects = new ArrayList<>(), fields = new ArrayList<>();
            for (int[] e : z.named) (z.strings.get(e[1] & 0x7fffffff).equals("metafield") ? fields : objects).add(z.strings.get(e[0] & 0x7fffffff));
            Map<String, Integer> found = new HashMap<>();
            for (Map.Entry<Integer, String> o : z.typed.entrySet()) if (o.getValue().equals("igLocalizedStringData"))
                found.put(objects.get((int) (z.u64(o.getKey() + 0x18) & 0x7fffffff)) + "\0" + fields.get((int) (z.u64(o.getKey() + 0x20) & 0x7fffffff)), o.getKey());
            for (Map.Entry<String, Map<String, String>> o : changes.entrySet()) for (Map.Entry<String, String> f : o.getValue().entrySet()) {
                Integer at = found.get(o.getKey() + "\0" + f.getKey());
                if (at == null) throw ModPackage.mismatch("text " + o.getKey() + " " + f.getKey());
                z.set64(at + 0x10, z.stringIndex(f.getValue()));
            }
            return z.build();
        } catch (RuntimeException e) { throw bad("damaged (" + e + ")"); }
    }
}

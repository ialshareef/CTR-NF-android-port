package dev.ctrnf.testapp;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** One of the game's archives (IGA version 13, archives/NAME.pak), only ever read, and the patch file that makes the
 *  game see some of its entries replaced. The archive itself is never changed: the loader puts the patch over what the
 *  game reads (runtime_file.c, BB_ARCHIVE_PATCHES), and only while the archive has the size the patch was made for.
 *  The layouts are those of OCTR's scripts/archive_reader.py and archive_patch.py, and the patch is the same byte for
 *  byte. No Android classes: tested on a computer. */
final class ModArchive {
    private static final int MAGIC = 0x1a414749, SECTOR = 0x800, BLOCK = 32768, MAX_ENTRY = 256 << 20;
    /** The loader refuses a patch with more ranges; a replaced entry takes two. */
    static final int MAX_RANGES = 65536;

    final long size;
    final int count;
    private final FileChannel in; // or else ALL
    private final byte[] all;
    private final long sector, namesAt, namesSize;
    private final int[] tableSizes = new int[3];

    ModArchive(FileChannel in) throws IOException { this(in, null); }
    /** An archive that is itself an entry of another. */
    ModArchive(byte[] all) throws IOException { this(null, all); }
    private ModArchive(FileChannel in, byte[] all) throws IOException {
        this.in = in;
        this.all = all;
        size = in == null ? all.length : in.size();
        ByteBuffer h = read(0, 0x38);
        if (h.getInt(0) != MAGIC || h.getInt(4) != 13) throw new IOException("not a game archive of the known kind");
        count = h.getInt(12);
        sector = h.getInt(16) & 0xffffffffL;
        for (int i = 0; i < 3; ++i) tableSizes[i] = h.getInt(28 + 4 * i);
        namesAt = h.getLong(40);
        namesSize = h.getInt(48) & 0xffffffffL;
        if (count <= 0 || count > (size - 0x38) / 20 || sector == 0 || namesAt < 0 || namesAt + namesSize > size || namesSize < 4L * count) throw new IOException("damaged archive index");
        for (int n : tableSizes) if (n < 0 || n > size) throw new IOException("damaged archive index");
    }

    private ByteBuffer read(long at, int n) throws IOException {
        if (at < 0 || n < 0 || at + n > (in == null ? all.length : in.size())) throw new EOFException("the archive is cut short");
        if (in == null) return ByteBuffer.wrap(java.util.Arrays.copyOfRange(all, (int) at, (int) at + n)).order(ByteOrder.LITTLE_ENDIAN);
        ByteBuffer b = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
        while (b.hasRemaining()) { int r = in.read(b, at + b.position()); if (r <= 0) throw new EOFException("the archive is cut short"); }
        b.flip();
        return b;
    }

    private long recordAt(int index) { return 0x38 + 4L * count + 16L * index; }

    /** Whether a file is one of OCTR's own tracks as its PC version keeps them: encrypted, with a trailer that says so
     *  (scripts/archive_patch.py). Only that program opens them; here a level in one could never load. */
    static boolean locked(File f) throws IOException {
        long n = f.length();
        if (n < 48) return false;
        try (java.io.RandomAccessFile r = new java.io.RandomAccessFile(f, "r")) {
            byte[] b = new byte[8];
            r.seek(n - 48);
            r.readFully(b);
            return new String(b, StandardCharsets.US_ASCII).equals("OCTRENC1");
        }
    }

    /** The path of an entry. */
    String path(int index) throws IOException {
        if (index < 0 || index >= count) throw new IOException("no entry " + index);
        long at = read(namesAt + 4L * index, 4).getInt(0) & 0xffffffffL;
        if (at >= namesSize) throw new IOException("damaged archive names");
        ByteBuffer b = read(namesAt + at, (int) Math.min(4096, namesSize - at)); // two texts, each ended by a zero: the second is the path
        int first = end(b, 0), second = end(b, first + 1);
        return new String(b.array(), first + 1, second - first - 1, StandardCharsets.UTF_8);
    }
    private static int end(ByteBuffer b, int from) throws IOException {
        for (int i = from; i < b.limit(); ++i) if (b.get(i) == 0) return i;
        throw new IOException("damaged archive names");
    }

    /** The path of every entry, in order (the first text for an entry without a second). */
    String[] paths() throws IOException {
        if (namesSize > MAX_ENTRY) throw new IOException("damaged archive names");
        ByteBuffer b = read(namesAt, (int) namesSize);
        String[] out = new String[count];
        for (int i = 0; i < count; ++i) {
            int at = b.getInt(4 * i);
            if (at < 0 || at >= namesSize) throw new IOException("damaged archive names");
            int first = end(b, at), second = end(b, first + 1);
            out[i] = (second > first + 1 ? new String(b.array(), first + 1, second - first - 1, StandardCharsets.UTF_8) : new String(b.array(), at, first - at, StandardCharsets.UTF_8)).replace('\\', '/');
        }
        return out;
    }
    int flags() throws IOException { return read(52, 4).getInt(0); }

    /** The bytes of an entry, unpacked. */
    /** How long an entry is, unpacked. */
    long length(int index) throws IOException { return read(recordAt(index), 16).getInt(8) & 0xffffffffL; }
    byte[] extract(int index) throws IOException {
        ByteBuffer r = read(recordAt(index), 16);
        long at = r.getInt(0) & 0xffffffffL | (r.getInt(4) & 0xffL) << 32, length = r.getInt(8) & 0xffffffffL;
        int how = r.getInt(12);
        if (length > MAX_ENTRY) throw new IOException("entry too large");
        if (how == -1) return read(at, (int) length).array();
        int shift = length <= 127 * sector ? 7 : length <= 32767 * sector ? 15 : 31, wide = shift == 7 ? 1 : shift == 15 ? 2 : 4;
        int blocks = (int) ((length + BLOCK - 1) / BLOCK), kind = how >>> 28;
        long table = 0x38 + 20L * count + (wide == 4 ? 0 : 4L * tableSizes[0]) + (wide == 1 ? 2L * tableSizes[1] : 0);
        ByteBuffer t = read(table + (long) (how & 0xfffffff) * wide, blocks * wide);
        byte[] out = new byte[(int) length];
        for (int i = 0; i < blocks; ++i) {
            long e = wide == 1 ? t.get(i) & 0xff : wide == 2 ? t.getShort(2 * i) & 0xffff : t.getInt(4 * i) & 0xffffffffL;
            long p = at + (e & (1L << shift) - 1) * sector;
            int to = i * BLOCK, n = Math.min(BLOCK, out.length - to);
            if (e >>> shift == 0) { System.arraycopy(read(p, n).array(), 0, out, to, n); continue; }
            int packed = read(p, 4).getInt(0);
            if (packed <= 0 || packed > 4 * BLOCK) throw new IOException("damaged archive block");
            if (kind == 1) inflate(read(p + 4, packed).array(), out, to, n);
            else if (kind == 2) {
                byte[] props = read(p + 4, 5).array();
                new Lzma(props[0] & 0xff, read(p + 9, packed).array()).decode(out, to, n);
            } else throw new IOException("unknown compression " + kind);
        }
        return out;
    }
    private static void inflate(byte[] packed, byte[] out, int to, int n) throws IOException {
        Inflater z = new Inflater(true);
        try {
            z.setInput(packed);
            for (int done = 0; done < n; ) {
                int r = z.inflate(out, to + done, n - done);
                if (r == 0) throw new IOException("damaged archive block");
                done += r;
            }
        } catch (DataFormatException e) { throw new IOException("damaged archive block"); }
        finally { z.end(); }
    }

    /** LZMA (version 1) without a header: one block whose unpacked size is known. After the public description of the format. */
    static final class Lzma {
        private final byte[] in; private int at = 5, range = -1, code;
        private final int lc, lp, pb;
        private final short[] match = probs(12 << 4), rep = probs(12), rep0 = probs(12), rep1 = probs(12), rep2 = probs(12), rep0Long = probs(12 << 4), literal;
        private final short[][] slot = {probs(64), probs(64), probs(64), probs(64)};
        private final short[] special = probs(128), align = probs(16);
        private final Lengths matchLength = new Lengths(), repLength = new Lengths();

        Lzma(int props, byte[] in) throws IOException {
            if (props >= 9 * 5 * 5 || in.length < 5) throw new IOException("damaged archive block");
            this.in = in;
            lc = props % 9; lp = props / 9 % 5; pb = props / 45;
            literal = probs(0x300 << lc + lp);
            for (int i = 1; i < 5; ++i) code = code << 8 | in[i] & 0xff;
        }
        private static short[] probs(int n) { short[] p = new short[n]; java.util.Arrays.fill(p, (short) 1024); return p; }
        private void normalize() throws IOException {
            if ((range & 0xff000000) != 0) return;
            if (at >= in.length) throw new IOException("damaged archive block");
            range <<= 8;
            code = code << 8 | in[at++] & 0xff;
        }
        private int bit(short[] p, int i) throws IOException {
            int v = p[i], bound = (range >>> 11) * v;
            if (Integer.compareUnsigned(code, bound) < 0) { range = bound; p[i] = (short) (v + (2048 - v >> 5)); normalize(); return 0; }
            range -= bound; code -= bound; p[i] = (short) (v - (v >> 5));
            normalize();
            return 1;
        }
        private int direct(int bits) throws IOException {
            int r = 0;
            while (bits-- > 0) {
                range >>>= 1;
                int b = Integer.compareUnsigned(code, range) >= 0 ? 1 : 0;
                if (b == 1) code -= range;
                r = r << 1 | b;
                normalize();
            }
            return r;
        }
        private int tree(short[] p, int from, int bits) throws IOException {
            int m = 1;
            for (int i = 0; i < bits; ++i) m = m << 1 | bit(p, from + m);
            return m - (1 << bits);
        }
        private int reverse(short[] p, int from, int bits) throws IOException {
            int m = 1, r = 0;
            for (int i = 0; i < bits; ++i) { int b = bit(p, from + m); m = m << 1 | b; r |= b << i; }
            return r;
        }
        private final class Lengths {
            final short[] choice = probs(2), low = probs(16 << 3), mid = probs(16 << 3), high = probs(256);
            int decode(int posState) throws IOException {
                if (bit(choice, 0) == 0) return 2 + tree(low, posState << 3, 3);
                if (bit(choice, 1) == 0) return 10 + tree(mid, posState << 3, 3);
                return 18 + tree(high, 0, 8);
            }
        }
        /** Writes exactly n bytes at `to`; what a block refers back to is within the block. */
        void decode(byte[] out, int to, int n) throws IOException {
            int state = 0, r0 = 0, r1 = 0, r2 = 0, r3 = 0;
            for (int pos = 0; pos < n; ) {
                int ps = pos & (1 << pb) - 1;
                if (bit(match, (state << 4) + ps) == 0) {
                    int before = pos == 0 ? 0 : out[to + pos - 1] & 0xff, base = 0x300 * (((pos & (1 << lp) - 1) << lc) + (before >> 8 - lc)), s = 1;
                    if (state >= 7) {
                        int m = back(out, to, pos, r0) & 0xff;
                        while (s < 0x100) {
                            int mb = m >> 7 & 1; m <<= 1;
                            int b = bit(literal, base + (1 + mb << 8) + s);
                            s = s << 1 | b;
                            if (mb != b) break;
                        }
                    }
                    while (s < 0x100) s = s << 1 | bit(literal, base + s);
                    out[to + pos++] = (byte) s;
                    state = state < 4 ? 0 : state < 10 ? state - 3 : state - 6;
                    continue;
                }
                int length;
                if (bit(rep, state) != 0) {
                    if (bit(rep0, state) == 0) {
                        if (bit(rep0Long, (state << 4) + ps) == 0) {
                            state = state < 7 ? 9 : 11;
                            out[to + pos] = back(out, to, pos, r0);
                            ++pos;
                            continue;
                        }
                    } else {
                        int d;
                        if (bit(rep1, state) == 0) d = r1;
                        else { if (bit(rep2, state) == 0) d = r2; else { d = r3; r3 = r2; } r2 = r1; }
                        r1 = r0; r0 = d;
                    }
                    length = repLength.decode(ps);
                    state = state < 7 ? 8 : 11;
                } else {
                    r3 = r2; r2 = r1; r1 = r0;
                    length = matchLength.decode(ps);
                    state = state < 7 ? 7 : 10;
                    int s = tree(slot[Math.min(length - 2, 3)], 0, 6);
                    if (s < 4) r0 = s;
                    else {
                        int bits = (s >> 1) - 1;
                        r0 = (2 | s & 1) << bits;
                        r0 += s < 14 ? reverse(special, r0 - s, bits) : (direct(bits - 4) << 4) + reverse(align, 0, 4);
                    }
                }
                for (; length > 0 && pos < n; --length, ++pos) out[to + pos] = back(out, to, pos, r0);
            }
        }
        private static byte back(byte[] out, int to, int pos, int distance) throws IOException {
            if (distance < 0 || distance >= pos) throw new IOException("damaged archive block");
            return out[to + pos - distance - 1];
        }
    }

    // ---- the patch ----

    /** A new content for an entry, read once when the patch is written. */
    interface Payload { InputStream open() throws IOException; }
    static final class Replacement {
        final Payload from; final long length; final String sha;
        Replacement(byte[] content) { this(() -> new java.io.ByteArrayInputStream(content), content.length, ModPackage.sha(content)); }
        Replacement(Payload from, long length, String sha) { this.from = from; this.length = length; this.sha = sha; }
    }

    /** The file name the loader's patches have in OCTR. */
    static String patchName(String guest) { return BootMaker.hex(BootMaker.sha256().digest(guest.getBytes(StandardCharsets.UTF_8))) + ".bbpatch"; }

    /** Writes the patch that replaces these entries: each new content after the archive's end, uncompressed, on a sector
     *  boundary, and the entry's 16 byte record pointing there. */
    void patch(File to, String guest, TreeMap<Integer, Replacement> entries) throws IOException {
        if (entries.isEmpty() || 2 * entries.size() > MAX_RANGES) throw new IOException("too many replaced entries");
        byte[] name = guest.getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream file = new FileOutputStream(to); OutputStream out = new BufferedOutputStream(file, 1 << 16)) {
            ByteBuffer head = le(24 + name.length);
            head.put("BBPAK001".getBytes(StandardCharsets.US_ASCII)).putLong(size).putInt(name.length).put(name).putInt(2 * entries.size());
            out.write(head.array());
            long end = size;
            for (Map.Entry<Integer, Replacement> e : entries.entrySet()) {
                long at = (end + SECTOR - 1) / SECTOR * SECTOR;
                ByteBuffer was = read(recordAt(e.getKey()), 16);
                if (e.getValue().length > MAX_ENTRY) throw new IOException("entry too large");
                out.write(le(28).putLong(recordAt(e.getKey())).putInt(16)
                    .putInt((int) at).putInt(was.getInt(4) & 0xffffff00 | (int) (at >>> 32)).putInt((int) e.getValue().length).putInt(-1).array());
                end = at + e.getValue().length;
            }
            end = size;
            byte[] buf = new byte[1 << 16];
            for (Replacement r : entries.values()) {
                long at = (end + SECTOR - 1) / SECTOR * SECTOR, n = 0;
                out.write(le(12).putLong(at).putInt((int) r.length).array());
                MessageDigest d = BootMaker.sha256();
                try (InputStream from = r.from.open()) { for (int k; (k = from.read(buf)) > 0; n += k) { out.write(buf, 0, k); d.update(buf, 0, k); } }
                if (n != r.length || !BootMaker.hex(d.digest()).equals(r.sha)) throw new IOException("a file of the mod changed since it was added");
                end = at + r.length;
            }
            out.flush();
            file.getFD().sync();
        }
    }

    /** The archive that a patch is for, as the game names it. */
    static String guest(File patch) throws IOException {
        try (FileChannel c = FileChannel.open(patch.toPath())) { return new String(whole(c, 20, whole(c, 0, 20).getInt(16)).array(), StandardCharsets.UTF_8); }
    }
    /** The entries that a patch of this archive replaces. */
    List<Integer> changes(File patch) throws IOException {
        List<Integer> out = new ArrayList<>();
        try (FileChannel c = FileChannel.open(patch.toPath())) {
            ByteBuffer h = whole(c, 0, 20);
            if (h.getLong(8) != size) throw new IOException("a patch of another archive");
            long at = 20L + h.getInt(16);
            int half = whole(c, at, 4).getInt(0) / 2;
            ByteBuffer records = whole(c, at + 4, 28 * half);
            for (int k = 0; k < half; ++k) {
                long i = records.getLong(28 * k) - recordAt(0);
                if (i < 0 || i % 16 != 0 || i / 16 >= count) throw new IOException("a patch of another kind");
                out.add((int) (i / 16));
            }
        }
        return out;
    }

    /** What a patch of this archive puts in the place of an entry, or null. */
    byte[] changed(File patch, int index) throws IOException {
        try (FileChannel c = FileChannel.open(patch.toPath())) {
            long at = 20L + whole(c, 0, 20).getInt(16);
            int half = whole(c, at, 4).getInt(0) / 2;
            ByteBuffer records = whole(c, at += 4, 28 * half);
            at += 28L * half;
            for (int k = 0; k < half; at += 12L + records.getInt(28 * k + 20), ++k)
                if (records.getLong(28 * k) == recordAt(index)) return whole(c, at + 12, records.getInt(28 * k + 20)).array();
        }
        return null;
    }

    /** Patches of the same archive as one. No entry may be in two of them. */
    static void combine(File to, List<File> patches) throws IOException { combine(to, patches, false); }
    /** Two patches as one, where the second one counts for an entry that both replace. */
    static void over(File to, File first, File second) throws IOException { combine(to, java.util.Arrays.asList(first, second), true); }
    private static void combine(File to, List<File> patches, boolean later) throws IOException {
        byte[] name = null;
        long size = 0;
        TreeMap<Long, long[]> entries = new TreeMap<>(); // where the record is -> {file, where its content is in it, its length, bits kept of the record}
        FileChannel[] in = new FileChannel[patches.size()];
        try {
            for (int i = 0; i < in.length; ++i) {
                FileChannel c = in[i] = FileChannel.open(patches.get(i).toPath());
                ByteBuffer h = whole(c, 0, 20);
                byte[] n = whole(c, 20, h.getInt(16)).array();
                if (name == null) { name = n; size = h.getLong(8); }
                if (!java.util.Arrays.equals(name, n) || size != h.getLong(8)) throw new IOException("patches of two archives");
                long at = 20 + n.length;
                int half = whole(c, at, 4).getInt(0) / 2;
                ByteBuffer records = whole(c, at += 4, 28 * half);
                at += 28L * half;
                for (int k = 0; k < half; ++k) { // the contents follow in the same order
                    int length = records.getInt(28 * k + 20);
                    if (entries.put(records.getLong(28 * k), new long[] {i, at + 12, length, records.getInt(28 * k + 16) & 0xffffff00}) != null && !later) throw new IOException("an entry changed twice");
                    at += 12L + length;
                }
            }
            if (entries.isEmpty() || 2 * entries.size() > MAX_RANGES) throw new IOException("too many replaced entries");
            try (FileOutputStream file = new FileOutputStream(to); OutputStream out = new BufferedOutputStream(file, 1 << 16)) {
                out.write(le(24 + name.length).put("BBPAK001".getBytes(StandardCharsets.US_ASCII)).putLong(size).putInt(name.length).put(name).putInt(2 * entries.size()).array());
                long end = size;
                for (Map.Entry<Long, long[]> e : entries.entrySet()) {
                    long at = (end + SECTOR - 1) / SECTOR * SECTOR;
                    out.write(le(28).putLong(e.getKey()).putInt(16).putInt((int) at).putInt((int) e.getValue()[3] | (int) (at >>> 32)).putInt((int) e.getValue()[2]).putInt(-1).array());
                    end = at + e.getValue()[2];
                }
                end = size;
                for (long[] e : entries.values()) {
                    long at = (end + SECTOR - 1) / SECTOR * SECTOR;
                    out.write(le(12).putLong(at).putInt((int) e[2]).array());
                    for (long done = 0; done < e[2]; ) { int n = (int) Math.min(1 << 16, e[2] - done); out.write(whole(in[(int) e[0]], e[1] + done, n).array()); done += n; }
                    end = at + e[2];
                }
                out.flush();
                file.getFD().sync();
            }
        } finally { for (FileChannel c : in) if (c != null) c.close(); }
    }
    private static ByteBuffer whole(FileChannel c, long at, int n) throws IOException {
        if (n < 0 || at + n > c.size()) throw new EOFException("a patch is cut short");
        ByteBuffer b = le(n);
        while (b.hasRemaining()) if (c.read(b, at + b.position()) <= 0) throw new EOFException("a patch is cut short");
        b.flip();
        return b;
    }

    // ---- a new archive ----

    static int fnv1a(String text) {
        int h = 0x811C9DC5;
        for (byte b : text.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.UTF_8)) h = (h ^ b & 0xff) * 0x01000193;
        return h;
    }
    /** An uncompressed archive of these files, by path, as OCTR's racer_registry.write makes it. */
    static void write(File to, Map<String, byte[]> files, int flags) throws IOException {
        Map<String, Integer> sizes = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : files.entrySet()) sizes.put(e.getKey(), e.getValue().length);
        write(to, sizes, files::get, flags);
    }
    /** Gives the content of one file. */
    interface Content { byte[] of(String path) throws IOException; }
    /** The same with the contents asked for one after the other, for more than fits in memory. */
    static void write(File to, Map<String, Integer> files, Content content, int flags) throws IOException {
        List<String> order = new ArrayList<>(files.keySet());
        order.sort((a, b) -> Integer.compareUnsigned(fnv1a(a), fnv1a(b)));
        int n = order.size(), toc = 20 * n;
        long start = (0x38 + toc + SECTOR - 1) / SECTOR * SECTOR, at = start, divider = (1L << 32) / n - 1, slop = 0;
        ByteBuffer ids = le(4 * n), infos = le(16 * n), offsets = le(4 * n);
        ByteArrayOutputStream names = new ByteArrayOutputStream();
        for (int i = 0; i < n; ++i) {
            String p = order.get(i);
            long id = fnv1a(p) & 0xffffffffL;
            int length = files.get(p);
            ids.putInt((int) id);
            infos.putInt((int) at).putInt(i << 8).putInt(length).putInt(-1);
            at += (length + SECTOR - 1L) / SECTOR * SECTOR;
            slop = Math.max(slop, Math.abs(i - id / divider));
            offsets.putInt(4 * n + names.size());
            names.write((PREFIX + p).getBytes(StandardCharsets.UTF_8)); names.write(0);
            names.write(p.getBytes(StandardCharsets.UTF_8)); names.write(new byte[5]);
        }
        if (at > 0xffffffffL) throw new IOException("the archive is too large");
        try (FileOutputStream file = new FileOutputStream(to); OutputStream out = new BufferedOutputStream(file, 1 << 16)) {
            out.write(le(0x38).putInt(MAGIC).putInt(13).putInt(toc).putInt(n).putInt(SECTOR).putInt((int) divider).putInt((int) slop + 1).putInt(0).putInt(0).putInt(0)
                .putLong(at).putInt(4 * n + names.size()).putInt(flags).array());
            out.write(ids.array()); out.write(infos.array());
            out.write(new byte[(int) (start - 0x38 - toc)]);
            for (String p : order) { byte[] d = content.of(p); if (d.length != files.get(p)) throw new IOException("another size: " + p); out.write(d); out.write(new byte[-d.length & SECTOR - 1]); }
            out.write(offsets.array()); names.writeTo(out);
            out.flush();
            file.getFD().sync();
        }
    }
    private static final String PREFIX = "temporary/octane/data/ps4/output/";
    private static ByteBuffer le(int n) { return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN); }
}

package dev.ctrnf.testapp;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Makes the resolution files and the Unlock Everything mod from the player's own executable, on the phone: what
 *  tools/mods/make_packages.py does on a computer with OCTR's scripts/patches.py, byte for byte.
 *
 *  Each write has a place in the code. It is made only where the code around it is the expected code (OCTR's
 *  signatures; for the USA mod file, which has none, the very instruction it replaces): anything else is refused, so a
 *  different build never gets bytes in the wrong place. No Android classes: tested on a computer. */
final class GamePatches {
    private static final long BASE = 0x400000L;
    static final String[] RENDER = {"480", "720", "1440", "2160"};

    /** One write: its address, its bytes, and the code expected there (hex, "??" any byte), the write being at `shift` in it. */
    static final class Line {
        final long address; final byte[] value; final String signature; final int shift;
        Line(long address, byte[] value, String signature, int shift) { this.address = address; this.value = value; this.signature = signature; this.shift = shift; }
    }

    static byte[] hex(String s) {
        s = s.replace(" ", "");
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; ++i) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    /** The render scale of a resolution (OCTR patches.py render_patches). 1440p is the game's own PS4 Pro path: nothing. */
    static List<Line> render(String res) {
        List<Line> out = new ArrayList<>();
        if (res.equals("1440")) return out;
        boolean low = !res.equals("2160");
        String size = "01 c9 41 89 8e 40 05 00 00 45 8b 86 44 05 00 00 45 01 c0";
        byte[] scale = new byte[5];
        scale[0] = (byte) 0xb8;
        ByteBuffer.wrap(scale, 1, 4).order(ByteOrder.LITTLE_ENDIAN).putFloat(low ? (float) (Integer.parseInt(res) / 1080.0) : 2.0f);
        out.add(new Line(0x017aa662L, scale, "41 8b 44 24 48 41 89 86 48 05 00 00", 0));
        if (low) {
            out.add(new Line(0x017aa648L, hex("9090"), size, 0));
            out.add(new Line(0x017aa658L, hex("909090"), size, 0x10));
        }
        if (!low) out.add(new Line(0x01fbb93eL, hex("70"), "c7 45 c8 00 00 00 3c e9", 6));
        return out;
    }

    /** The lines of one of OCTR's patch files (its XML is flat: one <Line .../> per write). */
    static List<Line> xml(String text) throws IOException {
        List<Line> out = new ArrayList<>();
        Matcher m = Pattern.compile("<Line\\s([^>]*)/>").matcher(text);
        while (m.find()) {
            String a = m.group(1), sig = attribute(a, "Signature"), shift = attribute(a, "SignatureOffset");
            if (!"bytes".equals(attribute(a, "Type"))) throw new IOException("unsupported patch line");
            out.add(new Line(Long.decode(attribute(a, "Address")), hex(attribute(a, "Value")), sig, shift == null ? 0 : Integer.decode(shift)));
        }
        if (out.isEmpty()) throw new IOException("no patch lines");
        return out;
    }
    private static String attribute(String s, String name) {
        Matcher m = Pattern.compile("(?:^|\\s)" + name + "=\"([^\"]*)\"").matcher(s);
        return m.find() ? m.group(1) : null;
    }

    /** `cmp byte [reg+0x81], 0`, the game's test of _unlockAll, as long as the write that replaces it. */
    private static final String[] TESTS = {"80 xx 81 00 00 00 00", "41 80 xx 81 00 00 00 00"};

    /** The BBPATCH2 file of these lines for this executable, or an exception naming the first place that does not match. */
    static byte[] compile(BootMaker.Elf elf, List<Line> lines) throws IOException {
        int size = 24;
        for (Line l : lines) size += 16 + l.value.length;
        ByteBuffer b = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
        b.put("BBPATCH2".getBytes(StandardCharsets.US_ASCII)).putLong(BASE).putLong(lines.size());
        for (Line l : lines) b.putLong(locate(elf, l) - BASE).putLong(l.value.length).put(l.value);
        return b.array();
    }

    /** Where a line goes, as an address like the line's own. */
    static long locate(BootMaker.Elf elf, Line l) throws IOException {
        int[] want;
        if (l.signature != null) {
            String[] p = l.signature.trim().split("\\s+");
            want = new int[p.length];
            for (int i = 0; i < p.length; ++i) want[i] = p[i].startsWith("?") ? -1 : Integer.parseInt(p[i], 16);
        } else {
            want = null;
            for (String t : TESTS) {
                String[] p = t.split(" ");
                if (p.length != l.value.length) continue;
                want = new int[p.length];
                for (int i = 0; i < p.length; ++i) want[i] = p[i].equals("xx") ? -2 : Integer.parseInt(p[i], 16);
            }
            if (want == null) throw refused(l, 0);
        }
        long at = l.address - BASE - l.shift;
        List<long[]> loads = new ArrayList<>(); // address in the image, ELF offset, size
        for (BootMaker.Segment s : elf.segments) if (s.type == 1 && s.filesz > 0) loads.add(new long[] {s.vaddr, s.offset, s.filesz});
        for (long[] s : loads) if (s[0] <= at && at + want.length <= s[0] + s[2] && matches(elf.view(s[1] + at - s[0], want.length), 0, want, l)) return l.address;
        int hits = 0;
        long found = 0;
        if (l.signature != null) for (long[] s : loads) { // moved in this build: its code must be found exactly once
            ByteBuffer v = elf.view(s[1], s[2]);
            for (int i = 0; i + want.length <= v.limit(); ++i) if (matches(v, i, want, l)) { ++hits; found = s[0] + i; }
        }
        if (hits != 1) throw refused(l, hits);
        return found + l.shift + BASE;
    }
    private static IOException refused(Line l, int hits) {
        return new BootMaker.BadGame("unknown", String.format("patch place 0x%08x not found (%d matches)", l.address, hits));
    }
    /** The expected code, or the same with the write already in it (some copies of 1.21 come patched). */
    private static boolean matches(ByteBuffer v, int at, int[] want, Line l) {
        boolean plain = true, done = true;
        for (int i = 0; i < want.length && (plain || done); ++i) {
            int have = v.get(at + i) & 0xff, k = i - l.shift;
            boolean same = want[i] == -1 || (want[i] == -2 ? have >= 0xb8 && have <= 0xbf : want[i] == have);
            plain &= same;
            done &= k >= 0 && k < l.value.length ? have == (l.value[k] & 0xff) : same;
        }
        return plain || done;
    }

    // ---- the folders ----

    /** The resolution files and graphics.json, into a new folder. */
    static void graphics(BootMaker.Elf elf, String title, String sha, File dir) throws IOException {
        make(dir);
        for (String r : RENDER) Files.write(new File(dir, "render-" + r + ".bin").toPath(), compile(elf, render(r)));
        text(new File(dir, "graphics.json"), "{\n  \"format\": 1,\n  \"title\": \"" + title + "\",\n  \"eboot_sha256\": \"" + sha + "\",\n"
            + "  \"resolutions\": [\n    \"480\",\n    \"720\",\n    \"1080\",\n    \"1440\",\n    \"2160\"\n  ]\n}\n");
    }

    /** The Unlock Everything mod (Camiloop's; OCTR's patch file for this edition), into a new folder. It is not turned on. */
    static void unlock(BootMaker.Elf elf, String title, String sha, String xml, File dir) throws IOException {
        if (!xml.contains("<ID>" + title + "</ID>")) throw new IOException("the patch file is for another edition");
        make(dir);
        Files.write(new File(dir, "patches.bin").toPath(), compile(elf, xml(xml)));
        String[] about = Mods.knownDescription("unlock-everything", "1.0");
        text(new File(dir, "mod.json"), "{\n  \"format\": 1,\n  \"id\": \"unlock-everything\",\n  \"name\": \"Unlock Everything\",\n  \"version\": \"1.0\",\n"
            + "  \"author\": \"Camiloop\",\n  \"description\": \"" + about[0] + "\",\n  \"description_ar\": \"" + about[1] + "\",\n"
            + "  \"game\": {\n    \"title\": \"" + title + "\",\n    \"version\": \"01.21\",\n    \"eboot_sha256\": \"" + sha + "\"\n  },\n"
            + "  \"patch\": \"patches.bin\",\n  \"save\": \"separate\"\n}\n");
    }
    private static void make(File dir) throws IOException { if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException(dir.getName()); }
    private static void text(File f, String s) throws IOException { Files.write(f.toPath(), s.getBytes(StandardCharsets.UTF_8)); }
}

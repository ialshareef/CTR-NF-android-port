package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/** What the game gets from an added mod (ModPackage) with the player's choices, made from the player's own game: the
 *  writes to the executable (patches.bin) and one patch per archive (*.bbpatch). Every place written to must hold
 *  exactly what the mod was made for; if one does not, nothing is made. The game's files are only read.
 *  No Android classes: tested on a computer, and against OCTR's own tools (tests/launcher/mod-compare.sh). */
final class ModBuild {
    /** The game's files by path, for reading at any place; null for one that is not there. */
    interface Game { FileInputStream open(String path) throws IOException; }

    private static final String KEY = "made.properties", VERSION = "2";
    static final long BASE = 0x400000L;
    /** The loader takes no longer write (probe.c). */
    static final int LONGEST = 4096;

    /** What the made files depend on. */
    static String key(ModPackage p, Map<String, String> values, String eboot) {
        return ModPackage.sha((VERSION + "\n" + p.sha + "\n" + new TreeMap<>(values) + "\n" + eboot.toLowerCase(Locale.ROOT)).getBytes(StandardCharsets.UTF_8));
    }
    static boolean ready(File made, String key) { return key.equals(Mods.load(new File(made, KEY)).getProperty("key")); }
    static File writes(File made) { File f = new File(made, "patches.bin"); return f.isFile() ? f : null; }
    /** The archives changed, in lower case, and the patch of each. */
    static Map<String, File> archives(File made) {
        Map<String, File> out = new TreeMap<>();
        Properties p = Mods.load(new File(made, KEY));
        for (String k : p.stringPropertyNames()) if (k.startsWith("archive.")) out.put(k.substring(8), new File(made, p.getProperty(k)));
        return out;
    }

    /** What the mod brings to a start with others (ModJoin). dir: the mod's own folder, where its whole files stay. */
    static ModJoin.Member member(ModPackage p, File dir, File made, String key) {
        ModJoin.Member m = new ModJoin.Member();
        m.id = p.id; m.key = key; m.archives = archives(made);
        Properties about = Mods.load(new File(made, KEY));
        for (String k : about.stringPropertyNames()) if (k.startsWith("file.")) m.files.put(k.substring(5), new File(new File(dir, "data"), about.getProperty(k)));
        for (String l : lines(new File(made, "edits.txt"))) { int tab = l.indexOf('\t'); m.edits.put(l.substring(0, tab), l.substring(tab + 1)); }
        File icons = new File(made, ModFill.STAND_IN); // what the mod lacks, from the game's own
        if (icons.isFile()) { m.files.put(ModFill.TARGET, icons); m.key += "+icons"; }
        m.racer.addAll(lines(new File(made, "racer.txt")));
        m.other.addAll(lines(new File(made, "other.txt")));
        return m;
    }
    private static List<String> lines(File f) {
        try { return f.isFile() ? java.nio.file.Files.readAllLines(f.toPath(), StandardCharsets.UTF_8) : new ArrayList<>(); } catch (IOException e) { return new ArrayList<>(); }
    }
    private static void write(File f, java.util.Collection<String> lines) throws IOException { if (!lines.isEmpty()) java.nio.file.Files.write(f.toPath(), lines, StandardCharsets.UTF_8); }

    /** The whole files: each checked against its sum, and the place it goes to against what the mod says of it. */
    private static void files(ModPackage p, File dir, List<ModPackage.Op> ops, Game game, File fresh, Properties about) throws IOException {
        java.util.Set<String> taken = new java.util.HashSet<>(), racer = new java.util.TreeSet<>(), other = new java.util.TreeSet<>();
        for (ModPackage.Op o : ops) {
            if (!taken.add(o.target.toLowerCase(Locale.ROOT))) throw ModPackage.invalid("two files for " + o.target);
            int number = ModJoin.number(o.target);
            if (!o.whole && number < 0) try (FileInputStream in = game.open(o.target)) { // an update archive gets a free number later
                if (o.original == null ? in != null : in == null || !sum(in).equals(o.original)) throw ModPackage.mismatch(o.target);
            }
            File f = p.file(dir, o.payload);
            try (FileInputStream in = new FileInputStream(f)) { if (!sum(in).equals(o.patched)) throw ModPackage.invalid("wrong content: " + o.payload); }
            about.setProperty("file." + o.target, f.getName());
            if (number < 0) continue;
            try (FileInputStream in = new FileInputStream(f)) {
                String[] paths = new ModArchive(in.getChannel()).paths();
                boolean racers = false;
                for (String x : paths) racers |= x.equals(ModRacers.SYSTEM) || x.equals(ModRacers.LISTING);
                for (String x : paths) (racers ? racer : other).add(x.toLowerCase(Locale.ROOT));
            }
        }
        write(new File(fresh, "racer.txt"), racer);
        write(new File(fresh, "other.txt"), other);
    }
    private static String sum(InputStream in) throws IOException {
        MessageDigest d = BootMaker.sha256();
        byte[] b = new byte[1 << 18];
        for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
        return BootMaker.hex(d.digest());
    }

    /** Makes everything in a new folder and then puts it in the place of `made`. work: a scratch folder of our own. */
    static void make(ModPackage p, File dir, Map<String, String> values, String title, String eboot, Game game, File made, File work) throws IOException {
        File fresh = new File(made.getPath() + ".new");
        Saves.deleteTree(fresh);
        Saves.deleteTree(work);
        try {
            if (!fresh.mkdirs() || !work.mkdirs()) throw new IOException("mkdir");
            ModPackage.Resolved r = p.resolve(values);
            Properties about = new Properties();
            if (!r.patches.isEmpty()) {
                File copy = new File(work, "eboot.bin");
                if (!copy(game, "eboot.bin", copy).equalsIgnoreCase(eboot)) throw ModPackage.mismatch("eboot.bin");
                List<Mods.Write> w = writes(p, dir, r.patches, title, new BootMaker.Elf("eboot.bin", BootMaker.map(copy)));
                try { Mods.writePatch(new File(fresh, "patches.bin"), BASE, w); } catch (Exception e) { throw new IOException(e.getMessage()); }
            }
            Map<String, List<ModPackage.Op>> by = new TreeMap<>();
            List<ModPackage.Op> whole = new ArrayList<>();
            List<String> edits = new ArrayList<>();
            for (ModPackage.Op o : r.ops) if (o.target != null) whole.add(o); else edits.add((o.archive + "/" + o.index + "\t" + o.asset).toLowerCase(Locale.ROOT));
            files(p, dir, whole, game, fresh, about);
            write(new File(fresh, "edits.txt"), edits);
            for (ModPackage.Op o : whole) for (ModPackage.Op x : r.ops) if (x.archive != null && o.target.equalsIgnoreCase("archives/" + x.archive)) throw ModPackage.invalid(o.target + " both brought and changed");
            for (ModPackage.Op o : r.ops) if (o.target == null) by.computeIfAbsent(o.archive.toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(o);
            for (Map.Entry<String, List<ModPackage.Op>> e : by.entrySet()) {
                String archive = e.getValue().get(0).archive, guest = "/app0/archives/" + archive, file = ModArchive.patchName(guest);
                try (FileInputStream in = game.open("archives/" + archive)) {
                    if (in == null) throw ModPackage.mismatch("archives/" + archive);
                    archive(p, dir, e.getValue(), new ModArchive(in.getChannel()), new File(fresh, file), guest);
                }
                about.setProperty("archive." + e.getKey(), file);
            }
            if (r.patches.isEmpty() && r.ops.isEmpty()) throw ModPackage.invalid("these options change nothing");
            about.setProperty("key", key(p, values, eboot));
            try (OutputStream out = new FileOutputStream(new File(fresh, KEY))) { about.store(out, null); } // last: without it the folder counts for nothing
            Saves.deleteTree(made);
            if (!fresh.renameTo(made)) throw new IOException("rename " + fresh.getName());
        } finally { Saves.deleteTree(fresh); Saves.deleteTree(work); }
    }

    private static void archive(ModPackage p, File dir, List<ModPackage.Op> ops, ModArchive a, File to, String guest) throws IOException {
        TreeMap<Integer, ModArchive.Replacement> entries = new TreeMap<>();
        for (ModPackage.Op o : ops) {
            byte[] was = o.index < a.count && a.path(o.index).equals(o.asset) ? a.extract(o.index) : null;
            if (was == null || !ModPackage.sha(was).equals(o.original)) throw ModPackage.mismatch(o.archive + ": " + o.asset);
            ModArchive.Replacement now;
            if (o.strings != null) now = new ModArchive.Replacement(ModRacers.texts(was, o.strings));
            else if (o.runs != null) {
                for (ModPackage.Run x : o.runs) {
                    if (x.at + x.was.length > was.length || !java.util.Arrays.equals(java.util.Arrays.copyOfRange(was, x.at, x.at + x.was.length), x.was)) throw ModPackage.mismatch(o.archive + ": " + o.asset);
                    System.arraycopy(x.now, 0, was, x.at, x.now.length);
                }
                now = new ModArchive.Replacement(was);
                if (!now.sha.equals(o.patched)) throw ModPackage.invalid("wrong result: " + o.asset);
            } else { File f = p.file(dir, o.payload); now = new ModArchive.Replacement(() -> new FileInputStream(f), p.files.get(o.payload).bytes, o.patched); }
            if (entries.put(o.index, now) != null) throw ModPackage.invalid("replaced twice: " + o.asset);
        }
        a.patch(to, guest, entries);
    }

    /** The writes of these patch files, each checked against the executable. */
    static List<Mods.Write> writes(ModPackage p, File dir, List<String> patches, String title, BootMaker.Elf elf) throws IOException {
        List<Mods.Write> out = new ArrayList<>();
        for (String path : patches) for (ModPackage.Change c : ModPackage.changes(p.content(dir, path))) {
            if (!c.title.equals(title)) throw ModPackage.mismatch(c.title);
            long at = c.at - BASE;
            if (c.signature != null) {
                long found;
                try { found = GamePatches.locate(elf, new GamePatches.Line(c.at, c.value, c.signature, c.shift)) - BASE; }
                catch (IOException e) { throw ModPackage.mismatch("eboot.bin " + c.address); }
                if (found != at && c.expected != null) throw ModPackage.mismatch("eboot.bin " + c.address);
                at = found;
            }
            if (!inside(elf, at, c.value.length)) throw ModPackage.mismatch("eboot.bin " + c.address);
            if (c.expected != null && !ModPackage.sha(original(elf, at, c.value.length, c.address)).equals(c.expected)) throw ModPackage.mismatch("eboot.bin " + c.address);
            List<Mods.Write> mine = split(at, c.value, p.id);
            if (Mods.overlap(out, mine) != null) throw ModPackage.invalid("two changes at " + c.address);
            out.addAll(mine);
        }
        return out;
    }
    /** A write in pieces the loader takes, cut where no 8 byte pointer is cut. */
    static List<Mods.Write> split(long at, byte[] value, String owner) {
        List<Mods.Write> out = new ArrayList<>();
        for (int done = 0; done < value.length; ) {
            int n = value.length - done;
            if (n > LONGEST) n = (int) ((at + done + LONGEST & ~7L) - at - done);
            Mods.Write w = new Mods.Write();
            w.offset = at + done;
            w.data = java.util.Arrays.copyOfRange(value, done, done + n);
            w.owner = owner;
            out.add(w);
            done += n;
        }
        return out;
    }
    private static boolean inside(BootMaker.Elf elf, long at, long n) {
        long more = BootMaker.codeExtension(elf);
        for (BootMaker.Segment s : elf.segments)
            if (s.type == 1 && s.vaddr <= at && at + n <= ((s.flags & 1) != 0 && more >= 0 ? more : s.vaddr + s.memsz)) return true;
        return false;
    }
    /** What the executable holds there. The room after its code, where mods put theirs, holds zeros. */
    static byte[] original(BootMaker.Elf elf, long at, int n, String address) throws IOException {
        long more = BootMaker.codeExtension(elf);
        for (BootMaker.Segment s : elf.segments) {
            if (s.type != 1) continue;
            if (s.vaddr <= at && at + n <= s.vaddr + s.filesz) {
                ByteBuffer v = elf.view(s.offset + at - s.vaddr, n);
                byte[] b = new byte[n];
                v.get(b);
                return b;
            }
        }
        for (BootMaker.Segment s : elf.segments)
            if (s.type == 1 && (s.flags & 1) != 0) { if (more >= 0 && s.vaddr + s.memsz <= at && at + n <= more) return new byte[n]; break; }
        throw ModPackage.mismatch("eboot.bin " + address);
    }

    private static String copy(Game game, String path, File to) throws IOException {
        MessageDigest d = BootMaker.sha256();
        try (InputStream in = game.open(path)) {
            if (in == null) throw ModPackage.mismatch(path);
            byte[] b = new byte[1 << 20];
            try (OutputStream out = new FileOutputStream(to)) { for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); d.update(b, 0, n); } }
        }
        return BootMaker.hex(d.digest());
    }
}

package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** What the game gets from all added mods that are on, together, where each by itself (ModBuild) is not enough:
 *    - the list of whole files the mods add, for the loader (BB_MOD_FILE_MAP). The game reads update3.pak, update4.pak...
 *      until a number is missing, so the mods' update archives get the numbers after the game's own, without a gap, in
 *      the order of the numbers their authors gave them;
 *    - one patch for an archive that several mods change (the loader takes one per archive);
 *    - one list of racers (ModRacers) in place of the last mod's.
 *  Two mods that change the same thing are never here together (Mods.clash). No Android classes. */
final class ModJoin {
    private static final String KEY = "together.properties", VERSION = "2";

    /** What one mod brings, as ModBuild left it. */
    static final class Member {
        String id = "", key = "";
        Map<String, File> archives = new TreeMap<>(); // the game's archives it changes (lower case) and the patch of each
        Map<String, File> files = new TreeMap<>();    // whole files: where in the game, and where the file is
        Map<String, String> edits = new TreeMap<>();  // "archive/index" of each entry changed -> its path, all lower case
        Set<String> racer = new HashSet<>(), other = new HashSet<>(); // what its update archives hold: those with a list of racers, the rest
    }

    static int number(String target) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("archives/update(\\d{0,4})\\.pak", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(target);
        return !m.matches() ? -1 : m.group(1).isEmpty() ? 1 : Integer.parseInt(m.group(1));
    }
    static boolean registration(String path) { return path.equalsIgnoreCase(ModRacers.SYSTEM) || path.equalsIgnoreCase(ModRacers.LISTING) || path.toLowerCase(Locale.ROOT).matches("loosedata/systemdata_[a-z]+\\.lng"); }

    /** Why two mods cannot be on together, or null. */
    static String clash(Member a, Member b) {
        Set<String> theirs = new HashSet<>();
        for (String t : b.files.keySet()) theirs.add(t.toLowerCase(Locale.ROOT));
        for (String t : a.files.keySet()) if (number(t) < 0 && theirs.contains(t.toLowerCase(Locale.ROOT))) return "brings the same file as " + b.id + " (" + t + ")";
        for (String e : a.edits.keySet()) if (b.edits.containsKey(e)) return "changes the same part of an archive as " + b.id + " (" + a.edits.get(e) + ")";
        String s = shared(a, b);
        if (s == null) s = shared(b, a);
        return s == null ? null : "changes the same part of the game as " + b.id + " (" + s + ")";
    }
    private static String shared(Member a, Member b) {
        for (String t : a.files.keySet()) if (t.toLowerCase(Locale.ROOT).startsWith("archives/") && b.archives.containsKey(t.toLowerCase(Locale.ROOT).substring(9))) return t;
        for (String p : a.other) if (b.other.contains(p) || b.racer.contains(p)) return p;
        for (String p : a.edits.values()) if (b.other.contains(p) || b.racer.contains(p) && !registration(p)) return p;
        return null;
    }

    static boolean needed(List<Member> all) {
        Set<String> archives = new HashSet<>();
        for (Member m : all) {
            if (!m.files.isEmpty()) return true;
            for (String a : m.archives.keySet()) if (!archives.add(a)) return true;
        }
        return false;
    }
    static String key(List<Member> all, String eboot) {
        StringBuilder s = new StringBuilder(VERSION).append('\n').append(eboot.toLowerCase(Locale.ROOT)).append('\n');
        for (Member m : all) s.append(m.id).append(' ').append(m.key).append('\n');
        return ModPackage.sha(s.toString().getBytes(StandardCharsets.UTF_8));
    }
    static boolean ready(File made, String key) { return key.equals(Mods.load(new File(made, KEY)).getProperty("key")); }
    /** The patches the loader gets, and the list of files, or null. */
    static List<File> patches(File made) {
        Properties p = Mods.load(new File(made, KEY));
        List<File> out = new ArrayList<>();
        for (String k : new TreeSet<>(p.stringPropertyNames())) if (k.startsWith("archive.")) out.add(new File(p.getProperty(k)));
        return out;
    }
    static File files(File made) { File f = new File(made, "files.bin"); return f.isFile() ? f : null; }

    /** Which numbers and racers there are, for game.log. */
    static List<String> said(File made) throws IOException { return Files.readAllLines(new File(made, "log.txt").toPath(), StandardCharsets.UTF_8); }

    /** Makes it in a new folder and puts that in the place of `made`. */
    static void make(List<Member> all, String key, ModBuild.Game game, File made) throws IOException {
        File fresh = new File(made.getPath() + ".new");
        Saves.deleteTree(fresh);
        try {
            if (!fresh.mkdirs()) throw new IOException("mkdir");
            Properties about = new Properties();
            Map<String, List<File>> by = new TreeMap<>();
            for (Member m : all) for (Map.Entry<String, File> e : m.archives.entrySet()) by.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(e.getValue());
            Map<String, File> patches = new TreeMap<>();
            for (Map.Entry<String, List<File>> e : by.entrySet()) {
                File one = e.getValue().get(0);
                if (e.getValue().size() > 1) ModArchive.combine(one = new File(fresh, one.getName()), e.getValue());
                patches.put(e.getKey(), one);
                about.setProperty("archive." + e.getKey(), one.getParentFile().equals(fresh) ? new File(made, one.getName()).getPath() : one.getPath());
            }
            List<String> said = new ArrayList<>();
            files(all, patches, game, fresh, made, said::add);
            Files.write(new File(fresh, "log.txt").toPath(), said, StandardCharsets.UTF_8);
            about.setProperty("key", key);
            try (OutputStream out = new FileOutputStream(new File(fresh, KEY))) { about.store(out, null); } // last: without it the folder counts for nothing
            Saves.deleteTree(made);
            if (!fresh.renameTo(made)) throw new IOException("rename " + fresh.getName());
        } finally { Saves.deleteTree(fresh); }
    }

    private static final class Update { int number; Member of; File file; Map<String, byte[]> entries; int flags; }

    private static void files(List<Member> all, Map<String, File> patches, ModBuild.Game game, File fresh, File made, java.util.function.Consumer<String> log) throws IOException {
        Map<String, String> map = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<Update> updates = new ArrayList<>();
        Set<String> brought = new HashSet<>();
        for (Member m : all) for (Map.Entry<String, File> f : m.files.entrySet()) {
            brought.add(f.getKey().toLowerCase(Locale.ROOT));
            int n = number(f.getKey());
            if (n < 0) { if (map.put(f.getKey(), f.getValue().getPath()) != null) throw new IOException("two mods bring " + f.getKey()); continue; }
            Update u = new Update();
            u.number = n; u.of = m; u.file = f.getValue();
            updates.add(u);
        }
        updates.sort((a, b) -> a.number != b.number ? Integer.compare(a.number, b.number) : a.of.id.compareTo(b.of.id));
        Update last = null;
        List<ModRacers.Source> sources = new ArrayList<>();
        for (Update u : updates) try (FileInputStream in = new FileInputStream(u.file)) {
            ModArchive a = new ModArchive(in.getChannel());
            String[] paths = a.paths();
            boolean racers = false;
            for (String p : paths) racers |= p.equals(ModRacers.SYSTEM) || p.equals(ModRacers.LISTING);
            if (!racers) continue;
            Map<String, byte[]> entries = new java.util.LinkedHashMap<>();
            for (int i = 0; i < paths.length; ++i) entries.put(paths[i], a.extract(i));
            Set<String> own = new HashSet<>();
            for (String t : u.of.files.keySet()) own.add(t.toLowerCase(Locale.ROOT));
            sources.add(new ModRacers.Source(u.of.id, entries, own));
            u.flags = a.flags();
            last = u;
        }
        if (last != null) {
            boolean[] changed = {false};
            Map<String, byte[]> own = registration(game, patches, changed);
            Set<String> missing = new TreeSet<>();
            boolean languages = false;
            for (String p : own.keySet()) for (ModRacers.Source s : sources) languages |= ModRacers.language(p) && !s.entries.containsKey(p);
            Set<String> known = new HashSet<>(ModRacers.racers(own.get(ModRacers.SYSTEM)));
            for (ModRacers.Source s : sources) if (s.entries.containsKey(ModRacers.SYSTEM)) for (String r : ModRacers.racers(s.entries.get(ModRacers.SYSTEM))) {
                String archive = "archives/" + r.toLowerCase(Locale.ROOT) + ".pak";
                if (!known.contains(r) && !brought.contains(archive) && !there(game, archive)) missing.add(r);
            }
            // One mod's own list is used as it is, unless something would be wrong with it in this game.
            if (sources.size() > 1 || !missing.isEmpty() || languages || changed[0]) {
                Map<String, String> added = new java.util.LinkedHashMap<>();
                Map<String, byte[]> merged = ModRacers.merge(own, sources, missing, added);
                ModArchive.write(new File(fresh, "racers.pak"), merged, last.flags);
                last.file = new File(made, "racers.pak");
                log.accept("racers: " + added + (missing.isEmpty() ? "" : ", left out (their files are not in any mod that is on): " + missing));
            }
        }
        if (!updates.isEmpty()) {
            int n = 3;
            while (there(game, "archives/update" + n + ".pak")) ++n;
            for (Update u : updates) { log.accept(u.of.id + " update" + u.number + ".pak as update" + n + ".pak"); map.put("archives/update" + n++ + ".pak", u.file.getPath()); }
        }
        if (map.isEmpty()) return;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).put("BBFILE01".getBytes(StandardCharsets.US_ASCII)).putInt(map.size()).array());
        for (Map.Entry<String, String> e : map.entrySet()) {
            byte[] a = e.getKey().getBytes(StandardCharsets.UTF_8), b = e.getValue().getBytes(StandardCharsets.UTF_8);
            if (a.length >= 1024 || b.length >= 4096 || map.size() > 65536) throw new IOException("the list of files is too long");
            out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(a.length).putInt(b.length).array());
            out.write(a); out.write(b);
        }
        Files.write(new File(fresh, "files.bin").toPath(), out.toByteArray());
    }
    /** The list of files that the loader gets, read again: where in the game -> the file. */
    static Map<String, File> read(File list) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(list.toPath())).order(ByteOrder.LITTLE_ENDIAN);
        Map<String, File> out = new TreeMap<>();
        try {
            b.position(8);
            for (int n = b.getInt(); n > 0; --n) {
                byte[] where = new byte[b.getInt()], file = new byte[b.getInt()];
                b.get(where).get(file);
                out.put(new String(where, StandardCharsets.UTF_8), new File(new String(file, StandardCharsets.UTF_8)));
            }
        } catch (RuntimeException e) { throw new IOException("the list of files is damaged"); }
        return out;
    }
    static boolean there(ModBuild.Game game, String path) throws IOException { try (FileInputStream in = game.open(path)) { return in != null; } }

    /** The game's own list of racers and its texts: the newest copy of each, with what other mods change in it. */
    private static Map<String, byte[]> registration(ModBuild.Game game, Map<String, File> patches, boolean[] changed) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        for (String name : new String[] {"update.pak", "update2.pak"}) try (FileInputStream in = game.open("archives/" + name)) {
            if (in == null) continue;
            ModArchive a = new ModArchive(in.getChannel());
            String[] paths = a.paths();
            for (int i = 0; i < paths.length; ++i) if (paths[i].equals(ModRacers.SYSTEM) || paths[i].equals(ModRacers.LISTING) || ModRacers.language(paths[i])) {
                byte[] d = patches.containsKey(name) ? a.changed(patches.get(name), i) : null;
                changed[0] |= d != null;
                out.put(paths[i], d != null ? d : a.extract(i));
            }
        }
        if (!out.containsKey(ModRacers.SYSTEM)) throw ModPackage.mismatch("archives/update2.pak: " + ModRacers.SYSTEM);
        return out;
    }
}

package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Looks, before the game starts, for what can keep a custom track on the loading screen for ever: a picture or a material
 *  that a file of the mod loads first, and that neither the mod nor the game has. The game then prints "Failed to load
 *  chunk", never finishes the level, and says nothing to the player (analysis/GAME_LANGUAGE_MODS_REGION_REPORT.md: two
 *  tracks of three, on both editions, each by one missing icon; none in the track that raced and none in the game's own).
 *
 *  It only reads. A mod is not refused for it: the rest of the mod may work, and what cannot be read here (some authors
 *  protect their files) is counted, not guessed. No Android classes: tests/launcher/ModCheckTest.java. */
final class ModCheck {
    static final String FILE = "check.txt";
    private static final String VERSION = "check 1";
    private static final int IGZ = 0x49475A01, LARGEST = 64 << 20;

    /** Missing file -> the mod's file that needs it (all lower case), and how many files could not be read. */
    static final class Result {
        final Map<String, String> missing = new TreeMap<>();
        /** Missing icons that one of the game's own stands in for (ModFill). */
        final java.util.Set<String> replaced = new java.util.TreeSet<>();
        int unreadable;
    }
    private ModCheck() { }

    static String plain(String path) { String p = path.toLowerCase(Locale.ROOT); return p.startsWith("/") ? p.substring(1) : p; }

    /** The textures and materials an IGZ file loads first (its TDEP list of names and places), as paths in archives. */
    static List<String> needs(byte[] blob) {
        List<String> out = new ArrayList<>();
        if (blob.length < 0x800) return out;
        ByteBuffer b = ByteBuffer.wrap(blob).order(ByteOrder.LITTLE_ENDIAN);
        if (b.getInt(0) != IGZ || b.getInt(4) != 10) return out;
        try {
            int p = b.getInt(0x18);
            for (int i = b.getInt(0x10); i > 0; --i) {
                int count = b.getInt(p + 4), length = b.getInt(p + 8), start = b.getInt(p + 12);
                if (count < 0 || start < 16 || length < start || length > blob.length - p) return out;
                if (new String(blob, p, 4, StandardCharsets.US_ASCII).equals("TDEP"))
                    for (int k = 0, at = p + start; k < 2 * count; ++k) {
                        int end = at;
                        while (end < p + length && blob[end] != 0) ++end;
                        if (k % 2 == 1) {
                            String path = new String(blob, at, end - at, StandardCharsets.UTF_8);
                            int colon = path.indexOf(":/");
                            String kind = colon < 0 ? "" : path.substring(0, colon);
                            if (kind.equals("materials")) kind = "materialinstances";
                            if (kind.equals("textures") || kind.equals("materialinstances")) out.add((kind + "/" + path.substring(colon + 2)).toLowerCase(Locale.ROOT));
                        }
                        at = end + 1;
                    }
                p += length;
            }
        } catch (RuntimeException damaged) { /* what was read of it counts */ }
        return out;
    }

    /** files: the whole archives a mod brings (their place in the game -> the file). archives: the names of the game's own. */
    static Result look(Map<String, File> files, ModBuild.Game game, Collection<String> archives) throws IOException {
        Result r = new Result();
        List<String> have = new ArrayList<>();
        for (File f : files.values()) try (FileInputStream in = new FileInputStream(f)) {
            ModArchive a = new ModArchive(in.getChannel());
            String[] paths = a.paths();
            for (int i = 0; i < paths.length; ++i) {
                String path = plain(paths[i]);
                have.add(path);
                if (!path.endsWith(".igz") || path.startsWith("textures/")) continue;
                byte[] d;
                try { d = a.length(i) > LARGEST ? null : a.extract(i); } catch (IOException | RuntimeException damaged) { d = null; }
                if (d == null || d.length < 4 || ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN).getInt(0) != IGZ) { ++r.unreadable; continue; }
                for (String n : needs(d)) r.missing.putIfAbsent(n, path);
            }
        }
        r.missing.keySet().removeAll(have);
        for (String name : order(archives)) {
            if (r.missing.isEmpty()) break;
            try (FileInputStream in = game.open("archives/" + name)) {
                if (in == null) continue;
                for (String p : new ModArchive(in.getChannel()).paths()) r.missing.remove(plain(p));
            }
        }
        return r;
    }
    /** The game's archives, those that every level shares first: usually no other is opened. */
    static List<String> order(Collection<String> archives) {
        List<String> order = new ArrayList<>();
        for (String a : archives) if (a.toLowerCase(Locale.ROOT).endsWith(".pak")) order.add(a);
        order.sort((x, y) -> { int d = rank(x) - rank(y); return d != 0 ? d : x.compareTo(y); });
        return order;
    }
    private static int rank(String name) { return name.startsWith("update") ? 0 : name.startsWith("permanent") ? 1 : name.startsWith("juicedomain") ? 2 : 3; }

    // ---- kept beside what was made of the mod ----
    static void keep(File made, Result r) throws IOException {
        List<String> l = new ArrayList<>();
        l.add(VERSION + "\t" + r.unreadable);
        for (Map.Entry<String, String> e : r.missing.entrySet()) l.add(e.getKey() + "\t" + e.getValue());
        for (String s : r.replaced) l.add(s + "\t");
        Files.write(new File(made, FILE).toPath(), l, StandardCharsets.UTF_8);
    }
    /** What was found, or null when the mod was not looked at yet. */
    static Result kept(File made) {
        File f = new File(made, FILE);
        if (!f.isFile()) return null;
        try {
            List<String> l = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            if (l.isEmpty() || !l.get(0).startsWith(VERSION + "\t")) return null;
            Result r = new Result();
            r.unreadable = Integer.parseInt(l.get(0).substring(VERSION.length() + 1));
            for (String s : l.subList(1, l.size())) { int t = s.indexOf('\t'); if (t == s.length() - 1) r.replaced.add(s.substring(0, t)); else r.missing.put(s.substring(0, t), s.substring(t + 1)); }
            return r;
        } catch (IOException | RuntimeException damaged) { return null; }
    }
    /** The short name of a file, for the screen: "octane_ui_raceselect_ico_neocortexcity" of a long place. */
    static String shown(String path) {
        String s = path.substring(path.lastIndexOf('/') + 1);
        int tick = s.indexOf('`');
        if (tick > 0) s = s.substring(0, tick);
        s = s.substring(s.lastIndexOf('!') + 1);
        return s.endsWith(".igz") ? s.substring(0, s.length() - 4) : s;
    }
}

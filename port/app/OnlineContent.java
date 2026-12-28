package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** What a start plays online with, told to the server and judged as OCTR's scripts/online_content.py does:
 *    clean       the game's own files and the app's own patches
 *    characters  and mods that only add racers, outfits and skins, looked at file by file
 *    modified    anything else, also what cannot be read: private rooms only.
 *  OCTR also knows some reviewed mods by their packages. Those are judged here by what they change, so an answer can be
 *  stricter than on a computer, never looser. No Android classes. */
final class OnlineContent {
    static final String CLEAN = "clean", CHARACTERS = "characters", MODIFIED = "modified";
    String kind = CLEAN;
    final List<String> reasons = new ArrayList<>();

    /** The patches of the game's code that the app itself makes from the player's own game (GamePatches), by content: Unlock
     *  Everything and the picture's resolutions, for the USA and the European 1.21. tests/ryunet/content_test.py makes them again. */
    private static final Set<String> OWN = new HashSet<>(Arrays.asList(
        "8ea07695b141e7874a4c87054052f63a962c31590a513b0f20d9ad77d9620456", "e22391164a803a8982f19b4214faf1c4551271787e0e023ad7807ac32c762dec",
        "b17f1726237f247cada636aa3995c28a7490f819e6756fbcc50a008d5df0ae29", "065b0ce1f300af96da527f1d3c82d231fc44d7fc22e36502392058528e98b518",
        "e8dc3712982766e6ea98fb89f1c6247121792ab172f74832b873167488440e53", "e264887142bb1baf9f23f4e9150c45cd079afd96291449c2f0c8ce0e59d13a32",
        "99290d9dd9374719cfa01edf850332870e558eed9005f1128a801cde247aa44c",
        "1562b76fc3ca8a3c446ca2399f0e5a964fe78a7ce4b6a8008762ccc3bbdf8dc4", "c88be31f224e172e7fd34a7f83e1e757591f12f1f14097f7783f1a51cd935d3c"));

    private static final Set<String> ADDED = new HashSet<>(Arrays.asList("CRacerDriverData", "CDriverSkinData", "CDriverSkinDataList", "COutfitData", "COutfitMaterialPackage", "COutfitMaterialPackageList"));
    private static final Set<String> CONTAINERS = new HashSet<>(Arrays.asList("CRacerDriverDataList", "CSystemData", "igNameList", "igObjectList"));
    private static final String[] VISUAL = {"textures/", "materialinstances/", "actors/", "actors_stripped/", "outfits/", "characters/", "packages/generated", "anims/",
        "behaviors/drivers/", "behavior_events/drivers/", "sound_samples/", "sound_streams/", "sounds/", "vfx/", "models/", "fonts/", "ui/"};
    private static final String SYSTEM = ModRacers.SYSTEM.toLowerCase(Locale.ROOT), EFFECTS = "vsc/common/common_driver_victimfx.igz", RACERS = "characterlisting.igz";
    /** Files of OCTR's official tracks that are no archives, as released. */
    private static final Map<String, String> TRACKS = new HashMap<>();
    static { TRACKS.put("archives/octane_ui_race_select_neo_bowser_city.bk2", "c8a126e96573c01489508600b40aa2319765e277be40750e5c577eed25f0f22f"); }

    private final ModBuild.Game game;
    private final List<String> archives;
    private Index index;

    private OnlineContent(ModBuild.Game game, List<String> archives) { this.game = game; this.archives = archives; }

    /** CODE: the patches of the game's code of this start and whose they are. OWN: the names in the game's archives folder.
     *  PATCHES: the loader's patches of the game's archives. FILES: whole files that mods bring, where in the game -> the file. */
    static OnlineContent of(ModBuild.Game game, List<String> own, Map<String, File> code, List<File> patches, Map<String, File> files) {
        OnlineContent c = new OnlineContent(game, own);
        try {
            for (Map.Entry<String, File> p : code.entrySet()) if (!OWN.contains(sha(p.getValue()))) c.reasons.add("executable patch \"" + p.getKey() + "\"");
            if (!patches.isEmpty() || !files.isEmpty()) {
                c.kind = CHARACTERS;
                c.index = c.new Index();
                for (Map.Entry<String, File> f : files.entrySet()) c.file(f.getKey(), f.getValue());
                for (File p : patches) c.patch(p);
            }
        } catch (IOException | RuntimeException e) { c.reasons.add("could not be checked (" + e + ")"); }
        finally { if (c.index != null) c.index.close(); c.index = null; }
        if (!c.reasons.isEmpty()) c.kind = MODIFIED;
        return c;
    }

    private void file(String where, File f) throws IOException {
        String key = where.toLowerCase(Locale.ROOT);
        if (key.startsWith("archives/") && key.endsWith(".pak")) {
            String label = "mod archive " + where.substring(where.lastIndexOf('/') + 1) + ": ";
            try (FileInputStream in = new FileInputStream(f)) {
                ModArchive a = new ModArchive(in.getChannel());
                String[] paths = a.paths();
                int said = 0;
                for (int i = 0; i < paths.length; ++i) for (String r : entry(paths[i], a.extract(i), 0)) { reasons.add(label + r); if (++said >= 4) return; }
            } catch (IOException e) { reasons.add(label + "cannot be read (" + e.getMessage() + ")"); }
            return;
        }
        if (TRACKS.containsKey(key) && TRACKS.get(key).equals(sha(f))) return;
        if (f.length() > 256 << 20) { reasons.add("mod file " + where + " is too large"); return; }
        for (String r : entry(where, java.nio.file.Files.readAllBytes(f.toPath()), 0)) reasons.add("mod file " + where + ": " + r);
    }
    private void patch(File p) throws IOException {
        String guest = ModArchive.guest(p).toLowerCase(Locale.ROOT), name = guest.substring(guest.lastIndexOf('/') + 1);
        ModArchive a = index.archives.get(name);
        if (a == null) { reasons.add("a mod changes " + name); return; }
        for (int i : a.changes(p)) {
            String path = a.path(i);
            for (String r : entry(path, a.changed(p, i), 0)) reasons.add("mod entry " + path + ": " + r);
        }
    }

    // ---- the game's own files ----
    private static final class At { final ModArchive in; final int index; At(ModArchive in, int index) { this.in = in; this.index = index; } }
    private final class Index {
        final TreeMap<String, ModArchive> archives = new TreeMap<>();
        private final List<FileInputStream> open = new ArrayList<>();
        private final Map<String, List<At>> where = new HashMap<>();
        private final Map<String, Set<String>> digests = new HashMap<>();
        private Object system; // the Counts of the game's systemData, once made

        Index() throws IOException {
            for (String n : new TreeSet<>(OnlineContent.this.archives)) {
                if (!n.toLowerCase(Locale.ROOT).endsWith(".pak")) continue;
                FileInputStream in = game.open("archives/" + n);
                if (in == null) continue;
                open.add(in);
                try {
                    ModArchive a = new ModArchive(in.getChannel());
                    String[] paths = a.paths();
                    archives.put(n.toLowerCase(Locale.ROOT), a);
                    for (int i = 0; i < paths.length; ++i) where.computeIfAbsent(paths[i].toLowerCase(Locale.ROOT), k -> new ArrayList<>(1)).add(new At(a, i));
                } catch (IOException damaged) { } // then none of its files count as the game's
            }
        }
        void close() { for (FileInputStream in : open) try { in.close(); } catch (IOException e) { } }
        boolean has(String key) { return where.containsKey(key); }
        List<At> at(String key) { return where.getOrDefault(key, new ArrayList<>()); }
        boolean same(String key, byte[] data) throws IOException {
            Set<String> d = digests.get(key);
            if (d == null) { d = new HashSet<>(); for (At x : at(key)) d.add(ModPackage.sha(x.in.extract(x.index))); digests.put(key, d); }
            return d.contains(ModPackage.sha(data));
        }
        /** The newest copy: of the last update archive. */
        byte[] system() throws IOException {
            for (String n : archives.descendingKeySet()) if (n.startsWith("update")) for (At x : at(SYSTEM)) if (x.in == archives.get(n)) return x.in.extract(x.index);
            for (At x : at(SYSTEM)) return x.in.extract(x.index);
            return null;
        }
    }

    // ---- one file ----
    /** Why a file that a mod gives the game is not one of a mod of characters; nothing when it is. */
    private List<String> entry(String path, byte[] data, int depth) throws IOException {
        String key = path.toLowerCase(Locale.ROOT).replace('\\', '/');
        List<String> none = new ArrayList<>();
        if (index.has(key) && index.same(key, data)) return none;
        if (key.endsWith(".pak") && depth < 2) return nested(path, key, data, depth);
        if (key.equals(SYSTEM)) return system(data);
        if (key.equals(RACERS) || key.startsWith("loosedata/systemdata_") && key.endsWith(".lng") || key.equals(EFFECTS)) return none;
        if (key.startsWith("vsc/")) { none.add("it changes the game script " + path); return none; }
        for (String v : VISUAL) if (key.startsWith(v)) return none;
        none.add((index.has(key) ? "it changes " : "it adds ") + path);
        return none;
    }
    /** The archive of one racer is itself a file in update.pak: looked at like an archive, against the game's own copy of it. */
    private List<String> nested(String path, String key, byte[] data, int depth) throws IOException {
        List<String> out = new ArrayList<>();
        ModArchive mod;
        String[] paths;
        try { mod = new ModArchive(data); paths = mod.paths(); } catch (IOException e) { out.add(path + " cannot be read (" + e.getMessage() + ")"); return out; }
        Map<String, Set<String>> own = new HashMap<>();
        for (At x : index.at(key)) try {
            ModArchive a = new ModArchive(x.in.extract(x.index));
            String[] p = a.paths();
            for (int i = 0; i < p.length; ++i) own.computeIfAbsent(p[i].toLowerCase(Locale.ROOT), k -> new HashSet<>()).add(ModPackage.sha(a.extract(i)));
        } catch (IOException notOne) { }
        for (int i = 0; i < paths.length; ++i) {
            byte[] d = mod.extract(i);
            if (own.getOrDefault(paths[i].toLowerCase(Locale.ROOT), new HashSet<>()).contains(ModPackage.sha(d))) continue;
            for (String r : entry(paths[i], d, depth + 1)) out.add(path + ": " + r);
            if (out.size() >= 4) break;
        }
        return out;
    }

    // ---- systemData: only racers, outfits and skins added ----
    private List<String> system(byte[] mod) throws IOException {
        List<String> out = new ArrayList<>();
        Map<String, Map<ByteBuffer, Integer>> theirs, ours;
        try {
            if (index.system == null) { byte[] own = index.system(); if (own != null) index.system = new Canon(own).kinds(); }
            if (index.system == null) { out.add("its systemData has no game copy to compare with"); return out; }
            @SuppressWarnings("unchecked") Map<String, Map<ByteBuffer, Integer>> kept = (Map<String, Map<ByteBuffer, Integer>>) index.system;
            ours = kept;
            theirs = new Canon(mod).kinds();
        } catch (IOException | RuntimeException e) { out.add("its systemData cannot be read (" + e + ")"); return out; }
        TreeSet<String> all = new TreeSet<>(ours.keySet()), changed = new TreeSet<>();
        all.addAll(theirs.keySet());
        Map<ByteBuffer, Integer> none = new HashMap<>();
        for (String t : all) if (!CONTAINERS.contains(t)) {
            Map<ByteBuffer, Integer> a = ours.getOrDefault(t, none), b = theirs.getOrDefault(t, none);
            if (more(a, b) || !ADDED.contains(t) && more(b, a)) changed.add(t);
        }
        if (!changed.isEmpty()) out.add("its systemData changes " + String.join(", ", new ArrayList<>(changed).subList(0, Math.min(6, changed.size()))) + (changed.size() > 6 ? "..." : ""));
        return out;
    }
    private static boolean more(Map<ByteBuffer, Integer> a, Map<ByteBuffer, Integer> b) {
        for (Map.Entry<ByteBuffer, Integer> e : a.entrySet()) if (e.getValue() > b.getOrDefault(e.getKey(), 0)) return true;
        return false;
    }

    /** The objects of a file by what they hold and not by where they are: numbers, texts, what references point at (two deep). */
    private static final class Canon {
        private final ModRacers.Igz z;
        private final int length;
        private final BitSet refs, texts, blocks;
        private final int[] bounds;
        private final Map<Long, byte[]> known = new HashMap<>();

        Canon(byte[] blob) throws IOException {
            z = new ModRacers.Igz(blob);
            length = z.length();
            refs = set("ROFS"); texts = set("RSTT"); blocks = set("RPID");
            TreeSet<Integer> b = new TreeSet<>(z.typed.keySet());
            for (int o = blocks.nextSetBit(0); o >= 0; o = blocks.nextSetBit(o + 1)) { long t = z.u64(4 * o) & Long.MAX_VALUE; if (t < length) b.add((int) t); }
            b.add(length);
            bounds = new int[b.size()];
            int n = 0;
            for (int o : b) bounds[n++] = o;
        }
        private BitSet set(String tag) throws IOException { BitSet s = new BitSet(); for (int o : z.sites(tag)) s.set(o >> 2); return s; }

        private byte[] flat(long from, long end, int depth) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            long o = from;
            while (o < end) {
                int w = (int) (o >> 2);
                boolean on = (o & 3) == 0;
                if (on && texts.get(w)) {
                    long i = z.u64((int) o);
                    out.write('S');
                    add(out, i >= 0 && i < z.strings.size() ? z.strings.get((int) i) : "?");
                    o += 8;
                } else if (on && refs.get(w)) {
                    long to = z.u64((int) o);
                    String t = to < 0 || to > length ? null : z.typed.get((int) to);
                    out.write('R');
                    add(out, t == null ? "?" : t);
                    if (t != null && depth > 0) add(out, sign((int) to, depth - 1));
                    o += 8;
                } else if (on && blocks.get(w)) {
                    long to = z.u64((int) o) & Long.MAX_VALUE;
                    add(out, to == 0 ? "M0" : "M");
                    if (to != 0 && depth > 0) {
                        int i = to >= length ? -1 : Arrays.binarySearch(bounds, (int) to);
                        long stop = to >= length ? length : bounds[Math.min(bounds.length - 1, i >= 0 ? i + 1 : -i - 1)];
                        add(out, sha1(flat(to, stop, depth - 1)));
                    }
                    o += 8;
                } else {
                    for (int i = 0; i < 4 && o + i < length; ++i) out.write(z.octet((int) o + i));
                    o += 4;
                }
            }
            return out.toByteArray();
        }
        private static void add(java.io.ByteArrayOutputStream out, String s) { add(out, s.getBytes(StandardCharsets.UTF_8)); }
        private static void add(java.io.ByteArrayOutputStream out, byte[] b) { out.write(b, 0, b.length); }
        byte[] sign(int o, int depth) {
            long key = (long) o << 2 | depth;
            byte[] s = known.get(key);
            if (s == null) {
                known.put(key, new byte[0]); // a circle of references reads as nothing
                known.put(key, s = sha1(flat(o, (long) o + z.sizeOf(z.typed.get(o)), depth)));
            }
            return s;
        }
        Map<String, Map<ByteBuffer, Integer>> kinds() {
            Map<String, Map<ByteBuffer, Integer>> out = new HashMap<>();
            for (Map.Entry<Integer, String> e : z.typed.entrySet()) out.computeIfAbsent(e.getValue(), k -> new HashMap<>()).merge(ByteBuffer.wrap(sign(e.getKey(), 2)), 1, Integer::sum);
            return out;
        }
        private static byte[] sha1(byte[] b) {
            try { return MessageDigest.getInstance("SHA-1").digest(b); } catch (java.security.GeneralSecurityException e) { throw new IllegalStateException(e); }
        }
    }

    private static String sha(File f) throws IOException {
        MessageDigest d = BootMaker.sha256();
        byte[] b = new byte[1 << 16];
        try (FileInputStream in = new FileInputStream(f)) { for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n); }
        return BootMaker.hex(d.digest());
    }
}

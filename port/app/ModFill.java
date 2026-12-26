package dev.ctrnf.testapp;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Small archives made here, from the player's own game, of what a custom track asks for and does not find: without it the
 *  track's level never finishes loading (analysis/GAME_LANGUAGE_MODS_REGION_REPORT.md).
 *    - shared(): files the USA game keeps where every level can read them and the European one only inside levels. Tracks
 *      are made on the USA game and count on them. The list is boot/shared-CUSA14876.txt.
 *    - standIns(): the track-select icon that a track's materials name and its archives do not have: one of the game's own.
 *  They are read before the mods' own archives, so anything a mod brings itself wins. The game's files are only read. No
 *  Android classes: tests/launcher/ModFillTest.java. */
final class ModFill {
    /** The first update archive of all: below any number an author can give (ModJoin sorts by it and gives the real one). */
    static final String TARGET = "archives/update0.pak";
    static final String STAND_IN = "standin.pak";
    private static final String ICON = "_raceselect_ico_";
    private ModFill() { }

    /** Whether a mod brings a level of its own (t929_x.pak). */
    static boolean level(Collection<String> targets) {
        for (String t : targets) if (t.toLowerCase(Locale.ROOT).matches("archives/[a-z]\\d{3}_[a-z0-9_-]+\\.pak")) return true;
        return false;
    }

    /** The one track known to need the change below: Neo Bowser City 1.3.1, by the SHA-256 of its archive. Another track,
     *  or another version of this one, does not get it. */
    static final String BOWSER = "archives/t929_neo_bowser_city.pak", BOWSER_SHA = "63176e1e3fe8553003693cd9b21d3f896bc3963de345a30038d3d66024d7e444";
    /** files: what a mod brings and where each file is kept: under its own SHA-256, checked when it was added (ModPackage). */
    static boolean badHandle(Map<String, File> files) {
        for (Map.Entry<String, File> f : files.entrySet()) if (f.getKey().equalsIgnoreCase(BOWSER) && f.getValue().getName().equalsIgnoreCase(BOWSER_SHA)) return true;
        return false;
    }

    /** n bytes at an offset of the image that the loader will run (boot-linked.bin: a header, then the image to the end), or
     *  null when the file is not of the kind that is made here. */
    static byte[] linked(File boot, long offset, int n) {
        try (java.io.RandomAccessFile f = new java.io.RandomAccessFile(boot, "r")) {
            byte[] head = new byte[16], out = new byte[n];
            f.readFully(head);
            long size = java.nio.ByteBuffer.wrap(head).order(java.nio.ByteOrder.LITTLE_ENDIAN).getLong(8);
            if (!new String(head, 0, 8, java.nio.charset.StandardCharsets.US_ASCII).equals("BBPROBE5") || offset < 0 || size <= 0 || size > f.length() - 16 || offset + n > size) return null;
            f.seek(f.length() - size + offset);
            f.readFully(out);
            return out;
        } catch (IOException e) { return null; }
    }

    /** The two games whose code is known here, and where each releases a field that holds a handle. */
    static final String USA_SHA = GameInfo.USA_121_SHA, EU_SHA = GameInfo.EU_121_SHA;
    /** In both, 14 bytes into that function: mov (%r14,%rbx),%rcx; test %rcx,%rcx; je end; mov $-1,%eax. */
    static final byte[] RELEASE = {0x49, (byte) 0x8b, 0x0c, 0x1e, 0x48, (byte) 0x85, (byte) 0xc9, 0x74, 0x24, (byte) 0xb8, -1, -1, -1, -1};
    /** The change a start with that track gets. A track made with other tools can bring a field that never held a handle
     *  (Neo Bowser City: 0x8000002c); leaving it, the game released that as an address and stopped (REDMAGIC 9 Pro, 2026-12-27:
     *  guest 0x14d720c, each time). No object is below 4 GB, so a field without a high half is passed over, as an empty one is:
     *  cmpl $0,4(%rsi,%rbx); je end; mov (%r14,%rbx),%rcx; or $-1,%eax. The rule is OCTR's (runtime_hero_guard.c, "Handle
     *  guard"), which the phone's loader does not have. In memory only. null, and nothing is changed, for a game that is not one of
     *  the two or when the image to be run does not hold exactly the bytes that are replaced. */
    static Mods.Write release(String sha, File boot) {
        Mods.Write w = new Mods.Write();
        w.offset = (USA_SHA.equalsIgnoreCase(sha) ? 0x14d7200L : EU_SHA.equalsIgnoreCase(sha) ? 0x14d71f0L : -100) + 14;
        w.data = new byte[] {(byte) 0x83, 0x7c, 0x1e, 0x04, 0, 0x74, 0x26, 0x49, (byte) 0x8b, 0x0c, 0x1e, (byte) 0x83, (byte) 0xc8, -1};
        w.owner = "added tracks";
        return w.offset < 0 || !java.util.Arrays.equals(linked(boot, w.offset, RELEASE.length), RELEASE) ? null : w;
    }

    /** A list of files: path, tab, the archive it is in. */
    static Map<String, String> list(BufferedReader in) throws IOException {
        Map<String, String> out = new TreeMap<>();
        for (String l; (l = in.readLine()) != null; ) { int t = l.indexOf('\t'); if (t > 0 && l.charAt(0) != '#') out.put(ModCheck.plain(l.substring(0, t)), l.substring(t + 1).trim()); }
        return out;
    }

    private static final class Entry { String archive; int index, length; }

    /** Makes the archive of the listed files that this game has; how many there are (0: no archive). One is held at a time. */
    static int shared(File to, Map<String, String> list, ModBuild.Game game) throws IOException {
        Map<String, List<String>> by = new TreeMap<>();
        for (Map.Entry<String, String> e : list.entrySet()) by.computeIfAbsent(e.getValue(), k -> new ArrayList<>()).add(e.getKey());
        Map<String, Entry> found = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : by.entrySet()) try (FileInputStream in = game.open("archives/" + e.getKey())) {
            if (in == null) continue;
            ModArchive a = new ModArchive(in.getChannel());
            String[] paths = a.paths();
            Set<String> want = new TreeSet<>(e.getValue());
            for (int i = 0; i < paths.length; ++i) if (want.remove(ModCheck.plain(paths[i]))) {
                Entry x = new Entry();
                x.archive = e.getKey(); x.index = i; x.length = (int) a.length(i);
                found.put(paths[i], x);
            }
        }
        if (found.isEmpty()) return 0;
        Map<String, Integer> sizes = new LinkedHashMap<>();
        for (Map.Entry<String, Entry> e : found.entrySet()) sizes.put(e.getKey(), e.getValue().length);
        FileInputStream[] open = {null};
        ModArchive[] at = {null};
        String[] name = {null};
        File fresh = new File(to.getPath() + ".new");
        try {
            ModArchive.write(fresh, sizes, p -> {
                Entry x = found.get(p);
                if (!x.archive.equals(name[0])) {
                    if (open[0] != null) open[0].close();
                    open[0] = game.open("archives/" + x.archive);
                    if (open[0] == null) throw new IOException("gone: " + x.archive);
                    at[0] = new ModArchive(open[0].getChannel());
                    name[0] = x.archive;
                }
                return at[0].extract(x.index);
            }, 1);
            if (!fresh.renameTo(to)) throw new IOException("rename " + to.getName());
        } finally { if (open[0] != null) open[0].close(); fresh.delete(); }
        return found.size();
    }

    /** Makes the archive of the icons that are missing, each a copy of one of the game's own; the ones that could be made. */
    static Set<String> standIns(File to, Collection<String> missing, ModBuild.Game game, Collection<String> archives) throws IOException {
        Set<String> want = new TreeSet<>();
        for (String m : missing) if (m.startsWith("textures/") && m.contains(ICON)) want.add(m);
        if (want.isEmpty()) return want;
        for (String name : ModCheck.order(archives)) try (FileInputStream in = game.open("archives/" + name)) {
            if (in == null) continue;
            ModArchive a = new ModArchive(in.getChannel());
            String[] paths = a.paths();
            Map<String, byte[]> out = new LinkedHashMap<>();
            for (String m : want) {
                String kind = m.substring(0, m.indexOf(ICON) + ICON.length()), end = m.indexOf('`') < 0 ? ".igz" : m.substring(m.indexOf('`'));
                for (int i = 0; i < paths.length; ++i) { String p = ModCheck.plain(paths[i]); if (p.startsWith(kind) && p.endsWith(end)) { out.put(m, a.extract(i)); break; } }
            }
            if (out.isEmpty()) continue;
            ModArchive.write(to, out, 1);
            want.retainAll(out.keySet());
            return want;
        }
        return new TreeSet<>();
    }
}

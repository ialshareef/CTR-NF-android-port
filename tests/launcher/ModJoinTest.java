package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Mods that bring files of their own (racers, tracks, sounds), and several mods together: ModRacers, ModJoin and their
 *  part of ModPackage, ModArchive and ModBuild. The racers are made up here in files shaped like the game's; real ones
 *  are compared with OCTR's own tool by join-compare.sh. Run: tests/launcher/run.sh */
public class ModJoinTest {
    static void check(boolean ok, String what) { ModPackageTest.check(ok, what); }
    static void refused(String what, String says, ModPackageTest.Try t) { ModPackageTest.refused(what, says, t); }
    static byte[] ascii(String s) { return s.getBytes(StandardCharsets.UTF_8); }
    static ByteBuffer le(int n) { return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN); }

    // ---- a made-up IGZ file, put together object by object (as OCTR's tests/test_racer_registry.py does) ----
    static final Map<String, Integer> SIZES = Map.of("igObjectList", 0x28, "igNameList", 0x28, "igStringRefList", 0x28, "CSharedUnlock", 0x10, "CRacerDriverDataList", 0x28,
        "CRacerDriverData", 0xA8, "CDriverSkinDataList", 0x28, "CDriverSkinData", 0x80, "igLocalizedStringDataList", 0x28, "igLocalizedStringData", 0x28);
    static final class Maker {
        final List<String> types, strings = new ArrayList<>(), depends = new ArrayList<>();
        final List<int[]> named = new ArrayList<>();
        final Map<String, TreeSet<Integer>> sites = new LinkedHashMap<>();
        byte[] data = new byte[1 << 16]; int used;
        Maker(String... types) { this.types = List.of(types); for (String t : new String[] {"RVTB", "RSTT", "ROFS", "RHND", "RNEX"}) sites.put(t, new TreeSet<>()); }
        ByteBuffer d() { return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN); }
        int index(String s) { if (!strings.contains(s)) strings.add(s); return strings.indexOf(s); }
        int raw(int n) { used = used + 7 & ~7; int at = used; used += n; return at; }
        int object(String kind) { int at = raw(SIZES.get(kind)); d().putLong(at, types.indexOf(kind)); sites.get("RVTB").add(at); return at; }
        void string(int at, String s) { d().putLong(at, index(s)); sites.get("RSTT").add(at); }
        void ref(int at, int to) { d().putLong(at, to); sites.get("ROFS").add(at); }
        void handle(int at, String name, String space, boolean mark, String tag) {
            int k = 0;
            boolean there = false;
            for (int[] e : named) if (e[1] < 0 == mark) { if (e[0] == index(name) && (e[1] & 0x7fffffff) == index(space)) { there = true; break; } ++k; }
            if (!there) named.add(new int[] {index(name), index(space) | (mark ? 0x80000000 : 0)});
            d().putInt(at, k | (mark ? 0x80000000 : 0));
            sites.get(tag).add(at);
        }
        int list(String kind, List<?> items) {
            int at = object(kind), size = kind.equals("igNameList") ? 16 : 8, block = raw(size * items.size()), i = 0;
            for (Object x : items) {
                if (x instanceof Integer) ref(block + 8 * i, (Integer) x); else string(block + size * i, (String) x);
                if (size == 16) d().putInt(block + 16 * i + 8, ModArchive.fnv1a((String) x));
                ++i;
            }
            d().putInt(at + 0xC, i).putInt(at + 0x10, i).putLong(at + 0x18, (long) size * i);
            ref(at + 0x20, block);
            return at;
        }
        static byte[] texts(List<String> l, boolean even) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            for (String s : l) { o.writeBytes(ascii(s)); o.write(0); if (even && o.size() % 2 != 0) o.write(0); }
            return o.toByteArray();
        }
        static byte[] pack(TreeSet<Integer> l) {
            ByteArrayOutputStream n = new ByteArrayOutputStream();
            int before = 0;
            for (int x : l) { int v = (x - before) / 4; before = x; do { n.write(v & 7 | (v > 7 ? 8 : 0)); v >>= 3; } while (v != 0); }
            byte[] b = n.toByteArray(), out = new byte[(b.length + 1) / 2];
            for (int i = 0; i < b.length; ++i) out[i / 2] |= b[i] << 4 * (i % 2);
            return out;
        }
        byte[] build(int root, int names) {
            List<Object[]> blocks = new ArrayList<>();
            if (!depends.isEmpty()) { byte[] t = texts(depends, false); blocks.add(new Object[] {"TDEP", depends.size() / 2, Arrays.copyOf(t, t.length + 4 - t.length % 4)}); }
            blocks.add(new Object[] {"TSTR", strings.size(), texts(strings, true)});
            blocks.add(new Object[] {"TMET", types.size(), texts(types, true)});
            ByteBuffer z = le(4 * types.size());
            for (String t : types) z.putInt(SIZES.get(t));
            blocks.add(new Object[] {"MTSZ", types.size(), z.array()});
            ByteBuffer e = le(8 * named.size());
            for (int[] x : named) e.putInt(x[0]).putInt(x[1]);
            if (!named.isEmpty()) blocks.add(new Object[] {"EXNM", named.size(), e.array()});
            for (Map.Entry<String, TreeSet<Integer>> s : sites.entrySet()) if (!s.getValue().isEmpty()) blocks.add(new Object[] {s.getKey(), s.getValue().size(), pack(s.getValue())});
            if (root >= 0) { blocks.add(new Object[] {"ROOT", 1, le(4).putInt(root).array()}); blocks.add(new Object[] {"ONAM", 1, le(4).putInt(names).array()}); }
            ByteArrayOutputStream f = new ByteArrayOutputStream();
            for (Object[] b : blocks) {
                byte[] body = (byte[]) b[2];
                body = Arrays.copyOf(body, body.length + 3 & ~3);
                f.writeBytes(le(16).put(ascii((String) b[0])).putInt((Integer) b[1]).putInt(16 + body.length).putInt(16).array());
                f.writeBytes(body);
            }
            ByteBuffer out = le(0x800 + f.size() + used);
            out.putInt(0x49475A01).putInt(10).putInt(0).putInt(0).putInt(blocks.size()).putInt(0).putInt(0x800).putInt(f.size()).putInt(16).putInt(0).putInt(0x800 + f.size()).putInt(used).putInt(16);
            out.position(0x800);
            return out.put(f.toByteArray()).put(data, 0, used).array();
        }
    }
    /** Racers as {name, skin, skin...}, all pointing at one object they share. */
    static byte[] system(String[]... racers) {
        Maker m = new Maker("igObjectList", "igNameList", "CSharedUnlock", "CRacerDriverDataList", "CRacerDriverData", "CDriverSkinDataList", "CDriverSkinData");
        List<String> names = new ArrayList<>(List.of("SystemData_availableDrivers", "SharedUnlock"));
        List<Integer> objects = new ArrayList<>(), drivers = new ArrayList<>();
        int shared = m.object("CSharedUnlock");
        for (String[] r : racers) {
            int d = m.object("CRacerDriverData");
            m.string(d + 0x10, r[0]); m.ref(d + 0x30, shared); m.string(d + 0x58, "Driver" + r[0]);
            m.handle(d + 0x70, "Driver" + r[0] + "_Racer_Icon", "Driver" + r[0] + "_HUD_materials", true, "RHND");
            m.depends.add("Driver" + r[0] + "_HUD_materials"); m.depends.add("materials:/" + r[0] + ".igz");
            names.add("SystemData_availableDrivers_" + r[0]); objects.add(d);
            List<Integer> skins = new ArrayList<>();
            for (int i = 1; i < r.length; ++i) { int s = m.object("CDriverSkinData"); m.string(s + 0x10, r[i]); skins.add(s); names.add("Skin_" + r[0] + "_" + r[i]); objects.add(s); }
            m.ref(d + 0x98, m.list("CDriverSkinDataList", skins));
            drivers.add(d);
        }
        objects.add(0, shared); objects.add(0, m.list("CRacerDriverDataList", drivers));
        int n = m.list("igNameList", names);
        return m.build(m.list("igObjectList", objects), n);
    }
    static boolean typeMarked;
    static byte[] language(String[]... racers) {
        Maker m = new Maker("igObjectList", "igNameList", "igLocalizedStringDataList", "igLocalizedStringData");
        List<Integer> all = new ArrayList<>();
        for (String[] r : racers) {
            int e = m.object("igLocalizedStringData");
            if (typeMarked) m.sites.computeIfAbsent("ROFS", k -> new TreeSet<>()).add(e);
            m.string(e + 0x10, "Name of " + r[0]);
            m.handle(e + 0x18, "SystemData_availableDrivers_" + r[0], "systemData", true, "RHND");
            m.handle(e + 0x20, "displayName", "metafield", false, "RNEX");
            all.add(e);
        }
        int l = m.list("igLocalizedStringDataList", all), n = m.list("igNameList", List.of("strings"));
        return m.build(m.list("igObjectList", List.of(l)), n);
    }
    static byte[] listing(String[]... racers) {
        Maker m = new Maker("igStringRefList");
        List<String> l = new ArrayList<>();
        for (String[] r : racers) l.add("Driver" + r[0]);
        m.list("igStringRefList", l);
        return m.build(-1, -1);
    }
    static Map<String, byte[]> registration(String[][] racers, String... more) {
        Map<String, byte[]> m = new LinkedHashMap<>();
        m.put(ModRacers.SYSTEM, system(racers)); m.put(ModRacers.LISTING, listing(racers)); m.put("looseData/systemData_en.lng", language(racers));
        for (int i = 0; i < more.length; i += 2) m.put(more[i], ascii(more[i + 1]));
        return m;
    }
    static String[][] plus(String[]... more) { List<String[]> l = new ArrayList<>(List.of(CRASH, COCO)); l.addAll(Arrays.asList(more)); return l.toArray(new String[0][]); }
    static final String[] CRASH = {"Crash", "Crash"}, COCO = {"Coco", "Coco"}, MIKU = {"Miku", "Miku", "Diva"}, OLD_MIKU = {"Miku", "Miku"}, GWEN = {"Gwen", "Gwen"};

    static List<String> skins(Map<String, byte[]> r, String racer) throws IOException {
        ModRacers.Igz z = new ModRacers.Igz(r.get(ModRacers.SYSTEM));
        List<String> out = new ArrayList<>();
        for (int d : z.items(z.drivers())) if (z.stringAt(d + 0x58).equals(racer)) for (int s : z.items(z.ref(d + 0x98))) out.add(z.stringAt(s + 0x10));
        return out;
    }
    static List<String> listed(byte[] listing) throws IOException {
        ModRacers.Igz z = new ModRacers.Igz(listing);
        int l = z.one("igStringRefList");
        List<String> out = new ArrayList<>();
        for (int i = 0; i < z.u32(l + 0xC); ++i) out.add(z.stringAt(z.ref(l + 0x20) + 8 * i));
        return out;
    }
    static List<String> names(byte[] language) throws IOException {
        ModRacers.Igz z = new ModRacers.Igz(language);
        List<String> out = new ArrayList<>();
        for (int o : z.items(z.one("igLocalizedStringDataList"))) out.add(z.handle(z.u32(o + 0x18))[0] + "=" + z.stringAt(o + 0x10));
        return out;
    }

    static void racers() throws Exception {
        String hud = "materialinstances/Drivers/DriverMiku_HUD_materials.igz";
        Map<String, byte[]> game = registration(plus()), miku = registration(plus(MIKU), hud, "Miku 2"), gwen = registration(plus(OLD_MIKU, GWEN), hud, "Miku 1", "x.igz", "of gwen");
        for (Map<String, byte[]> r : List.of(game, miku, gwen)) for (Map.Entry<String, byte[]> e : r.entrySet())
            if (e.getValue().length > 100) check(Arrays.equals(new ModRacers.Igz(e.getValue()).build(), e.getValue()), "IGZ read and written the same: " + e.getKey());
        List<ModRacers.Source> both = List.of(new ModRacers.Source("miku", miku, Set.of("archives/drivermiku.pak")), new ModRacers.Source("gwen", gwen, Set.of("archives/drivergwen.pak")));
        Map<String, String> added = new LinkedHashMap<>();
        Map<String, byte[]> all = ModRacers.merge(game, both, Set.of(), added);
        check(added.toString().equals("{DriverMiku=miku, DriverGwen=gwen}"), "racers: each from its own mod, " + added);
        check(ModRacers.racers(all.get(ModRacers.SYSTEM)).equals(List.of("DriverCrash", "DriverCoco", "DriverMiku", "DriverGwen")) && listed(all.get(ModRacers.LISTING)).equals(ModRacers.racers(all.get(ModRacers.SYSTEM))), "racers: all, in both lists");
        check(skins(all, "DriverMiku").equals(List.of("Miku", "Diva")) && new String(all.get(hud), StandardCharsets.UTF_8).equals("Miku 2"), "racers: a later mod's old copy does not hide the racer's own");
        check(names(all.get("looseData/systemData_en.lng")).equals(names(language(plus(MIKU, GWEN)))), "racers: their names");
        byte[] lng = all.get("looseData/systemData_en.lng"), odd;
        typeMarked = true;
        try { odd = language(plus(GWEN)); } finally { typeMarked = false; }
        check(!Arrays.equals(odd, language(plus(GWEN))), "a list with an object's type marked as a reference");
        Map<String, byte[]> marked = registration(plus(GWEN)), after;
        marked.put("looseData/systemData_en.lng", odd);
        after = ModRacers.merge(registration(plus()), List.of(new ModRacers.Source("miku", registration(plus(MIKU)), Set.of("archives/drivermiku.pak")), new ModRacers.Source("gwen", marked, Set.of("archives/drivergwen.pak"))), Set.of(), new LinkedHashMap<>());
        check(Arrays.equals(after.get("looseData/systemData_en.lng"), lng), "is merged as one without the mark");
        ModRacers.Igz z = new ModRacers.Igz(all.get(ModRacers.SYSTEM));
        int shared = z.items(z.root()).get(z.names().indexOf("SharedUnlock")), count = 0;
        for (int d : z.items(z.drivers())) check(z.ref(d + 0x30) == shared && z.handle(z.u32(d + 0x70))[1].equals(z.stringAt(d + 0x58) + "_HUD_materials") && z.depends.contains(z.stringAt(d + 0x58) + "_HUD_materials"), "racers: what " + z.stringAt(d + 0x58) + " points to");
        for (String k : z.typed.values()) if (k.equals("CSharedUnlock")) ++count;
        check(count == 1, "racers: a shared object is used, not copied");
        all = ModRacers.merge(game, both.subList(1, 2), Set.of("DriverMiku"), null);
        check(ModRacers.racers(all.get(ModRacers.SYSTEM)).equals(List.of("DriverCrash", "DriverCoco", "DriverGwen")) && names(all.get("looseData/systemData_en.lng")).size() == 3, "racers: one left out");
        byte[] raw = miku.get(ModRacers.SYSTEM);
        java.util.Random r = new java.util.Random(4);
        int refusedCount = 0;
        for (int i = 0; i < 300; ++i) { // damage ends in an IOException or in a file, never in anything else
            Map<String, byte[]> bad = new HashMap<>(miku);
            byte[] b = raw.clone();
            b[r.nextInt(8) == 0 ? r.nextInt(0x40) : 0x800 + r.nextInt(b.length - 0x800)] ^= 1 << r.nextInt(8);
            bad.put(ModRacers.SYSTEM, i % 10 == 0 ? Arrays.copyOf(b, b.length / 2) : b);
            try { ModRacers.merge(game, List.of(new ModRacers.Source("miku", bad, Set.of("archives/drivermiku.pak"))), Set.of(), null); } catch (IOException e) { ++refusedCount; }
        }
        check(refusedCount > 30, "racers: damaged files are refused (" + refusedCount + ")");
        byte[] said = ModRacers.texts(game.get("looseData/systemData_en.lng"), Map.of("SystemData_availableDrivers_Coco", Map.of("displayName", "كوكو")));
        check(names(said).equals(List.of("SystemData_availableDrivers_Crash=Name of Crash", "SystemData_availableDrivers_Coco=كوكو")), "texts: one changed");
        refused("texts: one that is not there", "Nobody", () -> ModRacers.texts(game.get("looseData/systemData_en.lng"), Map.of("Nobody", Map.of("displayName", "x"))));
    }

    // ---- packages with files of their own ----
    static byte[] pak(File t, Map<String, byte[]> files) throws IOException { File f = new File(t, "pak"); ModArchive.write(f, files, 7); return Files.readAllBytes(f.toPath()); }
    static File zip(File to, Map<String, byte[]> files) throws IOException {
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(to))) { for (Map.Entry<String, byte[]> f : files.entrySet()) { z.putNextEntry(new ZipEntry(f.getKey())); z.write(f.getValue()); z.closeEntry(); } }
        return to;
    }
    static Map<String, byte[]> pack(String id, String caps, String operations, Map<String, byte[]> files) {
        Map<String, byte[]> all = new LinkedHashMap<>();
        all.put("octr-mod.required", ascii("OCTR Mod Package 2\n"));
        all.putAll(files);
        StringBuilder l = new StringBuilder();
        for (Map.Entry<String, byte[]> f : all.entrySet()) l.append(l.length() == 0 ? "" : ",").append("{\"file\":\"" + f.getKey() + "\",\"sha256\":\"" + ModPackage.sha(f.getValue()) + "\",\"bytes\":" + f.getValue().length + "}");
        all.put("mod.json", ascii("{\"schemaVersion\":2,\"id\":\"" + id + "\",\"name\":\"" + id + "\",\"version\":\"1.0.0\",\"author\":\"nobody\",\"description\":\"x\",\"requiresCapabilities\":[" + caps
            + "],\"compatibility\":{\"online\":\"offline-only\"},\"files\":[" + l + "],\"operations\":[" + operations + "]}"));
        return all;
    }
    static String file(String target, String payload, byte[] content, byte[] original) {
        return "{\"kind\":\"game_file\",\"target\":\"" + target + "\",\"original_sha256\":" + (original == null ? "null" : "\"" + ModPackage.sha(original) + "\"") + ",\"patched_sha256\":\"" + ModPackage.sha(content) + "\",\"payload\":\"" + payload + "\"}";
    }
    static String entry(String kind, String archive, String asset, int index, byte[] was, String more) {
        return "{\"kind\":\"" + kind + "\",\"archive\":\"" + archive + "\",\"asset\":\"" + asset + "\",\"index\":" + index + ",\"original_sha256\":\"" + ModPackage.sha(was) + "\"," + more + "}";
    }
    /** The list of files, read by the loader's own rules (runtime_mod_files.h). */
    static Map<String, String> map(File f) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(f.toPath())).order(ByteOrder.LITTLE_ENDIAN);
        byte[] magic = new byte[8];
        b.get(magic);
        check(new String(magic, StandardCharsets.US_ASCII).equals("BBFILE01"), "files: the loader's list");
        Map<String, String> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (int n = b.getInt(); n > 0; --n) {
            byte[] g = new byte[b.getInt()], h = new byte[b.getInt()];
            b.get(g); b.get(h);
            check(g.length > 0 && g.length < 1024 && h.length > 0 && h.length < 4096 && out.put(new String(g, StandardCharsets.UTF_8), new String(h, StandardCharsets.UTF_8)) == null, "files: an entry the loader takes");
        }
        check(!b.hasRemaining(), "files: nothing after the end");
        return out;
    }

    static File game; static ModBuild.Game files;
    static ModJoin.Member member(File t, String id, File zip) throws Exception {
        File dir = new File(t, id), made = new File(t, id + "-made");
        ModPackage p = ModPackage.unpack(zip, dir, zip.getName()).pack;
        String key = ModBuild.key(p, Map.of(), "aa");
        ModBuild.make(p, dir, Map.of(), GameInfo.USA, "aa", files, made, new File(t, "work"));
        check(ModBuild.ready(made, key), id + ": made");
        return ModBuild.member(p, dir, made, key);
    }

    static void together(File t) throws Exception {
        game = new File(t, "game");
        files = p -> { File f = new File(game, p); return f.isFile() ? new FileInputStream(f) : null; };
        Map<String, byte[]> old = registration(plus()), now = registration(plus(), "ui/a.igz", "aaaa", "ui/b.igz", "bbbb");
        ModPackageTest.write(new File(game, "archives/update.pak"), pak(t, old));
        byte[] update2 = pak(t, now);
        ModPackageTest.write(new File(game, "archives/update2.pak"), update2);
        ModArchive a = ModPackageTest.open(new File(game, "archives/update2.pak"));
        List<String> paths = List.of(a.paths());
        for (String p : now.keySet()) check(Arrays.equals(a.extract(paths.indexOf(p)), now.get(p)) && a.path(paths.indexOf(p)).equals(p), "a new archive holds " + p);
        check(a.flags() == 7, "a new archive keeps the flags");
        byte[] one = pak(t, Map.of("model.igz", ascii("a racer")));

        // Miku: whole archives, no operation. Gwen: game_file operations, an update archive with a number beyond the free one.
        byte[] mikuList = pak(t, registration(plus(MIKU))), gwenList = pak(t, registration(plus(OLD_MIKU, GWEN), "g.igz", "g"));
        Map<String, byte[]> g = new LinkedHashMap<>();
        g.put("payload/driver.pak", one); g.put("payload/list.pak", gwenList);
        ModJoin.Member miku = member(t, "miku", zip(new File(t, "miku.zip"), pack("miku", "", "", new LinkedHashMap<>(Map.of("archives/drivermiku.pak", one, "archives/update3.pak", mikuList)))));
        ModJoin.Member gwen = member(t, "gwen", zip(new File(t, "gwen.zip"), pack("gwen", "\"game-files\"", file("archives/drivergwen.pak", "payload/driver.pak", one, null) + "," + file("archives/update7.pak", "payload/list.pak", gwenList, null), g)));
        check(miku.files.keySet().equals(Set.of("archives/drivermiku.pak", "archives/update3.pak")) && gwen.files.size() == 2 && miku.archives.isEmpty(), "what each mod brings");
        check(ModJoin.needed(List.of(gwen)) && ModJoin.clash(miku, gwen) == null, "two mods with racers fit together");
        File joined = new File(t, ".together");
        ModJoin.make(List.of(gwen), ModJoin.key(List.of(gwen), "aa"), files, joined);
        check(ModJoin.ready(joined, ModJoin.key(List.of(gwen), "aa")) && !ModJoin.ready(joined, ModJoin.key(List.of(gwen, miku), "aa")) && !ModJoin.ready(joined, ModJoin.key(List.of(gwen), "ab")), "made for these mods and this game");
        Map<String, String> m = map(ModJoin.files(joined));
        check(m.keySet().equals(Set.of("archives/drivergwen.pak", "archives/update3.pak")), "one mod: its list of racers gets the first free number, " + m.keySet());
        Map<String, byte[]> list = JoinCompareRead(new File(m.get("archives/update3.pak")));
        check(ModRacers.racers(list.get(ModRacers.SYSTEM)).equals(List.of("DriverCrash", "DriverCoco", "DriverGwen")) && list.containsKey("g.igz"), "one mod: another mod's racer in its list, whose files are missing, is left out");
        check(ModJoin.said(joined).toString().contains("DriverMiku"), "and game.log says so");
        ModJoin.make(List.of(gwen, miku), "k", files, joined);
        m = map(ModJoin.files(joined));
        check(m.keySet().equals(Set.of("archives/drivergwen.pak", "archives/drivermiku.pak", "archives/update3.pak", "archives/update4.pak")), "two mods: no gap in the numbers, " + m.keySet());
        check(m.get("archives/update3.pak").equals(miku.files.get("archives/update3.pak").getPath()), "two mods: in the order of their numbers");
        list = JoinCompareRead(new File(m.get("archives/update4.pak")));
        check(ModRacers.racers(list.get(ModRacers.SYSTEM)).equals(List.of("DriverCrash", "DriverCoco", "DriverMiku", "DriverGwen")) && skins(list, "DriverMiku").size() == 2, "two mods: the last archive has both racers");
        ModPackageTest.write(new File(game, "archives/update3.pak"), one);
        ModJoin.make(List.of(miku), "k", files, joined);
        check(map(ModJoin.files(joined)).containsKey("archives/update4.pak") && !map(ModJoin.files(joined)).containsKey("archives/update3.pak"), "a number the game folder has is not taken");
        new File(game, "archives/update3.pak").delete();

        // Entries changed: a payload, a few bytes, a text. Two mods in one archive become one patch.
        int ia = paths.indexOf("ui/a.igz"), ib = paths.indexOf("ui/b.igz"), il = paths.indexOf("looseData/systemData_en.lng");
        String runs = "\"patched_sha256\":\"" + ModPackage.sha(ascii("aXYa")) + "\",\"runs\":[[1,\"6161\",\"5859\"]]";
        ModJoin.Member ma = member(t, "ma", zip(new File(t, "ma.zip"), pack("ma", "\"archive-assets\"", entry("archive_asset", "update2.pak", "ui/a.igz", ia, ascii("aaaa"), runs), Map.of())));
        ModJoin.Member mb = member(t, "mb", zip(new File(t, "mb.zip"), pack("mb", "\"archive-assets\",\"localized-strings\"",
            entry("archive_asset", "update2.pak", "ui/b.igz", ib, ascii("bbbb"), "\"patched_sha256\":\"" + ModPackage.sha(ascii("new b")) + "\",\"payload\":\"b\"") + ","
            + entry("localized_strings", "update2.pak", "looseData/systemData_en.lng", il, now.get("looseData/systemData_en.lng"), "\"strings\":{\"SystemData_availableDrivers_Coco\":{\"displayName\":\"Coco!\"}}"), Map.of("b", ascii("new b")))));
        check(!ModJoin.needed(List.of(ma)) && ModJoin.needed(List.of(ma, mb)) && ModJoin.clash(ma, mb) == null, "two mods in one archive, each at its own place, fit together");
        ModJoin.make(List.of(ma, mb), "k", files, joined);
        check(ModJoin.files(joined) == null && ModJoin.patches(joined).size() == 1, "together: one patch, no files");
        byte[] seen = ModPackageTest.seen(update2, Files.readAllBytes(ModJoin.patches(joined).get(0).toPath()), "/app0/archives/update2.pak");
        a = ModPackageTest.open(ModPackageTest.write(new File(t, "seen"), seen));
        check(new String(a.extract(ia), StandardCharsets.UTF_8).equals("aXYa") && new String(a.extract(ib), StandardCharsets.UTF_8).equals("new b") && names(a.extract(il)).get(1).endsWith("=Coco!"), "together: the game sees every change");
        for (String p : now.keySet()) if (paths.indexOf(p) != ia && paths.indexOf(p) != ib && paths.indexOf(p) != il) check(Arrays.equals(a.extract(paths.indexOf(p)), now.get(p)), "together: and the rest as it was, " + p);
        check(ModJoin.clash(mb, member(t, "mc", zip(new File(t, "mc.zip"), pack("mc", "\"localized-strings\"", entry("localized_strings", "update2.pak", "looseData/systemData_en.lng", il, now.get("looseData/systemData_en.lng"), "\"strings\":{\"SystemData_availableDrivers_Coco\":{\"displayName\":\"C\"}}"), Map.of())))) != null, "two mods at the same place do not");
        check(ModJoin.clash(mb, miku) == null, "a changed text of the racers' list and a mod with a racer fit together");
        ModJoin.make(List.of(mb, miku), "k", files, joined);
        list = JoinCompareRead(new File(map(ModJoin.files(joined)).get("archives/update3.pak")));
        check(names(list.get("looseData/systemData_en.lng")).equals(List.of("SystemData_availableDrivers_Crash=Name of Crash", "SystemData_availableDrivers_Coco=Coco!", "SystemData_availableDrivers_Miku=Name of Miku")), "and the text is in the new list");

        // Tracks: archives alone, without a mod.json; sounds: files beside the archives.
        Map<String, byte[]> track = new LinkedHashMap<>();
        track.put("My Track/readme.txt", ascii("hi")); track.put("My Track/archives/t901_x.pak", one); track.put("My Track/archives/update3.pak", pak(t, Map.of("ui/b.igz", ascii("t"), "loosedata/guisystemdata.igz", ascii("t"))));
        File plain = zip(new File(t, "My \"Track\" 1.zip"), track);
        ModPackage.Added added = ModPackage.unpack(plain, new File(t, "plain"), plain.getName());
        check(added.pack.plain && added.pack.name.equals("My  Track  1") && added.pack.id.matches("pak-[0-9a-f]{12}") && added.titles.isEmpty(), "archives without a mod.json: " + added.pack.name + " " + added.pack.id);
        ModJoin.Member tr = member(t, "track", plain);
        check(tr.files.keySet().equals(Set.of("archives/t901_x.pak", "archives/update3.pak")) && ModJoin.clash(tr, miku) == null && ModJoin.clash(tr, tr) != null, "a track fits with a racer, not with another track");
        check(ModJoin.clash(tr, mb) != null && ModJoin.clash(mb, tr) != null && ModJoin.clash(tr, ma) == null, "nor with a mod that changes what its update archive replaces");
        ModJoin.make(List.of(miku, tr), "k", files, joined);
        check(map(ModJoin.files(joined)).size() == 4 && ModJoin.said(joined).size() == 2, "a track and a racer: both update archives, none merged");
        byte[] snd = ascii("music");
        ModJoin.Member sound = member(t, "sound", zip(new File(t, "s.zip"), pack("sound", "\"game-files\"", file("sound_streams/wavs/a,b,c.snd", "p.snd", snd, null), Map.of("p.snd", snd))));
        ModJoin.make(List.of(sound), "k", files, joined);
        check(map(ModJoin.files(joined)).get("sound_streams/wavs/a,b,c.snd").equals(sound.files.get("sound_streams/wavs/a,b,c.snd").getPath()), "a sound beside the archives");

        // What is refused.
        refused("a file that should be new", "sound_streams/x.snd", () -> { ModPackageTest.write(new File(game, "sound_streams/x.snd"), snd); member(t, "n", zip(new File(t, "n.zip"), pack("n", "\"game-files\"", file("sound_streams/x.snd", "p", snd, null), Map.of("p", snd)))); });
        refused("a file that is another one", "sound_streams/x.snd", () -> member(t, "n", zip(new File(t, "n.zip"), pack("n", "\"game-files\"", file("sound_streams/x.snd", "p", one, one), Map.of("p", one)))));
        check(member(t, "n", zip(new File(t, "n.zip"), pack("n", "\"game-files\"", file("sound_streams/x.snd", "p", one, snd), Map.of("p", one)))).files.size() == 1, "a file replaced");
        for (String bad : new String[] {"eboot.bin", "EBOOT.BIN", "sce_module/libc.prx", "sce_sys/param.sfo", "../x", "/x", "archives/a/b.pak", "archives/x.txt", "archives/update2.pak"})
            refused("a file at " + bad, bad, () -> ModPackage.unpack(zip(new File(t, "n.zip"), pack("n", "\"game-files\"", file(bad, "p", one, null), Map.of("p", one))), new File(t, "bad")));
        refused("bytes that are not there", "ui/a.igz", () -> member(t, "n", zip(new File(t, "n.zip"), pack("n", "\"archive-assets\"", entry("archive_asset", "update2.pak", "ui/a.igz", ia, ascii("aaaa"), runs.replace("6161", "6162")), Map.of()))));
        for (String bad : new String[] {"[[1,\"61\",\"5859\"]]", "[[-1,\"61\",\"58\"]]", "[[0,\"6161\",\"5858\"],[1,\"61\",\"58\"]]", "[[0,\"6\",\"5\"]]", "[]"})
            refused("runs " + bad, "runs", () -> ModPackage.unpack(zip(new File(t, "n.zip"), pack("n", "\"archive-assets\"", entry("archive_asset", "update2.pak", "ui/a.igz", ia, ascii("aaaa"), "\"patched_sha256\":\"" + ModPackage.sha(one) + "\",\"runs\":" + bad), Map.of())), new File(t, "bad")));
        refused("an archive that is none", "archives/update3.pak", () -> ModPackage.unpack(zip(new File(t, "n.zip"), pack("n", "", "", Map.of("archives/update3.pak", snd))), new File(t, "bad")));
        refused("a ZIP with a program in it", "x.exe", () -> ModPackage.unpack(zip(new File(t, "n.zip"), Map.of("a.pak", one, "x.exe", snd)), new File(t, "bad")));
        refused("a ZIP with a patch alone", "x.xml", () -> ModPackage.unpack(zip(new File(t, "n.zip"), Map.of("x.xml", snd)), new File(t, "bad")));
        refused("a ZIP with two mods", "more than one mod", () -> ModPackage.unpack(zip(new File(t, "n.zip"), Map.of("a/a.pak", one, "b/b.pak", one)), new File(t, "bad")));
        check(!new File(t, "bad").exists(), "nothing left of what was refused");
        Files.write(gwen.files.get("archives/drivergwen.pak").toPath(), snd);
        ModPackage again = ModPackage.parse(Files.readAllBytes(new File(t, "gwen/mod.json").toPath()));
        refused("a file changed after it was added", "wrong content", () -> ModBuild.make(again, new File(t, "gwen"), Map.of(), GameInfo.USA, "aa", files, new File(t, "x-made"), new File(t, "work")));
    }
    static Map<String, byte[]> JoinCompareRead(File f) throws Exception {
        Map<String, byte[]> out = new HashMap<>();
        ModArchive a = ModPackageTest.open(f);
        String[] p = a.paths();
        for (int i = 0; i < p.length; ++i) out.put(p[i], a.extract(i));
        return out;
    }

    public static void main(String[] args) throws Exception {
        File t = Files.createTempDirectory("join").toFile();
        try { racers(); together(t); } finally { Saves.deleteTree(t); }
        System.out.println("ModJoinTest: " + ModPackageTest.passed + " passed, " + ModPackageTest.failed + " failed");
        if (ModPackageTest.failed > 0) System.exit(1);
    }
}

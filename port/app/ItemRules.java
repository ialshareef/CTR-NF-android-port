package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** The rules for item boxes that a server gives every player (the odds by position, the waits), in every copy of
 *  looseData/systemData.igz that the game loads: OCTR's scripts/item_rules.py, with the same bytes as the result. The
 *  game's archives are never changed: the loader gets a patch for each (ModArchive). No Android classes. */
final class ItemRules {
    private ItemRules() { }
    private static final int ONLINE = 0x18, COOLDOWNS = 0x20, NAMES = 0x88, RACE = 1, BATTLE = 9, BACON = 12, POSITIONS = 8;

    private static IOException bad(String why) { return new IOException("item rules: " + why); }

    /** The tables of one systemData.igz, read in place. */
    private static final class Tables {
        final ModRacers.Igz z;
        final int data;
        final TreeSet<Integer> refs;
        final Map<Long, String> names = new HashMap<>();
        final Map<String, Long> keys = new HashMap<>();

        Tables(byte[] blob) throws IOException {
            z = new ModRacers.Igz(blob);
            data = z.one("CPowerUpData");
            refs = z.sites("ROFS");
            TreeSet<Integer> texts = z.sites("RSTT");
            for (Map.Entry<Long, Integer> e : table(ref(data + NAMES), 8).entrySet()) if (texts.contains(e.getValue())) names.put(e.getKey(), z.stringAt(e.getValue()));
            for (Map.Entry<Long, String> e : names.entrySet()) keys.put(e.getValue(), e.getKey());
        }
        int ref(int at) throws IOException {
            if (!refs.contains(at)) throw bad("no reference at " + at);
            return z.ref(at);
        }
        int slots(int table) { return z.u32(table + 0x20) >>> 2; }
        /** The keys of a hash table and where the value of each is. */
        Map<Long, Integer> table(int table, int step) throws IOException {
            int values = ref(table + 0x18), at = ref(table + 0x28);
            Map<Long, Integer> out = new TreeMap<>();
            for (int i = 0; i < slots(table); ++i) if (z.u32(at + 4 * i) != -1) out.put(z.u32(at + 4 * i) & 0xffffffffL, values + step * i);
            return out;
        }
        Map<String, Integer> named(int table) throws IOException {
            Map<String, Integer> out = new HashMap<>();
            for (Map.Entry<Long, Integer> e : table(table, 4).entrySet()) out.put(names.getOrDefault(e.getKey(), String.valueOf(e.getKey())), e.getValue());
            return out;
        }
        List<Integer> weights(int mode) throws IOException {
            Integer at = table(ref(data + ONLINE), 8).get((long) mode);
            List<Integer> out = new ArrayList<>();
            if (at == null || !refs.contains(at)) return out;
            int list = z.ref(at), items = ref(list + 0x20);
            for (int i = 0; i < z.u32(list + 0x10); ++i) out.add(ref(items + 8 * i));
            return out;
        }
    }

    private static double number(Object v) throws IOException {
        double d = Double.NaN;
        try { d = v instanceof Double ? (Double) v : v instanceof String ? Double.parseDouble(((String) v).trim()) : Double.NaN; } catch (NumberFormatException e) { }
        if (!(d >= 0 && d <= 1e6)) throw bad(v + " is not a weight");
        return d;
    }
    @SuppressWarnings("unchecked") private static Map<String, Object> map(Object v, String what) throws IOException {
        if (v == null) return Collections.emptyMap();
        if (!(v instanceof Map)) throw bad(what + " is not a table");
        return new TreeMap<>((Map<String, Object>) v); // in the order of the names, as run.py keeps the rules
    }

    /** systemData.igz with the rules in it; its size stays. NOTES gets what the game has no place for. */
    static byte[] apply(byte[] blob, Map<String, Object> rules, List<String> notes) throws IOException {
        try { return put(blob, rules, notes); } catch (RuntimeException e) { throw new IOException("item rules: a damaged systemData.igz (" + e + ")", e); }
    }
    private static byte[] put(byte[] blob, Map<String, Object> rules, List<String> notes) throws IOException {
        Tables t = new Tables(blob);
        byte[] out = blob.clone();
        ByteBuffer to = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
        int base = to.getInt(0x28);
        List<Integer> race = t.weights(RACE);
        if (race.size() != POSITIONS) throw bad("the online race has no table for each position");
        for (String section : new String[] {"race", "battle", "bacon"}) {
            Object asked = rules.get(section);
            if (asked == null) continue;
            boolean places = section.equals("race");
            List<Integer> tables = places ? race : t.weights(section.equals("battle") ? BATTLE : BACON);
            if (!places && tables.size() > 1) tables = tables.subList(0, 1);
            if (places && !(asked instanceof List)) throw bad("race is not a list");
            List<Object> wanted = places ? MiniJson.array(asked) : Collections.singletonList(asked);
            if (wanted.size() > tables.size()) throw bad(section + " has " + wanted.size() + " tables, the game " + tables.size());
            for (int p = 0; p < wanted.size(); ++p) {
                int table = tables.get(p), added = 0, slot = 0;
                String where = places ? "position " + (p + 1) : section;
                Map<String, Integer> has = t.named(table);
                for (Map.Entry<String, Object> e : map(wanted.get(p), where).entrySet()) {
                    float weight = (float) number(e.getValue());
                    Integer at = has.get(e.getKey());
                    if (at != null) { to.putFloat(base + at, weight); continue; }
                    if (number(e.getValue()) == 0) continue;
                    // An item that this table does not have goes into its next empty place.
                    int keys = t.ref(table + 0x28);
                    while (slot < t.slots(table) && t.z.u32(keys + 4 * slot) != -1) ++slot;
                    if (!t.keys.containsKey(e.getKey()) || slot >= t.slots(table)) { notes.add(e.getKey() + " cannot be added to the " + where + " table"); continue; }
                    to.putInt(base + keys + 4 * slot, (int) (long) t.keys.get(e.getKey()));
                    to.putFloat(base + t.ref(table + 0x18) + 4 * slot, weight);
                    ++slot; ++added;
                }
                if (added > 0) { to.putInt(base + table + 0x30, t.z.u32(table + 0x30) + added); notes.add(added + " item(s) added to the " + where + " table (experimental)"); }
            }
        }
        Map<String, Integer> waits = t.named(t.ref(t.data + COOLDOWNS));
        for (Map.Entry<String, Object> e : map(rules.get("cooldowns"), "cooldowns").entrySet()) {
            if (waits.containsKey(e.getKey())) to.putFloat(base + waits.get(e.getKey()), (float) number(e.getValue()));
            else notes.add(e.getKey() + " has no cooldown in this game");
        }
        if (rules.get("writes") != null && !(rules.get("writes") instanceof List)) throw bad("writes is not a list");
        String sha = null;
        for (Object x : MiniJson.array(rules.get("writes"))) { // values for exactly this file
            Map<String, Object> w = map(x, "write");
            if (sha == null) sha = ModPackage.sha(blob);
            if (!sha.equals(w.get("sha256"))) { notes.add("write at " + MiniJson.text(w, "offset") + " made for another systemData.igz: skipped"); continue; }
            Object o = w.get("offset"), f = w.get("f32"), u = w.get("u32");
            if (!(o instanceof Double) || (Double) o % 1 != 0 || (Double) o < 0 || (Double) o > t.z.length() - 4 || (Double) o % 4 != 0) throw bad("write offset " + o + " outside the data");
            int at = base + (int) (double) (Double) o;
            if (f instanceof Double && Math.abs((Double) f) <= Float.MAX_VALUE) to.putFloat(at, (float) (double) (Double) f);
            else if (f == null && u instanceof Double && Math.abs((Double) u) < 1L << 52) to.putInt(at, (int) (long) (double) (Double) u);
            else throw bad("write without a value");
        }
        return out;
    }

    /** PATCHES (the loader's, one for an archive at most) with the rules over them, for every update archive from the second on
     *  that the game loads: its own (OWN: the names in its archives folder) and the mods' (FILES: where in the game -> the file).
     *  The new patches are written to INTO. */
    static List<File> prepare(ModBuild.Game game, List<String> own, Map<String, File> files, List<File> patches, Map<String, Object> rules, File into, List<String> notes) throws IOException {
        Saves.deleteTree(into);
        if (rules.isEmpty()) return patches;
        Map<String, String> copies = new TreeMap<>(); // lower case -> as the game has it
        for (String n : own) if (ModJoin.number("archives/" + n) >= 2) copies.put("archives/" + n.toLowerCase(Locale.ROOT), "archives/" + n);
        Map<String, File> brought = new HashMap<>();
        for (Map.Entry<String, File> f : files.entrySet()) if (ModJoin.number(f.getKey()) >= 2) { copies.put(f.getKey().toLowerCase(Locale.ROOT), f.getKey()); brought.put(f.getKey().toLowerCase(Locale.ROOT), f.getValue()); }
        Map<String, File> was = new HashMap<>();
        for (File p : patches) was.put(ModArchive.guest(p).toLowerCase(Locale.ROOT), p);
        List<File> out = new ArrayList<>(patches);
        if (!into.mkdirs()) throw new IOException("mkdir " + into.getName());
        boolean done = false;
        for (Map.Entry<String, String> c : copies.entrySet()) {
            File mod = brought.get(c.getKey());
            try (FileInputStream in = mod != null ? new FileInputStream(mod) : game.open(c.getValue())) {
                if (in == null || mod != null && ModArchive.locked(mod)) continue;
                ModArchive a = new ModArchive(in.getChannel());
                String[] paths = a.paths();
                int index = -1;
                for (int i = 0; i < paths.length && index < 0; ++i) if (paths[i].equalsIgnoreCase(ModRacers.SYSTEM)) index = i;
                if (index < 0) continue;
                String guest = "/app0/" + c.getValue();
                File old = was.get(guest.toLowerCase(Locale.ROOT)), one = new File(into, ModArchive.patchName(guest));
                byte[] now = old == null ? null : a.changed(old, index);
                TreeMap<Integer, ModArchive.Replacement> entry = new TreeMap<>();
                entry.put(index, new ModArchive.Replacement(apply(now != null ? now : a.extract(index), rules, notes)));
                if (old == null) a.patch(one, guest, entry);
                else {
                    File only = new File(into, "one.tmp");
                    a.patch(only, ModArchive.guest(old), entry);
                    ModArchive.over(one, old, only);
                    only.delete();
                    out.remove(old);
                }
                out.add(one);
                done = true;
            }
        }
        if (!done) throw bad("the game has no " + ModRacers.SYSTEM);
        return out;
    }
}

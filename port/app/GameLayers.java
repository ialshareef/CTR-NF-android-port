package dev.ctrnf.testapp;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A game made of more than one folder, read as one and never merged on the storage: PS4 PKG Tool's Image0 (the files) with Sc0
 *  (its sce_sys), and the base game with the folder of its update over it, whose files win (as OCTR's tools/merge_update.py does).
 *
 *  The registration, the edition folders and the index's stamp know a game by one text, its document. A game of one folder keeps
 *  that folder's document as it always was; one of several holds them all in that text, the lowest first. */
final class GameLayers {
    private static final String MARK = "layers\n";
    /** A folder's document, and where its content stands in the game: "" at its root, or "sce_sys". */
    static final class Layer {
        final String at, doc;
        Layer(String at, String doc) { this.at = at; this.doc = doc; }
    }
    static List<Layer> of(String doc) {
        List<Layer> out = new ArrayList<>();
        if (!doc.startsWith(MARK)) { out.add(new Layer("", doc)); return out; }
        for (String l : doc.substring(MARK.length()).split("\n")) { int t = l.indexOf('\t'); if (t >= 0) out.add(new Layer(l.substring(0, t), l.substring(t + 1))); }
        return out;
    }
    static String doc(List<Layer> layers) {
        if (layers.size() == 1 && layers.get(0).at.isEmpty()) return layers.get(0).doc;
        StringBuilder s = new StringBuilder(MARK);
        for (Layer l : layers) s.append(l.at).append('\t').append(l.doc).append('\n');
        return s.toString();
    }
    /** The same game with another over it. */
    static String over(String base, String update) { List<Layer> all = of(base); all.addAll(of(update)); return doc(all); }

    interface Child { String of(String parent, String name) throws Exception; }
    /** The document of a file of the game ("sce_sys/param.sfo"), from the highest folder that has it, or null. */
    static String find(String doc, String path, Child child) throws Exception {
        List<Layer> all = of(doc);
        for (int i = all.size() - 1; i >= 0; --i) {
            Layer l = all.get(i);
            String rest = l.at.isEmpty() ? path : path.startsWith(l.at + "/") ? path.substring(l.at.length() + 1) : null, at = l.doc;
            if (rest == null) continue;
            for (String name : rest.split("/")) if ((at = child.of(at, name)) == null) break;
            if (at != null) return at;
        }
        return null;
    }

    /** A dump's folder as layers, and its eboot.bin and param.sfo (null when it has none). Null when it is no dump's folder. */
    static final class Dump { String doc; Importer.Entry eboot, sfo; }
    static Dump dump(Importer.Tree t, String id, List<Importer.Entry> kids) {
        Dump d = new Dump();
        Importer.Entry eboot = Importer.child(kids, "eboot.bin", false), sys = Importer.child(kids, "sce_sys", true), image = Importer.child(kids, "Image0", true);
        List<Importer.Entry> in = image == null ? null : t.in(image.id);
        Importer.Entry inner = in == null ? null : Importer.child(in, "eboot.bin", false);
        // eboot.bin copied by hand next to Image0 is still a folder of PKG Tool's, unless the rest of the game is there too
        if (eboot != null && sys != null && (inner == null || Importer.child(kids, "sce_module", true) != null)) {
            d.doc = id; d.eboot = eboot; d.sfo = Importer.child(t.in(sys.id), "param.sfo", false);
            return d;
        }
        if (inner == null) return null;
        List<Layer> layers = new ArrayList<>();
        layers.add(new Layer("", image.id));
        d.eboot = inner;
        Importer.Entry own = Importer.child(in, "sce_sys", true);
        if (own != null) d.sfo = Importer.child(t.in(own.id), "param.sfo", false);
        if (d.sfo == null) for (Importer.Entry e : new Importer.Entry[] {Importer.child(kids, "Sc0", true), sys}) {
            if (e == null || (d.sfo = Importer.child(t.in(e.id), "param.sfo", false)) == null) continue;
            layers.add(new Layer("sce_sys", e.id));
            break;
        }
        d.doc = doc(layers);
        return d;
    }

    /** Every file of a game by its place, the update's over the base game's. */
    static Map<String, Importer.Item> files(Importer.Tree t, String doc) {
        Map<String, Importer.Item> out = new LinkedHashMap<>();
        for (Layer l : of(doc)) { List<Importer.Item> in = new ArrayList<>(); Importer.list(t, l.doc, l.at, in, 0); for (Importer.Item i : in) out.put(i.rel, i); }
        return out;
    }
    /** An update's folder holds only what it changes; a folder into which the update was merged holds all that the base game has. */
    static boolean whole(java.util.Set<String> base, java.util.Set<String> update) {
        for (String f : base) if (!f.startsWith("sce_sys/") && !update.contains(f)) return false;
        return true;
    }
    static final String UPDATE = "01.21";
    /** Of the games found: an update's folder and the one base game of its edition become one game, in the update's place in the list.
     *  A merged folder stays as it is; two base games of an edition stay apart, since the app cannot know which one is meant. */
    static void join(Importer.Tree t, List<Importer.Found> games) {
        Map<String, Importer.Found> bases = new LinkedHashMap<>();
        java.util.Set<String> twice = new java.util.HashSet<>();
        for (Importer.Found f : games) if (f.problem == null && GameFolder.known(f.title) && !UPDATE.equals(f.version) && bases.put(f.title, f) != null) twice.add(f.title);
        for (Importer.Found f : new ArrayList<>(games)) {
            if (f.problem != null || !GameFolder.known(f.title) || !UPDATE.equals(f.version)) continue;
            Map<String, Importer.Item> own = files(t, f.id);
            for (Importer.Item i : own.values()) f.size += i.size;
            Importer.Found b = twice.contains(f.title) ? null : bases.get(f.title);
            if (b == null || whole(files(t, b.id).keySet(), own.keySet())) continue;
            f.id = over(b.id, f.id);
            f.size = 0;
            for (Importer.Item i : files(t, f.id).values()) f.size += i.size;
            f.path = (b.path.isEmpty() ? "." : b.path) + " + " + (f.path.isEmpty() ? "." : f.path);
            f.joined = true;
            games.remove(b);
        }
    }
    /** The whole game is about 22 GB; a folder far below that is likely an update alone, or a dump cut short. */
    static boolean small(Importer.Found f) { return UPDATE.equals(f.version) && f.size < (15L << 30); }
}

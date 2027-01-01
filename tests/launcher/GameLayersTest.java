package dev.ctrnf.testapp;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/** Extracted games as the player has them (GameLayers, Importer.look): PS4 PKG Tool's Image0 and Sc0, the base game with its update in
 *  a folder of its own, and what the app says of a folder with only a PKG file. Made-up folders, no game data. Run: tests/launcher/run.sh */
public class GameLayersTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }

    /** Folders in memory: a path is its own document. */
    static final class Made implements Importer.Tree {
        final Map<String, byte[]> files = new TreeMap<>();
        Made put(String path, String text) { files.put("/" + path, text.getBytes(StandardCharsets.UTF_8)); return this; }
        Made sfo(String path, String title, String version) { files.put("/" + path, GameLayersTest.sfo(title, version)); return this; }
        @Override public List<Importer.Entry> in(String id) {
            Map<String, Importer.Entry> out = new LinkedHashMap<>();
            for (Map.Entry<String, byte[]> f : files.entrySet()) if (f.getKey().startsWith(id + "/")) {
                String rest = f.getKey().substring(id.length() + 1), name = rest.split("/")[0];
                boolean dir = rest.indexOf('/') >= 0;
                out.put(name, new Importer.Entry(id + "/" + name, name, dir ? android.provider.DocumentsContract.Document.MIME_TYPE_DIR : "application/octet-stream", dir ? 0 : f.getValue().length));
            }
            return new ArrayList<>(out.values());
        }
        @Override public byte[] read(String id, int max) { return files.get(id); }
        Importer.Inspection look() { Importer.Inspection in = new Importer.Inspection(null); Importer.look(this, in, ""); return in; }
        String find(String doc, String path) throws Exception {
            return GameLayers.find(doc, path, (parent, name) -> { for (Importer.Entry e : in(parent)) if (e.name.equals(name)) return e.id; return null; });
        }
    }
    static byte[] sfo(String title, String version) {
        String[][] kv = {{"APP_VER", version}, {"TITLE", "Made up"}, {"TITLE_ID", title}};
        ByteArrayOutputStream keys = new ByteArrayOutputStream(), data = new ByteArrayOutputStream();
        ByteBuffer b = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46535000).putInt(0x101).putInt(0).putInt(0).putInt(kv.length);
        for (String[] e : kv) {
            byte[] v = (e[1] + "\0").getBytes(StandardCharsets.UTF_8), k = (e[0] + "\0").getBytes(StandardCharsets.UTF_8);
            b.putShort((short) keys.size()).putShort((short) 0x204).putInt(v.length).putInt(v.length).putInt(data.size());
            keys.write(k, 0, k.length); data.write(v, 0, v.length);
        }
        int at = b.position();
        b.put(keys.toByteArray()); b.putInt(8, at); b.putInt(12, b.position()); b.put(data.toByteArray());
        return Arrays.copyOf(b.array(), b.position());
    }
    static final String EU = GameInfo.EUROPE, US = GameInfo.USA;
    static Made flat(Made m, String at, String title, String version, String... more) {
        m.put(at + "/eboot.bin", "run " + version).put(at + "/sce_module/libc.prx", "m").sfo(at + "/sce_sys/param.sfo", title, version);
        for (String f : more) m.put(at + "/" + f, f + " " + version);
        return m;
    }
    static Made tool(Made m, String at, String title, String version, String... more) {
        m.put(at + "/Image0/eboot.bin", "run " + version).put(at + "/Image0/sce_module/libc.prx", "m").sfo(at + "/Sc0/param.sfo", title, version).put(at + "/Sc0/icon0.png", "i");
        for (String f : more) m.put(at + "/Image0/" + f, f + " " + version);
        return m;
    }
    static String text(Made m, String doc, String path) throws Exception { String d = m.find(doc, path); return d == null ? null : new String(m.files.get(d), StandardCharsets.UTF_8); }

    public static void main(String[] args) throws Exception {
        // one folder: its document stays what it always was, so settings of earlier versions go on working
        Made m = flat(new Made(), "CTR", EU, "01.21", "archives/a.pak");
        Importer.Inspection in = m.look();
        check(in.games.size() == 1 && in.games.get(0).id.equals("/CTR") && !in.games.get(0).joined, "a merged game is its folder: " + in.games);
        check(GameLayers.of("primary:CTR").size() == 1 && GameLayers.doc(GameLayers.of("primary:CTR")).equals("primary:CTR"), "a folder's document there and back");

        // PS4 PKG Tool's folders
        m = tool(new Made(), "x/CTR", US, "01.21", "archives/a.pak", "archives/b.pak");
        in = m.look();
        Importer.Found f = in.games.size() == 1 ? in.games.get(0) : new Importer.Found();
        check(f.problem == null && US.equals(f.title) && "01.21".equals(f.version) && "x/CTR".equals(f.path) && f.eboot.id.equals("/x/CTR/Image0/eboot.bin"), "Image0 and Sc0 are found as a game: " + in.games);
        check(m.find(f.id, "sce_sys/param.sfo").equals("/x/CTR/Sc0/param.sfo") && m.find(f.id, "archives/a.pak").equals("/x/CTR/Image0/archives/a.pak") && m.find(f.id, "Sc0/param.sfo") == null && m.find(f.id, "no/such") == null, "its files by their place in the game");
        check(new java.util.TreeSet<>(GameLayers.files(m, f.id).keySet()).toString().equals("[archives/a.pak, archives/b.pak, eboot.bin, sce_module/libc.prx, sce_sys/icon0.png, sce_sys/param.sfo]"), "the same list as a merged game's: " + GameLayers.files(m, f.id).keySet());
        m = tool(new Made(), "CTR", US, "01.21"); m.put("CTR/eboot.bin", "copied by hand").sfo("CTR/sce_sys/param.sfo", US, "01.21");
        in = m.look();
        check(in.games.size() == 1 && in.games.get(0).eboot.id.equals("/CTR/Image0/eboot.bin"), "an eboot.bin copied next to Image0 does not hide the game");
        m = new Made().put("CTR/Image0/eboot.bin", "run");
        in = m.look();
        check(in.games.size() == 1 && "sce_sys/param.sfo".equals(in.games.get(0).problem), "Image0 without Sc0: said as missing");
        in = new Made().put("eboot.bin", "run").put("archives/a.pak", "a").look();
        check(in.games.isEmpty() && in.noSystem, "Image0 itself picked: the folder above is asked for");

        // the base game and its update beside it, in every mix of the two layouts
        for (int i = 0; i < 4; ++i) {
            m = new Made();
            if ((i & 1) == 0) flat(m, "G/CUSA14876", EU, "01.00", "archives/a.pak", "archives/b.pak", "data/only-base"); else tool(m, "G/CUSA14876", EU, "01.00", "archives/a.pak", "archives/b.pak", "data/only-base");
            if ((i & 2) == 0) flat(m, "G/CUSA14876-patch", EU, "01.21", "archives/b.pak", "archives/new.pak"); else tool(m, "G/CUSA14876-patch", EU, "01.21", "archives/b.pak", "archives/new.pak");
            in = m.look();
            f = in.games.size() == 1 ? in.games.get(0) : new Importer.Found();
            check(f.joined && "01.21".equals(f.version) && f.path.equals("G/CUSA14876 + G/CUSA14876-patch"), i + ": one game of two folders: " + in.games);
            check("run 01.21".equals(text(m, f.id, "eboot.bin")) && f.eboot.id.contains("-patch") && "archives/b.pak 01.21".equals(text(m, f.id, "archives/b.pak")), i + ": the update's files win");
            check("archives/a.pak 01.00".equals(text(m, f.id, "archives/a.pak")) && "data/only-base 01.00".equals(text(m, f.id, "data/only-base")) && "archives/new.pak 01.21".equals(text(m, f.id, "archives/new.pak")), i + ": the rest from the base game, and what the update adds");
            check("01.21".equals(GameInfo.readSfo(m.files.get(m.find(f.id, "sce_sys/param.sfo"))).get("APP_VER")), i + ": and its version is the update's");
            long size = 0; for (String p : GameLayers.files(m, f.id).keySet()) size += m.files.get(m.find(f.id, p)).length;
            check(size == f.size, i + ": a file in both folders counts once");
            // the registration in the settings file, as one text
            Properties p = new Properties(); GameFolder.remember(p, EU, "tree", f.id, "w", f.version, f.name);
            java.io.StringWriter w = new java.io.StringWriter(); p.store(w, null); Properties q = new Properties(); q.load(new java.io.StringReader(w.toString()));
            check(GameFolder.slot(q, EU).doc.equals(f.id), i + ": kept in the settings as it is");
        }
        // what must not be joined
        m = flat(flat(new Made(), "base", EU, "01.00", "archives/a.pak"), "merged", EU, "01.21", "archives/a.pak", "archives/n.pak");
        in = m.look();
        check(in.games.size() == 2 && !in.games.get(0).joined && !in.games.get(1).joined, "a merged folder needs no base game: " + in.games);
        m = flat(flat(new Made(), "base", US, "01.00", "archives/a.pak"), "patch", EU, "01.21", "archives/n.pak");
        in = m.look();
        check(in.games.size() == 2 && !in.games.get(0).joined && !in.games.get(1).joined, "never one edition's update over the other edition: " + in.games);
        m = flat(flat(flat(new Made(), "one", EU, "01.00", "archives/a.pak"), "two", EU, "01.00", "archives/b.pak"), "patch", EU, "01.21", "archives/n.pak");
        in = m.look();
        check(in.games.size() == 3, "two base games: the app does not choose: " + in.games);
        m = tool(tool(flat(flat(new Made(), "US/app", US, "01.00", "archives/a.pak"), "US/patch", US, "01.21", "archives/n.pak"), "EU/app", EU, "01.00", "archives/a.pak"), "EU/patch", EU, "01.21", "archives/n.pak");
        in = m.look();
        check(in.games.size() == 2 && in.games.get(0).joined && in.games.get(1).joined && !in.games.get(0).title.equals(in.games.get(1).title), "both editions, each with its own update: " + in.games);

        // only part of a game, or a PKG file
        f = flat(new Made(), "patch", EU, "01.21", "archives/n.pak").look().games.get(0);
        check(GameLayers.small(f), "an update alone is far below the game's size"); f.size = 22L << 30; check(!GameLayers.small(f), "a whole game is not");
        in = new Made().put("CTR.PKG", "x").put("more/update.pkg", "x").look();
        check(in.games.isEmpty() && in.packages == 2 && !in.noSystem, "a folder with only PKG files is told apart from an empty one");
        List<GameFolder.Item> both = GameFolder.over(Arrays.asList(new GameFolder.Item("a", "base-a", false, 1, 1), new GameFolder.Item("d", "base-d", true, 0, 1), new GameFolder.Item("a", "update-a", false, 2, 2)));
        check(both.size() == 2 && both.get(0).doc.equals("update-a") && both.get(0).size == 2, "the loader's list names each file once, the update's");
        System.out.println("GameLayersTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

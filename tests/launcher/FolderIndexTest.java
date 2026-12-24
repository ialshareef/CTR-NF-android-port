package dev.ctrnf.testapp;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/** The list of a game folder's files when the storage is full (GameFolder.write), a prepared folder that cannot be put in place
 *  (GamePrep.replace, also of imported boot files), and the settings in a report (SettingsLog.forReport). Run: tests/launcher/run.sh */
public class FolderIndexTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    public static void main(String[] args) throws Exception {
        File tmp = Files.createTempDirectory("index").toFile();
        try {
            File idx = new File(tmp, "index"), docs = new File(tmp, "docs"), full = new File("/dev/full");
            List<GameFolder.Item> items = Arrays.asList(new GameFolder.Item("sce_sys", "d:1", true, 0, 5), new GameFolder.Item("sce_sys/über.sfo", "d:2", false, 7, 6));
            GameFolder.write(items, idx, docs);
            check(new String(Files.readAllBytes(idx.toPath()), StandardCharsets.UTF_8).equals("D\t0\t5\tsce_sys\nF\t7\t6\tsce_sys/über.sfo\n"), "the loader's index");
            check(GameFolder.docs(docs).toString().equals("{sce_sys=d:1, sce_sys/über.sfo=d:2}"), "the documents");
            if (full.exists()) for (int i = 0; i < 2; ++i) { // Linux: every write to it says that the storage is full
                boolean said = false;
                try { GameFolder.write(items, i == 0 ? full : idx, i == 0 ? docs : full); } catch (java.io.IOException e) { said = true; }
                check(said, "storage full: an error, never a list cut short");
            }
            File dest = new File(tmp, "boot-X"), aside = new File(tmp, "boot-X.old-1"), made = new File(tmp, "boot-X.part");
            dest.mkdirs(); Files.write(new File(dest, "boot-linked.bin").toPath(), new byte[3]);
            boolean said = false;
            try { GamePrep.replace(made, dest, aside); } catch (java.io.IOException e) { said = true; } // there is no new folder: its rename fails
            check(said && new File(dest, "boot-linked.bin").length() == 3 && !aside.exists(), "the new files cannot be put in place: the earlier ones are back");
            made.mkdirs(); GamePrep.replace(made, dest, aside);
            check(dest.list().length == 0 && new File(aside, "boot-linked.bin").isFile() && !made.exists(), "in place, the earlier ones kept aside");
        } finally { Saves.deleteTree(tmp); }

        Properties p = new Properties();
        String[] hidden = {"folder_where", "folder_tree", "folder_doc", "edition_CUSA14876_where", "import_uri", "import_game_id", "import_dest", "game_dir", PlayerName.KEY, "anything"};
        for (String k : hidden) p.setProperty(k, k.equals("anything") ? "some/folder" : "MyPlace");
        p.setProperty("lang", "ar"); p.setProperty("folder_title", "CUSA13795"); p.setProperty("game_dir2", "");
        Map<String, String> m = SettingsLog.forReport(p);
        boolean none = m.size() == hidden.length + 3;
        for (String k : hidden) none &= m.get(k).equals("(not shown)");
        check(none && !m.toString().contains("MyPlace") && m.get("lang").equals("ar") && m.get("folder_title").equals("CUSA13795"), "a report says what is set, not where the game is or who plays: " + m);
        check(p.getProperty("folder_where").equals("MyPlace"), "the settings themselves stay");
        System.out.println("FolderIndexTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

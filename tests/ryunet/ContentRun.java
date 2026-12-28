package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** The app's side for content_test.py. Reads one job a line: words with tabs between them; answers "= ..." for each. */
final class ContentRun {
    static byte[] all(String f) throws Exception { return Files.readAllBytes(new File(f).toPath()); }
    static Map<String, File> pairs(String s) { Map<String, File> m = new TreeMap<>(); if (!s.isEmpty()) for (String p : s.split("\\|")) { String[] w = p.split("=", 2); m.put(w[0], new File(w[1])); } return m; }
    static List<File> list(String s) { List<File> l = new ArrayList<>(); if (!s.isEmpty()) for (String p : s.split("\\|")) l.add(new File(p)); return l; }
    public static void main(String[] a) throws Exception {
        java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in, StandardCharsets.UTF_8));
        java.io.PrintStream out = new java.io.PrintStream(System.out, true, "UTF-8");
        for (String l; (l = in.readLine()) != null; ) {
            String[] w = l.split("\t", -1);
            try {
                if (w[0].equals("apply")) { // SYSTEMDATA RULES OUT
                    List<String> notes = new ArrayList<>();
                    byte[] made = ItemRules.apply(all(w[1]), MiniJson.object(MiniJson.parse(new String(all(w[2]), StandardCharsets.UTF_8))), notes);
                    Files.write(new File(w[3]).toPath(), made);
                    out.println("= " + String.join("|", notes));
                    continue;
                }
                File game = new File(w[1]);
                ModBuild.Game g = p -> { File f = new File(game, p); return f.isFile() ? new FileInputStream(f) : null; };
                List<String> own = Arrays.asList(new File(game, "archives").list());
                long t = System.nanoTime();
                if (w[0].equals("prepare")) { // GAME FILES PATCHES RULES INTO
                    List<File> r = ItemRules.prepare(g, own, pairs(w[2]), list(w[3]), MiniJson.object(MiniJson.parse(new String(all(w[4]), StandardCharsets.UTF_8))), new File(w[5]), new ArrayList<>());
                    StringBuilder s = new StringBuilder("= ");
                    for (File f : r) s.append(s.length() > 2 ? "|" : "").append(ModArchive.guest(f)).append('=').append(f.getPath());
                    out.println(s);
                } else { // content GAME CODE PATCHES FILES
                    OnlineContent c = OnlineContent.of(g, own, pairs(w[2]), list(w[3]), pairs(w[4]));
                    out.println("= " + c.kind + "|" + (System.nanoTime() - t) / 1000000 + "|" + String.join("|", c.reasons));
                }
            } catch (java.io.IOException e) { out.println("= REFUSED " + e.getMessage()); }
        }
    }
}

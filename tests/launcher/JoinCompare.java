package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The racers of real mods' update archives merged by the app's code, for join-compare.sh (not a test by itself).
 *  Arguments: the game's folder, the archive to write, and for each mod its update archive=its racer,racer... */
public class JoinCompare {
    static Map<String, byte[]> read(File f, boolean registration) throws Exception {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (FileInputStream in = new FileInputStream(f)) {
            ModArchive a = new ModArchive(in.getChannel());
            String[] p = a.paths();
            for (int i = 0; i < p.length; ++i) if (!registration || ModJoin.registration(p[i])) out.put(p[i], a.extract(i));
        }
        return out;
    }
    public static void main(String[] a) throws Exception {
        long t = System.nanoTime();
        Map<String, byte[]> game = new HashMap<>();
        for (String n : new String[] {"update.pak", "update2.pak"}) game.putAll(read(new File(a[0], "archives/" + n), true));
        List<ModRacers.Source> s = new ArrayList<>();
        int flags = 0;
        for (int i = 2; i < a.length; ++i) {
            String[] w = a[i].split("=");
            Set<String> own = new HashSet<>();
            for (String r : w[1].split(",")) own.add("archives/driver" + r.toLowerCase() + ".pak");
            s.add(new ModRacers.Source(w[0], read(new File(w[0]), false), own));
            try (FileInputStream in = new FileInputStream(w[0])) { flags = new ModArchive(in.getChannel()).flags(); }
        }
        Map<String, String> added = new LinkedHashMap<>();
        ModArchive.write(new File(a[1]), ModRacers.merge(game, s, new HashSet<>(), added), flags);
        System.out.println("app: " + added.keySet() + " in " + (System.nanoTime() - t) / 1000000 + " ms");
    }
}

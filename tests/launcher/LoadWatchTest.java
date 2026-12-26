package dev.ctrnf.testapp;

/** A load that can never end told from one that is only long (LoadWatch), on lines as the game and the loader print them.
 *  Run: tests/launcher/run.sh */
public class LoadWatchTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final String BEGIN = "LOADING LEVEL: 'octane/t929_neo_cortex_city/t929_neo_cortex_city'",
        ARMED = "Load guard: chunk 't929_neo_cortex_city:GlobalChunk' failed while 'octane/t929_neo_cortex_city/t929_neo_cortex_city' loads; the game restarts if it has not finished in 45 s",
        STUCK = "Load guard: 'octane/t929_neo_cortex_city/t929_neo_cortex_city' cannot finish loading: chunk 't929_neo_cortex_city:GlobalChunk' failed (it needs \"materialinstances/neocortexcity/neocortexcity_minimap_materials.igz\")",
        END = "------------- level finished loading in 4.90 secs (63.29)-------------";
    static LoadWatch watch() { LoadWatch w = new LoadWatch(); w.brought.put("t929_neo_cortex_city.pak", "Neo Cortex City"); return w; }

    public static void main(String[] args) {
        LoadWatch w = watch();
        check(w.line(BEGIN, 0) == null, "a load begins");
        check(w.line("ERROR: [Streaming] Failed to load chunk 't929_neo_cortex_city:GlobalChunk'", 1000) == null && w.line(ARMED, 1000) == null, "a part that failed is not yet a failure: the level may still finish");
        LoadWatch.Failure f = w.line(STUCK, 46_000);
        check(f != null && f.level.endsWith("t929_neo_cortex_city") && f.chunk.equals("t929_neo_cortex_city:GlobalChunk"), "the loader's finding is a failure");
        check(f != null && f.file.equals("materialinstances/neocortexcity/neocortexcity_minimap_materials.igz") && f.mod.equals("Neo Cortex City"), "it names the file and the mod");
        check(w.line(STUCK, 47_000) == null && w.note(500_000) == null, "said once");

        w = watch();
        w.line(BEGIN, 0); w.line(ARMED, 1000);
        check(w.line(END, 30_000) == null && w.line(STUCK, 46_000) == null, "a level that finished after all is never called stuck");

        w = watch();
        w.line(BEGIN, 0);
        check(w.note(59_000) == null, "no note in the first minute");
        String n = w.note(61_000);
        check(n != null && n.contains("Neo Cortex City") && n.contains("no failure"), "a long load without a failure is only noted: " + n);
        check(w.note(62_000) == null && w.note(125_000) != null, "once a minute");
        check(w.line("Frame stats: 30.0 FPS", 600_000) == null, "ten minutes without a finding: still no failure");

        w = watch();
        w.line(BEGIN, 0); w.paused(true, 10_000);
        check(w.note(300_000) == null, "nothing while paused");
        w.paused(false, 300_000);
        check(w.note(310_000) == null && w.note(351_000) != null, "the pause does not count as loading");

        w = watch();
        w.line("LOADING LEVEL: 'Octane/Octane_StartScreen/Octane_StartScreen'", 0);
        f = w.line("Load guard: 'Octane/Octane_StartScreen/Octane_StartScreen' cannot finish loading: chunk 'x' failed", 46_000);
        check(f != null && f.mod.isEmpty() && f.file.isEmpty(), "the game's own level: no mod is blamed, no file invented");
        check(watch().line(STUCK, 1) == null, "without a load there is nothing to fail");

        // as on the phone, whose loader has no guard: the game's own lines (REDMAGIC 9 Pro, 2026-12-27)
        String part = "ERROR: [Streaming] Failed to load chunk 't929_neo_cortex_city:GlobalChunk'",
            info = "Chunk info file \"packages/generated/maps/octane/t929_neo_cortex_city/t929_neo_cortex_city_pkg.igz\" for chunk \"t929_neo_cortex_city_pkg\" failed to load.  This is likely caused by an asset in the chunk failing to build.",
            need = "Required file \"textures/colormap,textures@!actors!crash1!enemies!gangsterrat!gangsterrat_gun_c`tga,111.igz\" for chunk \"t929_neo_cortex_city_pkg\" failed to load.";
        w = watch();
        w.line(BEGIN, 0); w.line(part, 1000); w.line(info, 1001);
        check(w.due(45_000) == null, "not before 45 s after the part failed");
        f = w.due(46_000);
        check(f != null && f.mod.equals("Neo Cortex City") && f.chunk.equals("t929_neo_cortex_city:GlobalChunk") && f.file.endsWith("_pkg.igz"), "then it is a failure, with the mod and the file");
        check(w.due(100_000) == null && w.line(STUCK, 100_000) == null, "said once");
        w = watch();
        w.line(BEGIN, 0); w.line(info, 900); w.line(need, 1000); w.line(need.replace("gun_c", "hat_c"), 1000); w.line(part, 1001);
        f = w.due(47_000);
        check(f != null && f.file.contains("gangsterrat_gun_c"), "the first required file is named, not the list of parts");
        w = watch();
        w.line(BEGIN, 0); w.line(part, 1000); w.line(END, 40_000);
        check(w.due(90_000) == null, "a level that finished after all");
        w = watch();
        w.line(BEGIN, 0); w.line(part, 1000); w.paused(true, 5_000);
        check(w.due(300_000) == null, "not while paused");
        w.paused(false, 300_000);
        check(w.due(320_000) == null && w.due(342_000) != null, "the pause does not count");
        w = watch();
        w.line(part, 0); w.line(BEGIN, 1000);
        check(w.due(900_000) == null, "a part that failed outside a level load changes nothing, and a long load alone is no failure");
        System.out.println("LoadWatchTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

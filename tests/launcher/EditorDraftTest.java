package dev.ctrnf.testapp;

import java.io.File;
import java.nio.file.Files;
import java.util.Properties;

/** What the touch controls editor stores (EditorDraft): every change at once, undo, reset, other layouts, and what
 *  earlier versions left. Run: tests/launcher/run.sh */
public class EditorDraftTest {
    static int failed, passed;
    static void check(boolean ok, String what) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    static final int CROSS = 0, L2 = 4, DOWN = 9;

    public static void main(String[] args) throws Exception {
        File dir = new File(Files.createTempDirectory("draft").toFile(), "settings/controls");
        dir.mkdirs();
        File draft = new File(dir, EditorDraft.FILE);

        String[] use = {"?"};
        java.util.function.Consumer<String> used = s -> use[0] = s;

        EditorDraft d = new EditorDraft(dir, "default", used);
        d.change(true);
        check(d.id.equals("default") && !d.canUndo() && dir.list().length == 0 && use[0].equals("?"), "looking stores nothing and chooses nothing");

        // ---- every change is stored at once ----
        d.layout.alpha[CROSS] = .5f; d.change(true);
        check(Controls.load(dir, "default").alpha[CROSS] == .5f && Controls.active(dir).equals("default") && use[0].equals("default"), "the game gets it without a Save, and it is the one in use");
        d.layout.x[L2] = .2f; d.change(true);
        d = new EditorDraft(dir, "default", used);
        check(d.layout.alpha[CROSS] == .5f && d.layout.alpha[DOWN] == 1 && d.layout.x[L2] == .2f && !d.canUndo(), "however the editor was left: every setting as last changed");

        // ---- undo, step by step ----
        d.layout.alpha[CROSS] = 1; d.change(true); d.layout.size[CROSS] = 1.5f; d.change(true);
        d.undo();
        check(d.layout.size[CROSS] == 1 && d.layout.alpha[CROSS] == 1 && Controls.load(dir, "default").size[CROSS] == 1, "one step back, stored too");
        d.undo();
        check(d.layout.alpha[CROSS] == .5f && !d.canUndo(), "and the other");
        d.undo();
        check(d.layout.alpha[CROSS] == .5f, "no further");
        d.reset();
        check(!new File(dir, "default.properties").exists() && d.layout.alpha[CROSS] == 1, "a reset leaves the original layout, not marked as changed");
        d.undo();
        check(Controls.load(dir, "default").alpha[CROSS] == .5f, "a reset can be taken back");

        // ---- other layouts: the one last chosen or changed is in use ----
        d.select("custom1");
        check(Controls.active(dir).equals("custom1") && use[0].equals("custom1") && !Controls.changed(dir, "custom1"), "chosen: in use from now on");
        d.layout.hidden[L2] = true; d.change(true);
        check(Controls.load(dir, "custom1").hidden[L2] && !Controls.load(dir, "default").hidden[L2], "changed: the other layouts untouched");
        d.select("driving");
        check(Controls.active(dir).equals("custom1") && use[0].equals("driving") && d.driving(), "the driving view stands beside the main layout, never in its place");
        d.layout.size[Controls.OPTIONS] = 1.5f; d.change(true);
        check(Controls.load(dir, "driving").size[Controls.OPTIONS] == 1.5f && Controls.active(dir).equals("custom1"), "and is stored as well");
        d.undo(); d.undo();
        check(d.id.equals("custom1") && !d.layout.hidden[L2] && use[0].equals("custom1") && !Controls.changed(dir, "driving"), "undo goes back to the layout the change was made on");
        for (int i = 0; i < EditorDraft.STEPS + 20; ++i) { d.layout.size[CROSS] = i % 2 == 0 ? 1.2f : 1; d.change(true); }
        int back = 0;
        while (d.canUndo()) { d.undo(); ++back; }
        check(back == EditorDraft.STEPS, "so many steps and no more");

        // ---- the buttons for Sticky Hold: stored too, but choosing them does not change what is shown in a race ----
        use[0] = "?";
        d.layout.sticky[CROSS] = false; d.layout.sticky[L2] = true; d.change(false);
        check(!Controls.load(dir, "custom1").sticky[CROSS] && Controls.load(dir, "custom1").sticky[L2] && Controls.load(dir, "default").sticky[CROSS] && use[0].equals("?"), "stored for this layout, the view as it was");

        // ---- a shift too small to see ----
        d.reset(); d = new EditorDraft(dir, "custom1", used);
        d.layout.x[CROSS] += .0002f; d.change(true);
        check(!d.canUndo(), "is not a change");

        // ---- unsaved work left by 1.5.0-beta.3 or earlier ----
        Properties old = new Controls.Layout().toProperties();
        old.setProperty("l2", "0.15,0.88,1.3,0.7,0"); old.setProperty("layout", "custom2"); old.remove("made");
        Mods.store(draft, old);
        d = new EditorDraft(dir, "default", used);
        check(d.id.equals("custom2") && Controls.load(dir, "custom2").size[L2] == 1.3f && Controls.active(dir).equals("custom2") && use[0].equals("custom2") && !draft.exists(), "it is stored now: the last edit is not lost");
        d.undo();
        check(!Controls.changed(dir, "custom2"), "and can be taken back");
        Mods.store(draft, old);
        Controls.reset(dir, "compact");
        check(draft.isFile(), "restoring another layout leaves it");
        Controls.reset(dir, "custom2");
        check(!draft.exists(), "restoring its layout removes it");
        Files.write(draft.toPath(), "layout=nothing\ncross=x\n".getBytes());
        check(new EditorDraft(dir, "default", used).id.equals("default") && !draft.exists(), "one for an unknown layout is dropped");
        Files.write(draft.toPath(), "layout=custom2\ncross=x,y\nhold=x lstick\n".getBytes());
        d = new EditorDraft(dir, "custom2", used);
        check(d.layout.x[CROSS] == Controls.CONTROLS[CROSS].x, "broken values fall back to the original ones");

        // ---- a layout stored by an earlier version opens unchanged and is not stored again by looking ----
        old = new Controls.Layout().toProperties();
        old.setProperty("l2", "0.15,0.88,1.3,0.7,0");
        old.remove("toggle"); old.remove("made");
        old.setProperty("hold", "cross"); // 1.2.0-beta.2
        Mods.store(new File(dir, "custom1.properties"), old);
        byte[] before = Files.readAllBytes(new File(dir, "custom1.properties").toPath());
        d = new EditorDraft(dir, "custom1", used); d.change(true);
        check(d.layout.size[L2] == 1.3f && java.util.Arrays.equals(before, Files.readAllBytes(new File(dir, "custom1.properties").toPath())), "an earlier version's layout: as it was");

        // ---- the driving view's pause button ----
        Controls.Layout v = Controls.Layout.driving();
        check(!v.hidden[Controls.OPTIONS], "OPTIONS is in the driving view");
        v.size[5] = 1.2f;
        old = v.toProperties(); old.remove("made"); old.setProperty("options", "-0.98,0.07,1,1,1"); // as stored before it was there
        check(!Controls.Layout.from(old, Controls.Layout.driving()).hidden[Controls.OPTIONS] && Controls.Layout.from(old, Controls.Layout.driving()).size[5] == 1.2f, "a driving view changed earlier gets it too, and keeps its own changes");
        v.hidden[Controls.OPTIONS] = true;
        check(Controls.Layout.from(v.toProperties(), Controls.Layout.driving()).hidden[Controls.OPTIONS], "hidden by the player's own choice it stays hidden");
        Controls.Layout main = new Controls.Layout(); main.hidden[Controls.OPTIONS] = true;
        old = main.toProperties(); old.remove("made");
        check(Controls.Layout.from(old, new Controls.Layout()).hidden[Controls.OPTIONS], "in the other layouts it was always a choice");

        // ---- which layout a view shows ----
        Properties app = new Properties();
        check(Controls.view(app) == Controls.DRIVE, "a new install: the driving view");
        app.setProperty(Controls.VIEW, "0"); check(Controls.view(app) == Controls.ALL, "all the buttons, when chosen");
        app.setProperty(Controls.VIEW, "1"); check(Controls.view(app) == Controls.NOTHING, "none, when chosen");
        check(Controls.viewOf("driving") == Controls.DRIVE && Controls.viewOf("custom1") == Controls.ALL, "the view of a layout");

        // ---- the picture of the screen keeps the screen's shape ----
        int[] s = ControlsEditor.Stage.fit(500, 300, 2480 / 1116f);
        check(s[0] == 500 && s[1] == 225, "fits by width");
        s = ControlsEditor.Stage.fit(900, 300, 2480 / 1116f);
        check(s[1] == 300 && s[0] == 667, "fits by height");
        for (int i = 0; i < Controls.CONTROLS.length; ++i) check(!Controls.title(i).trim().isEmpty(), "a name for " + Controls.NAMES[i]);

        File top = dir.getParentFile().getParentFile();
        try (java.util.stream.Stream<java.nio.file.Path> all = Files.walk(top.toPath())) { all.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        System.out.println("EditorDraftTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

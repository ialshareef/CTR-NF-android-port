package dev.ctrnf.testapp;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Properties;

/** What the touch controls editor (ControlsEditor) works on: one layout, stored again after every change, so that the last one is
 *  always the one the game gets, however the editor is left. Every change can be taken back (undo) until the editor closes. The layout that
 *  was changed or chosen last is the one in use: use tells which.
 *
 *  Until 1.5.0-beta.3 changes had to be saved by a button, and unsaved ones waited in a draft beside the layouts (FILE): one that is
 *  still there is stored now, as the first change.
 *
 *  Plain Java (no Android): tests/launcher/EditorDraftTest.java. */
final class EditorDraft {
    static final String FILE = "draft.properties";
    private final File dir;
    private final java.util.function.Consumer<String> use; // told the layout that is in use from now on
    private Controls.Layout stored;      // the edited layout as it is stored
    String id;
    Controls.Layout layout;              // the edited layout as it is on the screen
    private static final class Step { final String id; final Controls.Layout layout; Step(String id, Controls.Layout l) { this.id = id; layout = l; } }
    private final ArrayDeque<Step> steps = new ArrayDeque<>();
    /** More steps back than anybody counts, and no more memory than that. */
    static final int STEPS = 50;

    /** first: the layout to begin with. */
    EditorDraft(File layoutDir, String first, java.util.function.Consumer<String> use) throws Exception {
        dir = layoutDir;
        this.use = use;
        File old = new File(dir, FILE);
        Properties p = read(old);
        String was = p.getProperty("layout", "");
        if (java.util.Arrays.asList(Controls.EDITED).contains(was)) {
            open(was);
            layout = Controls.Layout.from(p, Controls.builtin(was));
            if (!same(layout, stored)) { change(true); old.delete(); return; }
        }
        old.delete();
        open(first);
    }
    private void open(String other) {
        id = other;
        stored = Controls.load(dir, id);
        layout = stored.copy();
    }
    /** Another layout, which is the one in use from now on. */
    void select(String other) throws Exception {
        open(other);
        used();
    }
    /** The driving view's layout: used beside the chosen one, never in its place. */
    boolean driving() { return id.equals(Controls.DRIVING); }

    /** After a change on the screen: stores it. uses: the layout is also the one in use from now on. */
    void change(boolean uses) throws Exception {
        if (same(layout, stored)) return;
        Step before = new Step(id, stored);
        store();
        steps.addLast(before);
        if (steps.size() > STEPS) steps.removeFirst();
        if (uses) used();
    }
    boolean canUndo() { return !steps.isEmpty(); }
    /** The last change taken back, on the layout it was made on. */
    void undo() throws Exception {
        Step s = steps.peekLast();
        if (s == null) return;
        if (!s.id.equals(id)) { open(s.id); used(); }
        layout = s.layout.copy();
        store();
        steps.removeLast();
    }
    /** The layout's original form: a change like any other. */
    void reset() throws Exception {
        layout = Controls.builtin(id);
        change(true);
    }
    /** One back in its original form is stored as "nothing changed". */
    private void store() throws Exception {
        if (same(layout, Controls.builtin(id))) new File(dir, id + ".properties").delete();
        else Controls.save(dir, id, layout);
        stored = layout.copy();
    }
    private void used() throws Exception {
        if (!driving()) Controls.setActive(dir, id);
        use.accept(id);
    }

    /** The same places, sizes, opacities, hidden buttons and buttons for Sticky Hold (places to a thousandth of the screen's height: less is not seen). */
    static boolean same(Controls.Layout a, Controls.Layout b) {
        for (int i = 0; i < a.x.length; ++i)
            if (far(a.x[i], b.x[i]) || far(a.y[i], b.y[i]) || far(a.size[i], b.size[i]) || far(a.alpha[i], b.alpha[i]) || a.hidden[i] != b.hidden[i]) return false;
        return java.util.Arrays.equals(a.sticky, b.sticky);
    }
    private static boolean far(float a, float b) { return Math.abs(a - b) > .001f; }
    private static Properties read(File f) {
        Properties p = new Properties();
        if (f.isFile()) try (InputStream in = new FileInputStream(f)) { p.load(in); } catch (Exception e) { p.clear(); }
        return p;
    }
}

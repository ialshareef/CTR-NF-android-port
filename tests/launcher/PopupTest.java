package dev.ctrnf.testapp;

import android.view.Window;
import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;

/** The app's dialogs (Popup): everything is passed on, and none is made without it. Real touches need a phone. Run: tests/launcher/run.sh */
public class PopupTest {
    static int failed, passed;
    static void check(boolean ok, String what) {
        if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); }
    }
    public static void main(String[] args) throws Exception {
        StringBuilder calls = new StringBuilder();
        Window.Callback dialog = (Window.Callback) Proxy.newProxyInstance(PopupTest.class.getClassLoader(), new Class<?>[] {Window.Callback.class}, (p, m, a) -> {
            calls.append(m.getName()).append(a == null ? "" : java.util.Arrays.toString(a)).append(' ');
            if (m.getName().equals("onDetachedFromWindow")) throw new IllegalStateException("its own");
            return m.getReturnType() == boolean.class ? (Object) true : null;
        });
        Window.Callback w = Popup.watched(dialog, "Launcher");
        check(w.dispatchTouchEvent(null) && calls.toString().equals("dispatchTouchEvent[null] "), "a touch goes to the dialog once, its answer comes back: " + calls);
        w.onWindowFocusChanged(true);
        check(w.dispatchKeyEvent(null) && calls.toString().endsWith("onWindowFocusChanged[true] dispatchKeyEvent[null] "), "focus and keys too: " + calls);
        try { w.onDetachedFromWindow(); check(false, "an error is passed on"); } catch (IllegalStateException e) { check(e.getMessage().equals("its own"), "an error is passed on as it was"); }
        for (File f : new File(System.getProperty("ctrnf.app")).listFiles((d, n) -> n.endsWith(".java"))) {
            String s = Files.readString(f.toPath());
            check(!s.contains("AlertDialog.Builder("), f.getName() + ": its dialogs are Popups");
            if (s.contains("extends Activity")) check(s.contains("SettingsLog.touched(this, e)"), f.getName() + ": its own touches are noted");
            if (s.contains("extends Activity") || f.getName().equals("Popup.java")) check(s.contains("Bars.hide(") || s.contains("c.hide(WindowInsets.Type.systemBars())"), f.getName() + ": the phone's status bar is hidden");
            if (f.getName().equals("WifiActivity.java")) check(s.contains("L.t(\"رجوع\", \"Back\")") && s.contains("v -> onBackPressed()") && s.contains("OnlineStart.pageName(this)") && s.indexOf("offButton(); return;") > s.indexOf("friends();"), "the multiplayer page has a way back and its app's own name, and turning online play off comes last");
        }
        System.out.println("PopupTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

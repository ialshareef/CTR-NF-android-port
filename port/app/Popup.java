package dev.ctrnf.testapp;

import android.app.AlertDialog;
import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/** The app's dialogs: Android's own, laid out in the direction of the app's language (not the phone's), whose touches
 *  SettingsLog also sees. */
final class Popup extends AlertDialog.Builder {
    private final String where;
    Popup(Context c) { super(c); where = c.getClass().getSimpleName(); }

    /** show() makes the dialog here too. */
    @Override public AlertDialog create() {
        AlertDialog d = super.create();
        Window w = d.getWindow();
        if (w != null && w.getCallback() != null) w.setCallback(watched(w.getCallback(), where));
        return d;
    }
    @Override public AlertDialog show() { 
        AlertDialog d = super.show();
        direct(d);
        Bars.hide(d.getWindow());
        Window w = d.getWindow();
        if (w == null) return d;
        int id = w.getContext().getResources().getIdentifier("alertTitle", "id", "android");
        View head = id == 0 ? null : d.findViewById(id);
        if (head instanceof android.widget.TextView && ((android.widget.TextView) head).length() > 0) Look.title((android.widget.TextView) head); // the menus' letters
        return d;
    }
    /** After show(): before it the window has no content yet, and asking for it would be too early. Set on the content,
     *  not on the window's outermost view: Android gives that one the phone's direction again at its first layout. */
    static void direct(AlertDialog d) {
        Window w = d.getWindow();
        View content = w == null ? null : w.findViewById(android.R.id.content);
        if (content != null) content.setLayoutDirection(L.direction());
    }
    /** Passes everything on unchanged; notes a touch first, so that what it presses finds it in the log. */
    static Window.Callback watched(Window.Callback to, String where) {
        return (Window.Callback) Proxy.newProxyInstance(Window.Callback.class.getClassLoader(), new Class<?>[] {Window.Callback.class}, (p, m, args) -> {
            if (m.getName().equals("dispatchTouchEvent") && args[0] != null) SettingsLog.touchedPopup(where, (MotionEvent) args[0]);
            if (m.getName().equals("dispatchKeyEvent") && args[0] != null) args[0] = PadFocus.translate((android.view.KeyEvent) args[0]); // ✕ presses, ○ goes back
            try { return m.invoke(to, args); }
            catch (InvocationTargetException e) { throw e.getCause(); }
        });
    }
}

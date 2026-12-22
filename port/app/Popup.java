package dev.ctrnf.testapp;

import android.app.AlertDialog;
import android.content.Context;
import android.view.MotionEvent;
import android.view.Window;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/** The app's dialogs: Android's own, whose touches SettingsLog also sees. */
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
    /** Passes everything on unchanged; notes a touch first, so that what it presses finds it in the log. */
    static Window.Callback watched(Window.Callback to, String where) {
        return (Window.Callback) Proxy.newProxyInstance(Window.Callback.class.getClassLoader(), new Class<?>[] {Window.Callback.class}, (p, m, args) -> {
            if (m.getName().equals("dispatchTouchEvent") && args[0] != null) SettingsLog.touchedPopup(where, (MotionEvent) args[0]);
            try { return m.invoke(to, args); }
            catch (InvocationTargetException e) { throw e.getCause(); }
        });
    }
}

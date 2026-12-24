package android.app;

import android.content.Context;
import android.content.DialogInterface;
import android.view.Window;

/** Stand-in for tests: the last dialog shown, answered by the test. */
public class AlertDialog implements DialogInterface {
    public static AlertDialog last;
    private OnClickListener items, yes;
    private OnDismissListener dismissed;
    public Window getWindow() { return null; }
    /** Chooses line i (-1: closes it without a choice). */
    public void choose(int i) { if (i >= 0) items.onClick(this, i); dismissed.onDismiss(this); }
    public void yes() { yes.onClick(this, -1); dismissed.onDismiss(this); }

    public static class Builder {
        private final AlertDialog d = new AlertDialog();
        public Builder(Context c) { }
        public Builder setTitle(CharSequence s) { return this; }
        public Builder setMessage(CharSequence s) { return this; }
        public Builder setItems(CharSequence[] s, DialogInterface.OnClickListener l) { d.items = l; return this; }
        public Builder setPositiveButton(CharSequence s, DialogInterface.OnClickListener l) { d.yes = l; return this; }
        public Builder setNegativeButton(CharSequence s, DialogInterface.OnClickListener l) { return this; }
        public Builder setOnDismissListener(DialogInterface.OnDismissListener l) { d.dismissed = l; return this; }
        public AlertDialog create() { return d; }
        public AlertDialog show() { create(); return last = d; }
    }
}

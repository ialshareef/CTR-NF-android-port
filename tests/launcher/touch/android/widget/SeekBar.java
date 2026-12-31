package android.widget;
import android.view.View;
public class SeekBar extends View {
    public interface OnSeekBarChangeListener { void onProgressChanged(SeekBar b, int v, boolean user); void onStartTrackingTouch(SeekBar b); void onStopTrackingTouch(SeekBar b); }
    public SeekBar(android.content.Context c) { super(c); }
    public void setMax(int m) { }
    public void setProgress(int p) { }
    public void setProgressTintList(android.content.res.ColorStateList c) { }
    public void setThumbTintList(android.content.res.ColorStateList c) { }
    public void setOnSeekBarChangeListener(OnSeekBarChangeListener l) { }
}

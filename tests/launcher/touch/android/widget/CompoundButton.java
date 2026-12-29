package android.widget;
public class CompoundButton extends Button {
    public interface OnCheckedChangeListener { void onCheckedChanged(CompoundButton b, boolean on); }
    public CompoundButton(android.content.Context c) { super(c); }
    public void setChecked(boolean on) { }
    public void setOnCheckedChangeListener(OnCheckedChangeListener l) { }
}

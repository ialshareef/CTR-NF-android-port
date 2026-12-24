package android.content;

import java.io.File;

public class Context {
    /** The test's folder, in the place of the app's own folders. */
    public static File home;
    public static Intent started;
    public File getExternalFilesDir(String s) { return new File(home, "files"); }
    public File getFilesDir() { return new File(home, "inner"); }
    public String getPackageName() { return "dev.ctrnf.testapp"; }
    public Context getApplicationContext() { return this; }
    public android.content.res.Resources getResources() { return new android.content.res.Resources(); }
    public void startActivity(Intent i) { started = i; }
}

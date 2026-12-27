package android.content;
public class Context {
    public static java.io.File dir;
    public Context getApplicationContext() { return this; }
    public java.io.File getFilesDir() { return dir; }
    public java.io.File getCacheDir() { return dir; }
    @SuppressWarnings("unchecked") public <T> T getSystemService(Class<T> c) { try { return c.getDeclaredConstructor().newInstance(); } catch (Exception e) { throw new RuntimeException(e); } }
}

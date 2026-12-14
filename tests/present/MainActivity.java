package dev.ctrnf.presenttest;

import android.app.Activity;
import android.os.Bundle;
import android.view.SurfaceView;
import android.view.WindowManager;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.util.Map;
import ro.cobrabm.fexdroid.BbPresent;

/** Shows on its SurfaceView the frames that a child process (square.c) renders, through BBA's BbPresent. The
 *  child's lines go to result.txt in the app's external files, which adb can read. */
public final class MainActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        SurfaceView view = new SurfaceView(this);
        setContentView(view);
        // A short path: sockaddr_un holds 108 bytes.
        String socket = getFilesDir().getPath() + "/p.sock";
        String started = BbPresent.start(view.getHolder(), socket);
        new Thread(() -> runAll(started, socket), "present-test").start();
    }

    private void runAll(String started, String socket) {
        try (PrintWriter out = new PrintWriter(new File(getExternalFilesDir(null), "result.txt"), "UTF-8")) {
            out.println("INFO  " + started);
            boolean ok = true;
            try {
                Thread.sleep(1000); // the surface
                ok &= run(out, socket, "2000", "0", "0");
                ok &= run(out, socket, "600", "1", "8");
                out.println("INFO  the app received " + BbPresent.frames() + " frames");
                ok &= BbPresent.frames() == 2600;
            } catch (Throwable e) {
                out.println("FAIL  " + e);
                ok = false;
            }
            out.println("#### present " + (ok ? "PASSED" : "FAILED"));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    private boolean run(PrintWriter out, String socket, String... arguments) throws Exception {
        ProcessBuilder b = new ProcessBuilder(getApplicationInfo().nativeLibraryDir + "/libsquare.so", arguments[0], arguments[1], arguments[2]);
        Map<String, String> env = b.redirectErrorStream(true).environment();
        env.clear();
        env.put("PATH", "/system/bin");
        env.put("BB_PRESENT_SOCKET", socket);
        Process p = b.start();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            for (String s; (s = r.readLine()) != null; ) { out.println(s); out.flush(); }
        }
        int code = p.waitFor();
        out.println("INFO  exit code " + code);
        out.flush();
        return code == 0;
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) BbPresent.stop();
    }
}

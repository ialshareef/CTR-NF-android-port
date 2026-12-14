package dev.ctrnf.picturetest;

import android.app.Activity;
import android.os.Bundle;
import android.view.SurfaceView;
import android.view.WindowManager;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import ro.cobrabm.fexdroid.BbPresent;

/** Runs our PS4 test program (guest_gfx.c) in the OCTR loader, a child process, and shows its frames. The extra
 *  "mode" says what to draw ("square 20", "triangle 600"). Output goes to result.txt in the app's external files. */
public final class MainActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        SurfaceView view = new SurfaceView(this);
        setContentView(view);
        String socket = getFilesDir().getPath() + "/p.sock"; // a short path: sockaddr_un holds 108 bytes
        String started = BbPresent.start(view.getHolder(), socket);
        String asked = getIntent().getStringExtra("mode");
        String mode = asked != null && asked.matches("(square|triangle) [0-9]{1,4}") ? asked : "square 20";
        new Thread(() -> runAll(started, socket, mode), "picture-test").start();
    }

    private void runAll(String started, String socket, String mode) {
        try (PrintWriter out = new PrintWriter(new File(getExternalFilesDir(null), "result.txt"), "UTF-8")) {
            out.println("INFO  " + started + ", " + mode);
            boolean ok = false;
            try {
                Thread.sleep(1000); // the surface
                ok = run(out, socket, mode);
            } catch (Throwable e) {
                out.println("FAIL  " + e);
            }
            out.println("INFO  the app received " + BbPresent.frames() + " frames");
            out.println("#### picture " + (ok && BbPresent.frames() > 0 ? "PASSED" : "FAILED"));
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
    }

    private File asset(File directory, String name) throws Exception {
        File to = new File(directory, name);
        try (InputStream in = getAssets().open(name)) { Files.copy(in, to.toPath(), StandardCopyOption.REPLACE_EXISTING); }
        return to;
    }

    private boolean run(PrintWriter out, String socket, String mode) throws Exception {
        File files = getFilesDir();
        File app0 = new File(files, "app0"), user = new File(files, "user"), home = new File(files, "home");
        app0.mkdirs(); user.mkdirs(); home.mkdirs();
        Files.write(new File(app0, "mode.txt").toPath(), mode.getBytes("UTF-8"));
        String library = getApplicationInfo().nativeLibraryDir;
        int seconds = Integer.parseInt(mode.substring(mode.indexOf(' ') + 1));
        ProcessBuilder b = new ProcessBuilder(library + "/liboctr.so", asset(files, "gfx.bin").getPath(), "--app0", app0.getPath(),
            "--user", user.getPath(), "--import-names", asset(files, "gfx-names.txt").getPath(), "--timeout", "" + (seconds + 30));
        Map<String, String> env = b.directory(files).redirectErrorStream(true).environment();
        env.clear();
        env.put("PATH", "/system/bin");
        env.put("HOME", home.getPath());
        env.put("TMPDIR", getCacheDir().getPath());
        env.put("LD_LIBRARY_PATH", library);
        env.put("BB_GPU_USER_DIR", user.getPath());
        env.put("BB_PRESENT_SOCKET", socket);
        env.put("BB_FRAME_STATS", "1");
        for (String kind : new String[] {"CONFIG", "DATA", "CACHE"}) env.put("FEX_APP_" + kind + "_LOCATION", home.getPath() + "/");
        Process p = b.start();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            for (String s; (s = r.readLine()) != null; ) { out.println(s); out.flush(); }
        }
        int code = p.waitFor();
        out.println("INFO  exit code " + code);
        return code == 7; // what guest_gfx.c ends with when every check passed
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) BbPresent.stop();
    }
}

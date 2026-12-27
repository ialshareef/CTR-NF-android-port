package dev.ctrnf.testapp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.View;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.function.Consumer;

/** The camera's picture, in grey, read for the room's QR code (Qr.find). Pictures are looked at in memory and never kept or
 *  sent. The camera is on only between start() and stop(). */
final class WifiCamera extends View {
    private final Consumer<String> found;
    private final Runnable failed;
    private HandlerThread thread;
    private Handler on;
    private CameraDevice camera;
    private ImageReader reader;
    private Bitmap shown;
    private int turn; // the sensor's picture against the screen
    private volatile boolean wanted;
    private final Paint smooth = new Paint(Paint.FILTER_BITMAP_FLAG);

    /** found: each text read, on the UI thread, until stop(). failed: there is no camera to use. */
    WifiCamera(Context c, Consumer<String> found, Runnable failed) { super(c); this.found = found; this.failed = failed; }

    @SuppressLint("MissingPermission") // the screen asks before it makes this view
    void start() {
        if (wanted) return;
        wanted = true;
        CameraManager m = getContext().getSystemService(CameraManager.class);
        try {
            String id = null;
            for (String k : m.getCameraIdList()) { Integer f = m.getCameraCharacteristics(k).get(CameraCharacteristics.LENS_FACING); if (id == null || f != null && f == CameraCharacteristics.LENS_FACING_BACK) { id = k; if (f != null && f == CameraCharacteristics.LENS_FACING_BACK) break; } }
            if (id == null) { stop(); failed.run(); return; }
            CameraCharacteristics c = m.getCameraCharacteristics(id);
            Integer sensor = c.get(CameraCharacteristics.SENSOR_ORIENTATION);
            turn = sensor == null ? 90 : sensor;
            StreamConfigurationMap sizes = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size best = null;
            for (Size s : sizes.getOutputSizes(ImageFormat.YUV_420_888)) // near 1280 x 960: enough for a code that fills a third of the picture
                if (best == null || Math.abs(s.getWidth() * s.getHeight() - 1_228_800) < Math.abs(best.getWidth() * best.getHeight() - 1_228_800)) best = s;
            thread = new HandlerThread("qr-camera"); thread.start();
            on = new Handler(thread.getLooper());
            reader = ImageReader.newInstance(best.getWidth(), best.getHeight(), ImageFormat.YUV_420_888, 2);
            reader.setOnImageAvailableListener(this::look, on);
            m.openCamera(id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) { camera = d; if (!wanted) { d.close(); return; } stream(d); }
                @Override public void onDisconnected(CameraDevice d) { d.close(); }
                @Override public void onError(CameraDevice d, int e) { d.close(); broken(); }
            }, on);
        } catch (CameraAccessException | RuntimeException e) { stop(); failed.run(); }
    }
    @SuppressWarnings("deprecation") // the newer call needs a list of the same two things
    private void stream(CameraDevice d) {
        try {
            d.createCaptureSession(Collections.singletonList(reader.getSurface()), new CameraCaptureSession.StateCallback() {
                @Override public void onConfigured(CameraCaptureSession s) {
                    if (!wanted) return;
                    try {
                        CaptureRequest.Builder b = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        b.addTarget(reader.getSurface());
                        b.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                        s.setRepeatingRequest(b.build(), null, on);
                    } catch (CameraAccessException | RuntimeException e) { broken(); }
                }
                @Override public void onConfigureFailed(CameraCaptureSession s) { broken(); }
            }, on);
        } catch (CameraAccessException | RuntimeException e) { broken(); }
    }
    private void broken() { post(() -> { if (wanted) { stop(); failed.run(); } }); }

    private void look(ImageReader r) {
        byte[] g;
        int w, h, stride;
        try (Image i = r.acquireLatestImage()) {
            if (i == null || !wanted) return;
            w = i.getWidth(); h = i.getHeight(); stride = i.getPlanes()[0].getRowStride();
            ByteBuffer b = i.getPlanes()[0].getBuffer(); // the brightness alone
            g = new byte[Math.max(b.remaining(), stride * h)]; // the last row may be shorter
            b.get(g, 0, b.remaining());
        } catch (RuntimeException e) { return; }
        int k = Math.max(1, w / 480), pw = w / k, ph = h / k;
        int[] p = new int[pw * ph];
        for (int y = 0; y < ph; ++y) for (int x = 0; x < pw; ++x) p[y * pw + x] = 0xff000000 | (g[y * k * stride + x * k] & 0xff) * 0x10101;
        Bitmap m = Bitmap.createBitmap(p, pw, ph, Bitmap.Config.ARGB_8888);
        byte[] text = Qr.find(g, w, h, stride);
        post(() -> {
            if (!wanted) return;
            shown = m;
            invalidate();
            if (text != null) found.accept(new String(text, StandardCharsets.UTF_8));
        });
    }
    void stop() {
        wanted = false;
        final HandlerThread t = thread;
        if (t != null) { on.post(() -> { if (camera != null) camera.close(); if (reader != null) reader.close(); t.quitSafely(); }); thread = null; }
    }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); stop(); }
    @Override protected void onDraw(Canvas c) {
        c.drawColor(0xff000000);
        if (shown == null) return;
        int by = (turn - getDisplay().getRotation() * 90 + 360) % 360;
        float w = by % 180 == 0 ? shown.getWidth() : shown.getHeight(), h = by % 180 == 0 ? shown.getHeight() : shown.getWidth(), s = Math.max(getWidth() / w, getHeight() / h);
        Matrix m = new Matrix();
        m.postTranslate(-shown.getWidth() / 2f, -shown.getHeight() / 2f);
        m.postRotate(by);
        m.postScale(s, s);
        m.postTranslate(getWidth() / 2f, getHeight() / 2f);
        c.drawBitmap(shown, m, smooth);
    }
}

package dev.ctrnf.testapp;
import java.util.Arrays;
import java.util.Random;
/** The QR code drawn and read back: whole, damaged, and as a camera sees it (turned, leaning, in uneven light, noisy, blurred).
 *  With an argument: also writes a code as a PNG there, to be read by another program. */
public final class QrTest {
    private static int passed, failed;
    private static void check(String what, boolean ok) { if (ok) ++passed; else { ++failed; System.out.println("FAIL " + what); } }
    /** A picture w x h of the code, turned by `turn`, one module `m` points, leaning by `lean`. */
    static byte[] photo(boolean[][] q, int w, int h, double m, double turn, double lean, int noise, boolean shade, Random r) {
        int n = q.length;
        byte[] g = new byte[w * h];
        double c = Math.cos(turn), s = Math.sin(turn);
        for (int y = 0; y < h; ++y) for (int x = 0; x < w; ++x) {
            int sum = 0;
            for (int k = 0; k < 4; ++k) { // four samples: soft edges
                double px = x + (k & 1) * .5 - w / 2.0, py = y + (k >> 1) * .5 - h / 2.0, z = 1 + lean * py / h;
                px /= z; py /= z;
                double u = (c * px + s * py) / m + n / 2.0, v = (-s * px + c * py) / m + n / 2.0;
                boolean paper = u > -4 && v > -4 && u < n + 4 && v < n + 4, on = u >= 0 && v >= 0 && u < n && v < n && q[(int) v][(int) u];
                sum += on ? 30 : paper ? 225 : (Math.floorMod(x * 7 / 40 + y * 5 / 33, 3)) * 60 + 40;
            }
            double v = sum / 4.0;
            if (shade) v *= .35 + .65 * x / w;
            v += r.nextGaussian() * noise;
            g[y * w + x] = (byte) Math.max(0, Math.min(255, (int) v));
        }
        return g;
    }
    public static void main(String[] a) throws Exception {
        Random r = new Random(5);
        for (int n = 1; n <= Qr.MOST; ++n) {
            byte[] t = new byte[n];
            r.nextBytes(t);
            boolean[][] q = Qr.draw(t);
            check("whole, " + n + " bytes", Arrays.equals(t, Qr.read(q)));
            for (int k = 0; k < 6; ++k) { int y = 9 + r.nextInt(q.length - 18), x = 9 + r.nextInt(q.length - 18); q[y][x] = !q[y][x]; }
            byte[] back = Qr.read(q);
            check("six wrong modules, " + n + " bytes", back == null ? n > 2 && n < 15 : Arrays.equals(t, back)); // version 1 repairs five bytes of each block
        }
        boolean tooLong = false;
        try { Qr.draw(new byte[Qr.MOST + 1]); } catch (IllegalArgumentException e) { tooLong = true; }
        check("too long is refused", tooLong);
        int seen = 0, all = 0;
        long took = 0, most = 0;
        for (int i = 0; i < 120; ++i) {
            byte[] t = new byte[59];
            for (int k = 0; k < t.length; ++k) t[k] = (byte) (33 + r.nextInt(90));
            byte[] p = photo(Qr.draw(t), 640, 480, 4 + r.nextDouble() * 6, r.nextDouble() * 2 * Math.PI, (r.nextDouble() - .5) * .7, r.nextInt(16), i % 2 == 0, r);
            long from = System.nanoTime();
            byte[] back = Qr.find(p, 640, 480, 640);
            long ms = (System.nanoTime() - from) / 1_000_000;
            took += ms; most = Math.max(most, ms);
            ++all;
            if (Arrays.equals(t, back)) ++seen; else check("never a wrong text", back == null);
        }
        System.out.println("photos read: " + seen + " of " + all + ", " + took / all + " ms each, longest " + most + " ms");
        check("nearly every photo is read", seen >= all * 95 / 100);
        byte[] none = new byte[640 * 480];
        r.nextBytes(none);
        check("nothing in noise", Qr.find(none, 640, 480, 640) == null);
        check("nothing in black", Qr.find(new byte[640 * 480], 640, 480, 640) == null);
        if (a.length > 0) {
            boolean[][] q = Qr.draw("CTRNF1:this-is-only-a-test-of-the-code-59-characters-long-ok".getBytes());
            int n = q.length + 8;
            java.awt.image.BufferedImage b = new java.awt.image.BufferedImage(n * 8, n * 8, java.awt.image.BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < n * 8; ++y) for (int x = 0; x < n * 8; ++x) { int u = x / 8 - 4, v = y / 8 - 4; b.setRGB(x, y, u >= 0 && v >= 0 && u < q.length && v < q.length && q[v][u] ? 0 : 0xffffff); }
            javax.imageio.ImageIO.write(b, "png", new java.io.File(a[0]));
        }
        System.out.println("QrTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}

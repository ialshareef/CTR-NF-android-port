package dev.ctrnf.testapp;

import android.content.Context;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import java.io.FileDescriptor;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;

/** Opens the game folder's files for the loader (runtime_broker.h): the loader cannot open them by path, the app can
 *  through its read grant. Requests "O <path>\n" on an abstract Unix socket with a random name; the reply is one
 *  byte, 0 with the file's descriptor attached (read only), else an errno. Only the loader of this app (same user)
 *  may connect, and only files listed in the folder's index are opened. */
final class Broker {
    private static final int ENOENT = 2, EIO = 5, EACCES = 13;
    final String name;
    private final LocalServerSocket server;
    private final Context context;
    private final Uri tree;
    private final Map<String, String> docs;
    private final java.util.function.Consumer<String> log;
    private volatile boolean closed;
    private long opens, failures, nanos, slowest;

    Broker(Context c, Uri tree, Map<String, String> docs, java.util.function.Consumer<String> log) throws Exception {
        this.context = c.getApplicationContext(); this.tree = tree; this.docs = docs; this.log = log;
        name = "ctrnf.app0." + Long.toHexString(new java.security.SecureRandom().nextLong());
        server = new LocalServerSocket(name);
        Thread t = new Thread(this::accept, "app0-broker");
        t.setDaemon(true);
        t.start();
    }

    private void accept() {
        while (!closed) {
            try {
                LocalSocket s = server.accept();
                if (closed || s.getPeerCredentials().getUid() != android.os.Process.myUid()) { s.close(); continue; }
                Thread t = new Thread(() -> serve(s), "app0-broker-link");
                t.setDaemon(true);
                t.start();
            } catch (Exception e) {
                if (!closed) log.accept("A| game folder: broker stopped: " + e);
                return;
            }
        }
    }

    private void serve(LocalSocket s) {
        try (LocalSocket socket = s; InputStream in = new java.io.BufferedInputStream(socket.getInputStream()); OutputStream out = socket.getOutputStream()) {
            StringBuilder line = new StringBuilder();
            for (int b; (b = in.read()) >= 0; ) {
                if (b != '\n') { if (line.length() < 4096) line.append((char) b); continue; }
                String request = new String(line.toString().getBytes(java.nio.charset.StandardCharsets.ISO_8859_1), java.nio.charset.StandardCharsets.UTF_8);
                line.setLength(0);
                if (!request.startsWith("O ")) { out.write(EACCES); continue; }
                String rel = request.substring(2), doc = docs.get(rel);
                if (doc == null) { out.write(ENOENT); fail(); continue; }
                long t0 = System.nanoTime();
                ParcelFileDescriptor pfd;
                try { pfd = context.getContentResolver().openFileDescriptor(DocumentsContract.buildDocumentUriUsingTree(tree, doc), "r"); }
                catch (java.io.FileNotFoundException e) { pfd = null; }
                catch (SecurityException e) { log.accept("A| game folder: permission lost (" + rel + ")"); out.write(EACCES); fail(); continue; }
                catch (Exception e) { // the provider's own failure (it died, the card went away): this file fails, the link stays
                    log.accept("A| game folder: " + rel + " could not be opened: " + e);
                    out.write(EIO); fail(); continue;
                }
                if (pfd == null) { out.write(ENOENT); fail(); log.accept("A| game folder: " + rel + " is no longer there"); continue; }
                try {
                    socket.setFileDescriptorsForSend(new FileDescriptor[] {pfd.getFileDescriptor()});
                    out.write(0);
                    out.flush();
                } finally {
                    socket.setFileDescriptorsForSend(null);
                    pfd.close();
                }
                long took = System.nanoTime() - t0;
                synchronized (this) { ++opens; nanos += took; slowest = Math.max(slowest, took); }
            }
        } catch (Exception e) {
            if (!closed) log.accept("A| game folder: broker link: " + e);
        }
    }

    private synchronized void fail() { ++failures; }

    /** "N opens, mean X ms, slowest Y ms" of the app's side (the provider's open included). */
    synchronized String summary() {
        return opens + " opens" + (opens > 0 ? String.format(java.util.Locale.ROOT, ", mean %.2f ms, slowest %.2f ms", nanos / 1e6 / opens, slowest / 1e6) : "")
            + (failures > 0 ? ", " + failures + " not opened" : "");
    }

    /** Stops accepting. On Android closing a LocalServerSocket does not wake a thread waiting in accept(), so a
     *  connection is made to wake it (it sees closed and ends). Links already open end with the loader. */
    void close() {
        if (closed) return;
        closed = true;
        try (LocalSocket wake = new LocalSocket()) { wake.connect(new android.net.LocalSocketAddress(name)); } catch (Exception ignored) { }
        try { server.close(); } catch (Exception ignored) { }
    }
}

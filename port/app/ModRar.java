package dev.ctrnf.testapp;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A mod that comes as a RAR file: made into a ZIP file of the same files, which ModPackage then checks as any other. The RAR
 *  file is read by a program of its own (rar/rarread.c, libarchive), so that a damaged one cannot take the app with it; it gives
 *  the files on its output and writes nothing. No Android classes: tested on a computer. */
final class ModRar {
    private ModRar() { }
    static final String PROGRAM = "librarread.so";
    private static final int MAX_NAME = 4096, MAX_PIECE = 1 << 20;

    static boolean is(File f) throws IOException {
        byte[] b = head(f);
        return b.length >= 7 && b[0] == 'R' && b[1] == 'a' && b[2] == 'r' && b[3] == '!' && b[4] == 0x1a && b[5] == 7;
    }
    static boolean named(String file) { return file.toLowerCase(java.util.Locale.ROOT).endsWith(".rar"); }

    private static IOException damaged(String detail) { return new IOException(L.t("ملف RAR تالف أو لا يمكن فتحه: ", "The RAR file is damaged or cannot be opened: ") + L.ltr(detail)); }
    private static IOException password() { return new IOException(L.t("ملف RAR محمي بكلمة مرور، فلا يمكن إضافته.", "The RAR file is protected with a password, so it cannot be added.")); }

    private static byte[] head(File f) throws IOException {
        byte[] b = new byte[64];
        int n = 0;
        try (FileInputStream in = new FileInputStream(f)) { for (int k; n < b.length && (k = in.read(b, n, b.length - n)) > 0; ) n += k; }
        return java.util.Arrays.copyOf(b, n);
    }
    /** What the archive says of itself at its start: one part of several, or its list of files locked. */
    private static void first(File f) throws IOException {
        byte[] b = head(f);
        boolean parts = false, locked = false;
        if (b.length > 12 && b[6] == 0) { // RAR 4: a 7-byte mark, then the main header: CRC (2), type 0x73, flags (2)
            if (b[9] == 0x73) { parts = (b[10] & 1) != 0; locked = (b[10] & 0x80) != 0; }
        } else if (b.length > 16 && b[6] == 1) { // RAR 5: an 8-byte mark, then CRC (4), and numbers of 7 bits a byte: size, type, flags, [size of more], archive flags
            int[] at = {12};
            number(b, at);
            long type = number(b, at);
            if (type == 4) locked = true;
            else if (type == 1) { if ((number(b, at) & 1) != 0) number(b, at); parts = (number(b, at) & 1) != 0; }
        }
        if (locked) throw password();
        if (parts) throw new IOException(L.t("هذا جزء من ملف RAR مقسّم إلى عدة أجزاء، ولا يُضاف إلا ملف واحد كامل.", "This is one part of a RAR file split into several; only a single whole file can be added."));
    }
    private static long number(byte[] b, int[] at) {
        long v = 0;
        for (int shift = 0; at[0] < b.length && shift < 63; shift += 7) { byte x = b[at[0]++]; v |= (long) (x & 0x7f) << shift; if (x >= 0) break; }
        return v;
    }

    /** All files of the RAR file, stored in a new ZIP file; max: the most bytes in them together; spare: storage to leave free.
     *  Nothing is left at zip when it cannot be done. */
    static void toZip(File program, File rar, File zip, int maxFiles, long max, long spare) throws IOException {
        first(rar);
        boolean done = false;
        Process p = null;
        StringBuilder said = new StringBuilder();
        try {
            p = new ProcessBuilder(program.getPath(), rar.getPath()).start();
            p.getOutputStream().close();
            final InputStream err = p.getErrorStream();
            Thread reads = new Thread(() -> {
                byte[] b = new byte[512];
                try { for (int n; (n = err.read(b)) > 0; ) synchronized (said) { if (said.length() < 300) said.append(new String(b, 0, n, StandardCharsets.UTF_8)); } } catch (IOException ended) { /* the program is gone */ }
            }, "rar-err");
            reads.setDaemon(true);
            reads.start();
            boolean whole = false;
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(p.getInputStream(), 1 << 16)); ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
                out.setLevel(0);
                byte[] buf = new byte[MAX_PIECE];
                long all = 0, checked = 0;
                for (int files = 0, kind; (kind = in.read()) >= 0; ) {
                    if (kind == 'E') { whole = true; break; }
                    if (kind != 'F') throw damaged("output");
                    if (++files > maxFiles) throw ModPackage.invalid("too many files");
                    int n = Integer.reverseBytes(in.readInt());
                    if (n <= 0 || n > MAX_NAME) throw damaged("name");
                    in.readFully(buf, 0, n);
                    out.putNextEntry(new ZipEntry(new String(buf, 0, n, StandardCharsets.UTF_8).replace('\\', '/')));
                    while ((n = Integer.reverseBytes(in.readInt())) != 0) {
                        if (n < 0 || n > MAX_PIECE) throw damaged("output");
                        in.readFully(buf, 0, n);
                        if ((all += n) > max) throw ModPackage.invalid("too large");
                        if (all - checked > 8 << 20 || checked == 0) { checked = all; if (zip.getAbsoluteFile().getParentFile().getUsableSpace() < spare) throw new IOException(L.t("المساحة غير كافية", "Not enough storage")); }
                        out.write(buf, 0, n);
                    }
                    out.closeEntry();
                }
                if (!whole) throw new EOFException();
            } catch (EOFException short_) { whole = false; } // the program ended before its end mark, and says why below
            catch (java.util.zip.ZipException | IllegalArgumentException e) { throw damaged(String.valueOf(e.getMessage())); }
            int code;
            try { code = p.waitFor(); reads.join(2000); } catch (InterruptedException e) { throw new IOException(e); }
            if (code == 3) throw password();
            if (code != 0 || !whole) { String why; synchronized (said) { why = said.toString().trim(); } throw damaged(why.isEmpty() ? "code " + code : why); }
            done = true;
        } finally {
            if (p != null) p.destroyForcibly();
            if (!done) zip.delete();
        }
    }
}

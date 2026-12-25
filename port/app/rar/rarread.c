/* Reads a RAR archive (versions 4 and 5) and writes its files, one after the other, to standard output for ModRar.java.
 * A program of its own and not a library in the app: a damaged or made-up archive can end it, never the launcher.
 * It writes no file and opens only the one it is given. The reading is libarchive's (BSD licence).
 *
 *   rarread FILE.rar  ->  for each file: 'F', name length, name (UTF-8), pieces (length, bytes), a piece of length 0; at last 'E'
 *   lengths: 4 bytes, the lowest first. Ends with 0; 3: needs a password; 4: something else, said on standard error. */
#include <archive.h>
#include <archive_entry.h>
#include <locale.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>

enum { PASSWORD = 3, REFUSED = 4, STALLED = 60, PIECE = 1 << 20 };

static int refuse(const char* why) { fprintf(stderr, "%s\n", why ? why : "unknown error"); return REFUSED; }
static int put(const void* p, size_t n) { return fwrite(p, 1, n, stdout) == n; }
static int put32(uint32_t v) { const unsigned char b[4] = {(unsigned char) v, (unsigned char) (v >> 8), (unsigned char) (v >> 16), (unsigned char) (v >> 24)}; return put(b, 4); }

int main(int argc, char** argv) {
    if (argc != 2) return refuse("usage: rarread FILE.rar");
    setlocale(LC_CTYPE, "C.UTF-8"); /* names go through the C library's own characters */
    struct archive* a = archive_read_new();
    if (!a || archive_read_support_format_rar(a) != ARCHIVE_OK || archive_read_support_format_rar5(a) != ARCHIVE_OK) return refuse("no memory");
    if (archive_read_open_filename(a, argv[1], 1 << 16) != ARCHIVE_OK) return refuse(archive_error_string(a));
    for (;;) {
        alarm(STALLED); /* no step takes this long: the archive leads the reader in circles */
        struct archive_entry* e;
        int r = archive_read_next_header(a, &e);
        if (r == ARCHIVE_EOF) break;
        if (r != ARCHIVE_OK && r != ARCHIVE_WARN) return archive_read_has_encrypted_entries(a) > 0 ? PASSWORD : refuse(archive_error_string(a));
        if (archive_entry_is_encrypted(e)) return PASSWORD;
        const char* name = archive_entry_pathname_utf8(e);
        if (!name) name = archive_entry_pathname(e); /* an old archive in the letters of some country: as they are, ModRar.java marks them */
        if (!name || !*name) return refuse("a file name that cannot be read");
        if (archive_entry_filetype(e) == AE_IFDIR) continue;
        if (archive_entry_filetype(e) != AE_IFREG || archive_entry_hardlink(e) || archive_entry_symlink(e)) return refuse("a link in the archive");
        const size_t length = strlen(name);
        if (length > 4096) return refuse("a file name that is too long");
        if (!put("F", 1) || !put32((uint32_t) length) || !put(name, length)) return refuse("output");
        int64_t at = 0;
        for (;;) {
            const void* p;
            size_t n;
            int64_t offset;
            alarm(STALLED);
            r = archive_read_data_block(a, &p, &n, &offset);
            if (r == ARCHIVE_EOF) break;
            if (r != ARCHIVE_OK) return archive_read_has_encrypted_entries(a) > 0 ? PASSWORD : refuse(archive_error_string(a));
            if (n == 0) continue;
            if (offset != at) return refuse("a file with a gap in it");
            at += (int64_t) n;
            for (const char* c = p; n > 0; ) {
                const size_t k = n < PIECE ? n : PIECE;
                if (!put32((uint32_t) k) || !put(c, k)) return refuse("output");
                c += k;
                n -= k;
            }
        }
        if (archive_entry_size_is_set(e) && archive_entry_size(e) != at) return refuse("a file is not complete");
        if (!put32(0)) return refuse("output");
    }
    return put("E", 1) && fflush(stdout) == 0 ? 0 : refuse("output");
}

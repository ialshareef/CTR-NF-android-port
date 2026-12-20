/* The loader's file layer reading a game folder through the broker (runtime_broker.h), on a computer: a server
 * process plays the app's part (opens a file of the folder on request, passes the descriptor), and the guest's own
 * calls (sceKernelOpen, Read, Pread, Lseek, Fstat, Stat, Getdents, ...) are made through the loader's exports.
 * Synthetic files only. Also measures the cost of an open through the broker against a plain open.
 *   broker_test FOLDER INDEX */
#define _GNU_SOURCE
#include "runtime.h"
#include "runtime_broker.h"
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/un.h>
#include <sys/wait.h>
#include <sys/prctl.h>
#include <time.h>
#include <pthread.h>
#include <dirent.h>
#include <sys/time.h>
#include <unistd.h>

typedef int64_t (*Open)(const char *, int, int);
typedef int64_t (*Close)(int);
typedef int64_t (*Read)(int, void *, uint64_t);
typedef int64_t (*Pread)(int, void *, uint64_t, int64_t);
typedef int64_t (*Lseek)(int, int64_t, int);
typedef int64_t (*Fstat)(int, void *);
typedef int64_t (*Stat)(const char *, void *);
typedef int64_t (*Getdents)(int, char *, uint64_t);
typedef int64_t (*Unlink)(const char *);
typedef int64_t (*Access)(const char *, int);
typedef int64_t (*Rename)(const char *, const char *);
typedef int64_t (*Truncate)(const char *, int64_t);
typedef int64_t (*Ftruncate)(int, int64_t);
typedef int64_t (*Mkdir)(const char *, int);
typedef int64_t (*Rmdir)(const char *);
typedef int64_t (*Write)(int, const void *, uint64_t);
static Open op; static Close cl; static Read rd; static Pread pr; static Lseek ls;
static const char *root_dir;
static int fd_count(void) {
    int n = 0; DIR *d = opendir("/proc/self/fd"); struct dirent *e;
    while (d && (e = readdir(d))) if (e->d_name[0] != '.') ++n;
    if (d) closedir(d);
    return n;
}

static int failed, passed;
static void check(int ok, const char *what) { if (ok) ++passed; else { ++failed; printf("FAIL %s\n", what); } if (getenv("TEST_VERBOSE")) printf("ok? %d %s\n", ok, what); }
static unsigned long long now_ns(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec * 1000000000ull + t.tv_nsec; }
static volatile int served;

/* The app's part: "O <path>\n" -> one byte, 0 with the descriptor, else errno. */
static void serve(const char *name, const char *root) {
    int s = socket(AF_UNIX, SOCK_STREAM, 0);
    struct sockaddr_un a = {.sun_family = AF_UNIX};
    size_t n = strlen(name);
    memcpy(a.sun_path + 1, name, n);
    if (bind(s, (struct sockaddr *)&a, offsetof(struct sockaddr_un, sun_path) + 1 + n) || listen(s, 4)) { perror("server"); _exit(1); }
    for (;;) {
        int c = accept(s, NULL, NULL);
        if (c < 0) continue;
        FILE *in = fdopen(c, "r");
        char line[4096];
        while (fgets(line, sizeof line, in)) {
            size_t k = strlen(line);
            if (k < 3 || line[0] != 'O' || line[k - 1] != '\n') break;
            line[k - 1] = 0;
            char path[8192];
            snprintf(path, sizeof path, "%s/%s", root, line + 2);
            if (strstr(line + 2, "drop-me")) break; /* the app's side fails: the link closes without a reply */
            errno = 0;
            int fd = strstr(line + 2, "..") ? -1 : strstr(line + 2, "denied") ? (errno = EACCES, -1) : open(path, O_RDONLY | O_CLOEXEC);
            char status = fd < 0 ? (char)(errno ? errno : EIO) : 0;
            union { struct cmsghdr h; char space[CMSG_SPACE(sizeof(int))]; } control;
            struct iovec v = {&status, 1};
            struct msghdr m = {.msg_iov = &v, .msg_iovlen = 1};
            if (fd >= 0) {
                m.msg_control = &control; m.msg_controllen = sizeof control;
                struct cmsghdr *h = CMSG_FIRSTHDR(&m);
                h->cmsg_level = SOL_SOCKET; h->cmsg_type = SCM_RIGHTS; h->cmsg_len = CMSG_LEN(sizeof(int));
                memcpy(CMSG_DATA(h), &fd, sizeof fd);
            }
            sendmsg(c, &m, 0);
            if (fd >= 0) close(fd);
        }
        fclose(in);
    }
}

static int same_as_file(const char *rel, int64_t fd, int64_t at, size_t len) {
    char p[8192], a[65536], b[65536];
    snprintf(p, sizeof p, "%s/%s", root_dir, rel);
    int h = open(p, O_RDONLY);
    if (h < 0) return 0;
    ssize_t want = pread(h, b, len, at);
    close(h);
    int64_t got = pr((int)fd, a, len, at);
    return want >= 0 && got == want && !memcmp(a, b, (size_t)want);
}

/* many threads at once: open, random pread, lseek+read, close; the same file in several threads */
static const char *const shared_files[] = {"archives/big.pak", "archives/sub/small3.bin", "sce_sys/param.sfo", "archives/big.pak",
                                           "archives/My File (1).bin", "donn\xc3\xa9" "es/\xc3\x89t\xc3\xa9 \xc3\xa9.bin"};
static int worker_bad;
static void *worker(void *arg) {
    unsigned seed = (unsigned)(uintptr_t)arg * 2654435761u + 1;
    for (int i = 0; i < 300; ++i) {
        seed = seed * 1103515245u + 12345u;
        const char *rel = shared_files[seed % 6];
        char guest[600]; snprintf(guest, sizeof guest, "/app0/%s", rel);
        int64_t fd = op(guest, 0, 0);
        if (fd < 0) { __atomic_add_fetch(&worker_bad, 1, __ATOMIC_RELAXED); continue; }
        int64_t size = ls((int)fd, 0, 2);
        int64_t at = size > 4096 ? (int64_t)((seed >> 3) % (uint64_t)(size - 4096)) : 0;
        if (!same_as_file(rel, fd, at, 4096)) __atomic_add_fetch(&worker_bad, 1, __ATOMIC_RELAXED);
        char a[512];
        if (ls((int)fd, at, 0) != at || rd((int)fd, a, sizeof a) < 0) __atomic_add_fetch(&worker_bad, 1, __ATOMIC_RELAXED);
        if (cl((int)fd) != 0) __atomic_add_fetch(&worker_bad, 1, __ATOMIC_RELAXED);
    }
    return NULL;
}
static volatile unsigned long long alarms;
static void on_alarm(int s) { (void)s; ++alarms; }

static void extra_tests(Stat st, Fstat fs, Getdents gd, Rename rn, Truncate tr, Ftruncate ftr, Mkdir mk, Rmdir rmd, Write wr) {
    uint8_t g[120];
    char a[8192], b[8192];
    /* 8. the same file opened twice: separate offsets */
    int64_t f1 = op("/app0/archives/big.pak", 0, 0), f2 = op("/app0/archives/big.pak", 0, 0);
    check(f1 >= 0 && f2 >= 0 && f1 != f2, "same file opened twice: two handles");
    rd((int)f1, a, 100);
    int64_t n2 = rd((int)f2, b, 50);
    check(n2 == 50 && ls((int)f1, 0, 1) == 100 && ls((int)f2, 0, 1) == 50, "separate offsets (100 and 50)");
    check(same_as_file("archives/big.pak", f2, 0, 50) && !memcmp(a, b, 50), "both read the file's first bytes");
    cl((int)f2);
    check(ls((int)f1, 0, 1) == 100, "closing one leaves the other's offset");
    /* 9. lseek from the start, the current position and the end; partial read at the end; EOF; zero-byte read */
    int64_t size = ls((int)f1, 0, 2);
    check(size == 64ll << 20, "lseek end: the size");
    check(ls((int)f1, 1000, 0) == 1000 && ls((int)f1, 10, 1) == 1010 && ls((int)f1, -16, 2) == size - 16, "lseek set, cur, end");
    check(rd((int)f1, a, 32) == 16, "a read across the end: the bytes left");
    check(rd((int)f1, a, 32) == 0, "a read at the end: 0 (EOF)");
    check(rd((int)f1, a, 0) == 0, "a zero-byte read: 0");
    check(pr((int)f1, a, 32, size + 100) == 0, "pread past the end: 0");
    check(ls((int)f1, -1, 0) < 0, "lseek before the start: error");
    check(ls((int)f1, size + 4096, 0) == size + 4096 && rd((int)f1, a, 8) == 0, "lseek past the end, then read: 0");
    char *big = malloc(8 << 20);
    check(pr((int)f1, big, 8 << 20, 3 << 20) == 8 << 20, "an 8 MB read at once");
    free(big);
    cl((int)f1);
    /* 10. an empty file */
    int64_t fe = op("/app0/archives/empty.bin", 0, 0);
    check(fe >= 0 && rd((int)fe, a, 10) == 0 && fs((int)fe, g) == 0 && *(int64_t *)(g + 72) == 0, "empty file: opens, reads 0, size 0");
    if (fe >= 0) cl((int)fe);
    /* 11. spaces and non-ASCII names; listing; case of the ASCII part */
    int64_t fu = op("/app0/donn\xc3\xa9" "es/\xc3\x89t\xc3\xa9 \xc3\xa9.bin", 0, 0);
    check(fu >= 0 && same_as_file("donn\xc3\xa9" "es/\xc3\x89t\xc3\xa9 \xc3\xa9.bin", fu, 0, 100), "UTF-8 name with a space: opens, reads the right bytes");
    if (fu >= 0) cl((int)fu);
    int64_t fsp = op("/app0/ARCHIVES/my file (1).BIN", 0, 0);
    check(fsp >= 0 && same_as_file("archives/My File (1).bin", fsp, 0, 200), "name with spaces and brackets, other case");
    if (fsp >= 0) cl((int)fsp);
    int64_t dd = op("/app0/donn\xc3\xa9" "es", 0x20000, 0);
    char d[4096]; int64_t got = dd >= 0 ? gd((int)dd, d, sizeof d) : -1;
    check(got > 0 && memmem(d, (size_t)got, "\xc3\x89t\xc3\xa9 \xc3\xa9.bin", 11), "listing shows the UTF-8 name");
    if (dd >= 0) cl((int)dd);
    /* 12. ".": ignored; "..": refused anywhere, as the loader always did for every path (translate) */
    int64_t fdd = op("/app0/archives/./sub//small1.bin", 0, 0);
    check(fdd >= 0 && same_as_file("archives/sub/small1.bin", fdd, 0, 1001), "'.' and '//' in a path: the file");
    if (fdd >= 0) cl((int)fdd);
    check(op("/app0/archives/sub/../sub/small1.bin", 0, 0) < 0 && op("/app0/archives/../../hidden.bin", 0, 0) < 0 && st("/app0/../etc/passwd", g) < 0, "'..' refused");
    /* 13. no fallback: a file on disk but not in the index, a file in the index but gone from disk */
    check(op("/app0/hidden.bin", 0, 0) < 0 && st("/app0/hidden.bin", g) < 0, "not in the index: not found, though on disk");
    check(st("/app0/gone.bin", g) == 0 && op("/app0/gone.bin", 0, 0) < 0, "in the index but gone: stat from the index, open fails");
    /* 14. the app refuses or its side fails: an error, and the next open works */
    check(op("/app0/denied.bin", 0, 0) < 0, "refused by the app: error");
    check(op("/app0/drop-me.bin", 0, 0) < 0, "the app's side fails mid-request: error, no hang");
    int64_t after = op("/app0/archives/sub/small2.bin", 0, 0);
    check(after >= 0, "after a failure the next open works");
    if (after >= 0) cl((int)after);
    /* 15. nothing that changes the folder */
    char p[8192]; struct stat before; snprintf(p, sizeof p, "%s/archives/sub/small5.bin", root_dir); stat(p, &before);
    check(rn("/app0/archives/sub/small5.bin", "/app0/archives/sub/x.bin") < 0, "rename refused");
    check(tr("/app0/archives/sub/small5.bin", 0) < 0, "truncate refused");
    check(mk("/app0/newdir", 0755) < 0 && rmd("/app0/archives/sub") < 0, "mkdir and rmdir refused");
    int64_t fw = op("/app0/archives/sub/small5.bin", 0, 0);
    check(fw >= 0 && wr((int)fw, "x", 1) < 0 && ftr((int)fw, 0) < 0, "write and ftruncate on a read handle refused");
    if (fw >= 0) cl((int)fw);
    check(op("/app0/archives/sub/small5.bin", 0x402, 0) < 0 && op("/app0/archives/sub/small5.bin", 0x8 | 1, 0) < 0, "open for truncate or append refused");
    struct stat now; stat(p, &now);
    check(now.st_size == before.st_size && now.st_mtime == before.st_mtime && access(p, F_OK) == 0, "file unchanged");
    /* 16. eight threads at once */
    int fds0 = fd_count();
    pthread_t t[8];
    for (int i = 0; i < 8; ++i) pthread_create(&t[i], NULL, worker, (void *)(uintptr_t)(i + 1));
    for (int i = 0; i < 8; ++i) pthread_join(t[i], NULL);
    check(worker_bad == 0, "8 threads x 300 open/read/seek/close: all bytes right");
    check(fd_count() == fds0, "8 threads: no descriptor left");
    /* 17. signals arriving during opens (EINTR): every open still gives the right file */
    struct sigaction sa = {0}; sa.sa_handler = on_alarm; sigaction(SIGALRM, &sa, NULL); /* no SA_RESTART */
    struct itimerval it = {{0, 100}, {0, 100}}; setitimer(ITIMER_REAL, &it, NULL);
    int bad = 0;
    for (int i = 0; i < 2000; ++i) {
        int64_t f = op("/app0/archives/sub/small4.bin", 0, 0);
        if (f < 0 || !same_as_file("archives/sub/small4.bin", f, 0, 1004)) ++bad;
        if (f >= 0) cl((int)f);
    }
    struct itimerval off = {{0, 0}, {0, 0}}; setitimer(ITIMER_REAL, &off, NULL);
    printf("Signals during the opens: %llu\n", alarms);
    check(bad == 0 && alarms > 0, "2000 opens with signals arriving: all right");
    check(fd_count() == fds0, "signals: no descriptor left");
}

int main(int argc, char **argv) {
    if (argc != 3) { fprintf(stderr, "usage: broker_test FOLDER INDEX\n"); return 2; }
    setvbuf(stdout, NULL, _IONBF, 0);
    const char *root = argv[1];
    root_dir = root;
    char name[64];
    snprintf(name, sizeof name, "ctrnf-test-%d", getpid());
    pid_t server = fork();
    if (!server) { prctl(PR_SET_PDEATHSIG, SIGKILL); serve(name, root); _exit(0); }
    usleep(100000);
    setenv("BB_APP0_BROKER", name, 1);
    setenv("BB_APP0_INDEX", argv[2], 1);
    char user[] = "/tmp/ctrnf-broker-user-XXXXXX";
    if (!mkdtemp(user)) return 2;
    runtime_file_configure(BROKER_ROOT, user);

    /* the loader resolves imports by NID (runtime_lookup): name them as an import_names.txt would */
    static const char *const nids[][2] = {{"1G3lF1Gg1k8", "sceKernelOpen"}, {"UK2Tl2DWUns", "sceKernelClose"},
        {"Cg4srZ6TKbU", "sceKernelRead"}, {"+r3rMFwItV4", "sceKernelPread"}, {"oib76F-12fk", "sceKernelLseek"},
        {"kBwCPsYX-m4", "sceKernelFstat"}, {"eV9wAD2riIA", "sceKernelStat"}, {"j2AIqSqJP0w", "sceKernelGetdents"},
        {"AUXVxWeJU-A", "sceKernelUnlink"}, {"8vE6Z6VEYyk", "access"}, {"52NcYU9+lEo", "sceKernelRename"},
        {"WlyEA-sLDf0", "sceKernelTruncate"}, {"VW3TVZiM4-E", "sceKernelFtruncate"}, {"1-LFLmRFxxM", "sceKernelMkdir"},
        {"naInUjYt3so", "sceKernelRmdir"}, {"4wSze92BhLI", "sceKernelWrite"}};
    char names_file[] = "/tmp/ctrnf-broker-names-XXXXXX";
    int nf = mkstemp(names_file);
    FILE *nfp = fdopen(nf, "w");
    for (size_t i = 0; i < sizeof nids / sizeof *nids; ++i) fprintf(nfp, "%s libkernel %s\n", nids[i][0], nids[i][1]);
    fclose(nfp);
    runtime_load_import_names(names_file);
    unlink(names_file);
#define R(n) runtime_file_resolve(nids[n][0])
    op = (Open)R(0);
    cl = (Close)R(1);
    rd = (Read)R(2);
    pr = (Pread)R(3);
    ls = (Lseek)R(4);
    Rename rn = (Rename)R(10); Truncate tr = (Truncate)R(11); Ftruncate ftr = (Ftruncate)R(12);
    Mkdir mk = (Mkdir)R(13); Rmdir rmd = (Rmdir)R(14); Write wr = (Write)R(15);
    check(rn && tr && ftr && mk && rmd && wr, "modifying exports found");
    { int64_t w = op("/app0/sce_sys/param.sfo", 0, 0); if (w >= 0) cl((int)w); } /* the link to the app: one socket, kept */
    int fds_at_start = fd_count();
    Fstat fs = (Fstat)R(5);
    Stat st = (Stat)R(6);
    Getdents gd = (Getdents)R(7);
    Unlink ul = (Unlink)R(8);
    Access ac = (Access)R(9);
    check(op && cl && rd && pr && ls && fs && st && gd && ul && ac, "exports found");
    uint8_t gstat[120];

    /* 1. a small file: open, read all, fstat size */
    int64_t fd = op("/app0/sce_sys/param.sfo", 0, 0);
    check(fd >= 0, "open small file");
    char buf[65536];
    int64_t n = rd((int)fd, buf, sizeof buf);
    check(n == 1024 && buf[0] == 0 && !memcmp(buf, "\0PSF", 4), "read small file");
    check(fs((int)fd, gstat) == 0 && *(int64_t *)(gstat + 72) == 1024, "fstat small file size");
    check(cl((int)fd) == 0, "close");

    /* 2. a large file: random positions through pread and lseek+read, against the file itself */
    fd = op("/app0/archives/big.pak", 0, 0);
    check(fd >= 0, "open large file");
    char path[8192];
    snprintf(path, sizeof path, "%s/archives/big.pak", root);
    int direct = open(path, O_RDONLY);
    struct stat ds; fstat(direct, &ds);
    unsigned seed = 7; int same = 1;
    for (int i = 0; i < 2000; ++i) {
        seed = seed * 1103515245u + 12345u;
        off_t at = (off_t)(((uint64_t)seed * 2654435761u) % (uint64_t)(ds.st_size - 4096));
        char a[4096], b[4096];
        if (i & 1) { if (pr((int)fd, a, 4096, at) != 4096) same = 0; }
        else { if (ls((int)fd, at, 0) != at || rd((int)fd, a, 4096) != 4096) same = 0; }
        if (pread(direct, b, 4096, at) != 4096 || memcmp(a, b, 4096)) same = 0;
    }
    check(same, "2000 random reads match the file");
    check(ls((int)fd, 0, 2) == ds.st_size, "lseek to the end gives the size");
    cl((int)fd);

    /* 3. stat, case, missing files */
    check(st("/app0/archives/big.pak", gstat) == 0 && *(int64_t *)(gstat + 72) == ds.st_size, "stat size");
    check(st("/app0/ARCHIVES/Big.PAK", gstat) == 0, "stat ignores case");
    fd = op("/app0/Archives/BIG.pak", 0, 0);
    check(fd >= 0, "open ignores case");
    if (fd >= 0) cl((int)fd);
    check(op("/app0/archives/none.pak", 0, 0) < 0, "missing file: error");
    check(st("/app0/archives/none.pak", gstat) < 0, "missing file: stat error");
    check(ac("/app0/sce_sys/param.sfo", 4) == 0 && ac("/app0/nothing", 0) < 0, "access");
    check(op("/app0/../etc/passwd", 0, 0) < 0, "'..' refused");

    /* 4. the folder is never written */
    check(op("/app0/archives/big.pak", 1, 0) < 0, "open for writing refused");
    check(op("/app0/new.bin", 0x201, 0644) < 0, "create refused");
    check(ul("/app0/archives/big.pak") < 0, "unlink refused");
    check(access(path, F_OK) == 0, "file still there");

    /* 5. directories: listing, fstat, O_DIRECTORY on a file */
    fd = op("/app0/archives", 0x20000, 0);
    check(fd >= 0, "open directory");
    char d[4096]; int64_t got = gd((int)fd, d, sizeof d);
    int names = 0, big = 0, sub = 0;
    for (int64_t at = 0; at < got;) {
        uint16_t reclen; memcpy(&reclen, d + at + 4, 2);
        char nm[256]; memcpy(nm, d + at + 8, (size_t)d[at + 7]); nm[(int)d[at + 7]] = 0;
        ++names; if (!strcmp(nm, "big.pak") && d[at + 6] == 8) big = 1; if (!strcmp(nm, "sub") && d[at + 6] == 4) sub = 1;
        at += reclen;
    }
    check(names == 5 && big && sub, "directory listing: 5 entries, types");
    check(fs((int)fd, gstat) == 0, "fstat directory");
    cl((int)fd);
    fd = op("/app0", 0x20000, 0);
    check(fd >= 0, "open the root");
    if (fd >= 0) cl((int)fd);
    check(op("/app0/archives/big.pak", 0x20000, 0) < 0, "O_DIRECTORY on a file refused");

    /* 6. many open and close: no descriptor kept */
    int before = 0; for (int i = 0; i < 1024; ++i) if (fcntl(i, F_GETFD) >= 0) ++before;
    for (int i = 0; i < 500; ++i) { int64_t f = op("/app0/archives/sub/small7.bin", 0, 0); if (f >= 0) cl((int)f); }
    int after = 0; for (int i = 0; i < 1024; ++i) if (fcntl(i, F_GETFD) >= 0) ++after;
    check(before == after, "500 open/close: no descriptor leaked");

    extra_tests(st, fs, gd, rn, tr, ftr, mk, rmd, wr);
    check(fd_count() == fds_at_start + 1, "no descriptor left open after all the tests above (the one more is this test's own plain handle to big.pak)");

    /* 7. cost of an open: broker against a plain open of the same file (same machine, no Android) */
    const int rounds = 2000;
    unsigned long long t0 = now_ns();
    for (int i = 0; i < rounds; ++i) { int64_t f = op("/app0/archives/sub/small7.bin", 0, 0); cl((int)f); }
    unsigned long long tb = now_ns() - t0;
    snprintf(path, sizeof path, "%s/archives/sub/small7.bin", root);
    t0 = now_ns();
    for (int i = 0; i < rounds; ++i) { int f = open(path, O_RDONLY); close(f); }
    unsigned long long tp = now_ns() - t0;
    /* sequential read of the large file: through a broker descriptor and through a plain one */
    char *chunk = malloc(1 << 20);
    fd = op("/app0/archives/big.pak", 0, 0);
    t0 = now_ns(); for (off_t at = 0; at < ds.st_size; at += 1 << 20) pr((int)fd, chunk, 1 << 20, at); unsigned long long rb = now_ns() - t0;
    cl((int)fd);
    t0 = now_ns(); for (off_t at = 0; at < ds.st_size; at += 1 << 20) if (pread(direct, chunk, 1 << 20, at) < 0) break; unsigned long long rp = now_ns() - t0;
    printf("Open+close: broker %.1f us, plain %.1f us (mean of %d)\n", tb / 1e3 / rounds, tp / 1e3 / rounds, rounds);
    printf("Sequential read of %lld MB (cached): broker fd %.0f MB/s, plain fd %.0f MB/s\n", (long long)ds.st_size >> 20,
           ds.st_size / 1048576.0 / (rb / 1e9), ds.st_size / 1048576.0 / (rp / 1e9));
    close(direct);
    kill(server, SIGTERM); waitpid(server, NULL, 0);
    /* the app gone (process ended, permission withdrawn): an error at once, nothing kept open */
    int before_gone = fd_count();
    unsigned long long tg = now_ns();
    check(op("/app0/archives/sub/small1.bin", 0, 0) < 0, "app gone: open fails");
    check(now_ns() - tg < 2000000000ull, "app gone: no wait");
    check(fd_count() == before_gone - 1, "app gone: its link closed, nothing else kept");
    printf("%d passed, %d failed\n", passed, failed);
    return failed ? 1 : 0;
}

/* Preloaded in tests only: writes every way out to the network to stderr and refuses it, except this computer itself. */
#define _GNU_SOURCE
#include <arpa/inet.h>
#include <dlfcn.h>
#include <errno.h>
#include <netdb.h>
#include <stdio.h>
#include <sys/socket.h>
#include <sys/un.h>
static int out(const char *what, const struct sockaddr *a) {
    char t[64] = "?"; int port = 0, local = 0;
    if (!a) return 0;
    if (a->sa_family == AF_INET) { const struct sockaddr_in *i = (const void *)a; inet_ntop(AF_INET, &i->sin_addr, t, sizeof t); port = ntohs(i->sin_port); local = (ntohl(i->sin_addr.s_addr) >> 24) == 127; }
    else if (a->sa_family == AF_INET6) { const struct sockaddr_in6 *i = (const void *)a; inet_ntop(AF_INET6, &i->sin6_addr, t, sizeof t); port = ntohs(i->sin6_port); }
    else return 0;
    fprintf(stderr, "NET %s %s:%d%s\n", what, t, port, local ? " (itself)" : " REFUSED");
    if (!local) errno = ENETUNREACH;
    return !local;
}
#define REAL(f) static __typeof__(f) *real; if (!real) real = (__typeof__(f) *)dlsym(RTLD_NEXT, #f)
int socket(int d, int t, int p) { REAL(socket); if (d == AF_INET || d == AF_INET6) fprintf(stderr, "NET socket\n"); return real(d, t, p); }
int connect(int s, __CONST_SOCKADDR_ARG a, socklen_t n) { REAL(connect); return out("connect", a.__sockaddr__) ? -1 : real(s, a, n); }
ssize_t sendto(int s, const void *b, size_t l, int f, __CONST_SOCKADDR_ARG a, socklen_t n) { REAL(sendto); return out("sendto", a.__sockaddr__) ? -1 : real(s, b, l, f, a, n); }
ssize_t sendmsg(int s, const struct msghdr *m, int f) { REAL(sendmsg); return out("sendmsg", m->msg_name) ? -1 : real(s, m, f); }
int sendmmsg(int s, struct mmsghdr *m, unsigned n, int f) { REAL(sendmmsg); for (unsigned i = 0; i < n; ++i) if (out("sendmmsg", m[i].msg_hdr.msg_name)) return -1; return real(s, m, n, f); }
int getaddrinfo(const char *h, const char *p, const struct addrinfo *i, struct addrinfo **r) { REAL(getaddrinfo); fprintf(stderr, "NET name %s\n", h ? h : "-"); return real(h, p, i, r); }
struct hostent *gethostbyname(const char *h) { REAL(gethostbyname); fprintf(stderr, "NET name %s\n", h); return real(h); }

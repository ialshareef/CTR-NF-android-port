"""Lets OCTR's scripts read a game folder that this process may not open by path.

On Android the player picks the game's folder and only the app may read it. For the loader the app opens each file and hands
it over (Broker.java, runtime_broker.h); this does the same for Python: below ROOT, a folder that does not exist, the listing
comes from the app's index and every open file from the app. Read only. The scripts see ordinary files and are unchanged.

On a phone the app needs about 20 ms for each file, and the scripts open many of them again and again. So a file that was
opened stays open here, and is given again once whoever had it has closed it: two at a time would share one position.
"""
import builtins
import errno
import glob
import io
import os
import socket
import stat
import threading
import weakref

KEEP = 600  # files kept open; a process may have 1024, and a whole start needs about 400


class _Entry:
    """os.DirEntry, for the index."""
    def __init__(self, tree, folder, rel):
        self._tree, self._rel, self.name = tree, rel, rel.rsplit('/', 1)[-1]
        self.path = os.path.join(folder, self.name)

    def __fspath__(self): return self.path
    def is_dir(self, *, follow_symlinks=True): return self._tree.items[self._rel][0]
    def is_file(self, *, follow_symlinks=True): return not self.is_dir()
    def is_symlink(self): return False
    def is_junction(self): return False
    def stat(self, *, follow_symlinks=True): return self._tree.stat_of(self._rel)
    def inode(self): return self.stat().st_ino


class _Listing(list):
    """What os.scandir returns: a list that can be closed."""
    def __enter__(self): return self
    def __exit__(self, *_): self.close()
    def close(self): self.clear()
    def __next__(self):
        if not self: raise StopIteration
        return self.pop(0)
    def __iter__(self): return self


class _Kept:
    """A file that stays open: its descriptor, and the file object that has a copy of it now, if any."""
    def __init__(self, fd, lent): self.fd, self.user, self.lent = fd, None, lent

    def free(self):
        if self.lent: return False
        user = self.user and self.user()
        return user is None or user.closed


class Tree:
    def __init__(self, root, index, broker):
        self.root, self.broker, self.link, self.lock = root.rstrip('/'), broker, None, threading.Lock()
        self.kept, self.keeping, self.count, self.again = {}, threading.Lock(), 0, 0
        self.items, self.children = {'': (True, 0, 0)}, {'': []}
        with builtins.open(index, encoding='utf-8') as f:
            for line in f:
                kind, size, when, rel = line.rstrip('\n').split('\t', 3)
                self.items[rel] = (kind == 'D', int(size), int(when))
                self.children.setdefault(rel, [])
                self.children.setdefault(rel.rpartition('/')[0], []).append(rel)
        # as on the phone's storage, a name fits in any case
        self.folded = {}
        for rel in self.items:
            self.folded.setdefault(rel.casefold(), rel)
        self.inode = {rel: n + 2 for n, rel in enumerate(self.items)}

    def inside(self, path):
        """The path below ROOT, or None for any other."""
        if isinstance(path, int): return None
        try: path = os.fspath(path)
        except TypeError: return None
        if isinstance(path, bytes): path = os.fsdecode(path)
        if not path.startswith(self.root): return None
        rest = path[len(self.root):]
        if rest and rest[0] != '/': return None
        rel = os.path.normpath(rest.strip('/')) if rest.strip('/') else ''
        return '' if rel == '.' else None if rel.startswith('..') else rel

    def find(self, path, rel):
        have = rel if rel in self.items else self.folded.get(rel.casefold())
        if have is None: raise FileNotFoundError(errno.ENOENT, os.strerror(errno.ENOENT), os.fspath(path))
        return have

    def stat_of(self, rel):
        folder, size, when = self.items[rel]
        mode = stat.S_IFDIR | 0o555 if folder else stat.S_IFREG | 0o444
        ns, when = when * 1_000_000, when / 1000  # the index has milliseconds
        return os.stat_result((mode, self.inode[rel], 0x41505030, 1, 0, 0, size, int(when), int(when), int(when)),
                              {'st_atime_ns': ns, 'st_mtime_ns': ns, 'st_ctime_ns': ns, 'st_atime': when, 'st_mtime': when, 'st_ctime': when})

    def connect(self):
        link = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
        link.connect('\0' + self.broker)
        return link

    def ask(self, link, rel):
        """A file that the app opens now."""
        link.sendall(b'O ' + rel.encode('utf-8') + b'\n')
        said, given, _flags, _from = socket.recv_fds(link, 1, 1)
        if said == b'\0' and given:
            os.set_inheritable(given[0], False)
            return given[0]
        for f in given: os.close(f)
        code = said[0] if said and said != b'\0' else errno.EIO
        raise OSError(code, os.strerror(code), rel)

    def descriptor(self, path, rel):
        rel = self.find(path, rel)
        if self.items[rel][0]: raise IsADirectoryError(errno.EISDIR, os.strerror(errno.EISDIR), os.fspath(path))
        with self.lock:
            if self.link is None: self.link = self.connect()
            try: return self.ask(self.link, rel)
            except OSError as e: raise OSError(e.errno, e.strerror, os.fspath(path)) from None

    def keep(self, rel, fd, lent):
        """A second descriptor on what FD is, kept; None when there are enough."""
        with self.keeping:
            if self.count >= KEEP: return None
            self.count += 1
            kept = _Kept(os.dup(fd) if lent else fd, lent)
            self.kept.setdefault(rel, []).append(kept)
            return kept

    def ahead(self, folder, end, links=3):
        """Opens the files of FOLDER whose names end with END beside the work, several at a time: the scripts are about to go
        through them. Only helps: what fails here is asked for again, and told, when a script opens it."""
        names = iter(sorted(rel for rel in self.children.get(folder, ()) if rel.endswith(end)))
        one = threading.Lock()

        def work():
            try:
                with self.connect() as link:
                    while True:
                        with one: rel = next(names, None)
                        if rel is None or self.count >= KEEP: return
                        if rel in self.kept: continue
                        fd = self.ask(link, rel)
                        if not self.keep(rel, fd, False): os.close(fd)
            except OSError:
                pass
        for _ in range(links): threading.Thread(target=work, daemon=True).start()

    def file(self, path, rel, make):
        """What MAKE(opener) returns: a file object on a file that the app opened, now or before."""
        rel = self.find(path, rel)
        with self.keeping:
            kept = next((k for k in self.kept.get(rel, ()) if k.free()), None)
            if kept:
                kept.lent, self.again = True, self.again + 1
                os.lseek(kept.fd, 0, os.SEEK_SET)
                fd = os.dup(kept.fd)
        if not kept:
            fd = self.descriptor(path, rel)
            kept = self.keep(rel, fd, True)
        taken = []
        try:
            made = make(lambda *_: taken.append(fd) or fd)
        except BaseException:
            if not taken: os.close(fd)
            if kept: kept.user, kept.lent = None, False
            raise
        if kept:
            raw = getattr(made, 'buffer', made)
            kept.user, kept.lent = weakref.ref(getattr(raw, 'raw', raw)), False
        return made


def install(root, index, broker):
    """From here on, os and open() know the folder ROOT."""
    tree = Tree(root, index, broker)
    real = {name: getattr(os, name) for name in ('stat', 'lstat', 'open', 'listdir', 'scandir', 'access', 'readlink')}
    real_open = io.open

    def stat_(path, *args, **more):
        rel = tree.inside(path)
        return real['stat'](path, *args, **more) if rel is None else tree.stat_of(tree.find(path, rel))

    def lstat(path, *args, **more):
        rel = tree.inside(path)
        return real['lstat'](path, *args, **more) if rel is None else tree.stat_of(tree.find(path, rel))

    def readlink(path, *args, **more):
        if tree.inside(path) is None: return real['readlink'](path, *args, **more)
        raise OSError(errno.EINVAL, os.strerror(errno.EINVAL), os.fspath(path))

    def access(path, mode, *args, **more):
        rel = tree.inside(path)
        if rel is None: return real['access'](path, mode, *args, **more)
        return not mode & os.W_OK and (rel in tree.items or rel.casefold() in tree.folded)

    def open_fd(path, flags, *args, **more):
        rel = tree.inside(path)
        if rel is None: return real['open'](path, flags, *args, **more)
        if flags & (os.O_WRONLY | os.O_RDWR | os.O_CREAT | os.O_TRUNC): raise OSError(errno.EROFS, os.strerror(errno.EROFS), os.fspath(path))
        return tree.descriptor(path, rel)

    def folder(path):
        rel = tree.find(path, tree.inside(path))
        if not tree.items[rel][0]: raise NotADirectoryError(errno.ENOTDIR, os.strerror(errno.ENOTDIR), os.fspath(path))
        return tree.children[rel]

    def listdir(path='.'):
        return real['listdir'](path) if tree.inside(path) is None else [rel.rsplit('/', 1)[-1] for rel in folder(path)]

    def scandir(path='.'):
        return real['scandir'](path) if tree.inside(path) is None else _Listing(_Entry(tree, os.fspath(path), rel) for rel in folder(path))

    def open_(file, mode='r', buffering=-1, encoding=None, errors=None, newline=None, closefd=True, opener=None):
        rel = tree.inside(file)
        if rel is None: return real_open(file, mode, buffering, encoding, errors, newline, closefd, opener)
        if set(mode) & set('wax+'): raise OSError(errno.EROFS, os.strerror(errno.EROFS), os.fspath(file))
        # with an opener, and not the descriptor itself: the file keeps its name, which the scripts open again
        return tree.file(file, rel, lambda opener: real_open(file, mode, buffering, encoding, errors, newline, True, opener))

    os.stat, os.lstat, os.readlink, os.access, os.open, os.listdir, os.scandir = stat_, lstat, readlink, access, open_fd, listdir, scandir
    io.open = builtins.open = open_
    for holder in (getattr(glob, '_StringGlobber', None), getattr(glob, '_Globber', None)):  # some versions keep the function itself
        if getattr(holder, 'scandir', None) is real['scandir']: holder.scandir = staticmethod(scandir)
    return tree

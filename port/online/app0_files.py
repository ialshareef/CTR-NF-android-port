"""Lets OCTR's scripts read a game folder that this process may not open by path.

On Android the player picks the game's folder and only the app may read it. For the loader the app opens each file and hands
it over (Broker.java, runtime_broker.h); this does the same for Python: below ROOT, a folder that does not exist, the listing
comes from the app's index and every open file from the app. Read only. The scripts see ordinary files and are unchanged.
"""
import builtins
import errno
import glob
import io
import os
import socket
import stat
import threading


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


class Tree:
    def __init__(self, root, index, broker):
        self.root, self.broker, self.link, self.lock = root.rstrip('/'), broker, None, threading.Lock()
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

    def descriptor(self, path, rel):
        """A file that the app opened."""
        rel = self.find(path, rel)
        if self.items[rel][0]: raise IsADirectoryError(errno.EISDIR, os.strerror(errno.EISDIR), os.fspath(path))
        with self.lock:
            if self.link is None:
                link = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
                link.connect('\0' + self.broker)
                self.link = link
            self.link.sendall(b'O ' + rel.encode('utf-8') + b'\n')
            said, given, _flags, _from = socket.recv_fds(self.link, 1, 1)
        if said == b'\0' and given:
            os.set_inheritable(given[0], False)
            return given[0]
        for f in given: os.close(f)
        code = said[0] if said and said != b'\0' else errno.EIO
        raise OSError(code, os.strerror(code), os.fspath(path))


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
        return real_open(file, mode, buffering, encoding, errors, newline, True, lambda *_: tree.descriptor(file, rel))

    os.stat, os.lstat, os.readlink, os.access, os.open, os.listdir, os.scandir = stat_, lstat, readlink, access, open_fd, listdir, scandir
    io.open = builtins.open = open_
    for holder in (getattr(glob, '_StringGlobber', None), getattr(glob, '_Globber', None)):  # they keep the functions they were made with
        if holder is not None and 'scandir' in vars(holder): holder.scandir = staticmethod(scandir)
    return tree

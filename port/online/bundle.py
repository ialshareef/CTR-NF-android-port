"""What prepare_online.py needs of OCTR, and nothing else.   bundle.py OCTR_CHECKOUT INTO_FOLDER COMMIT

INTO/octr      OCTR's scripts, texts and code changes, as they are: for the app
INTO/fetch.txt files in the game's own formats and all pictures, some of which show the game's characters and logo
               (sha256, bytes, path in OCTR): NOT for the app. It takes them from OCTR's
               own repository, by their hashes, when a player turns online on (OnlineParts.java). COMMIT: the release's
               commit there (40 digits), whose files the checkout's must equal.
Written every time from the checkout; --all puts the second kind into octr too (for tests)."""
import ast
import hashlib
import shutil
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
FOLDERS = ('scripts/assets', 'scripts/tacho_card', 'scripts/tacho_pack', 'lang', 'patches')
CODE = {'.py', '.json', '.xml', '.txt'}


def modules(octr):
    """The scripts that prepare_online.py imports, and those that these import."""
    found, todo = {}, [HERE / 'prepare_online.py']
    while todo:
        for node in ast.walk(ast.parse(todo.pop().read_text(encoding='utf-8'))):
            names = [a.name for a in node.names] if isinstance(node, ast.Import) else [node.module] if isinstance(node, ast.ImportFrom) and node.module else []
            for name in names:
                for folder in ('scripts', 'tools'):
                    f = octr / folder / (name.split('.')[0] + '.py')
                    if f.is_file() and f not in found:
                        found[f] = True
                        todo.append(f)
    return sorted(found)


def main():
    octr, into, everything = Path(sys.argv[1]).resolve(), Path(sys.argv[2]), '--all' in sys.argv
    commit = sys.argv[3] if len(sys.argv) > 3 else ''
    if len(commit) != 40 or set(commit) - set('0123456789abcdef'):
        raise SystemExit('COMMIT: 40 digits')
    files = modules(octr) + [f for d in FOLDERS for f in sorted((octr / d).rglob('*')) if f.is_file()] + [octr / 'LICENSE']
    target = into / 'octr'
    if target.exists():
        raise SystemExit(f'{target} is there already')
    fetch, size = [f'# https://raw.githubusercontent.com/Ryu7w7/OCTR-NitroFueled-PC/{commit}/\n'], 0
    for f in files:
        name = f.relative_to(octr).as_posix()
        if f.suffix not in CODE and f.name != 'LICENSE':
            data = f.read_bytes()
            fetch.append(f'{hashlib.sha256(data).hexdigest()} {len(data)} {name}\n')
            if not everything:
                continue
        (target / name).parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(f, target / name)
        size += f.stat().st_size
    (into / 'fetch.txt').write_text(''.join(fetch), encoding='utf-8', newline='\n')
    print(f'{size} bytes in octr; {len(fetch) - 1} files to fetch, {sum(int(l.split()[1]) for l in fetch[1:])} bytes')


if __name__ == '__main__':
    main()

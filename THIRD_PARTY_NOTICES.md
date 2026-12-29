# Third-party components and licences

The CTR Nitro-Fueled Android port APK contains the libraries below. **It contains no game files.** You must dump your
own copy of the game (PS4, CUSA13795 v1.21) yourself. The licence texts are in [`port/app/licenses/`](port/app/licenses)
and also inside the APK, under `assets/licenses/`. You can open them in the app at **Settings → Licences and source**.

| File in the APK | What it is | Built from | Licence |
|---|---|---|---|
| `liboctr.so` | The OCTR loader that runs the game's code | [OCTR](https://github.com/Ryu7w7/OCTR-NitroFueled-PC) 0.9.14 (`ba02756`) + this repo's [`port/patches`](port/patches) 0001–0029 (and `proposed/` for the graphics library) | GPL-2.0-or-later |
| `libbbgpu.so` | The PS4 graphics renderer (shadPS4 code in OCTR) on Vulkan | the same OCTR tree + BBA 1.2.0 graphics parts | GPL-2.0-or-later, with the MIT/BSD/zlib parts listed below |
| `libbbcpu.so` | x86-64 → ARM64 JIT for the game's code | [FEX](https://github.com/FEX-Emu/FEX) `FEX-2609.1` (`9fbdc00`), unmodified, with BBA 1.2.0's `cpu/` build glue | FEX: MIT; BBA glue: GPL-2.0-or-later |
| `libbbpresent.so`, `BbPresent` (Java) | Shows the frames on the Android surface | BBA 1.2.0 `tools/android` + this repo's [`port/app/present/bbpresent-pacing.patch`](port/app/present) | GPL-2.0-or-later |
| `libvulkan_freedreno.so` | Mesa Turnip, Vulkan driver for Adreno | [Mesa](https://gitlab.freedesktop.org/mesa/mesa) tag `mesa-26.3.2`, built by [`tests/gpu/build-turnip.sh`](tests/gpu/build-turnip.sh) | MIT |
| `librarread.so` | The program that reads RAR files of mods: this repo's [`port/app/rar/rarread.c`](port/app/rar/rarread.c) with the RAR readers of libarchive | [libarchive](https://github.com/libarchive/libarchive) 3.8.12, with [`port/app/rar/libarchive.patch`](port/app/rar/libarchive.patch) | GPL-2.0-or-later, with libarchive's BSD-2-Clause parts (BLAKE2: CC0) |
| `libc++_shared.so` | C++ runtime | Android NDK 29.0.14206865 | Apache-2.0 WITH LLVM-exception |
| `classes.dex` (`dev.ctrnf.testapp`) | The Android app (launcher, controls, settings; `BootMaker` and `GamePatches` follow OCTR's `scripts/`) | this repo's [`port/app`](port/app) | GPL-2.0-or-later |
| `assets/boot/import-symbols.txt` | Names of the PS4 system functions the game imports (names only) | [shadPS4](https://github.com/shadps4-emu/shadPS4) `src/core/aerolib/aerolib.inl`, picked by OCTR's `tools/gen_import_names.py` | GPL-2.0-or-later |
| `assets/boot/unlock-*.xml` | The *Unlock Everything* patch: addresses and replacement bytes, by Camiloop | OCTR `patches/`, unchanged | as in OCTR (GPL-2.0-or-later) |
| `assets/gfx.bin` | A small test program of our own (not the game) | `tests/core` of the OCTR tree, added by [`port/patches`](port/patches) 0003/0015/0018 | GPL-2.0-or-later |

Libraries compiled into the files above, with their licence files in `port/app/licenses/third-party/`:

- **FEX:** fmt (MIT), vixl (BSD-3-Clause), xxhash (BSD-2-Clause), jemalloc (BSD-2-Clause), rpmalloc (MIT / public domain),
  tiny-json (MIT), range-v3 (BSL-1.0), unordered_dense (MIT), cephes (BSD), SoftFloat 3e (BSD-3-Clause),
  zydis (MIT), Vulkan-Headers (Apache-2.0 / MIT).
- **OCTR loader:** LibAtrac9 (MIT), the ATRAC9 audio decoder.
- **OCTR / BBA graphics:** sirit (BSD-3-Clause), half (MIT), imgui (MIT), magic_enum (MIT), miniz (MIT),
  zydis (MIT), FidelityFX FSR (MIT), Snapdragon GSR2 (BSD-3-Clause), DejaVu fonts, cpp-httplib (MIT), gcn2hlsl,
  ctrnf-replay-mode.

## Online parts (test builds only so far)

Builds made with OCTR's online play also hold these. Other builds do not have them; no published release has them so far.

| File in the APK | What it is | Built from | Licence |
|---|---|---|---|
| `assets/online_layer.so` | OCTR's online layer, its own files unchanged, as a module for the game's processor | the same OCTR tree as `liboctr.so` | GPL-2.0-or-later |
| `assets/online/scripts.zip` | OCTR's own scripts that make the online files on the phone, and two of ours ([`port/online`](port/online)) | OCTR `ba02756` + this repository | GPL-2.0-or-later |
| `libpystart.so` | Starts Python: [`port/online/python_main.c`](port/online/python_main.c) | this repository | GPL-2.0-or-later |
| `libpython3.14.so`, `libpy_*.so`, `assets/online/python314.zip` | Python, which runs those scripts | [CPython](https://github.com/python/cpython) 3.14.3, python.org's own Android package | PSF-2.0 |

What was changed in Python: nothing in its code. [`prepare-python.sh`](port/online/prepare-python.sh) keeps only the modules in
[`python-parts.txt`](port/online/python-parts.txt), strips the libraries' symbols and renames them so that Android installs them.

Compiled into those Python files, with their texts in [`port/online/licenses/`](port/online/licenses): Expat 2.7.3 (MIT), libffi 3.4.4 (MIT),
bzip2 1.0.8 (bzip2 licence), liblzma of XZ Utils 5.4.6 (public domain), Zstandard 1.5.7 (BSD-3-Clause), HACL* (MIT), mimalloc (MIT) and
the smaller parts named in Python's own list. OpenSSL, SQLite and libmpdec are left out; zlib is Android's own.

OCTR's pictures and its files in the game's own formats are not in the APK: the app fetches them from OCTR's public repository when the player asks for it.

## Source code (GPL-2.0)

The complete corresponding source of each APK is attached to the same GitHub Release as
`CTR-NF-Android-<version>-source.tar.xz`. It holds the exact trees the APK's libraries were compiled from, plus this
repository's patches, app source and build scripts. To build it yourself, see [SOURCE.md](SOURCE.md).

## Wi-Fi rooms (from 1.4.0-beta.2)

The room server, the joining code and the QR code (`Lan*.java`, `Wifi*.java`, `Qr.java` in `port/app`) are this project's own code, GPL-2.0-or-later.
What the game expects was learned from OCTR's GPL client code, our own logs and reading the game on our own copy. The author had earlier studied a public PS4 server
whose licence forbids competing products; none of its code is used or included. No third-party library was added. The same holds for internet rooms (from 1.4.0-beta.3: `RelayLink.java`, `DirectPath.java`, `relay/`), which use Cloudflare's
service for the relay and its public STUN servers.

## Backgrounds of the start screen

`menu_default_bg.jpg` and `page_default_bg.jpg` were made with an AI image tool for this project. They are not official art of the game.

## Lalezar (font of the titles and the main menu in Arabic)

Copyright 2015 The Lalezar Project Authors (https://github.com/BornaIz/Lalezar). SIL Open Font License 1.1, unchanged file from
https://github.com/google/fonts/tree/main/ofl/lalezar. Full text: `licenses/third-party/Lalezar-OFL.txt`.

## Bangers (font of the titles and the main menu in Latin letters)

Copyright 2010 The Bangers Project Authors (https://github.com/googlefonts/bangers). SIL Open Font License 1.1,
unchanged file from https://github.com/google/fonts/tree/main/ofl/bangers. Full text: `licenses/third-party/Bangers-OFL.txt`.

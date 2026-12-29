# Source code and building (GPL-2.0)

Each APK release on GitHub has `CTR-NF-Android-<version>-source.tar.xz` beside it. That archive is the complete
corresponding source: the exact trees the APK's native libraries were compiled from, with source files only (no build
outputs, no game files, no keys).

| Folder in the archive | Becomes | Origin |
|---|---|---|
| `octr-android/` | `liboctr.so`, `libbbgpu.so`, `assets/gfx.bin` | OCTR 0.9.14 (`ba02756`) with `ctr-nf-android-port/port/patches/0001…0026` applied, plus the four graphics patches in `port/patches/proposed/` (`port/prepare-core.sh` applies them all) |
| `bba/` (+ `gpu/third_party/fsr-vulkan`, `imgui`) | `libbbcpu.so` glue (`cpu/`), `libbbpresent.so` and `BbPresent.java` (`tools/android`), graphics parts | BBA `android-1.2.0` (`0ca25cb`) |
| `FEX-2609.1/` | the JIT in `libbbcpu.so` | FEX `9fbdc00`, unmodified, with the submodules the build uses |
| `LibAtrac9/` | the ATRAC9 audio decoder in `liboctr.so` (`ATRAC9_DIR`) | LibAtrac9 (MIT), as OCTR uses it |
| `ctr-nf-android-port/` | the app (`port/app`), frame pacing patch, build and test scripts, these documents | this repository at the release commit |

Left out because nothing in the APK is built from them: OCTR's art, packaging and picture folders' images, its interface files and archives that come from the game's own files, its shader recipe, and screenshots in the documentation.

Not in the archive (permissive licences, public and unmodified):
- Mesa `mesa-26.3.2` (MIT): `ctr-nf-android-port/tests/gpu/build-turnip.sh` downloads and builds it.
- Python 3.14.3 (PSF-2.0, only in builds with the online parts): python.org's Android package, cut down by `ctr-nf-android-port/port/online/prepare-python.sh`.
- Android NDK `29.0.14206865` (`libc++_shared.so`) and SDK build-tools from Google.

## Building

On Linux x86-64 (we use Ubuntu 24.04 under WSL2) with Android NDK 29.0.14206865, an SDK platform and build-tools,
clang, cmake, ninja, python3, perl and zip:

1. **CPU library:** in `bba/`, put `FEX-2609.1/` at `third_party/FEX`, then build target `bbcpu` with FEX's CMake for
   Android ARM64, as `bba/build.sh` does (`-DCMAKE_PROJECT_FEX_INCLUDE=cpu/fex_project.cmake`).
2. **Loader and graphics:** follow `ctr-nf-android-port/port/README.md`, which covers `port/prepare-core.sh`,
   `tests/gpu/fetch-deps.sh`, `port/prepare-gpu.sh` and `port/prepare-picture.sh`. These steps patch OCTR into
   `octr-android/`; that tree is already patched in the archive.
3. **Turnip (optional):** run `tests/gpu/build-turnip.sh`.
   `port/app/build.sh` also builds the RAR reader (`port/app/rar`) from libarchive 3.8.12, which it downloads unless `LIBARCHIVE_TAR` names the file.
4. **APK:** run `port/app/build.sh LOADER_DIR GUEST_DIR LIBRARY_DIR`. Without `CTRNF_RELEASE_DIR` it signs with a debug
   key. Official releases are signed with the project's release key, which is not published (see
   [docs/en/SIGNING.md](docs/en/SIGNING.md)). An APK you build will therefore not update an official install: uninstall
   that first, and back up `Android/data/dev.ctrnf.testapp/files` before you do.

The game itself is not here, and nothing in this project can download it. You need your own PS4 dump of
CTR Nitro-Fueled (USA, CUSA13795, v1.21).

# Native Libraries

Tool: `llvm-readelf` from NDK 30.0.16248370 (`-h -d -n --dyn-syms`). Full dumps are in `metadata/elf/`.

**ABI coverage (FACT):** every native binary in both versions is ELF64 `AArch64`, type DYN (PIE / shared object). No armeabi-v7a, x86 or x86_64 binaries exist anywhere in either APK.

Build toolchain (FACT, `.note.android.ident` + `.comment`): Android API level 30 target, NDK r29 build 14206865, clang 21.0.0 (r563880c), LLD.

## Inventory (v0.5.14)
| Binary | Size | Exports / Imports | DT_NEEDED | Role (evidence) |
|---|---|---|---|---|
| `lib/arm64-v8a/libbbpresent.so` (in APK lib dir) | 56,864 | 4 / 38 | libandroid, liblog, libnativewindow, libdl, libc | **FACT:** JNI `BbPresent.native*`, `ANativeWindow`. **Inference:** receives frames over `bbpresent.sock` and blits them to the app's Surface |
| `bionic/bin/bb-probe` | 1,776,056 | 313 / 266 | libm, libz, **libbbgpu, libbbcpu, libSDL3**, libdl, libc | **FACT:** ARM64 build of OCTR's loader + HLE runtime (strings "bbport", "SacredFire", OCTR's `BB_*` env vars, symbols `runtime_pad_menu_*`). Main executable of the game process |
| `bionic/lib/libbbcpu.so` | 3,088,936 | 349 / 189 | libdl, libm, libc++_shared, libc | **FACT:** contains **FEXCore** (mangled `FEXCore::…` symbols, `AddThunkTrampoline`, `HostThunks`) plus a custom C API `guest_cpu_*` (`init`, `call`, `set_gs`, `handle_fault`, `host_function`, `hook`, `thread_stack`, `tsc`…) and `bbcpu_host_call`. Also SoftFloat/extF80 (x87), rpmalloc, xxHash. = **the x86-64→ARM64 translator, executing guest code only** |
| `bionic/lib/libbbgpu.so` | 27,720,872 | 7,215 / 516 | libnativewindow, libm, libc++_shared, libdl, libc | **FACT:** ARM64 build of OCTR `gpu/` (strings "shadps4" ×101, "bbport", "SacredFire"; exports `bbgpu_init`, `bbgpu_patch_image`, `bbgpu_handle_fault`, `BbGnmEnter/Leave`, `bbgpu_adpf_*` (Android performance hints), `bbgpu_pad_status`, `bbgpu_text_input_*`, Zydis decoder). Vulkan through `bb_vk_get_instance_proc_addr` (loads `BB_VULKAN_DRIVER` directly) |
| `bionic/lib/libSDL3.so` | 9,275,736 | 1,233 / 297 | OpenSLES, GLESv1/2, android, log, c++_shared | Standard SDL3 Android build (AAudio/OpenSLES, ANativeWindow strings). **Inference:** used by bb-probe for timing/threads/pads; audio and video go through the app's IPC instead (`BB_ANDROID_INPUT=1`, `BB_AUDIO_FIFO`) |
| `bionic/lib/libc++_shared.so` | 9,290,184 | — | — | NDK C++ runtime |
| `bionic/bin/kgsl-chip-id` | 6,688 | 0 / 9 | libdl, libc | Tool that reads the Adreno chip ID |
| `python/bin/python3` + `libpython3.14.so` | — | — | — | CPython 3.14 for Android (python.org build, per `prepare-ctr.sh`). Runs OCTR's prep scripts on the phone |
| `drivers/turnip/libvulkan_freedreno.so` | 13,896,584 | 1 / 2154 | libhardware… | Mesa Turnip "Gen8 V37" (Adreno 8xx) |
| `drivers/turnip-a7xx/libvulkan_freedreno.so` | 13,744,072 | 4 / 2117 | no libhardware (patched) | Mesa 26.3-devel Turnip for Adreno 6xx/7xx |
| `drivers/turnip-a6xx/vulkan.ad07xx.so` | 13,624,248 | 1 / 1419 | libhardware, libcutils | Mesa Turnip 25.3.0-R11 |
| `drivers/panvk/libvulkan_panfrost.so` | 21,506,944 | 4 / 242 | — | Mesa PanVK for Mali (CSF) |

## Technology indicators (string search; presence ≠ proof of use)
| Indicator | Found in | Assessment |
|---|---|---|
| FEXCore / FEX | libbbcpu (many), libbbgpu (1) | **Confirmed in use:** API symbols wired to bb-probe imports |
| Box64 | none | Not used |
| shadPS4 | libbbgpu | **Confirmed:** OCTR's vendored video core |
| Vulkan | bb-probe, libbbgpu, drivers | **Confirmed** renderer API |
| SDL3 | libSDL3, bb-probe imports | Linked; exact use partly inferred |
| OpenGL ES | only as libSDL3 NEEDED | Not the game renderer (inference) |
| Wine / QEMU | none | Not used |
| Custom translation layer | `guest_cpu_*` API in libbbcpu | **Confirmed:** custom wrapper around FEXCore |

## Relationships (FACT from DT_NEEDED + imports)
```
GameActivity (Java) ──ProcessBuilder──> /system/bin/sh run-ctr.sh ──exec──> bb-probe
bb-probe ──NEEDED──> libbbcpu.so  (guest_cpu_*: runs eboot x86-64 code via FEXCore)
         ──NEEDED──> libbbgpu.so  (bbgpu_*: PM4→Vulkan, shader recompiler) ──dlopen──> drivers/*/libvulkan_*.so
         ──NEEDED──> libSDL3.so
libbbpresent.so (in app process, JNI) <──unix socket── libbbgpu (BB_PRESENT_SOCKET)
```

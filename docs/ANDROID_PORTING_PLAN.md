# Android Porting Plan

Each phase ends with a report (PASS / FAIL / BLOCKED / NOT TESTED) and a git restore point.

| Phase | Gate to enter | Main work | Exit criterion (measured) |
|---|---|---|---|
| **B0 Spike** | Device + game dump + tools | Linux x86-64 SacredFire under Box64 in a glibc container on Adreno; VA-range probe (`mmap` at guest ranges); `vulkaninfo` | Guest reaches title screen **or** a root-caused failure; VA report; baseline FPS |
| B Architecture | B0 done | Translator choice (Box64 core vs FEX) by measurement; thunk design; storage/SAF layout; lifecycle | `ANDROID_ARCHITECTURE.md` approved |
| C Foundation | B | Gradle/AGP, NDK, CMake, arm64-v8a, SDL3 activity, JNI, logging, Kotlin UI shell | Debug APK installs and starts on device (PASS on device) |
| D Runtime | C | `src/` builds for ARM64; translator embedded; thunks generated from `import_names.inc`; TLS, threads, sync, timers, files, faults | Per-component tests on device |
| E Graphics | D | `gpu/` ARM64: intrinsics fallback, replace xbyak pass, exclude D3D11/DLSS; Android surface; pipeline cache | Renderer self-tests + first guest frames |
| F Boot | E | Prepare image on device (or import from PC), boot sequence 1–8 | Main menu reached |
| G Gameplay | F | Menus, race, items, AI, audio, saves | Gameplay checklist |
| H Optimization | G | Profiler-driven: dynarec tuning, GPU thread, shader cache, thermals | 30 FPS stable → 60 FPS target on 8 Gen 3 |
| I Final | H | Touch editor, gamepads, settings, save manager, release APK (local only, no publishing) | Release checklist |

Offline-first: online play (RyuNET) is out of scope until the core game works and the server operator's terms are reviewed.

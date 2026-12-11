# Architecture (draft, pending Phase-B spike)

Status: **proposed, NOT TESTED on device.** The final version will be `ANDROID_ARCHITECTURE.md` (Phase B).

```
┌──────────────────────────── APK (arm64-v8a) ─────────────────────────────┐
│ Kotlin UI layer (independent of engine)                                  │
│  setup wizard · file picker (SAF) · version/SHA-256 check · settings     │
│  touch overlay editor · save manager · log viewer                        │
├───────────────────────────── JNI boundary ───────────────────────────────┤
│ libctrnf_host.so (native ARM64, NDK + CMake)                             │
│  SDL3 (window/input/audio) · profiler · crash handler                    │
│  ├─ HLE runtime  = OCTR src/runtime_*.c built for ARM64                  │
│  ├─ GPU library  = OCTR gpu/ (shadPS4 core) built for ARM64, Vulkan 1.3   │
│  └─ Guest executor: x86-64→ARM64 dynarec (Box64 core candidate, MIT)     │
│        executes ONLY the prepared game image at 0x800000000              │
│        import trampolines ⇄ native runtime (SysV x86 ⇄ AAPCS64 thunks)   │
│        per-thread FS/GS base emulation, guest fault delivery             │
└──────────────────────────────────────────────────────────────────────────┘
User data (app-specific storage, never in APK): game dump, prepared image,
saves, shader/pipeline cache, settings, control layouts, logs.
```

Key decisions and their reasons: [ANDROID_FEASIBILITY_REPORT.md §3](ANDROID_FEASIBILITY_REPORT.md).

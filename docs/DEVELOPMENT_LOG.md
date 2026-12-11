# Development Log

## 2026-12-11 — Phase A
- Workspace empty; no prior project. Tooling: JDK 25 only (no git/SDK/NDK/CMake).
- Downloaded source ZIPs of OCTR (main, pushed 2026-12-06) and ctr-native-android (master) into `sources/` (git-ignored, reference only).
- Finding: OCTR runs the PS4 x86-64 eboot natively plus an HLE runtime and a shadPS4-derived Vulkan renderer, so Android ARM64 requires x86-64→ARM64 translation of guest code.
- Decision (pending proof): hybrid native runtime + GPU lib, with an embedded translator for guest code only. Box64-in-container spike first as go/no-go.
- Decision: offline-first; online (RyuNET) deferred.
- Toolchain: installed Git, CMake, Ninja (winget) and Android cmdline-tools 24.0 (checksum verified). SDK/NDK packages not installed until the user accepts the Android SDK license.
- Project repo initialised (`main`, tag `phase-a-complete`); OCTR cloned recursively to `sources/OCTR` @ 309417bd (ignored by git).
- Blockers recorded in KNOWN_ISSUES.md.
- User accepted the Android SDK license; installed platform-tools 37.0.3, build-tools 37.0.0, platforms android-36, NDK 30.0.16248370 (`--no-metrics`).
- Reference APK analysis (v0.4.0, v0.5.14; static, read-only): the app is OCTR built for ARM64 with FEXCore embedded as `libbbcpu.so` (`guest_cpu_*` API), shadPS4-derived `libbbgpu.so`, bundled Mesa Turnip/PanVK, and CPython running OCTR prep scripts on device; the game runs in a separate process started via `/system/bin/sh` (targetSdk 28). This confirms the Phase-A hybrid architecture. Decision D (B + A). Reports: `analysis/reference_apks/`.
- Found the open source of the Android layer: ducvd89/Bloodborne-Android (GPL-2.0+, bbport fork). `src/guest_cpu.h` is the same API as the reference `libbbcpu.so`. The FEXCore backend `cpu/guest_cpu_fex.cpp` is at tag android-1.2.0 (FEX pinned 9fbdc00b); FEX was replaced by AOT recompilation in 2.0.0. Plan: FEX (JIT) path first for CTR boot, AOT evaluated in Phase H. Shallow clone at `sources/Bloodborne-Android` (ignored). Phase B not started (architecture not yet proven on device).

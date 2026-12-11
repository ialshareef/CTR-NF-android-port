# Development Log

## 2026-12-11 — Phase A
- Workspace empty; no prior project. Tooling: JDK 25 only (no git/SDK/NDK/CMake).
- Downloaded source ZIPs of OCTR (main, pushed 2026-12-06) and ctr-native-android (master) into `sources/` (git-ignored, reference only).
- Finding: OCTR runs the PS4 x86-64 eboot natively plus an HLE runtime and a shadPS4-derived Vulkan renderer, so Android ARM64 requires x86-64→ARM64 translation of guest code.
- Decision (pending proof): hybrid native runtime + GPU lib, with an embedded translator for guest code only. Box64-in-container spike first as go/no-go.
- Decision: offline-first; online (RyuNET) deferred.
- Toolchain: installed Git, CMake, Ninja (winget) and Android cmdline-tools 24.0 (checksum verified). SDK/NDK packages not installed until the user accepts the Android SDK license.
- Project repo initialised (`main`, tag `phase-a-complete`); OCTR cloned recursively to `sources/OCTR` @ 309417bd (ignored by git).
- Blockers recorded in KNOWN_ISSUES.md. Phase B not started (architecture not yet proven on device).

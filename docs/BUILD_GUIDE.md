# Build Guide

## Current environment status (2026-12-11, this PC)
| Tool | Status |
|---|---|
| JDK | Present (Temurin 25) — AGP needs JDK 17/21; to be confirmed in Phase C |
| Git | **Missing** |
| Android SDK / platform-tools (adb) | **Missing** |
| Android NDK (r27+) | **Missing** |
| CMake / Ninja | **Missing** |
| Python 3 | Only the Windows Store stub detected (not verified) |

## Planned toolchain (Phase C)
Android Studio or cmdline-tools, NDK r27+, CMake 3.22+, Gradle/AGP current, `arm64-v8a` only, minSdk 29 (to be justified in Phase B: memfd, Vulkan 1.1+ baseline).

Build steps will be written once the project exists. No APK has been built yet.

# Build Guide

## Current environment status (2026-12-11, this PC)
| Tool | Status |
|---|---|
| JDK | Present (Temurin 25) — AGP needs JDK 17/21; to be confirmed in Phase C |
| Git | Installed 2.56.1 (winget `Git.Git`), `core.longpaths=true` in repo |
| CMake / Ninja | Installed (winget `Kitware.CMake`, `Ninja-build.Ninja`); open a new shell for PATH |
| Android cmdline-tools | Installed 24.0 (`commandlinetools-win-17093898`, SHA-1 verified) at `%LOCALAPPDATA%\Android\Sdk\cmdline-tools\latest`. `sdkmanager` now delegates to the new `android` CLI; use `--no-metrics` |
| Android SDK platform / build-tools / platform-tools (adb) | **Not installed**: waiting on Android SDK license acceptance by the user |
| Android NDK | **Not installed** (same reason). Planned: `ndk/30.0.16248370` (latest stable listed) |

Reference source: `sources/OCTR` = OCTR @ `309417bd` (2026-12-06), cloned `--recursive --depth 1`, git-ignored.
| Python 3 | Only the Windows Store stub detected (not verified) |

## Planned toolchain (Phase C)
Android Studio or cmdline-tools, NDK r27+, CMake 3.22+, Gradle/AGP current, `arm64-v8a` only, minSdk 29 (to be justified in Phase B: memfd, Vulkan 1.1+ baseline).

Build steps will be written once the project exists. No APK has been built yet.

# CTR Nitro-Fueled Android — Project Overview

**Goal:** an installable Android ARM64 app that runs the user's own legally dumped copy of Crash Team Racing Nitro-Fueled (PS4, v1.21). It is built on the OCTR/SacredFire runtime and renderer and keeps the original game's behaviour, assets and modes.

**Not included, ever:** game files, decryption keys, DRM circumvention, protected assets.

## Sources
| Source | Role | License |
|---|---|---|
| [Ryu7w7/OCTR-NitroFueled-PC](https://github.com/Ryu7w7/OCTR-NitroFueled-PC) | Primary: loader, HLE runtime, Vulkan renderer (shadPS4-derived) | GPL-2.0+ |
| [Simon358/ctr-native-android](https://github.com/Simon358/ctr-native-android) | Reference only: SDL3 Android shell, Gradle/CMake, touch/gamepad (PS1 decomp, 32-bit, GLES) | GPL-3.0 |
| Portuguese Android build (video `G2_XWSYTVeY`) | Practical reference; technology unknown | Unknown |

## Phases
A Feasibility ✅ · B Architecture · C Android foundation · D Runtime port · E Graphics · F Game boot · G Gameplay · H Optimization · I Final app

Current state: see [ANDROID_FEASIBILITY_REPORT.md](ANDROID_FEASIBILITY_REPORT.md) and [DEVELOPMENT_LOG.md](DEVELOPMENT_LOG.md).

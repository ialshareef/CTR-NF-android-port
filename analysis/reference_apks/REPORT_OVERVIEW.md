# Reference APK Analysis — Overview

Date 2026-12-11 · Static analysis only. The APKs were not modified, not installed and not run. No network access was used for the analysis. No protection was bypassed.

## ملخص (Arabic summary)
- **التقنية مكتشفة بالأدلة:** التطبيق البرتغالي هو بورت OCTR نفسه مبني لمعمارية ARM64 عبر Android NDK. يشغّل ملف اللعبة الأصلي (`eboot.bin`) من النسخة التي يقدمها المستخدم، عبر **FEXCore** لترجمة تعليمات x86-64 إلى ARM64، مدمجاً في `libbbcpu.so`.
- محرك الرسوميات `libbbgpu.so` (المأخوذ من shadPS4) يعمل أصلياً على ARM64، ويستخدم تعريفات Vulkan مفتوحة المصدر: Mesa Turnip لمعالجات Adreno وPanVK لمعالجات Mali. CPython يجهّز ملفات اللعبة على الهاتف نفسه.
- **هذه هي المعمارية الهجينة نفسها التي أوصينا بها في المرحلة A**، وهي تعمل فعلياً على هواتف حقيقية حسب تعليقات المطور.
- القرار: **D (هجين) = B + A**. ننقل مكونات OCTR من مصدرها، ونعيد بناء نفس المعمارية بشكل مستقل من المصادر المفتوحة الأصلية (FEXCore وMesa وSDL3)، دون استخدام ثنائيات المطور.

## Files
| File | Bytes | SHA-256 |
|---|---|---|
| CTR-NitroFueled-Android-v0.4.0.apk | 152,669,363 | `b9aa3bc9a34b52e9c94b924d38da7a658d9def16aad7e2837e6a0510c00c1ea1` |
| CTR-NitroFueled-Android-v0.5.14.apk | 202,805,046 | `78f7a6cea9a37c20ab6c4f86d77145831887c79a68558f04e0b4d1d677a48568` |

## Tools used
aapt2 and apksigner (build-tools 37.0.0), `llvm-readelf` (NDK 30.0.16248370), `keytool` (JDK 25), `tar`, `grep -a`, `diff`. JADX and Apktool were **not** used: they are not installed, and the brief forbids installing unvetted tools. Java logic was read only from the dex string table, not decompiled.

## Key facts
1. App `com.brunosousaf.port.ctr`, arm64-v8a only, minSdk 28, **targetSdk 28**, debuggable, self-signed (`CN=CTR Android dev`). `AUTOR.txt` declares the base: "OCTR-NitroFueled-PC (SacredFire/bbport), FEXCore, Mesa Turnip, CPython".
2. The whole engine sits in `assets/runtime.tar`:
   - `bb-probe` = OCTR loader and runtime;
   - `libbbcpu.so` = FEXCore + `guest_cpu_*` API;
   - `libbbgpu.so` = OCTR gpu/shadPS4;
   - SDL3, Mesa drivers, CPython 3.14, OCTR prep scripts and patches.
3. The game runs in a **separate process**, started with `/system/bin/sh run-ctr.sh`. Frames, input and audio cross back over a unix socket, a state file and a FIFO.
4. The game image is prepared **on the phone** from the user's dump, with OCTR's own scripts.

## Reports
- [V0_4_0_ANALYSIS.md](V0_4_0_ANALYSIS.md) · [V0_5_14_ANALYSIS.md](V0_5_14_ANALYSIS.md)
- [VERSION_COMPARISON.md](VERSION_COMPARISON.md)
- [NATIVE_LIBRARIES.md](NATIVE_LIBRARIES.md)
- [RUNTIME_ARCHITECTURE.md](RUNTIME_ARCHITECTURE.md)
- [CTR_PC_COMPARISON.md](CTR_PC_COMPARISON.md)
- [ANDROID_PORTING_RECOMMENDATIONS.md](ANDROID_PORTING_RECOMMENDATIONS.md)

## Unresolved
- Exact data formats of `pad.state`, `audio.fifo` and `bbpresent.sock`.
- What `Integrity` hashes.
- How the guest VA range fits 39-bit kernels.
- The source of the `guest_cpu_*` layer.
- Real on-device performance on our own devices.

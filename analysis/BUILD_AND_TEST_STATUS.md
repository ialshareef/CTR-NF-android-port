# حالة البناء والاختبار — BUILD_AND_TEST_STATUS

**آخر تحديث:** 2026-12-11

**القاعدة:**
- لا يُكتب PASS إلا لما نُفّذ فعلاً على هذا الجهاز.
- نجاح الترجمة لا يعني نجاح التشغيل.

## 1. البيئة (مُتحقَّق منها)

| الأداة | الإصدار | الحالة |
|---|---|---|
| Windows 11 Pro | 10.0.26300 | — |
| Git | 2.56.1 | PASS |
| CMake | 4.4 | PASS |
| Ninja | (winget) | PASS |
| Android NDK | 30.0.16248370 (Clang 21.0.0) | PASS |
| Android SDK | platforms 36، build-tools 37.0.0، platform-tools 37.0.3 | PASS |
| Python 3.9 أو أحدث | غير مثبت (اسم مستعار لمتجر Microsoft فقط) | **BLOCKED**، مطلوب لـFEX |
| WSL2 | غير مثبت (`wsl --status` → خروج برمز 50) | **BLOCKED**، مطلوب لسكربتات BBA |
| جهاز Android | غير متصل | **BLOCKED** |
| نسخة اللعبة (CUSA13795/CUSA14876 v1.21) | غير متوفرة | **BLOCKED** |

## 2. الاختبارات المنفذة

| # | الاختبار | الأمر (ملخص) | النتيجة | الدليل |
|---|---|---|---|---|
| T1 | الوسم `android-1.2.0` → commit | `git rev-parse` / `ls-tree` | **PASS**: `0ca25cb6` يحتوي ملفات الجسر | FEX report §1 |
| T2 | FEX submodule = إصدار رسمي | GitHub compare | **PASS**: مطابق لـFEX-2609.1 | §1 |
| T3 | `bbcpu_host_call` في الـAPK مطابق للمصدر | `llvm-objdump` | **PASS** (34 تعليمة، النسختان) | §7 |
| T4 | صادرات `libbbcpu.so` | `llvm-nm -D` | **PASS**: 17 دالة `guest_cpu_*` | U1 |
| T5 | واردات `bb-probe` و`libbbgpu.so` في الـAPK | `llvm-nm -D -u` | **PASS**: 15 و4 دوال | U1 |
| T6 | JNI في الـAPK | `llvm-nm -D` على `libbbpresent.so` | **PASS**: 4 دوال `Java_com_brunosousaf_port_ctr_BbPresent_*`، وهي مكتبة JNI الوحيدة | — |
| T7 | تهيئة FEX-2609.1 لـAndroid ARM64 بـNDK r30 على ويندوز | `cmake -G Ninja … android.toolchain.cmake` | **BLOCKED**: نجح اكتشاف المترجم، وفشل عند `find_package(Python 3.9)` | U2 |
| T8 | تجميع `host_call_arm64.S` | `clang --target=aarch64-linux-android30 -c` | **PASS** | U3 |
| T9 | فحص نحوي لـOCTR `src/*.c` على ARM64 | `clang -fsyntax-only` | **PARTIAL**: نجح 64 من 71، والأسباب الجذرية للفشل موثقة | U3؛ السجلات في `build/octr-arm64-syntax/` (مستثناة من git) |
| T10 | العينة الضابطة: BBA 1.2.0 `src/*.c` على ARM64 | نفس الأمر | **PASS** (21 من 22، والفاشل بسبب وحدة فرعية غير مستنسخة) | U3؛ `build/bba-arm64-syntax/` |

## 3. ما لم يُنفّذ (NOT TESTED)
- بناء `libbbcpu.so`، وأي جزء من FEX.
- بناء `libbbgpu.so` أو `bb-probe` لـAndroid.
- أي تشغيل على جهاز Android.
- أي تشغيل للعبة، على أي منصة.
- أي قياس أداء أو حرارة أو ذاكرة.

## 4. ما يفك الحظر

| المتطلب | يفك | ملاحظة |
|---|---|---|
| تثبيت Python 3.9 أو أحدث (winget أو python.org) | T7 على ويندوز، مع بقاء احتمال أخطاء خاصة بمضيف ويندوز | يحتاج إذنك |
| أو WSL2 + Ubuntu | بناء FEX وسكربتات BBA كما صُممت (المسار الموصى به) | يحتاج إذنك (ENV-3) |
| جهاز Android ARM64 مع USB debugging | P2 وما بعدها | — |
| نسخة لعبتك القانونية | P6 وP7 | لن أتجاوز أي تشفير أو DRM |

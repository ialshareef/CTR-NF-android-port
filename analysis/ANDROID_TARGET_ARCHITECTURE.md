# المعمارية المقترحة لـAndroid — ANDROID_TARGET_ARCHITECTURE

**التاريخ:** 2026-12-12
**الحالة:** مقترحة. لا شيء منها مبني أو مختبر.
**الأساس:**
- `ANDROID_NATIVE_EXECUTION_ANALYSIS.md`.
- `X86_TO_ARM64_TRANSLATION_OPTIONS.md`.
- `GPU_ANDROID_COMPATIBILITY.md`.
- مصادر BBA 1.2.0 (`tools/android/`، `gpu/shim/`، `cpu/`).

**المبدأ:** يُترجَم **كود اللعبة فقط**. كل ما نملك مصدره (الـruntime وGPU والواجهة) يُبنى أصلياً لـARM64.

---

## 1. الصورة العامة

```
┌───────────────────── عملية التطبيق (Java/Kotlin + JNI) ─────────────────────┐
│ MainActivity: اختيار مجلد اللعبة (SAF)، التحقق، التحضير، الإعدادات، السجلات │
│ GameActivity: SurfaceView + طبقة لمس + gamepad + AudioTrack                  │
│   libctrpresent.so (JNI): يستقبل AHardwareBuffer → ANativeWindow              │
│   PadBridge → pad.state   ·   AudioBridge ← audio.fifo   ·   menu.state      │
└──────────────┬───────────────────────────────────────────────────────────────┘
               │ IPC محلي: unix socket للإطارات، FIFO للصوت، ملف للإدخال
               │ التشغيل: ProcessBuilder → ملف تنفيذي من nativeLibraryDir
┌──────────────▼────────────── عملية اللعبة (ELF أصلي ARM64) ─────────────────┐
│ ctr-probe (OCTR src/ مكيَّف)                                                 │
│   loader BBPROBE5 · HLE لحوالي 730 import · ميزات CTR · الذاكرة · الخيوط    │
│   ├── libbbcpu.so : FEXCore 2609.1 + guest_cpu_fex.cpp  (x86-64 → ARM64)     │
│   │     ▲ كود اللعبة فقط (eboot + libc.prx + Fios2 + NpToolkit2 المربوطة)    │
│   ├── libbbgpu.so : shadPS4 video core + shim (PM4→Vulkan، GCN→SPIR-V)       │
│   │     └── vk_driver_loader: Turnip/PanVK من بيانات التطبيق، أو الرسمي      │
│   └── libc++_shared.so                                                       │
└──────────────┬───────────────────────────────────────────────────────────────┘
               ▼ Vulkan 1.3
             GPU (Adreno / Mali)
```

---

## 2. الطبقات

### 2.1 Android ARM64 Native Layer
| المكوّن | المصدر | ملاحظات |
|---|---|---|
| `ctr-probe` (ملف تنفيذي PIE) | `OCTR/src/*.c` مع تكييف B2–B14 (راجع تقرير التنفيذ الأصلي §4) | يُبنى بـNDK، `aarch64-linux-android30` |
| `libbbcpu.so` | BBA 1.2.0 `cpu/` + `third_party/FEX` @ `9fbdc00b` (FEX-2609.1) | يُبنى كما هو أولاً |
| `libbbgpu.so` | `OCTR/gpu` + نقل انتقائي من BBA `gpu/` | راجع تقرير GPU §7 |
| اعتماديات ثابتة | fmt وxxhash وminiz وBoost (headers) وVMA وVulkan-Headers 1.4.x وLibAtrac9 وliblzma وOpus | مأخوذة من نمط `build_bionic_deps.sh` |

**قرار: عملية منفصلة للعبة.**
- **[F]** BBA والـAPK المرجعي يفعلان ذلك.
- **[I]** السبب: FEX والـruntime يتحكمان في معالجات SIGSEGV وSIGILL وSIGBUS والذاكرة المنخفضة بـ`MAP_FIXED_NOREPLACE`، ووجود ART في نفس العملية يعرّض ذلك لتعارض. وانهيار اللعبة لا يُسقط الواجهة.
- **[R]** تشغيل ملف تنفيذي من بيانات التطبيق ممنوع منذ targetSdk 29. المرجع يستخدم targetSdk 28، وهو مرفوض في Google Play. **البديل:** تسمية الملف التنفيذي `libctrprobe.so` في `jniLibs` مع `extractNativeLibs="true"`، وتشغيله من `nativeLibraryDir`. **يجب اختباره على الجهاز.**

### 2.2 JNI
مكتبة واحدة صغيرة `libctrpresent.so`، على نمط `bbpresent.c` في BBA (4 دوال في المرجع: `nativeStart` و`nativeSetSurface` و`nativeFrames` و`nativeShutdown` [P: T6]):
- استقبال الإطارات (AHardwareBuffer عبر socket)، ثم `ANativeWindow`.
- لا منطق لعب في JNI. الصوت والإدخال يمرّان بـJava فقط.

### 2.3 Game Runtime
- **يبقى منطق OCTR كما هو:** HLE، والحفظ، والمحتوى، والترقيعات، وميزات CTR.
- **التكييف عبر واجهة `guest_cpu.h`** (17 دالة). على الحاسوب تُبنى `runtime_cpu.c` (تمرير مباشر)، فتبقى نسخة الحاسوب سليمة ونفس الكود يخدم المنصتين.
- **الأونلاين (EOS وOpenSSL وغيرها):** خارج النموذج الأول، بسبب الترخيص (OpenSSL مع GPLv2) والتعقيد.

### 2.4 CPU Translation Layer (ضرورية)
- FEXCore مضمَّن، وليس FEXInterpreter.
- الإعدادات الابتدائية: نسخة من `fex-compatible.json` في BBA. **مع تجربة TSO مفعّلاً** كاختبار صحة، لأن BBA يعطّله [F].
- ذاكرة الترجمة (cache) في بيانات التطبيق.
- الحالة لكل خيط عبر `guest_cpu_thread_stack` / `thread_end`.

### 2.5 GPU / Vulkan
- `libbbgpu.so` بلا SDL وبلا X11.
- `vk_driver_loader`: يحاول Turnip أولاً على Adreno (من `/sys/class/kgsl/kgsl-3d0/gpu_model`، كما في `run-ctr.sh`) [P]، وPanVK على Mali، والتعريف الرسمي كخيار احتياطي.
- العرض: AHB swapchain → socket → التطبيق.
- إعدادات ابتدائية للمحمول: دقة 480p أو 720p، وFSR1، وخيط تسجيل واحد، ونسخ مخازن GPU (`BB_COPY_GPU_BUFFERS=1`)، كما في `bbport.default.ini` المرجعي [P].
- بناء shaders مسبقاً من `recipe-android.zip`: ملف في المرجع، ويجب التحقق من مصدره قبل استخدامه.

### 2.6 SDL3 أو بديل
- **النموذج الأول: بلا SDL3** في عملية اللعبة. البديل: present socket + FIFO + pad file، لأن له مصدراً مختبراً في BBA.
- `runtime_pad.c` و`runtime_audio.c` يعتمدان على SDL3 [P: U3]. يُضاف لهما backend بديل على Android (نمط `BB_NO_SDL` في BBA)، ويبقى SDL على الحاسوب.

### 2.7 Touch Controls
- طبقة Java فوق `SurfaceView` (`TouchControllerOverlay` في BBA، و`TouchController` و`TouchEditor` في المرجع).
- تخطيط CTR: عصا يسار، وتسريع، وفرامل، وقفز/drift (R1)، وعنصر (L1)، وتحكم كاميرا. والمرجع v0.5.14 أضاف `btn_drift_auto` [F].
- تُكتب الحالة في `pad.state`، وتُدمج مع gamepad حقيقي (KeyEvent/MotionEvent).

### 2.8 Audio
- `runtime_audio.c` يكتب PCM إلى `audio.fifo`، و`AudioBridge` يقرأه في Java ويمرّره إلى `AudioTrack` (نمط BBA والمرجع).
- **[R]** الكمون: يُقاس ويُقارن لاحقاً بـAAudio المباشر (من JNI).
- ATRAC9 يُفك بـLibAtrac9 أصلياً على ARM64.

### 2.9 إدارة ملفات اللعبة التي يوفّرها المستخدم
| الخطوة | التنفيذ | القاعدة |
|---|---|---|
| الاختيار | SAF `ACTION_OPEN_DOCUMENT_TREE` | المستخدم يختار مجلد نسخته من جهازه |
| التحقق | `CUSA13795`/`CUSA14876`، و`eboot.bin` + `param.sfo`، و`game_check.py` | **رفض المقاطع المشفّرة** كما يفعل `prepare.py:87`. لا فك تشفير ولا تجاوز DRM |
| النسخ | إلى `files/ctr/game` (بيانات التطبيق الخاصة) | لأن عملية اللعبة تقرأ بمسارات ملفات |
| التحضير | تشغيل `prepare.py` → `link_modules.py` → `patches.py` على الجهاز | يلزم مفسّر Python على الجهاز (المرجع يشحن CPython)، **أو** نقل هذه السكربتات إلى C/Kotlin. قرار مفتوح |
| الحفظ | `--user files/ctr/user` | نسخة احتياطية اختيارية |
| ممنوع | تضمين أي ملف من اللعبة، أو ناتج مشتق منها، في الـAPK أو المستودع | قاعدة المشروع |

---

## 3. تسلسل التشغيل

1. `MainActivity` → فك `runtime.tar` عند تغيّر الإصدار.
2. المستخدم يختار مجلد اللعبة، ثم التحقق والنسخ والتحضير (مرة واحدة).
3. `GameActivity` تنشئ Surface، وتشغّل `libctrprobe.so` بمتغيرات البيئة (`BB_*`) والوسائط (`--app0 --user --patches --import-names --content-profile`).
4. `ctr-probe`: يحمّل الصورة → `guest_cpu_init` → يسجّل الصورة والـtraps (`guest_cpu_code`) → يربط الـimports (`guest_cpu_host_function`) → يهيّئ Vulkan → يدخل اللعبة عبر `guest_cpu_call`.
5. الإطارات تمرّ عبر socket إلى `libctrpresent`، والصوت عبر FIFO، والإدخال من `pad.state`.

---

## 4. ما يتشاركه الحاسوب وAndroid

| الطبقة | مشترك؟ |
|---|---|
| `src/` (الـruntime) | ✅ نفس الملفات، مع `#ifdef GUEST_CPU_NATIVE` / `__ANDROID__` |
| `gpu/shadps4` | ✅ مع فروع `ARCH_X86_64` |
| `gpu/shim` | ⚠️ مشترك أغلبه. النافذة والعرض لكل منصة |
| سكربتات التحضير | ✅ |
| `cpu/` (FEX) | Android فقط |
| واجهة التطبيق | Android فقط |

---

## 5. ما لم يُثبت في هذه المعمارية
- بناء أي مكوّن من المكوّنات أعلاه محلياً.
- سلوك FEX مع OCTR، وعمل `libbbgpu` على Turnip أو Mali.
- قبول Android 14 أو 15 لتشغيل ملف تنفيذي من `nativeLibraryDir`.
- الأداء والحرارة واستهلاك الذاكرة.

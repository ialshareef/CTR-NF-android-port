# معمارية Runtime على Android — ANDROID_RUNTIME_ARCHITECTURE

**التاريخ:** 2026-12-11
**الحالة:** مقترحة. لا شيء منها مبني أو مختبر بعد (NOT TESTED).
**الأدلة:**
- `analysis/FEX_CTR_COMPATIBILITY_REPORT.md`، بما فيه قسم التحديث U1–U4.
- `analysis/reference_apks/*`.
- المصادر في `sources/OCTR` و`sources/BBA-1.2.0` و`sources/Bloodborne-Android` و`sources/FEX-2609.1`.

## 1. الصورة العامة

```
┌──────────────────────────── تطبيق Android (Java/Kotlin) ─────────────────────────────┐
│ Activity (SurfaceView) · اختيار مجلد اللعبة (SAF) · واجهة اللمس · الإعدادات · السجلات │
│        │ JNI (libctrpresent.so: Surface→ANativeWindow، الصوت، الإدخال)              │
└────────┼──────────────────────────────────────────────────────────────────────────────┘
         │ IPC محلي (socket/ملفات مشتركة) — نمط الـAPK المرجعي وBBA
┌────────▼──────────────── عملية اللعبة (ELF أصلي ARM64، PIE) ──────────────────────────┐
│ bb-probe (OCTR src/ مكيَّف: loader + HLE لحوالي 730 import + ميزات CTR)              │
│   ├── libbbcpu.so   ← FEXCore 2609.1 + guest_cpu_fex.cpp (JIT x86-64→ARM64)          │
│   ├── libbbgpu.so   ← OCTR gpu/ (shadPS4: PM4→Vulkan، GCN→SPIR-V) مكيَّف لـARM64     │
│   ├── libSDL3.so    ← نافذة/صوت/إدخال (أو بدائل IPC كما في BBA: BB_NO_SDL)            │
│   └── libc++_shared.so                                                               │
│ ذاكرة اللعبة: [0x800000000,0x1000000000) للصورة والمكدسات، و[0x1000000000, حد VA)    │
│   للذاكرة المباشرة والمرنة                                                           │
└────────┬──────────────────────────────────────────────────────────────────────────────┘
         │ Vulkan 1.3 (التعريف القياسي أو Mesa Turnip المحمَّل من بيانات التطبيق)
         ▼
       GPU (Adreno / Mali)
```

## 2. المكوّنات وقرار كل منها

| المكوّن | المصدر | القرار | الدليل |
|---|---|---|---|
| ترجمة المعالج | FEXCore 2609.1 (MIT) + `cpu/guest_cpu_fex.cpp` من BBA 1.2.0 (GPL-2.0+) | **معتمد** | §12 من التقرير، وU1 |
| الواجهة بين الـruntime والمعالج | `src/guest_cpu.h` (17 دالة) + `runtime_cpu.c` للحاسوب | **معتمد**؛ يُستورد كما هو | U1: `bb-probe` في الـAPK يستورد 15 منها |
| Loader وHLE | OCTR `src/` | يُكيَّف، ولا يُستبدل | U3: نجح 64 ملفاً من 71 نحوياً، والقائمة الدقيقة للفشل معروفة |
| GPU | OCTR `gpu/` | يُكيَّف بالاستعانة بتعديلات BBA 1.2.0 | لم تُقارن بعد (P4) |
| العرض | نمط `bbpresent` (عملية منفصلة → JNI → ANativeWindow)، أو SDL3 داخل العملية | **قرار مؤجل** إلى P7 | الـAPK يستخدم `BbPresent.native{Start,SetSurface,Frames,Shutdown}` |
| الصوت | FIFO → AudioTrack (BBA/APK)، أو SDL3/AAudio | قرار مؤجل | — |
| الإدخال | ملف حالة الـpad (BBA) + طبقة لمس في Java | قرار مؤجل | — |
| ملفات اللعبة | يوفرها المستخدم من جهازه عبر SAF، وتُنسخ إلى بيانات التطبيق الخاصة | **إلزامي:** لا تُضمَّن في الـAPK ولا في المستودع | قواعد المشروع |
| تعريف Vulkan | التعريف القياسي أولاً، وTurnip خياراً لاحقاً | يُختبر على الجهاز | الـAPK يحمل Turnip، والمؤلف يذكر حوالي 3FPS على التعريف القياسي (ادعاء غير مُتحقَّق) |

## 3. لماذا عمليتان (التطبيق + عملية اللعبة)؟
- **مثبت من المرجع:** الـAPK وBBA يشغّلان اللعبة كعملية منفصلة.
- **السبب التقني (استنتاج):**
  - FEX والـruntime يتحكمان في معالجات الإشارات وتخطيط الذاكرة المنخفضة (`MAP_FIXED_NOREPLACE` تحت 64GiB). ARTُ (آلة Java في Android) داخل نفس العملية قد يتعارض مع ذلك.
  - انهيار اللعبة لا يُسقط واجهة التطبيق.
- **قيد Android:** تشغيل ملف تنفيذي من بيانات التطبيق ممنوع على targetSdk 29 وما بعده (W^X). المرجع يستخدم targetSdk 28. البديل الشائع: وضع الملف التنفيذي باسم `lib*.so` في `jniLibs` مع `extractNativeLibs=true`، ثم تشغيله من `nativeLibraryDir`. **يجب اختباره على الجهاز في P5.**

## 4. نقاط التكامل الحرجة في OCTR (من U3/U4)

| النقطة | الملفات | التكييف |
|---|---|---|
| x86 intrinsics | `runtime_kernel.c` | استبدال `__rdtsc` بـ`guest_cpu_tsc`، وعزل الباقي بـ`#ifdef GUEST_CPU_NATIVE` |
| `cpuid.h` | `probe.c` و`cpu_check.c` | فحص CPU خاص بالمضيف، يُعطَّل على ARM64 (FEX يقدّم CPUID للعبة) |
| سجلات الإشارات (`gregs`، `REG_*`) | `probe.c` و`bbport_guest_hooks.cpp` و`bbport_free_check.cpp` | `guest_cpu_handle_fault` → `guest_cpu_signal_regs` |
| `arch_prctl` | `runtime_thread.c` | `guest_cpu_set_gs` |
| mallopt من glibc | `probe.c:1069-1070` | `#ifndef __ANDROID__` |
| `close_range` | `src/` (موضع واحد) | مسار بديل عند ENOSYS |
| مكدس اللعبة لكل خيط | `runtime_thread.c` | نقل نمط BBA (`guest_stack`) |
| الاستدعاءات المباشرة لدوال اللعبة (287) | 16 ملفاً | `guest_cpu_call` |
| Stubs تحمل عناوين مضيف | 8 ملفات | `guest_cpu_host_function` + `guest_cpu_code` + `guest_cpu_invalidate` |
| Hooks عبر int3 | ملفان في shim + مواقع ISA | `guest_cpu_hook`، وتعطيل ISA rewrite |

## 5. المسارات البديلة التي دُرست

| المسار | الوصف | الحكم |
|---|---|---|
| **A: FEX JIT** (المعتمد) | المعالج فقط مُترجَم، والـruntime وGPU أصليان ARM64 | الأفضل: الأقل عبئاً والأوضح دليلاً |
| **B: AOT** (BBA 2.x) | ترجمة مسبقة للصورة | مرفوض الآن: بلا بديل للكود غير المترجم، ويرفض الكود خارج الصورة والترقيعات (§8 من التقرير) |
| **C: Box64 للعملية كاملة** | تشغيل نسخة Linux x86-64 من `bb-probe` كما هي تحت Box64 | بديل واقعي كتجربة فقط. لا يحتاج تعديل OCTR، لكن الـruntime وGPU يصبحان مُحاكَيين أيضاً (أبطأ بكثير)، ويحتاج مكتبات glibc x86 وwrapping لـVulkan. مفيد كأداة مقارنة لا كمنتج |
| **D: إعادة كتابة اللعبة** | — | خارج النطاق، ومخالف لقاعدة "لا إعادة بناء من الصفر" |

## 6. ما لم يُثبت في هذه المعمارية
- تشغيل FEX نفسه على أي جهاز من قبلنا: لم يُبنَ بعد (BLOCKED، Python/Linux).
- عمل OCTR المكيَّف تحت FEX، وعمل `gpu/` على Turnip أو Adreno أو Mali.
- الأداء على Snapdragon: لا قياسات. الرقم الوحيد المتاح هو ادعاء المؤلف (34–48FPS بدقة 480p على S25 Ultra)، وهو غير مُتحقَّق.

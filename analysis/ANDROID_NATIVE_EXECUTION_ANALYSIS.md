# تحليل بنية التنفيذ الأصلي (Native Execution) — ANDROID_NATIVE_EXECUTION_ANALYSIS

**التاريخ:** 2026-12-12
**النطاق:** دراسة فقط. لم يُعدَّل أي ملف مصدر، ولم يُشغَّل `build.sh`، ولم يُثبَّت شيء.
**المصدر المفحوص:** `sources/OCTR` @ `309417b` (2026-12-06). للمقارنة: `sources/BBA-1.2.0` (وسم `android-1.2.0`).

**تصنيف الأدلة:**
- **[F]** حقيقة مقروءة مباشرة من الملف (مع رقم السطر).
- **[I]** استنتاج من الكود، غير مختبر.
- **[R]** مخاطرة.
- **[P]** رقم من تقرير سابق (`FEX_CTR_COMPATIBILITY_REPORT.md`) لم يُعَد عدّه هنا.

---

## 1. الخلاصة

OCTR **ليس محاكياً**. هو loader يشغّل كود اللعبة x86-64 **مباشرة على المعالج المضيف**، ويستبدل مكتبات PS4 بدوال C أصلية (HLE). أول سطر في `src/probe.c` يقول ذلك صراحة [F]:

> `/* Minimal x86-64 native loader experiment. Not a PS4 emulator or game port. */`

والسطر 12–14 يمنع البناء على أي معمارية أخرى [F]:

```c
#if !defined(__x86_64__) || !defined(__GNUC__)
#error This prototype requires x86-64 GCC or Clang (including MinGW).
#endif
```

**النتيجة:** على ARM64 لا يمكن تشغيل هذه البنية كما هي. بايتات `eboot.bin` تعليمات x86-64، ولا يوجد ما ينفّذها. أي بورت يحتاج **طبقة ترجمة للمعالج** (CPU translation) لكود اللعبة فقط، مع إبقاء الـruntime وGPU أصليين ARM64. هذا هو النموذج الذي اتّبعه BBA 1.2.0.

---

## 2. مسار التحميل: من `eboot.bin` إلى صورة ذاكرة مسطّحة (flat image)

### 2.1 التحضير خارج العملية (Python)
| الخطوة | الملف | ما يفعله | الدليل |
|---|---|---|---|
| 1 | `scripts/prepare.py` (320 سطراً) | يقرأ SELF غير مشفّر أو ELF عادياً. يرفض أي شيء غير x86-64 (`e_machine == 62`). يرفض المقاطع المشفّرة أو المضغوطة. يكتب `BBPROBE2`: الصورة، والمقاطع، والـrelocations، وأسماء الـimports | [F] `prepare.py:2-4,33,87,252` |
| 2 | `scripts/link_libc.py` (215) | يربط `libc.prx` الأصلية للعبة في نفس الصورة → `BBPROBE4` | [F] `link_libc.py:79,189` |
| 3 | `scripts/link_modules.py` (262) | يربط libc وFios2 وNpToolkit2 → `out/boot-linked.bin` بصيغة `BBPROBE5`. **ويعيد كتابة** `mov rax, fs:[0]` إلى `gs:[0]` لأن glibc يملك FS على Linux | [F] `link_modules.py:11,22,78,226` |
| 4 | `scripts/isa_rewrite.py` (232) | يولّد جدول `BBISA1` لمواقع MOVBE/BMI1/LZCNT، للمعالجات التي تفتقدها | [F] |
| 5 | `scripts/patches.py` | ملفات ترقيع `BBPATCH2` | [F] `probe.c:983` |

**ملاحظة مهمة:** هذه السكربتات لا تعتمد على معمارية المضيف. الـAPK المرجعي يشغّلها على الهاتف بـCPython [F: `analysis/reference_apks/RUNTIME_ARCHITECTURE.md`]. **هي قابلة لإعادة الاستخدام كما هي.**

### 2.2 التحميل داخل العملية (`probe.c` main، الأسطر 1186–1444)
1. يقرأ الترويسة: `BBPROBE1..5`، والحجم، ونقطة الدخول، وعدد المقاطع والـrelocations والـimports [F `:1189-1192`].
2. يحجز الصورة في الذاكرة المنخفضة عبر `allocate()` → `runtime_low_map()` [F `:87-89,1288`]، ويقرأ الملف كاملاً إليها [F `:1291`].
3. يبني **import traps**: لكل import كتلة 32 بايت من **كود x86 مولَّد يدوياً** [F `:1315-1324`]:
   ```
   mov rsi,rdi ; mov edi,index ; movabs rax,unresolved ; jmp rax
   ```
   العنوان المكتوب هو **عنوان دالة C على المضيف**.
4. لكل relocation، يكتب العنوان النهائي: دالة runtime أصلية (`runtime_resolve`)، أو export من libc المربوطة، أو trap [F `:1329-1345`].
5. يطبّق ملف الـpatches، و`bbgpu_patch_image`، وإعادة كتابة ISA، و`runtime_lzma_patch` [F `:1357-1373`].
6. يضبط الصلاحيات بـ`mprotect` لكل مقطع [F `:1374-1386`].
7. يضبط TLS الخاص بكل وحدة والخيط الرئيسي، ثم **يستدعي مُهيِّئ كل وحدة كمؤشر دالة C مباشرة** [F `:1406-1407`]:
   ```c
   int result=((ModuleInit)(image+modules[m].init))(0,NULL,NULL);
   ```
8. يثبّت حوالي 15 hook خاصاً بـCTR (`runtime_*_start(image, size)`) [F `:1412-1432`].
9. يدخل اللعبة على مكدس منفصل منخفض العنوان بـ`enter_on_stack`، وهي **دالة asm x86-64** [F `:127-131,1440`].

### 2.3 ربط PS4 libc والمكتبات
- **مكتبات النظام الأصلية للعبة** (libc.prx، Fios2، NpToolkit2) تُربط داخل الصورة نفسها وتُنفَّذ ككود x86 مثل اللعبة [F `link_modules.py`].
- **باقي الـimports** تُوجَّه إلى دوال C في `src/runtime_*.c` و`gpu/shim`، معلَّمة بـ`ABI` = `__attribute__((sysv_abi))` [F `runtime.h:20`]. على Linux x86-64 هذا هو الـABI الافتراضي أصلاً. وعلى Windows يجبر الاتفاق إلى SysV.
- **المعنى على ARM64:** دالة `sysv_abi` لا وجود لها على ARM64. كل حدّ بين كود اللعبة والـruntime يحتاج **جسر ABI** من SysV x86-64 إلى AAPCS64. في BBA هذا هو `host_call_arm64.S`.

---

## 3. التنفيذ والذاكرة والخيوط والاستثناءات

### 3.1 تنفيذ التعليمات
- كود اللعبة يُنفَّذ **مباشرة** على المعالج [F `probe.c:56-63`]. التعليق يذكر أن اللعبة مترجمة لمعالج AMD Jaguar، وتستخدم AVX وBMI1 وMOVBE وLZCNT وPOPCNT "آلاف المرات".
- `isa_rewrite.c` (297) و`isa_emulate.c` (128): لمعالجات x86 القديمة فقط. يعيدان كتابة المواقع إلى `jmp` نحو stubs، أو إلى `int3` يعالجه SIGTRAP. `isa_emulate.c` يُبنى بـ`-mgeneral-regs-only` لأنه يعمل داخل كود اللعبة [F `build.sh`، `gpu/CMakeLists.txt`].
- **على ARM64:** هذا المسار كله بلا معنى. المترجم (FEX) يجب أن يدعم هذه التعليمات بنفسه. **تحقّقت من ذلك في المصدر:** FEX-2609.1 يضبط `HostFeatures.SupportsAVX = true` دون شرط على ARM64 [F `FEX-2609.1/Source/Common/HostFeatures.cpp:540`]، ويعلن في CPUID: MOVBE وPOPCNT وAVX وF16C وFMA3 [F `CPUID.cpp:473-490`]، وBMI1 وBMI2 وAVX2 [F `:672-677`]، وABM/LZCNT [F `:1046`].
- **[R]** AVX 256-بت على ARM بلا SVE256 يُنفَّذ بتقسيمه إلى عمليتي ASIMD بعرض 128 بت. هذا صحيح وظيفياً لكنه أبطأ. معظم هواتف Snapdragon لا تملك SVE بعرض 256.

### 3.2 الذاكرة (`runtime_memory.c`، 1211 سطراً)
| البند | القيمة | الدليل |
|---|---|---|
| صفحة PS4 | 16KiB (`PAGE`) | [F `:43`] |
| نطاق المستخدم | `USER_MIN 0x1000000000` (64GiB) إلى `USER_MAX 0xFC00000000` (حوالي 1008GiB) | [F `:44-45`] |
| الذاكرة المنخفضة | `runtime_low_map` في `[0x800000000, 0x1000000000)` بـ`MAP_FIXED_NOREPLACE`. **السبب:** "PS4 code packs pointers into 40-bit fields" | [F `:898-915`] |
| الذاكرة المباشرة والمرنة | `memfd_create("bb-guest-memory")` واحد، مع `mmap(MAP_SHARED|MAP_FIXED)` لكل view | [F `:351-405`] |
| ذاكرة مرئية للـGPU | chunks من dma-buf تقدّمها مكتبة GPU | [F `:89-114`] |

**على Android:**
- `memfd_create` و`MAP_FIXED_NOREPLACE` متاحان (Bionic API 30 ونواة 4.17 أو أحدث) [I].
- **[R] مساحة العناوين:** كثير من أنوية Android مبنية بـVA بطول 39 بت، أي حتى `0x8000000000` (512GiB)، وهذا أقل من `USER_MAX`. البحث عن مساحة كسول يبدأ من `USER_MIN` [F `:551-552`]، فالأرجح أنه يعمل ضمن 448GiB المتاحة، لكن **غير مختبر على جهاز**.
- **[R] صفحة المضيف:** أجهزة Android 15 وما بعدها قد تعمل بصفحات 16KiB. هذا يطابق صفحة PS4، ويقلّل مخاطر المحاذاة، لكن كل `mmap` بإزاحة 4KiB سيفشل. يجب اختباره.

### 3.3 الخيوط وTLS (`runtime_thread.c`، 481 سطراً)
- كل خيط للعبة = `pthread` على المضيف، مع TCB بأسلوب FreeBSD variant II [F `:1-5`].
- `set_gs(tcb)` ينفّذ `syscall(SYS_arch_prctl, ARCH_SET_GS, base)` [F `:88`]. **هذا الـsyscall غير موجود على arm64 إطلاقاً.**
- إعادة كتابة `fs:[0]` إلى `gs:[0]` تتم وقت التحضير [F `link_modules.py:78`].
- **[I] على ARM64 تحت مترجم:** قيمة GS بالنسبة للعبة جزء من حالة المعالج المُحاكى، لا من المعالج الحقيقي. فالبديل استدعاء في واجهة المترجم (`guest_cpu_set_gs` في BBA).
- **[P]** OCTR يستخدم `pthread_create` في 43 موضعاً. أي خيط يشغّل كود لعبة يحتاج حالة CPU مُحاكاة خاصة به ومكدساً للعبة.

### 3.4 الاستثناءات والإشارات
- `probe.c` يثبّت `fault()` لـSIGSEGV وSIGILL وSIGBUS وSIGTRAP، ومعالجات لـSIGUSR2 (تفريغ الخيوط) وSIGALRM (watchdog) [F `:1174-1183`].
- `fault()` يقرأ ويعدّل سجلات x86 مباشرة: `uc_mcontext.gregs[REG_RIP]` و`REG_RSP` و`REG_RAX` و`REG_EFL` [F `:700-744`]. أمثلة:
  - مواقع ISA (int3).
  - **ترقيع منطقي خاص بـCTR:** تخطّي استدعاء vtable قديم عند `image+0x1490000` بتعديل RIP وRSP يدوياً [F `:720-743`].
  - تتبّع صفحات GPU (`bbgpu_handle_fault`) [F `:719`].
  - الاستعادة بـ`siglongjmp` لقراءات الذاكرة التخمينية [F `:745-753`].
- `gpu/`: عشرة ملفات تقرأ `ucontext`/`gregs`/`REG_RIP`، منها `page_manager.cpp` و`signal_context.cpp` و`bbport_guest_hooks.cpp` و`bbport_free_check.cpp` [F: grep].
- **على ARM64:** `REG_RIP` غير موجود في `ucontext` الخاص بـarm64. عند خطأ داخل كود مُترجَم، الـPC الحقيقي يشير إلى كود JIT لا إلى عنوان اللعبة. لذلك يجب أن يمرّ كل معالج أولاً على المترجم ليعيد بناء حالة x86 (`guest_cpu_handle_fault` و`guest_cpu_signal_regs` في BBA).

### 3.5 الكود الذي يولّده المضيف والاستدعاءات العكسية
- **[F]** traps الـimports، و`enter_on_stack`، وstubs الـISA، كلها بايتات x86 تحمل عناوين دوال المضيف.
- **[P]** 287 استدعاءً مباشراً لدوال اللعبة كمؤشرات C (`((Fn)addr)(...)`) في 16 ملفاً. أكبرها `runtime_public_itemless.c` (112) و`runtime_online_mode.c` (65) و`runtime_race_options.c` (45).
- **[P]** 8 ملفات تولّد stubs بصيغة `mov rax, helper; call rax`.
- **[P]** 22 ملفاً تكتب opcodes للترقيع أثناء التشغيل، و34 استدعاء `mprotect`.
- **[I]** على ARM64 تحت JIT: كل استدعاء مباشر لعنوان في اللعبة سينفّذ بايتات x86 على معالج ARM (SIGILL أو سلوك عشوائي). وكل عنوان مضيف داخل كود x86 سيقفز إليه كود مُترجَم كأنه كود x86. **كلاهما يجب تحويله صراحة**.

### 3.6 الوقت
- **[P]** `__rdtsc` في 6 ملفات، و`x86intrin.h` في `runtime_kernel.c`.
- **[F]** في `gpu/`: الـintrinsics في 9 ملفات، و`rdtsc` في 14 ملفاً (49 سطراً).
- البديل على ARM64: `cntvct_el0`. BBA يفعل ذلك في `gpu/shadps4/common/rdtsc.h:42` [F].

---

## 4. ما يمنع التشغيل على ARM64 — القائمة الدقيقة

| # | العائق | النوع | الموقع | قابل للحل؟ |
|---|---|---|---|---|
| B1 | كود اللعبة x86-64 | جوهري | `eboot.bin` + libc.prx المربوطة | **فقط بمترجم CPU** (JIT أو AOT) |
| B2 | `#error` و`cpuid.h` و`__x86_64__` | بناء | `probe.c:8,12-14`، `cpu_check.c` | نعم، `#ifdef` |
| B3 | ABI من نوع `sysv_abi` على حدود اللعبة/الـruntime | جوهري | `runtime.h:20`، وكل الدوال المصدّرة (حوالي 730 import) | نعم، بجسر ABI (stub ينتهي بـ`syscall` → AAPCS64) |
| B4 | stubs x86 تحمل عناوين مضيف | منطقي | `probe.c:1315-1324`، و8 ملفات [P] | نعم، تسجيل كل helper في المترجم |
| B5 | استدعاء دوال اللعبة كمؤشرات C | منطقي | 287 موضعاً [P] | نعم، `guest_cpu_call`، مع عناية بوسائط float |
| B6 | `enter_on_stack` asm x86 | بناء | `probe.c:127-131` | نعم، دخول عبر المترجم |
| B7 | `arch_prctl(ARCH_SET_GS)` | بناء + منطقي | `runtime_thread.c:88` | نعم، `guest_cpu_set_gs` |
| B8 | معالجات إشارات تقرأ سجلات x86 | منطقي | `probe.c:700-760`، و10 ملفات في `gpu/` | نعم، لكنه **الأدق**: إعادة بناء حالة اللعبة من JIT |
| B9 | int3/SIGTRAP كآلية hooks | منطقي | مواقع ISA، `bbport_guest_hooks.cpp`، `bbport_free_check.cpp` | نعم، hooks يدعمها المترجم (BBA: حد 64) |
| B10 | ترقيع الكود أثناء التشغيل | منطقي | 22 ملفاً [P] | نعم، `invalidate` بعد كل كتابة |
| B11 | `__rdtsc` و`x86intrin` | بناء | `runtime_kernel.c` + 14 ملفاً في gpu | نعم، `cntvct_el0` |
| B12 | mallopt (`M_ARENA_MAX`)، glibc فقط | بناء | `probe.c` [P] | نعم، `#ifndef __ANDROID__` |
| B13 | `SYS_close_range` | تشغيل | `src/` [P] | نعم، مسار بديل عند ENOSYS |
| B14 | مساحة VA بطول 39 بت مقابل `USER_MAX` | تشغيل | `runtime_memory.c:44-45` | محتمل، يحتاج جهازاً |
| B15 | SDL3/X11 للنافذة والصوت والإدخال | منصة | `gpu/shim/window.cpp` وغيرها | نعم، استبدال بطبقة Android (راجع GPU_ANDROID_COMPATIBILITY.md) |
| B16 | xbyak + Zydis (SRT walker يولّد كود x86 للمضيف) | بناء + منطقي | `flatten_extended_userdata_pass.cpp:7-8` | نعم، BBA يملك فرعاً بديلاً لغير x86 (bytecode "SRTB") [F] |

**ما ليس عائقاً:**
- [F] سكربتات Python للتحضير.
- [I] منطق HLE نفسه في `runtime_*.c`، ما عدا النقاط أعلاه، وهو C محمول. **[P]** الفحص النحوي السابق: نجح 64 ملفاً من 71 على `aarch64-linux-android30`، والسبعة الفاشلة أسبابها محصورة في B2 وB7 وB11 وB12 والاعتماديات.
- [F] صيغة الصورة المسطّحة (BBPROBE5) مستقلة عن معمارية المضيف.

---

## 5. الحكم

1. **إثبات أن الـ loader لا يعمل على ARM64 كما هو: مثبت** (B1، B2، B3).
2. **إثبات أن الإصلاح ممكن دون إعادة كتابة: قوي لكن غير مختبر.** BBA 1.2.0 أجرى نفس التكييف على loader من نفس السلالة، وبنى منه APK. والـAPK المرجعي الخاص بـCTR يستورد 15 دالة `guest_cpu_*` من `bb-probe` [P: U1]، فقد فعل أحدهم ذلك لـCTR فعلاً. لكن **مصدر ذلك التكييف لـCTR غير منشور**.
3. **أصعب جزء:** B8 (الإشارات) وB5 (287 استدعاءً) وB10 (الترقيع أثناء التشغيل). هذه ليست مسائل بناء، بل صحة سلوك، ولن تُكتشف إلا بالتشغيل.

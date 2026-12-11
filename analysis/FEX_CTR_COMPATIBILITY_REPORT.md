# تقرير توافق FEX مع CTR (OCTR) — FEX_CTR_COMPATIBILITY_REPORT

**التاريخ:** 2026-12-11
**النطاق:** مراجعة تقنية فقط. لم يُدمج أي كود، ولم يُعدّل أي ملف في المشروع، ولم يُنفَّذ أي commit.
**المصادر المحلية (للقراءة فقط، مستثناة من git):**
- `sources/BBA-1.2.0`: استنساخ بعمق 1 للوسم `android-1.2.0`.
- `sources/OCTR` @ `309417bd`.
- `sources/Bloodborne-Android` @ `307fbf99` (أحدث نسخة، مسار AOT).
- ملفات APK المستخرجة تحت `analysis/reference_apks/`.

**تعريف الحالات:**

| الحالة | المعنى |
|---|---|
| PASS | تحقّقت منه بنفسي |
| FAIL | ثبت أنه غير متوافق |
| PARTIAL | متوافق جزئياً، وتوجد فجوة موثّقة |
| NOT TESTED | يحتاج بناءً أو جهازاً |

---

## 0. الخلاصة التنفيذية

1. **الوسم موثّق.** `android-1.2.0` وسم مُعلَّق (annotated) يشير إلى الـcommit `0ca25cb63af5128536fafe7ca5aa496c5e8f7c6f`، بتاريخ 2026-10-20. هذا الـcommit يحتوي على `cpu/guest_cpu_fex.cpp` و`src/guest_cpu.h`. وFEX مثبّت فيه على `9fbdc00b`، وهو **مطابق تماماً لإصدار FEX-2609.1** (ahead 0، behind 0).
2. **الواجهة نفسها جاهزة لـCTR، لكن OCTR الحالي لا يستخدمها إطلاقاً.**
   - عدد مرات ظهور `guest_cpu` في OCTR: صفر.
   - OCTR مبني على افتراض أن كود اللعبة يعمل مباشرة على معالج x86-64. فهو:
     - يستدعي دوال اللعبة كمؤشرات دوال C عادية (287 سطراً في 16 ملفاً).
     - يكتب عناوين دوال المضيف داخل كود x86 يولّده بنفسه (`mov rax, imm64; call rax`).
     - يعتمد على `int3` مع SIGTRAP، وعلى `ucontext` بصيغة x86، وعلى `arch_prctl` و`rdtsc`.
   - النتيجة: التوافق ممكن، لكنه **ليس استبدال مكتبة**. يتطلب تكييف OCTR نقطةً نقطة، كما فعل Bloodborne-Android مع bbport.
3. **مكتبات الـAPK تتفق مع هذه المعمارية بدليل أقوى من الحجم والأسماء:**
   - تعليمات `bbcpu_host_call` في `libbbcpu.so` تطابق `cpu/host_call_arm64.S` تعليمةً تعليمة، 34 تعليمة بنفس الإزاحات.
   - رسائل التشخيص الست الخاصة بـ`guest_cpu_fex.cpp` موجودة حرفياً في المكتبة.
   - `bb-probe` يحمل نصوصاً خاصة بـOCTR/SacredFire.
4. **القرار:** FEX JIT هو أفضل مسار لإثبات التشغيل الأول. AOT غير صالح لـCTR في هذه المرحلة: لا يملك أي آلية بديلة لتشغيل كود لم يُترجَم مسبقاً، ويرفض تشغيل أي كود خارج صورة اللعبة. وOCTR يولّد كود x86 أثناء التشغيل ويرقّع الصورة باستمرار.
5. **ما يمنع البدء الفعلي** (تفاصيله في §10):
   - موافقتك على بيئة بناء Linux (WSL2).
   - جهاز Android ARM64.
   - نسخة لعبة قانونية منك.

---

## 1. التحقق من الوسم والـcommit (البند 1)

| البند | القيمة | الحالة |
|---|---|---|
| نوع الوسم | annotated tag (`git cat-file -t` → `tag`) | PASS |
| الـcommit المشار إليه | `0ca25cb63af5128536fafe7ca5aa496c5e8f7c6f` | PASS |
| تاريخه ومؤلفه ورسالته | 2026-10-20T14:12:09+07:00، "Cid"، "README: 1.2.0 online play and route finding; credits; GPL-2.0-or-later" | PASS |
| `cpu/guest_cpu_fex.cpp` | blob `04d1114918a19cc3449a3d371bd4de5dcd499cf6`، 554 سطراً، SPDX GPL-2.0-or-later | PASS |
| `src/guest_cpu.h` | blob `4cbedbfcd70dd2181cbb145e85a32ec67f209106` | PASS |
| `cpu/host_call_arm64.S` | blob `7d5ad6c94b00be6999f327bd6eba4d4c41925868` | PASS |
| `cpu/bbcpu.cmake`، `cpu/fex_project.cmake` | `1a3d0784…`، `a723e66e…` | PASS |
| submodule `third_party/FEX` | `9fbdc00bd6401aff3b32d79e78ff98b8a13e4dcf`، "Docs: Update for release FEX-2609.1"، 2026-09-21. مقارنة GitHub مع الوسم `FEX-2609.1`: identical | PASS |

**ملاحظة صريحة:** الاستنساخ بعمق 1، لذلك لم أحدد أول commit أضاف هذه الملفات. المؤكد فقط أن commit الوسم يحتويها بالـblobs المذكورة. للبناء نعتمد هذا الـcommit بالتحديد، لا الوسم وحده، لأن الوسم قابل للنقل.

---

## 2. التوافق الفعلي لواجهة `guest_cpu_*` مع OCTR (البندان 2 و3)

### 2.1 الحقيقة الأساسية
- **في Bloodborne-Android 1.2.0:** الواجهة مستخدمة في 16 ملفاً، منها:
  - `probe.c` (18)، `runtime_cpu.c` (18)، `runtime_kernel.c` (9)، `runtime_thread.c` (5).
  - في `gpu/shim`: `bbport_display`، `bbport_frame_rate`، `bbport_guest_code_hooks`، `bbport_guest_guards`، `bbport_guest_hooks`، `bbport_write_log`.
- **في OCTR @309417bd:** صفر استخدام. لا يحتوي `guest_cpu.h` ولا `runtime_cpu.c`.
- **في Bloodborne-Android:** `runtime_cpu.c` هو تنفيذ x86-64 الأصلي للواجهة، وكل دالة فيه مجرد تمرير، مثل `guest_cpu_host_function(fn) → fn`. هذا يتيح إدخال الواجهة إلى OCTR **دون كسر نسخة الحاسوب**، وهي نقطة مهمة لخطة البناء.

### 2.2 مقارنة الواجهات

| المجال | OCTR الحالي (x86 أصلي) | واجهة FEX في BBA 1.2.0 | التوافق |
|---|---|---|---|
| **استدعاء المضيف من اللعبة** (imports، حوالي 730) | الدالة تُعلَّم `ABI` = `sysv_abi`، ويُكتب عنوانها مباشرة في جدول الربط (1039 سطراً في 45 ملفاً) | `guest_cpu_host_function(fn)` تعيد stub بطول 16 بايت (`mov r10,rcx; syscall; ret`). `HandleSyscall` يحوّل السجلات من SysV إلى AAPCS64 عبر `bbcpu_host_call` | PARTIAL: الدوال نفسها لا تحتاج تغييراً، ونقطة الربط في `probe.c` تحتاج لفّاً (BBA: `probe.c:925,941,1013`) |
| **حدود ABI للمضيف** | لا حدود (تنفيذ أصلي) | حتى 14 وسيطاً صحيحاً (6 سجلات + x6/x7 + 8 من المكدس) و8 وسائط متجهة. لا هياكل بالقيمة ولا `va_list`. تُعاد RAX وRDX وXMM0 وXMM1 | PASS بفحص أولي: لم أجد في OCTR دوال `ABI` متغيّرة الوسائط ولا `va_list`. الفحص نصّي، ويلزم تأكيده بفحص آلي للتواقيع عند البناء |
| **استدعاء اللعبة من المضيف** (خيوط، callbacks، دوال CTR) | تحويل مؤشر وتنفيذ مباشر `((Fn)addr)(...)`: 287 سطراً في 16 ملفاً، منها `runtime_online_mode.c` (65) و`runtime_public_itemless.c` (112) و`runtime_race_options.c` (45) | `guest_cpu_call(fn, count, args)`: وسائط صحيحة فقط، والقيمة المعادة RAX فقط، وتُدار ضمن مكدس اللعبة الحالي أو مكدس الخيط | FAIL بلا تعديل، فكل موضع سينفّذ بايتات x86 على ARM. أي موضع يمرّر float/XMM أو يقرأ قيمة معادة float يحتاج غلافاً إضافياً. **عدد هذه المواضع غير محصور بعد** |
| **كود يولّده المضيف** (stubs/trampolines) | يكتب بايتات x86 ويضع فيها عنوان دالة مضيف مباشرة (`memcpy(p,&helper,8)` ثم `ff d0`) في 8 ملفات: `runtime_race_options.c` (5)، `runtime_public_itemless.c` (4)، `runtime_itemless.c`، `runtime_elimination.c`، `isa_emulate.c`، `probe.c`، `bbport_gnm_hooks.cpp`، `bbport_hook.cpp` | يبقى المولّد x86، لكن العنوان المكتوب يجب أن يكون `guest_cpu_host_function(helper)`، وتُسجَّل منطقة الـstubs عبر `guest_cpu_code` (BBA: `bbport_frame_rate.cpp:299`، `bbport_display.cpp:414`) | PARTIAL: تعديل محدود لكل موضع، والمولّدات نفسها تبقى |
| **ترقيع البايتات** (patches) | `apply_patches` قبل التشغيل، وترقيعات أثناء التشغيل (22 ملفاً تكتب 0xE9/0xE8/0xCC، و34 استدعاء `mprotect` في 19 ملفاً) | ما يُرقَّع قبل أول تنفيذ آمن. أي كتابة على كود ربما نُفّذ تتطلب `guest_cpu_invalidate(addr,size)` لأن JIT لا يتتبع الصفحات | PARTIAL: يلزم تدقيق كل ترقيع أثناء التشغيل |
| **Hooks عبر int3/SIGTRAP** | `bbport_guest_hooks.cpp` و`bbport_free_check.cpp` ومواقع ISA في `probe.c:704,1177` | `guest_cpu_hook(addr,size≥2,fn)`: يستبدل بايتين بـ`syscall`، والحد الأقصى 64 hook، ويفسد RCX وR11 | FAIL بلا تعديل: int3 داخل JIT لا يصل إلى معالج SIGTRAP الخاص بالمضيف بالطريقة المتوقعة. الحل منقول في BBA (`bbport_guest_hooks.cpp:212`) |
| **الإشارات والاستثناءات** | معالجات SIGSEGV/SIGILL/SIGBUS/SIGTRAP تقرأ `uc_mcontext.gregs[REG_RIP…]` بصيغة x86 (54 سطراً في 6 ملفات) | `guest_cpu_handle_fault` أولاً (يعالج call-return stack وJIT guard page وsplit-lock/unaligned atomics). ثم `guest_cpu_signal_regs` لاستعادة سجلات اللعبة وRIP، عبر `RestoreRIPFromHostPC` وSRA mapping | FAIL بلا تعديل؛ يُنقل من نمط BBA |
| **الخيوط وTLS** | `arch_prctl(ARCH_SET_GS)` في `runtime_thread.c:88` | `guest_cpu_set_gs` (يضبط gs_cached وfs_cached)، و`guest_cpu_thread_stack`، و`guest_cpu_thread_end`، و`guest_cpu_abandon` (longjmp/pthread_exit) | PARTIAL: نقاط محددة في `runtime_thread.c` وBBA عدّلها (5 مواضع) |
| **الوقت (TSC)** | `__rdtsc` في 6 ملفات: `runtime_kernel.c`، `bbgpu.cpp`، `bbport_native_vk.cpp`، `bbport_sections.h`، `bbport_write_log.cpp`، `d3d11/renderer.cpp` | `guest_cpu_tsc` / `guest_cpu_tsc_frequency` من `cntvct_el0`، مكبّرة إلى 1GHz أو أكثر | PARTIAL: استبدال مباشر. ملف `d3d11/` خاص بويندوز ولا يُبنى على Android |
| **الذاكرة** | `runtime_low_map` موجود في OCTR (`runtime_memory.c:901`) ويُستخدم للصورة (`probe.c:85`) ومكدس الخيط الرئيسي ومكدسات الخيوط. النطاق `USER_MIN 0x1000000000`–`USER_MAX 0xFC00000000` | نفس النطاق ونفس `runtime_low_map`، لكن `runtime_memory.c` في BBA أطول بكثير (2400 سطر مقابل 1211) | PARTIAL: الأساس مشترك. فرق 1789 سطراً يجب فهمه قبل النقل (راجع المخاطرة R2) |
| **التشخيص** | `__builtin_return_address` و`__builtin_frame_address` | `guest_cpu_return_address` و`guest_cpu_stack_pointer` | PASS بعد استبدال بسيط |

### 2.3 الحكم
- `guest_cpu.h` **عقد واجهة صحيح ومكتمل** لحالة OCTR. لا توجد دالة يحتاجها OCTR بلا مقابل. وعقد الواجهة ليس مجرد تشابه أسماء: تحقّقت منه سطراً سطراً أعلاه.
- **التوافق السلوكي غير متحقق بعد.** لم أجرِ أي اختبار، ولن يُعرف إلا بالبناء والتشغيل (NOT TESTED).

---

## 3. الملفات المشتركة والملفات التي تحتاج إلى تكييف

### 3.1 ملفات تُؤخذ من BBA 1.2.0 كما هي (المرشّحة)

| الملف | الدور |
|---|---|
| `src/guest_cpu.h` | العقد |
| `src/runtime_cpu.c` | تنفيذ x86 (تمرير)، للحفاظ على نسخة الحاسوب |
| `cpu/guest_cpu_fex.cpp` | الجسر، 554 سطراً |
| `cpu/host_call_arm64.S` | تحويل الاستدعاءات SysV↔AAPCS64 |
| `cpu/bbcpu.cmake`، `cpu/fex_project.cmake` | دمج البناء داخل مشروع FEX |
| `third_party/FEX` @ `9fbdc00b` | FEX-2609.1 |

### 3.2 ملفات مشتركة بين المشروعين لكنها متباعدة

| الملف | BBA 1.2.0 | OCTR | أسطر الفرق |
|---|---|---|---|
| `probe.c` | 1017 | 1444 | 1431 |
| `runtime_memory.c` | 2400 | 1211 | 1789 |
| `runtime_kernel.c` | 543 | 664 | 295 |
| `runtime_thread.c` | 431 | 481 | 274 |
| `runtime.c` | 287 | 339 | 116 |

**النتيجة:** لا يصح نسخ هذه الملفات من BBA فوق OCTR، لأن ذلك يحذف كل ما يخص CTR. **المطلوب نقل التعديلات الخاصة بـguest_cpu وAndroid فقط**، بحسب مواضع `#ifdef __ANDROID__ / __aarch64__ / GUEST_CPU_NATIVE`:
- `probe.c`: 11 موضعاً.
- `runtime_thread.c:288`.
- `runtime_kernel.c:354`.

### 3.3 ملفات خاصة بـOCTR تحتاج إلى تكييف (لا مقابل لها في BBA)

OCTR يضيف حوالي 90 ملف runtime خاصاً بـCTR (الأونلاين، الإعادة، Time Trial، itemless، الترتيب، وغيرها). المتأثر منها بالواجهة:

| الفئة | الملفات |
|---|---|
| استدعاءات مباشرة لدوال اللعبة | `runtime_public_itemless.c` (112)، `runtime_online_mode.c` (65)، `runtime_race_options.c` (45)، `runtime_elimination.c` (13)، `runtime_nsane.c` (13)، `runtime_itemless.c` (11)، `runtime_hero_guard.c` (8)، `runtime_kernel.c` (6)، `runtime_time_trial.c` (3)، `probe.c` و`runtime.c` (2 لكل منهما)، `runtime_friends_native.c` و`runtime_lzma.c` و`runtime_services.c` و`runtime_thread.c` (1 لكل منها)، `runtime.h` (3، تعريفات النوع) |
| Stubs تحمل عنوان مضيف | `runtime_race_options.c`، `runtime_public_itemless.c`، `runtime_itemless.c`، `runtime_elimination.c`، `isa_emulate.c`، `probe.c`، `gpu/shim/bbport_gnm_hooks.cpp`، `gpu/shim/bbport_hook.cpp` |
| Hooks عبر int3 | `gpu/shim/bbport_guest_hooks.cpp`، `gpu/shim/bbport_free_check.cpp`، `probe.c` (ISA) |
| ترقيع أثناء التشغيل (تدقيق invalidate) | 22 ملفاً تكتب opcodes. القائمة الكاملة في ملحق §A |
| خاص بويندوز (لا يُبنى) | `compat_win.c`، `gpu/shim/d3d11/*`، `dlss_bridge/`، `eosbridge/` (تقييم لاحق) |
| **ISA rewrite** | `isa_rewrite.c` و`isa_emulate.c` موجودان لمعالجات x86 التي تفتقد MOVBE/BMI1/LZCNT. تحت FEX يفترض أن FEX يحاكي هذه التعليمات بنفسه، فالمسار يُعطَّل على Android ولا يُنقل. **يجب التحقق** من أن FEX-2609.1 يعلن هذه الميزات في CPUID |

### 3.4 جانب GPU (`gpu/`)
- BBA بنى `libbbgpu.so` على Android، فقد عالج الأجزاء الخاصة بـx86 داخل `gpu/`: `x86intrin`، وxbyak في `flatten_extended_userdata_pass.cpp`، وZydis.
- `gpu/` في OCTR متباعد عن BBA. **لم أُجرِ مقارنة `gpu/` في هذه المراجعة.** هذه مهمة مستقلة في الخطة (المرحلة P4).

---

## 4. FEXCore: الإصدار والاعتماديات والبناء (البند 4)

**الإصدار:** FEX-2609.1، الـcommit `9fbdc00b`. الترخيص: **MIT** (من GitHub API).

### 4.1 خيارات البناء التي يستخدمها BBA
مصدرها `tools/android/build_bionic.sh` في 1.2.0:
- `-DCMAKE_TOOLCHAIN_FILE=$NDK/build/cmake/android.toolchain.cmake -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-30 -DANDROID_STL=c++_shared`
- `-DCMAKE_PROJECT_FEX_INCLUDE=cpu/fex_project.cmake`: يضيف هدف `bbcpu` داخل مشروع FEX، ويحوّل `CMAKE_SYSTEM_NAME` من Android إلى Linux.
- `-DBUILD_TESTING=OFF -DBUILD_THUNKS=OFF -DBUILD_FEXCONFIG=OFF -DBUILD_STEAM_SUPPORT=OFF -DBUILD_FEX_LINUX_TESTS=OFF -DENABLE_ZYDIS=OFF -DTUNE_ARCH=armv8.2-a -DTUNE_CPU=generic -DENABLE_JEMALLOC_GLIBC_ALLOC=OFF`
- يُستثنى `FEXServerClient.cpp` من `Common`، لأن libc++ في NDK لا يلبّي متطلبات `fextl::move_only_function`.
- الهدف: `ninja bbcpu` → `libbbcpu.so`، مربوطة بـFEXCore وCommon وJemallocLibs وfmt بشكل ثابت.
- **NDK المثبّت في BBA:** r29 (`29.0.14206865`). **المثبّت عندنا:** r30 (`30.0.16248370`). البناء بـr30 لم يُجرَّب (NOT TESTED). التوصية: استخدام r29 أولاً لمطابقة المرجع، ثم تجربة r30.
- **بيئة البناء:** سكربتات BBA مكتوبة لـLinux x86-64 (`toolchains/llvm/prebuilt/linux-x86_64`، `taskset`، bash). بناء FEX على ويندوز مباشرة غير مدعوم من FEX. **يلزم WSL2 أو Linux**، وهذا هو ENV-3 المعلّق.

### 4.2 Submodules الخاصة بـFEX-2609.1 (من `.gitmodules`)

| المكوّن | الاستخدام في `libbbcpu` | الترخيص المعتاد (يُتحقق من ملف LICENSE عند البناء) |
|---|---|---|
| vixl (fork خاص بـFEX) | مولّد كود ARM64، أساسي | BSD-3-Clause |
| fmt | أساسي | MIT |
| xxhash | أساسي | BSD-2-Clause |
| range-v3 | headers | BSL-1.0 |
| unordered_dense | headers | MIT |
| rpmalloc / jemalloc (fork خاص بـFEX) | المخصِّص | MIT/Public domain، BSD-2-Clause |
| cpp-optparse | Common | MIT |
| drm-headers | headers | MIT |
| Vulkan-Headers | headers | Apache-2.0/MIT |
| zydis | معطّل (`ENABLE_ZYDIS=OFF`) | MIT |
| tracy | اختياري، غير مستخدم | BSD-3-Clause |
| Catch2 وposixtest/gvisor/gcc-tests-bins | اختبارات فقط، لا تُبنى | — |

### 4.3 اعتماديات بقية الـruntime
مصدرها `build_bionic_deps.sh`:
- fmt 10.1.1
- zycore 1.5.2 وzydis 4.1.1 (لـgpu)
- xxHash 0.8.3
- miniz 3.1.2
- SDL3 3.2.10
- Vulkan-Headers 1.4.363
- SPIRV-Headers 1.4.309
- FFmpeg 7.1.5
- Boost 1.92 وmagic_enum وrobin-map وVMA (headers)
- للأونلاين فقط: OpenSSL 3.5.4 وprotobuf 21.12 وnlohmann-json 3.12.0 وminiupnpc 2.3.3

---

## 5. Hooks وPatches في OCTR مقابل FEX JIT (البند 5)

| الآلية في OCTR | تحت FEX JIT | الإجراء |
|---|---|---|
| `apply_patches` (ملف patches قبل التشغيل، يعيد بناء مؤشرات base-relative) | آمن، لأن الترقيع يتم قبل أي ترجمة | لا تغيير |
| `BbHook::PassThrough/Replace` (يكتب `jmp` إلى stub يحفظ السجلات ويستدعي handler) | الـstub كود x86 يُترجم بشكل طبيعي، لكن `handler` عنوان مضيف ARM64 | لفّ `handler` بـ`guest_cpu_host_function`، وتسجيل منطقة الـstub بـ`guest_cpu_code`، ثم `guest_cpu_invalidate` بعد الكتابة |
| Stubs خاصة بـCTR (race options، itemless، elimination…) تكتب `mov rax,helper; call rax` | نفس الحالة | نفس الإجراء، في 8 ملفات |
| `BbGuestHooks` (int3 ثم SIGTRAP) | int3 داخل JIT لا يوصل المعالج الخاص بالمضيف | استبداله بـ`guest_cpu_hook`، كما فعل BBA. **قيود:** 64 hook كحد أقصى، و2 بايت على الأقل، ويُفسَد RCX وR11، فيجب التأكد أن كل موقع لا يقرأ RCX/R11 |
| مواقع ISA (int3 + جدول) | غير لازمة إذا دعم FEX التعليمات | تعطيل على ARM64 |
| `bbport_free_check.cpp` (فحص تشخيصي يعتمد على SIGTRAP) | نفس مشكلة int3 | تعطيله على Android في النموذج الأول **كأداة تشخيص فقط**، مع توثيقه في KNOWN_ISSUES. هذا ليس إخفاءً لميزة لعب |
| ترقيعات أثناء التشغيل (`mprotect` ثم كتابة) | JIT لا يتتبع الصفحات، فيستمر في تنفيذ الترجمة القديمة | `guest_cpu_invalidate` بعد كل كتابة، وتدقيق المواضع في 19 ملفاً |

**ميزة إضافية لـFEX:** `QueryGuestExecutableRange` في الجسر لا يعتبر كوداً إلا ما سُجّل بـ`guest_cpu_code`. أي stub غير مسجّل سيفشل بوضوح، ولن يمرّ بصمت. هذا مفيد لاكتشاف المواضع المنسية.

---

## 6. التراخيص والتزامات التوزيع (البند 6)

| المكوّن | الترخيص (المصدر) | ملاحظة |
|---|---|---|
| OCTR | ملف `LICENSE` = GPLv2. ملفات shim تحمل `SPDX GPL-2.0-or-later` | يجب تدقيق الترويسات في `src/`: هل كلها "or-later"؟ |
| Bloodborne-Android 1.2.0 (الجسر وأدوات Android) | GPL-2.0-or-later (SPDX في الملف، وLICENSE نصه GPLv2) | متوافق مع OCTR |
| FEX-2609.1 | MIT | متوافق |
| shadPS4 (داخل `gpu/`) | GPL-2.0-or-later | متوافق |
| Bloodborne-android-rebuild-tool (AOT) | GPL-3.0 | **غير متوافق مع أي ملف GPL-2.0-only.** إن كان كل OCTR "or-later" فالمزيج يصبح GPL-3.0. غير مطلوب الآن |
| Mesa Turnip/PanVK | MIT (أساساً) | — |
| SDL3 | zlib | — |
| FFmpeg 7.1.5 | LGPL-2.1+، أو GPL إذا فُعّلت مكونات GPL | يجب تسجيل خيارات configure |
| OpenSSL 3.5.4 (الأونلاين فقط) | Apache-2.0 | **غير متوافق مع GPLv2-only**، ومتوافق مع GPLv3. يُستبعد من النموذج الأول |
| CPython (إن استُخدم على الجهاز) | PSF | — |

### التزامات توزيع APK
تنطبق فقط إذا قررتَ التوزيع لاحقاً بإذنك الصريح. التوزيع غير مصرّح به الآن.
1. إتاحة **المصدر المقابل الكامل** لكل جزء GPL، بما فيه سكربتات البناء والترقيعات وملف الـtoolchain، بنفس الـcommits المستخدمة.
2. تضمين نصوص التراخيص وإشعارات حقوق النشر لكل المكونات، بما فيها FEX وMIT/BSD.
3. توثيق التعديلات وتواريخها (GPLv2 §2a).
4. **ممنوع تضمين أي ملف من اللعبة**، أو أي ناتج مشتق منها مثل ناتج AOT.
5. **ملاحظة سابقة:** الـAPK المرجعي لا يفي بالبندين 1 و2، فلا رابط مصدر فيه ولا نصوص تراخيص. هذا لا ينبغي تقليده.

**ضمن المستودع المحلي:** نسخ ملفات BBA وFEX مسموح، مع الإبقاء على ترويساتها، وإضافة `THIRD_PARTY_NOTICES` عند الدمج.

---

## 7. هل تتفق مكتبات APK v0.4.0 وv0.5.14 مع هذه المعمارية؟ (البند 7)

المعيار: دليل سلوكي أو بنيوي، لا الحجم ولا أسماء الرموز.

| الدليل | v0.4.0 | v0.5.14 | القوة |
|---|---|---|---|
| تفكيك `bbcpu_host_call` (`llvm-objdump` من NDK r30) | 34 تعليمة **مطابقة تعليمةً تعليمة** لـ`host_call_arm64.S`، بنفس الإزاحات `#0x40` و`#0x48` و`#0x50…#0xb0`، وهي ما تفرضه `static_assert` في الجسر | مطابق ومتطابق مع v0.4.0 | قوي: يثبت أن الـABI bridge نفسه مبني من هذا المصدر |
| رسائل خاصة بالجسر | `Guest CPU: FEXCore JIT (x86-64 guest o…`، `STOP: guest CPU: %s (%#llx, %#llx)`، `call of an unregistered host stub`، `the game executed a syscall instruction`، `cannot allocate host function stubs`، `too many host functions` | نفس الست | قوي: نصوص فريدة لهذا الملف |
| `bb-probe` من OCTR | `--content-profile`، `CUSA13795`، `SacredFire`، `STOP: first unsupported PS4 import` | نفس النصوص | قوي على أن الـloader مبني من سلالة OCTR |
| إصدار FEX في الثنائي | لا يوجد نص إصدار قابل للقراءة | — | **غير محدد**: لا يمكن الجزم بأن FEX المستخدم هو 2609.1 بالضبط |

**الحكم:** PASS على أن الـAPK يستخدم نفس الجسر (`guest_cpu_fex.cpp` + `host_call_arm64.S`) مع loader من OCTR.

**غير مثبت:**
- أي وسم بعينه من 0.5.2 إلى 1.2.0. الملفات قد تكون متطابقة عبر عدة وسوم.
- إصدار FEX الدقيق.
- طريقة تكييف OCTR في التطبيق البرتغالي. مصدر ذلك التكييف **غير منشور**، فسنكتبه بأنفسنا.

---

## 8. مقارنة FEX JIT مع AOT الحديث (البند 8)

مصدر AOT: `sources/Bloodborne-Android/cpu/guest_cpu_aot.cpp` (1140 سطراً).

| المعيار | FEX JIT (1.2.0) | AOT (2.0.0+) |
|---|---|---|
| كود لم يُترجم مسبقاً | يُترجم وقت التشغيل | **لا يوجد بديل.** نص الملف: "there is no interpreter, JIT or other fallback CPU"، وأي عنوان غير مغطى يتوقف بـ`STOP: AOT: native code is missing an entry` |
| كود يولّده المضيف خارج الصورة (stubs الخاصة بـCTR) | مدعوم عبر `guest_cpu_code` | **غير مدعوم**: `guest code ran … outside the image, which native code cannot run` |
| الترقيعات والـhooks | تُدعم مع `invalidate` | الوحدات المترجمة تُقارن بـhash بايتات الصورة (`PrepareImage`). الوحدة المرقّعة تُرفض، وتحتاج إعادة ترجمة |
| خصوصية اللعبة | عام | الأداة وملف `guest_cpu_aot_hooks.inc` مضبوطة لـBloodborne، بما في ذلك افتراضات `bb-prepare`، مثل تحويل `fs:` إلى `gs:` في الصورة |
| الأداء والحرارة | أبطأ، مع كلفة ترجمة أولية وتقطّع | أسرع وأبرد نظرياً |
| قانونياً | لا ينتج أي مشتق من اللعبة | الناتج `.so` **مشتق من كود اللعبة**: لا يدخل المستودع ولا الـAPK، ويجب توليده على جهاز المستخدم |
| الترخيص | MIT + GPL-2.0+ | الأداة GPL-3.0 |
| إثبات على CTR | الـAPK البرتغالي (مع تحفظات §7) | لا يوجد |

**الحكم:** AOT ليس مساراً لإثبات التشغيل الأول لـCTR. يُعاد تقييمه في المرحلة H بعد أن يعمل FEX، مع قائمة الكود المكتشف من FEX كمدخل لأداة الترجمة.

---

## 9. التعديلات اللازمة لتشغيل FEX مع OCTR على Android (البند 9)

مرتّبة حسب الاعتماد:

1. **استيراد العقد:** إضافة `guest_cpu.h` و`runtime_cpu.c` (تنفيذ x86 الذي يمرّر الاستدعاءات كما هي) إلى `src/`، وربطهما في بناء الحاسوب. لا تغيير سلوكي على x86.
2. **ربط الـimports:** لفّ عناوين الـimports والـhandler الخاص بـunresolved وguest_exit بـ`guest_cpu_host_function` في `probe.c`، ثم `guest_cpu_code` للصورة ولمناطق import traps.
3. **الاستدعاءات العكسية:** تحويل 287 موضع `((Fn)addr)(…)` إلى `guest_cpu_call`، مع حصر المواضع التي تمرّر أو تعيد float وكتابة غلاف لها.
4. **الـstubs المولّدة:** في 8 ملفات، استبدال العنوان المكتوب بـ`guest_cpu_host_function(helper)`، وتسجيل المنطقة، ثم `invalidate`.
5. **الـhooks:** نقل `BbGuestHooks` إلى `guest_cpu_hook`، والتحقق من قيد RCX/R11 لكل موقع، وتعطيل ISA rewrite على ARM64.
6. **الترقيع أثناء التشغيل:** `guest_cpu_invalidate` بعد كل كتابة كود محتملة التنفيذ.
7. **الإشارات:** إعادة كتابة المعالجات لتستدعي `guest_cpu_handle_fault` أولاً، ثم `guest_cpu_signal_regs`/`guest_cpu_host_pc`، بدل قراءة `gregs` الخاصة بـx86.
8. **الخيوط:** `guest_cpu_set_gs` بدل `arch_prctl`، إضافة إلى `thread_stack` و`thread_end` و`abandon`.
9. **TSC:** `guest_cpu_tsc`/`guest_cpu_tsc_frequency` بدل `__rdtsc`.
10. **الذاكرة وAndroid:** نقل تعديلات `runtime_memory.c` الخاصة بـAndroid من BBA (VA بـ39 أو 48 بت، و`MAP_FIXED_NOREPLACE`، وحدود Bionic)، بعد فهم الفرق البالغ 1789 سطراً.
11. **فروق Bionic:** `#ifdef __ANDROID__` في `probe.c` و`runtime_thread.c` و`runtime_kernel.c`، وBB_NO_SDL، والصوت عبر FIFO، والـpad عبر ملف، كما في BBA.
12. **GPU:** نقل تعديلات BBA على `gpu/` الخاصة بـARM64 (إزالة x86intrin وxbyak وZydis أو استبدالها)، وبناء `libbbgpu.so` بـNDK.
13. **البناء:** سكربت `build_bionic` خاص بنا، مأخوذ من BBA ومقيّد بـcommits ثابتة، مع r29 أولاً.
14. **التطبيق:** Activity والعرض (`bbpresent`)، ومسار تشغيل كعملية منفصلة. **ملاحظة:** targetSdk 28 الذي يسمح بـexec من بيانات التطبيق لن يقبله Google Play، والبديل `jniLibs` + `extractNativeLibs`. هذا قرار المرحلة C، لا النموذج الأول.

---

## 10. المخاطر

| # | المخاطرة | الأثر | التخفيف |
|---|---|---|---|
| R1 | 287 استدعاءً عكسياً قد يمرّر بعضها float/XMM أو يعيد هياكل | تعطّل ميزات CTR | فحص آلي للتواقيع وغلاف للحالات الخاصة. أي ميزة لا تعمل تُوثَّق ولا تُعطَّل بصمت |
| R2 | مساحة عناوين Android 39 بت (512GiB) أصغر من `USER_MAX` (حوالي 1008GiB) | فشل تخصيص ذاكرة اللعبة | فهم حل BBA في `runtime_memory.c`، والاختبار على جهاز حقيقي |
| R3 | ترقيع أثناء التشغيل بلا `invalidate` | سلوك صامت خاطئ (تُنفَّذ نسخة قديمة) | تدقيق المواضع، واختبار تشخيصي لـ"stub غير مسجل" |
| R4 | حد 64 hook، وإفساد RCX/R11 | فشل hooks | عدّ الـhooks المطلوبة، وتجميع المواقع |
| R5 | TSO وترتيب الذاكرة الضعيف | أعطال نادرة في الخيوط | إعدادات TSO في FEX؛ الأداء مقابل الصحة |
| R6 | الأداء: Adreno القياسي حوالي 3FPS بحسب مؤلف المرجع | تجربة غير قابلة للعب | Turnip، والإثبات الأول لا يستهدف FPS |
| R7 | تباعد `gpu/` بين OCTR وBBA | جهد غير مقدّر | مقارنة مستقلة في المرحلة P4 |
| R8 | NDK r30 مقابل r29 | أخطاء بناء FEX | البدء بـr29 |
| R9 | الترخيص: OpenSSL مع GPLv2-only، وAOT GPL-3.0 | عائق توزيع | استبعادهما من النموذج الأول، وتدقيق SPDX لـ`src/` |
| R10 | مصدر تكييف OCTR في الـAPK البرتغالي غير منشور | لا يمكن النسخ، والكتابة من جديد لازمة | الخطة أدناه تفترض الكتابة بأنفسنا |

---

## 11. خطة بناء أول نموذج Android

كل مرحلة لها معيار نجاح، ولا تبدأ مرحلة قبل نجاح سابقتها.

| المرحلة | العمل | معيار PASS | يحتاج |
|---|---|---|---|
| **P0** بيئة | WSL2 Ubuntu، وNDK r29 (`29.0.14206865`)، وcmake وninja وclang | `cmake --version`، وNDK يعمل داخل WSL | **موافقتك على WSL2** |
| **P1** libbbcpu | بناء `libbbcpu.so` من `0ca25cb6` دون أي تعديل | الملف ARM64، ويصدّر كل رموز `guest_cpu_*` الـ17، وتطابق قائمته رموز libbbcpu في الـAPK | P0 |
| **P2** اختبار الجسر على الجهاز (بلا ملفات اللعبة) | برنامج في `tests/` يحمّل كتلة x86-64 صغيرة **نكتبها نحن**: استدعاء `guest_cpu_call`، وcallback عبر `host_function` مع وسائط int وXMM، و`hook`، و`invalidate` بعد ترقيع، و`set_gs`، وخيطان | كل الحالات تعيد القيم المتوقعة على جهاز ARM64، والسجل محفوظ | P1 وجهاز |
| **P3** OCTR مع العقد على الحاسوب | فرع `fex-octr`: الخطوات 1–9 من §9 بتنفيذ x86 التمريري | بناء نسخة الحاسوب ينجح بلا تحذيرات جديدة. **ملاحظة:** تشغيلها يحتاج Linux x86 واللعبة، وإلا فالحالة NOT TESTED | P0 |
| **P4** GPU على Android | مقارنة `gpu/` ونقل تعديلات ARM64 وبناء `libbbgpu.so` | البناء ينجح | P3 |
| **P5** bb-probe على Bionic | بناء `bb-probe` من OCTR المعدّل مع libbbcpu | `bb-probe --cpu-features` يعمل على الجهاز | P3 وP4 وجهاز |
| **P6** أول تشغيل | `--list-imports` ثم `--cpu-only` على نسخة اللعبة الخاصة بك (على الجهاز فقط، خارج المستودع) | الوصول إلى أول import غير مدعوم أو أبعد، بلا أي خطأ `STOP: guest CPU` | P5 ونسخة اللعبة |
| **P7** أول إطار | مسار العرض (`bbpresent`) أو SDL مباشرة | ظهور أول إطار من اللعبة على الشاشة | P6 |

**كل نتيجة تسجَّل في:**
- `docs/COMPATIBILITY_MATRIX.md`
- `docs/TESTING_GUIDE.md`
- `docs/DEVELOPMENT_LOG.md`

---

## 12. القرار الهندسي

**FEX JIT هو أفضل مسار لإثبات التشغيل الأول.** الأسباب:
1. هو الوحيد الذي يدعم كود x86 المولّد أثناء التشغيل والترقيعات، وكلاهما جوهري في OCTR.
2. الجسر مفتوح المصدر، ومثبّت على إصدار FEX رسمي (2609.1).
3. يوجد دليل بنيوي على أنه نفس ما في الـAPK الذي يشغّل CTR.
4. تنفيذ x86 التمريري للعقد يحافظ على نسخة الحاسوب أثناء التكييف.
5. لا ينتج أي مشتق من ملفات اللعبة.

### متطلبات تمنع البدء

| المتطلب | يمنع | الحالة |
|---|---|---|
| موافقتك على تثبيت WSL2 + Ubuntu (بيئة بناء Linux) | P0 وما بعدها | **BLOCKED**، بانتظار إذنك (ENV-3) |
| جهاز Android ARM64 مع USB debugging (ويُفضَّل Adreno 6xx/7xx وAndroid 11 أو أحدث) | P2 وP5 وما بعدها | **BLOCKED** |
| نسخة لعبة قانونية خاصة بك (CUSA13795 أو CUSA14876، الإصدار 1.21، مفكوكة بطريقة مشروعة من جهازك) | P6 وP7 | **BLOCKED**. لن أتجاوز أي تشفير أو DRM |
| لا شيء من التراخيص | — | لا يمنع العمل المحلي، والتوزيع يحتاج إذنك والتزامات §6 |

**ما يمكن فعله دون أي متطلب:** P3 (تكييف OCTR على فرع منفصل). لكنك طلبت عدم دمج أي كود في هذه المرحلة، لذلك لم أبدأه.

---

## ملحق A: الملفات التي تكتب opcodes للترقيع أو الـhooks في OCTR

- **`src/`:**
  - `bb_sha256.h` (غالباً ثوابت، وليس ترقيعاً)
  - `isa_rewrite.c`، `runtime_elimination.c`، `runtime_frontend.c`، `runtime_hero_guard.c`
  - `runtime_itemless.c`، `runtime_lzma.c` (غالباً ثوابت)، `runtime_np_online.c`، `runtime_nsane.c`
  - `runtime_online_mode.c`، `runtime_public_itemless.c`، `runtime_race_options.c`
  - `runtime_replay.c`، `runtime_replay_play.c`، `runtime_tips.c`
- **`gpu/shim/`:**
  - `bbport_free_check.cpp`، `bbport_gnm_hooks.cpp`، `bbport_graphics_tab.cpp`
  - `bbport_guest_hooks.cpp`، `bbport_hook.cpp`، `bbport_live_graphics.h`
  - `common/debug.h`

**تحفظ:** القائمة ناتجة عن بحث نصي (`0xe9`، `0xe8`، `0xcc`)، فقد تتضمن ثوابت لا علاقة لها بالترقيع. التدقيق اليدوي جزء من P3.

## ملحق B: الأوامر المستخدمة في التحقق

- `git clone --depth 1 --branch android-1.2.0 …` → `git rev-parse HEAD`، و`git ls-tree HEAD cpu/ src/guest_cpu.h third_party/FEX`، و`git cat-file -t android-1.2.0`.
- GitHub API:
  - `repos/FEX-Emu/FEX/commits/9fbdc00b…`
  - `compare/FEX-2609.1...9fbdc00b…` → identical
  - `repos/FEX-Emu/FEX/license` → MIT
- `llvm-objdump -d --disassemble-symbols=bbcpu_host_call` على `libbbcpu.so` في النسختين.
- `grep` لعدّ المواضع في `sources/OCTR/src` و`sources/OCTR/gpu/shim`. الأرقام أعلاه من هذه الأوامر، وهي نصية: تقريبية للحصر، لا بديلاً عن مراجعة الكود.

---

## تحديث 2026-12-11 (الدفعة الثانية): أدلة عملية جديدة

هذا القسم يضيف نتائج تم تنفيذها فعلاً، ولا يغيّر ما سبق إلا حيث يُذكر صراحةً.

### U1. واردات `guest_cpu_*` في ثنائيات الـAPK (`llvm-nm -D`)

| الثنائي | الدوال المستوردة من `libbbcpu.so` | ملاحظات |
|---|---|---|
| `libbbcpu.so` (v0.4.0 = v0.5.14) | يصدّر 17 دالة `guest_cpu_*`، وهي كل دوال `guest_cpu.h`. يعتمد على `libdl` و`libm` و`libc++_shared` و`libc` فقط | **مثبت** |
| `bb-probe` (OCTR) | 15 دالة: `abandon` و`call` و`code` و`handle_fault` و`host_function` و`host_pc` و`init` و`return_address` و`set_gs` و`signal_regs` و`stack_pointer` و`thread_end` و`thread_stack` و`tsc` و`tsc_frequency` | **مثبت:** مؤلف التطبيق البرتغالي كيّف loader OCTR فعلاً على هذه الواجهة. لا يستورد `guest_cpu_hook` ولا `guest_cpu_invalidate` |
| `libbbgpu.so` | 4 دوال فقط: `call` و`hook` و`host_pc` و`signal_regs`. ويستورد أيضاً 41 رمز `runtime_*` من الملف التنفيذي | **مثبت** |
| `libbbgpu.so` في BBA 1.2.0 (للمقارنة، من المصدر) | يستخدم `host_function` (12) و`call` (11) و`code` (6) و`invalidate` (4) و`hook` (2) و`signal_regs` (1) | — |

**استنتاجات (غير مثبتة):**
- طبقة GPU في التطبيق البرتغالي **ليست** طبقة BBA 1.2.0: لا تستورد `host_function` ولا `code` ولا `invalidate`.
- الأرجح أن جزءاً من hooks الخاصة بـGPU (مثل `BbHook::PassThrough` و`bbport_display`/`frame_rate`) إما عُطّل في نسخة Android أو أعيد توجيهه عبر `guest_cpu_hook`.
- وغياب `guest_cpu_invalidate` في `bb-probe` يعني أحد أمرين: إما أن كل ترقيعات OCTR في تلك النسخة تحدث قبل أول تنفيذ، أو أن هناك خطر كود قديم في الترقيعات أثناء التشغيل.
- **النتيجة لنا:** لا نستطيع اعتبار الـAPK دليلاً على أن كل ميزات OCTR تعمل تحت FEX.

### U2. تهيئة FEX-2609.1 بـNDK على ويندوز
- استنسختُ `FEX-2609.1` مع الوحدات الفرعية اللازمة فقط، إلى `sources/FEX-2609.1` (مستثنى من git). HEAD = `9fbdc00b`، ويطابق الـsubmodule في BBA.
- شغّلتُ `cmake` بنفس خيارات `build_bionic.sh` مع NDK r30 وNinja:
  - **نجح:** اكتشاف المترجم (Clang 21.0.0) واختبار `clang::preserve_all`.
  - **فشل:** `find_package(Python 3.9 REQUIRED)` في `CMakeLists.txt:399`. Python غير مثبت على الجهاز، ولا توجد WSL.
- **الحالة: BLOCKED.** يلزم Python 3.9 أو أحدث، أو بيئة Linux. لم أثبّت شيئاً لأن تثبيت البرامج يحتاج إذنك.
- لا يُعرف بعد إن كان باقي بناء FEX سينجح على مضيف ويندوز. FEX لا يدعم ذلك رسمياً.

### U3. تجميع تجريبي لمصادر OCTR على ARM64
الأمر: `clang --target=aarch64-linux-android30 -fsyntax-only`.
- **`host_call_arm64.S`:** تجمّع بنجاح بـNDK r30 (PASS).
- **OCTR `src/*.c`:** نجح فحص 64 ملفاً من 71، وفشل 7. الأسباب الجذرية:
  - `runtime_kernel.c`: يتضمن `x86intrin.h`، ومنه 2728 خطأً متتالياً.
  - `probe.c` (69):
    - `#error` صريح: "This prototype requires x86-64 GCC or Clang".
    - `cpuid.h`.
    - `REG_RAX` وأخواتها و`uc_mcontext.gregs`.
    - `M_ARENA_MAX` و`M_MMAP_THRESHOLD`، وهما من mallopt في glibc وغير موجودين في Bionic.
  - `cpu_check.c`: `cpuid.h`.
  - `runtime_thread.c`: `asm/prctl.h`، لأن `arch_prctl` غير موجود على arm64.
  - `runtime_pad.c` و`runtime_audio.c`: SDL3 غير متاح (اعتمادية، لا عيب).
  - `runtime_lzma.c`: `lzma.h` غير متاح (اعتمادية).
- **عينة ضابطة (BBA 1.2.0 `src/*.c`):** نجح 21 من 22. الفاشل الوحيد سببه وحدة فرعية لم تُستنسخ (LibAtrac9). هذا يثبت أن نمط `#ifdef __ANDROID__/GUEST_CPU_NATIVE` المستخدم في BBA يُترجم نظيفاً لـARM64.
- **تحذير:** نجاح الفحص النحوي لا يعني صحة السلوك. الملفات الـ64 الناجحة تتضمن الاستدعاءات المباشرة لدوال اللعبة (287 موضعاً)، وهي تُترجم بلا أخطاء لكنها ستنهار وقت التشغيل تحت FEX.

### U4. الذاكرة والإشارات والخيوط واستدعاءات النظام (من المصدر)
- **التخطيط:** متطابق في المشروعين:
  - `PAGE` = 16KiB (حجم صفحة PS4، وليس صفحة المضيف).
  - `USER_MIN 0x1000000000` و`USER_MAX 0xFC00000000`.
  - البحث عن مساحة كسول يبدأ من `USER_MIN` صعوداً.
  - `runtime_low_map` يعمل في `[0x800000000, 0x1000000000)` بـ`MAP_FIXED_NOREPLACE`.
- **أثر 39 بت (استنتاج، NOT TESTED):** مساحة 39 بت تنتهي عند `0x8000000000`، أي 512GiB. يبقى للعبة حوالي 448GiB فوق `USER_MIN`، وهذا يكفي لأن البحث كسول ولا يحجز النطاق كاملاً على Linux. حجز النطاق كاملاً موجود في مسار ويندوز فقط (`VirtualAlloc2`). المخاطرة R2 تنخفض من "عالية" إلى "متوسطة، تحتاج تأكيداً على الجهاز".
- **الخيوط:** تحت FEX يخصّص BBA مكدساً منفصلاً للعبة لكل خيط (`runtime_thread.c:288`، `#ifndef GUEST_CPU_NATIVE`)، وOCTR يفتقده. يستخدم OCTR `pthread_create` في 43 موضعاً، وBBA في 10.
- **استدعاءات النظام المباشرة في OCTR:**
  - `SYS_arch_prctl`: غير موجود على arm64، والبديل `guest_cpu_set_gs`.
  - `SYS_close_range`: يحتاج نواة 5.9 أو أحدث، وكثير من أجهزة Android 11/12 بنواة 4.19 أو 5.4، فيلزم مسار بديل عند ENOSYS.
  - `SYS_getdents64` و`SYS_gettid` و`SYS_tgkill`: متاحة.
- **الإشارات في OCTR:**
  - SIGSEGV وSIGILL وSIGBUS وSIGTRAP (`probe.c:1176-1177`).
  - SIGUSR2 وSIGALRM (`probe.c:1181-1183`).
  - SIGPROF (`runtime_kernel.c:619`، أداة عيّنات تشخيصية).
  - SIGTRAP في `bbport_guest_hooks.cpp` و`bbport_free_check.cpp`.
  - تحت FEX يجب أن تبدأ سلسلة الأخطاء بـ`guest_cpu_handle_fault` (BBA `probe.c:414`).
  - أداة SIGPROF تقرأ مكدس اللعبة عبر `process_vm_readv` (BBA `runtime_kernel.c:354`).

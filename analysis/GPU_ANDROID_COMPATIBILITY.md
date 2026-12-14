# توافق طبقة GPU مع Android — GPU_ANDROID_COMPATIBILITY

**التاريخ:** 2026-12-12
**النطاق:** فحص `sources/OCTR/gpu/CMakeLists.txt` (475 سطراً) ومصادر `gpu/`، ومقارنتها بـ`sources/BBA-1.2.0/gpu`. لم يُبنَ شيء.

**تصنيف الأدلة:**
- **[F]** من ملف، مع السطر أو أمر grep.
- **[I]** استنتاج.
- **[R]** مخاطرة.
- **[K]** معرفة عامة غير متحقَّق منها محلياً.

---

## 1. ما هي `libbbgpu`

| البند | القيمة | الدليل |
|---|---|---|
| المحتوى | نواة الفيديو من shadPS4 (PM4 → Vulkan)، ومترجم shaders (GCN → SPIR-V عبر sirit)، وتعريفا Gnm وVideoOut، ومحوّلات في `shim/` تربطها بالـruntime | [F] `CMakeLists.txt:1-2` |
| الحجم | `shim/`: 103 ملفات، حوالي 33 ألف سطر. `shadps4/`: 369 ملفاً، حوالي 114.5 ألف سطر | [F] `wc` |
| اللغة | C++23 | [F] `:5` |
| النوع | `SHARED` على Linux، وتبقى رموز `runtime_*` غير محلولة حتى تُحلّ مقابل `bb-probe` (`--allow-shlib-undefined`) | [F] `:209-214,233-235` |
| TLS | `-ftls-model=initial-exec`، لأنها محمّلة بـDT_NEEDED لا dlopen | [F] `:231` |
| أين يُبنى `bb-probe` على Linux | في `build.sh` (gcc/clang مباشرة)، لا في CMake. CMake يبني الملف التنفيذي على Windows فقط | [F] `build.sh:95-110`، `CMakeLists.txt:262+` |

---

## 2. الاعتماديات وتوافقها مع Android NDK

| الاعتمادية | كيف تُجلب في OCTR | Android NDK | الإجراء | الدليل |
|---|---|---|---|---|
| Vulkan | `find_package(Vulkan REQUIRED)` (loader + headers) | ⚠️ ترويسات NDK قديمة (vulkan.hpp مفقود). BBA يستخدم Vulkan-Headers 1.4.363 ولا يربط libvulkan، بل يفتح التعريف بـdlopen (`vk_driver_loader.cpp`) | استبدال بنمط BBA | [F] BBA `CMakeLists.txt:43-52` |
| fmt، Boost (headers)، magic_enum، tsl-robin-map، VMA، xxhash، miniz | `find_package` / pkg-config | ✅ مكتبات محمولة. BBA يبنيها في `build_bionic_deps.sh` | بناء ثابت بالـNDK | [F/P] |
| **SDL3** | `pkg_check_modules(SDL3 REQUIRED)` | ✅ SDL3 يدعم Android رسمياً [K]. **لكن** BBA اختار عدم استخدامه في `libbbgpu` على Android: يحوّل `PkgConfig::SDL3` إلى هدف فارغ | راجع §4 | [F] BBA `:60-66` |
| **X11** | `pkg_check_modules(X11 REQUIRED)` لغير Windows | ❌ لا يوجد على Android | هدف فارغ (نمط BBA) + إزالة الاستخدام من 4 ملفات | [F] OCTR `:80-82`؛ BBA `:66` |
| Zydis | `find_package(Zydis REQUIRED)` | ✅ مكتبة C محمولة (فك تعليمات x86) | تبقى، فلا تزال مفيدة لتحليل كود اللعبة | [F] `:97-105` |
| **xbyak** | ترويسات (`third_party/xbyak`) | ❌ **يولّد كود x86 للمضيف**، ولا يعمل على ARM64 | فرع ARM64 بديل (BBA: bytecode "SRTB") | [F] §3.2 |
| glslang (أداة بناء) | `find_program(glslang)` على المضيف | ✅ تعمل على مضيف البناء، والناتج SPIR-V محمول | لا تغيير | [F] `:106` |
| sirit | `add_subdirectory` | ✅ C++ محمول [I] | لا تغيير | [F] `:108-109` |
| FSR 3.1 (fsr-vulkan) | `add_subdirectory` | ✅ BBA يبنيه على Android | لا تغيير | [F] BBA `:219` |
| **FSR 4** (`fsr4-v07-vulkan`) | مربوط دائماً | ❌ BBA: "FSR 4 … PC only" | استبعاد على Android | [F] OCTR `:237`؛ BBA `:139-141,220-221` |
| Opus | `pkg_check_modules(OPUS REQUIRED)` للدردشة الصوتية | ✅ محمول [K] | يُبنى، أو تُعطَّل الدردشة الصوتية في النموذج الأول | [F] `:193` |
| FFmpeg (AvPlayer) | `SACREDFIRE_AVPLAYER` = OFF افتراضياً، فـCTR لا يستورده | ✅ لا حاجة | لا شيء | [F] `:180-191` |
| Dear ImGui | مصادر | ✅ (backend Vulkan فقط) | لا تغيير | [F] `:204-212` |
| LTO / PGO | `BB_LTO=ON` | ✅ يدعمها Clang في NDK | لا تغيير | [F] `:27-35` |
| D3D11 | Windows فقط، ومستثنى أصلاً | — | لا شيء | [F] `:195-198` |

---

## 3. الاعتماد على Linux desktop وx86 داخل الكود

عدد الملفات من grep على `shim/` و`shadps4/` [F]:

| الفئة | الملفات | الأثر على Android |
|---|---|---|
| x86 intrinsics (`x86intrin`، `immintrin`…) | 9: `bbport_native_vk.cpp`، `bbport_sections.h`، `bbport_write_log.cpp`، `bit_array.h`، `spin_lock.cpp`، `va_ctx.h`، `buffer_cache.cpp`، `vk_bind_helper.h`، `vk_draw_pipe.h` | ❌ فشل بناء. استبدال بـNEON أو كود عام. BBA عالج `spin_lock.cpp` و`arch.h` و`rdtsc.h` (`cntvct_el0`) |
| `rdtsc` | 14 ملفاً، 49 سطراً | ❌ استبدال بـ`cntvct_el0` |
| xbyak + Zydis في `flatten_extended_userdata_pass.cpp` | 1 | ❌ هو **مولّد كود x86 يُنفَّذ على المضيف** (SRT walker لكل draw). BBA أضاف فرع `#else` لغير x86، بصيغة bytecode `SrtMagic = "SRTB"` (السطور 131–299 و853–987) |
| SDL (`SDL_`) | 6 ملفات، 215 سطراً: `bbgpu.cpp`، `bbport_overlay.*`، `bbport_voice.cpp`، `sdl_window.h`، `window.cpp` | ⚠️ النافذة والإدخال والصوت |
| X11 | 4: `bbport_overlay.cpp`، `sdl_window.h`، `window.cpp`، `vk_platform.cpp` | ❌ إزالة |
| `ucontext` / `gregs` / `REG_RIP` | 10: `bbgpu.cpp`، `bbport_clobber.*`، `bbport_free_check.*`، `bbport_guest_hooks.cpp`، `bbport_write_log.*`، `signal_context.cpp`، `page_manager.cpp` | ❌ سجلات x86. تحت FEX يجب المرور عبر `guest_cpu_signal_regs` |
| hooks بـint3/SIGTRAP | `bbport_guest_hooks.cpp`، `bbport_free_check.cpp` | ❌ → `guest_cpu_hook` |
| stubs تحمل عناوين مضيف | `bbport_gnm_hooks.cpp`، `bbport_hook.cpp` [P] | ❌ → `guest_cpu_host_function` + `guest_cpu_code` |
| `VK_EXT_external_memory_host` | `vk_instance.cpp:446`، `bbport_native_vk_buffer.h` | ⚠️ **غير مدعوم في كثير من تعريفات Android** [K]. يلزم مسار احتياطي (نسخ) |

**ملاحظة:** grep عن `0xCC`/`int3` يعطي 76 ملفاً، لكن معظمها ثوابت لا علاقة لها بالـhooks. لا يُعتمد على هذا الرقم.

---

## 4. SDL3 على Android

| السؤال | الجواب |
|---|---|
| هل يدعم SDL3 نظام Android؟ | نعم: `SDLActivity` وVulkan surface والصوت (AAudio/OpenSL) والإدخال واللمس [K] |
| هل يناسب بنية OCTR؟ | ⚠️ SDL3 على Android يفترض أن **التطبيق نفسه هو العملية** (`SDLActivity` + JNI). أما BBA والـAPK المرجعي فيشغّلان اللعبة **كعملية منفصلة** (FEX يتحكم في الإشارات وتخطيط الذاكرة المنخفضة) [F/I]. في عملية منفصلة لا توجد Activity ولا JNI، فـSDL لا يستطيع فتح نافذة |
| ماذا فعل BBA؟ | ألغى SDL في `libbbgpu` على Android [F `:60-66`]. **العرض:** swapchain بـAHardwareBuffer (`bb_present_client.cpp`) يرسل الإطارات عبر socket إلى التطبيق (`libbbpresent.so`). **الصوت:** FIFO إلى `AudioTrack`. **الإدخال:** ملف `pad.state` من `PadBridge` |
| الـAPK المرجعي لـCTR | يشحن `libSDL3.so` [F]، و`bb-probe` + `libbbgpu` + socket present. فهو على الأرجح يستخدم SDL لشيء جزئي فقط (صوت أو إدخال) [I] |

**التوصية:** عدم الاعتماد على SDL3 في النموذج الأول. اتّباع نمط BBA (AHB present + FIFO + pad file) لأنه **مصدر موجود ومختبر على Android**. يمكن تقييم SDL3 لاحقاً إن انتقلنا إلى عملية واحدة.

---

## 5. Vulkan ومتطلبات الجهاز

| البند | الحالة |
|---|---|
| إصدار Vulkan | shaders المضيف تُبنى بـ`--target-env vulkan1.3` [F `:126`]. **يلزم Vulkan 1.3**، وهو متوفر في Android 13 وما بعده على معظم أجهزة Adreno 6xx/7xx وMali الحديثة [K] |
| التعريف | الرسمي لـAdreno: حوالي 3FPS بحسب تعليق مؤلف الـAPK المرجعي (ادعاء غير متحقَّق) [P]. الـAPK يشحن Mesa **Turnip** لـAdreno و**PanVK** لـMali [F] |
| ميزات حساسة | `geometryShader` و`tessellationShader` و`shaderFloat64` و`depthClipEnable` و`custom_border_color` في 4 ملفات [F]. **الأجهزة المحمولة غالباً تفتقد geometry shaders و`shaderFloat64`** [K]. يلزم تحقق هل يحتاجها CTR فعلاً |
| بنية GPU مبلّطة (tile-based) | قطع render pass مكلف جداً. المؤلف خفّضه من 500 إلى 110 مرة في الثانية بخيط تسجيل واحد (`BB_VK_RECORD_THREADS=1`) [P] |
| ذاكرة موحّدة (UMA) | BBA يملك `bbport_uma.cpp` [F] لتقليل النسخ على الأجهزة ذات الذاكرة المشتركة |
| الحد الأدنى المقترح | Android 11 (API 30) أو أحدث، ARM64، Vulkan 1.3، Adreno 6xx/7xx أو Mali-G7x/G610 أو أحدث، و8GB RAM [I] |

---

## 6. ما يمكن بناؤه بالـNDK

| المكوّن | الحالة |
|---|---|
| `shadps4/video_core` وrecompiler (ما عدا SRT walker وintrinsics) | ✅ قابل، والدليل: BBA بنى 384 ملفاً من نفس الأصل [F] |
| `shim/` الخاص بـOCTR (103 ملفات) | ⚠️ قابل بعد إزالة SDL/X11، وتكييف ucontext والـhooks |
| sirit، fsr-vulkan، ImGui، miniz، fmt، xxhash، Zydis | ✅ |
| FSR4، D3D11، DLSS bridge، EOS bridge | ❌ تُستبعد |

---

## 7. الفرق بين `gpu/` في OCTR وفي BBA 1.2.0

قياس بالملفات (`.cpp`/`.h` في `shim/` و`shadps4/`) [F]:

| البند | العدد |
|---|---|
| ملفات مشتركة بالاسم | 405 |
| منها **متطابقة بايت ببايت** | 265 |
| منها مختلفة | 140 |
| خاصة بـOCTR | 67 |
| خاصة بـBBA | 56 |

**ملفات خاصة بـBBA ومفيدة مباشرة لـAndroid** (GPL-2.0+) [F]:
- `shim/bb_present_client.{cpp,h}` (العرض إلى التطبيق).
- `shim/window_android.cpp`.
- `shim/vk_driver_loader.{cpp,h}` (فتح Turnip أو التعريف الرسمي بـdlopen).
- `shim/vk_forwarders.cpp` (موجّهات لكل دالة vk*، مولَّدة).
- `shim/bbport_uma.{cpp,h}`.
- `shim/bbport_adpf.{cpp,h}` (تلميحات أداء Android).
- `shim/bbport_guest_code_hooks.*` و`bbport_guest_call.h` و`bbport_guest_code.h` (hooks عبر guest_cpu).
- فرع ARM64 في `flatten_extended_userdata_pass.cpp`، و`common/arch.h` و`rdtsc.h` و`spin_lock.cpp`.

**النتيجة:** نصف العمل تقريباً موجود في BBA. لكن **لا يصح نسخ `gpu/` من BBA فوق OCTR**، لأن 67 ملفاً و140 تعديلاً خاصة بـCTR. المطلوب نقل انتقائي لتعديلات Android.

---

## 8. هل يمكن فصل محرك GPU عن واجهة سطح المكتب؟

**نعم، والدليل موجود:**
- [F] `libbbgpu` مكتبة مستقلة بواجهة C (`gpu/bbgpu.h`: `bbgpu_init` و`bbgpu_patch_image` و`bbgpu_handle_fault`…).
- [F] النافذة معزولة في `shim/window.cpp` و`sdl_window.h`.
- [F] BBA استبدلها بـ`window_android.cpp` و`bb_present_client.cpp` دون المساس بنواة shadPS4.
- [F] الـAPK المرجعي يشحن `libbbgpu.so` ARM64 تعمل بلا نافذة سطح مكتب.

**ما يجب فصله تحديداً:**
1. إنشاء النافذة والـsurface (SDL/X11) → AHB swapchain أو `ANativeWindow`.
2. القائمة داخل اللعبة (ImGui overlay + SDL input) → إدخال من التطبيق.
3. الدردشة الصوتية (`bbport_voice.cpp`، SDL audio) → تُعطَّل أولاً.
4. فحوص x86 وhooks → واجهة `guest_cpu_*`.

---

## 9. الحكم

| السؤال | الجواب |
|---|---|
| هل يمكن بناء GPU لـAndroid؟ | **نعم، احتمال عالٍ.** BBA فعلها من نفس الأصل، والـAPK المرجعي يشحن نسخة CTR منها |
| حجم العمل | متوسط: نقل انتقائي لحوالي 15–20 ملفاً من BBA، وتكييف حوالي 25 ملفاً في OCTR (intrinsics، SDL/X11، ucontext، hooks) [I] |
| أكبر خطر | **الأداء** على التعريف الرسمي، والاعتماد على Turnip (توافق الأجهزة يتغيّر بين إصدارات Mesa) [R] |
| خطر ثانٍ | ميزات Vulkan المفقودة على المحمول (geometry shaders، float64، `external_memory_host`) [R]. يجب حصر ما يحتاجه CTR منها فعلاً |

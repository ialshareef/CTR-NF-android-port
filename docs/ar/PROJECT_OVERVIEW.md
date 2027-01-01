<div dir="rtl">

# نظرة عامة على المشروع

[English](../en/PROJECT_OVERVIEW.md) · **العربية**

الهدف تشغيل لعبة *Crash Team Racing Nitro-Fueled* لجهاز PS4 على هواتف Android من نسخة اللاعب نفسه، دون أن يحتوي
التطبيق أي شيء مأخوذ من اللعبة.

## طريقة العمل

```
Android app (Java: launcher, touch/gamepad, settings)
  └─ starts liboctr.so as a child process ─── OCTR loader: loads your eboot.bin with the boot files from OCTR PC,
       │                                       provides the PS4 system functions the game calls
       ├─ libbbcpu.so  FEX JIT: runs the game's x86-64 code on ARM64
       ├─ libbbgpu.so  shadPS4 renderer: PS4 GPU commands → Vulkan
       │     └─ libvulkan_freedreno.so  Mesa Turnip, the Vulkan driver for Adreno
       └─ libbbpresent.so  frames → the app's surface (with frame pacing); sound through a pipe; pad state from a file
```

- [OCTR](https://github.com/Ryu7w7/OCTR-NitroFueled-PC) هو مشغّل الكمبيوتر الذي يقوم عليه هذا النقل (الإصدار 0.9.14, `ba02756`
  مع رقع `port/patches` في هذا المستودع).
- BBA 1.2.0 وFEX 2609.1 يوفّران جسر المعالج ومسار عرض الصورة على Android.
- رقع اللعبة (الدقات، وضبابية الحركة، والمودات) تُبنى على بايتات ملف `eboot.bin` عندك بالضبط، وتُطبَّق في الذاكرة فقط.
  ملفات اللعبة لا تتغير أبدًا.

## محتويات المستودع

| المجلد | المحتوى |
|---|---|
| `port/app` | تطبيق Android وسكربت بنائه |
| `port/patches` | رقع OCTR الخاصة بـ Android |
| `tools/mods` | يبني حزم الدقات والمودات من ملف `eboot.bin` عندك |
| `tests` | اختبارات على الهاتف (الجسر، والرسوم، والصورة، والعرض، والأداء) |
| `analysis` | تقارير تقنية مفصلة لكل مرحلة |
| `docs/en` و`docs/ar` | توثيق المستخدم |
| `release/<الإصدار>` | ملاحظات الإصدار وبصماته (ملفات APK في صفحة الإصدارات على GitHub) |

## نتائج القياس على REDMAGIC 9 Pro (‏Adreno 750)

- السباقات بمعدل 30 إطارًا في الثانية ثابت، وهو هدف اللعبة نفسها على PS4.
- «موفّر 900p» يستهلك طاقة أقل بنسبة 26% ويسخن أبطأ بنسبة 37% مقارنة بـ 1080p.
- انتظام الإطارات v2: ‏94.5 إلى 96.5% من الإطارات منتظمة، وهو الافتراضي لأن البديل الذي اختُبر كانت نتيجته أسوأ.

الأرقام وطرق القياس في `analysis/`، مثل `CTR_ANDROID_FEATURE_EXPANSION_AND_OPTIMIZATION.md`
و`CTR_ANDROID_FRAME_PACING_VALIDATION.md`.

</div>

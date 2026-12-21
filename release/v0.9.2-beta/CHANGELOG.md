# Changelog 0.9.2-beta

## 0.9.2-beta (2026-12-21), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.1-beta; settings, saves, mods and
game setup are kept. Only the launcher's Mods page changed; the game, its native libraries and the icon are as in 0.9.1-beta.

**Mods page**
- Mod descriptions follow the interface language: English for every language but Arabic, Arabic for Arabic. Packages
  made with the new [`tools/mods/make_packages.py`](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.2-beta/tools/mods/README.md) carry both (`description` and `description_ar`); older packages keep
  showing their one description.
- An Arabic description stays right to left even when the interface is English, so punctuation and Latin words such as
  `_unlockAll` no longer jump around.
- More space between mods, so a mod's status line ("Invalid — …") no longer looks like part of the next mod.
- The 60 FPS description no longer names an internal report file.

**Tested**
- Offline (automated tests): the description choice and text direction (10 new checks; 2,623 launcher checks in all).
  Not yet tried on a phone in this build. Existing mod packages keep their one (Arabic) description until they are made
  again with the new [`tools/mods/make_packages.py`](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.2-beta/tools/mods/README.md).

---

<div dir="rtl">

## ‏0.9.2-beta (‏2026-12-21)، نسخة تجريبية عامة (للاختبار المجتمعي)

**هذه نسخة لاختبار المجتمع، وليست إصدارًا مستقرًا.** تُثبَّت فوق 0.9.1-beta، وتبقى الإعدادات والحفظ والمودات وإعداد اللعبة.
تغيّرت صفحة المودات في واجهة التشغيل فقط، واللعبة ومكتباتها والأيقونة كما في 0.9.1-beta.

**صفحة المودات**
- وصف المودات يتبع لغة الواجهة: بالإنجليزية لكل اللغات عدا العربية، وبالعربية للعربية. الحزم التي يصنعها
  `tools/mods/make_packages.py` الجديد تحمل الوصفين (`description` و`description_ar`)، والحزم الأقدم تبقى تعرض وصفها الوحيد.
- الوصف العربي يبقى من اليمين إلى اليسار حتى في الواجهة الإنجليزية، فلا تتبعثر علامات الترقيم والكلمات اللاتينية مثل `_unlockAll`.
- مسافة أكبر بين المودات، فلا يبدو سطر حالة مود («غير صالح — …») جزءًا من المود التالي.
- وصف مود 60 FPS لم يعد يذكر اسم ملف تقرير داخلي.

**ما اختُبر**
- دون هاتف (اختبارات آلية): اختيار الوصف واتجاه النص (10 فحوص جديدة، و2,623 فحصًا للواجهة إجمالًا). لم تُجرَّب على هاتف بهذه
  النسخة بعد. حزم المودات الحالية تبقى بوصفها العربي الوحيد حتى تُصنع من جديد بـ `tools/mods/make_packages.py` الجديد.

</div>

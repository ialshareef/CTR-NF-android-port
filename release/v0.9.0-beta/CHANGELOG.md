# Changelog 0.9.0-beta

## 0.9.0-beta (2026-12-20), public beta (community testing build)

The first release since 0.8.3-beta. It brings the launcher work done since then. **This is a community testing build,
not a stable release.**

**Name and languages**
- The app is now called **CTR port** on the home screen, with a new original icon (no game art). The package
  (`dev.ctrnf.testapp`), the app's folders, saves and settings are unchanged, so it installs over 0.8.x.
- **13 interface languages**, listed by their own names in the order of their English names: Arabic, Chinese
  (Simplified), Chinese (Traditional), English, French, German, Italian, Japanese, Korean, Polish, Portuguese,
  Russian, Spanish. Choose with **🌐** (top right) or **Settings → Language**; the first start follows the phone.
  Arabic is right to left, the rest left to right.
- Arabic and English are complete. The other eleven are **partial** (marked so in the picker): interface names are
  translated (AI-drafted, not yet reviewed by native speakers), while instructions and error messages stay in English
  until reviewed. Coverage: [tools/i18n/REPORT.md](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.0-beta/tools/i18n/REPORT.md).

**Game setup and game folders**
- A **Game setup** page: the game's state step by step (files, executable fingerprint, boot files, optional packages,
  GPU driver, shader cache), each with the button that fixes it.
- **The game runs from its own folder**, read in place through Android's folder access: nothing is copied and the
  folder is never written to. Copying into the app is still possible.
- **Edition folders:** one place each for USA and Europe, with a recommended layout `game/CTR-Port/US` and
  `game/CTR-Port/EU`. Editions are recognised from the game's files (`param.sfo` and the `eboot.bin` fingerprint),
  never from folder names, and one edition is never used in place of the other. A folder is kept only after its files
  are checked. Existing setups keep working and are filed under their edition automatically; no folder is moved,
  created or deleted.
- **Import boot files from a folder…**, and the boot files are checked against the executable they were made for.

**Touch controls**
- **Button Toggle:** one touch button with two functions (default ✕ and D-pad ▼, any pair can be chosen), switched
  with a small **⇄** control: **Tap to toggle** or **Hold to switch**, with a chosen default. The button shows its
  current function and turns amber for the second one. A press keeps its function until the finger lifts, and
  everything is released on the ☰ menu, focus loss or background, so no input stays stuck. Off by default; older
  layouts open unchanged.

**Saves**
- **Export saves to a folder…** copies the main save, its backups and the mods' saves to a folder you choose, with
  `SHA256SUMS.txt`; every copy is read back and compared. Nothing is replaced.

**Fixes**
- The slow-frame GPU diagnostic no longer crashes the game: it used to read a kind of GPU sync object that the
  Adreno driver cannot report, and a single long GPU wait (for example on the first run) could end the session.

**Tested**
- On a REDMAGIC 9 Pro (Android 16) only. Tested there: reading the game from its folder (the European copy), the folder
  permission across a reboot and its recovery after a moved folder, save export (86 files, all hashes matched on a
  PC), and the GPU diagnostic fix in a USA race (29.6 FPS mean, no crash).
- Tested **offline only** (automated tests, not yet on a phone): the 13 languages and right-to-left layout, Button
  Toggle, the edition folders and their migration, and the new name and icon.

**Known limitations**
- Europe (CUSA14876) is still **experimental**: it runs at 1080p only (about 16–23 FPS in races), because the 720p
  package exists for the USA executable only.
- The eleven partial languages show English for instructions and error messages. The in-game pause item **Exit Game**
  is always in English.
- The app cannot see the game's own pause screen, so Button Toggle keeps its current function there (it resets on the
  app's ☰ menu).
- Long play sessions (over 30 minutes of real racing) have not been tested with this build.

---

<div dir="rtl">

# سجل التغييرات 0.9.0-beta

## ‏0.9.0-beta (‏2026-12-20)، نسخة تجريبية عامة (للاختبار المجتمعي)

أول إصدار بعد 0.8.3-beta، وفيه عمل واجهة التشغيل منذ ذلك الحين. **هذه نسخة لاختبار المجتمع، وليست إصدارًا مستقرًا.**

**الاسم واللغات**
- اسم التطبيق على الشاشة الرئيسية أصبح **CTR port**، بأيقونة أصلية جديدة (بلا رسوم من اللعبة). اسم الحزمة
  (`dev.ctrnf.testapp`) ومجلدات التطبيق والحفظ والإعدادات لم تتغير، فيُثبَّت فوق 0.8.x.
- **13 لغة للواجهة** بأسمائها الأصلية، مرتبة بأسمائها الإنجليزية: العربية، والصينية (المبسطة)، والصينية (التقليدية)،
  والإنجليزية، والفرنسية، والألمانية، والإيطالية، واليابانية، والكورية، والبولندية، والبرتغالية، والروسية، والإسبانية.
  تختار من **🌐** (أعلى الشاشة) أو **الإعدادات ← اللغة**؛ وأول تشغيل يتبع لغة الهاتف. العربية من اليمين إلى اليسار،
  والبقية من اليسار إلى اليمين.
- العربية والإنجليزية كاملتان. اللغات الإحدى عشرة الأخرى **جزئية** (ومعلَّمة بذلك في القائمة): أسماء الواجهة مترجمة
  (صاغها مساعد ذكاء اصطناعي ولم يراجعها متحدثون أصليون بعد)، والتعليمات ورسائل الخطأ تبقى بالإنجليزية حتى تُراجَع.
  النسب: [tools/i18n/REPORT.md](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.0-beta/tools/i18n/REPORT.md).

**إعداد اللعبة ومجلداتها**
- صفحة **«إعداد اللعبة»**: حالة اللعبة خطوة خطوة (الملفات، وبصمة الملف التنفيذي، وملفات الإقلاع، والحزم الاختيارية،
  وتعريف الرسوم، وذاكرة الـ Shaders)، ولكل خطوة زر يصلحها.
- **تعمل اللعبة من مجلدها نفسه** وتُقرأ في مكانها عبر صلاحية المجلدات في Android: لا يُنسخ شيء ولا يُكتب في المجلد
  أبدًا. النسخ إلى التطبيق ما زال ممكنًا.
- **مجلدات النسخ:** مكان للأمريكية وآخر للأوروبية، بترتيب مقترح `game/CTR-Port/US` و`game/CTR-Port/EU`. تُعرف النسخة من
  ملفات اللعبة (`param.sfo` وبصمة `eboot.bin`) لا من أسماء المجلدات، ولا تُستعمل نسخة مكان الأخرى أبدًا. لا يُحفظ
  المجلد إلا بعد فحص ملفاته. الإعدادات الحالية تبقى تعمل وتُسجَّل تحت نسختها تلقائيًا؛ ولا يُنقل أي مجلد ولا يُنشأ ولا
  يُحذف.
- **«استيراد ملفات الإقلاع من مجلد…»**، ويُتحقق من أن ملفات الإقلاع صُنعت للملف التنفيذي نفسه.

**أزرار اللمس**
- **زر بوظيفتين:** زر لمس واحد بوظيفتين (الافتراضي ✕ و▼ في الاتجاهات، ويمكن اختيار أي زوج)، يُبدَّل بمفتاح صغير
  **⇄**: **«اللمس للتبديل»** أو **«الضغط المستمر»**، مع اختيار الوظيفة الافتراضية. يعرض الزر وظيفته الحالية ويصبح
  كهرمانيًا للوظيفة الثانية. الضغطة تحتفظ بوظيفتها حتى يُرفع الإصبع، ويُفلَت كل شيء عند قائمة ☰ أو فقد التركيز أو
  الانتقال إلى الخلفية، فلا يعلق أي زر. متوقف افتراضيًا، والتخطيطات القديمة تُفتح كما هي.

**الحفظ**
- **«تصدير الحفظ إلى مجلد…»** ينسخ الحفظ الرئيسي ونسخه الاحتياطية وحفظ المودات إلى مجلد تختاره، مع `SHA256SUMS.txt`؛
  وتُقرأ كل نسخة وتُقارن بأصلها. لا يُستبدل أي ملف.

**إصلاحات**
- تشخيص الإطارات البطيئة في الرسوم لم يعد يُسقط اللعبة: كان يقرأ نوعًا من كائنات المزامنة لا يستطيع تعريف Adreno
  الإبلاغ عنه، فكان انتظار طويل واحد للرسوم (في أول تشغيل مثلًا) ينهي الجلسة.

**ما اختُبر**
- على REDMAGIC 9 Pro (‏Android 16) فقط. اختُبر عليه: قراءة اللعبة من مجلدها (النسخة الأوروبية)، وبقاء صلاحية
  المجلد بعد إعادة التشغيل واستعادتها بعد نقل المجلد، وتصدير الحفظ (86 ملفًا، كل البصمات تطابقت على الكمبيوتر)، وإصلاح
  تشخيص الرسوم في سباق أمريكي (متوسط 29.6 إطارًا في الثانية، بلا انهيار).
- اختُبر **دون الهاتف فقط** (اختبارات آلية، لم تُجرَّب على هاتف بعد): اللغات الثلاث عشرة والاتجاه من اليمين إلى اليسار،
  والزر بوظيفتين، ومجلدات النسخ وترحيلها، والاسم والأيقونة الجديدان.

**قيود معروفة**
- النسخة الأوروبية (CUSA14876) ما زالت **تجريبية**: تعمل بدقة 1080p فقط (نحو 16–23 إطارًا في الثانية في السباقات)،
  لأن حزمة 720p موجودة للملف التنفيذي الأمريكي وحده.
- اللغات الجزئية تعرض التعليمات ورسائل الخطأ بالإنجليزية. وعنصر الإيقاف داخل اللعبة **Exit Game** بالإنجليزية دائمًا.
- لا يرى التطبيق شاشة الإيقاف الخاصة باللعبة، فيحتفظ الزر بوظيفتين بوظيفته الحالية هناك (ويعود إلى الافتراضي عند قائمة ☰).
- لم تُختبر جلسات لعب طويلة (أكثر من 30 دقيقة من السباق الفعلي) بهذا الإصدار.

</div>

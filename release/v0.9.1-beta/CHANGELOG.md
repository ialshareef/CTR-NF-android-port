# Changelog 0.9.1-beta

## 0.9.1-beta (2026-12-21), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.0-beta; settings, saves, mods and
game setup are kept.

**New icon**
- A new launcher icon for **CTR port** (adaptive, monochrome and round, in every screen density).

**European edition: 720p**
- The European edition (CUSA14876) can now use the **720p resolution** (the Performance preset), like the USA edition.
  The patch places are found in your own European executable by code signatures (each must match exactly once), never
  by copying USA addresses, and the app uses the files only for the exact executable they were made from (SHA-256).
- Make the European files once on a computer with `tools/mods/make_packages.py` from your European `eboot.bin`, and put
  the new folder `graphics-CUSA14876/` into the app's files folder ([how](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.1-beta/tools/mods/README.md)). Without them,
  Europe runs at 1080p as before. The motion-blur patch and the mods stay USA-only.
- On the test phone, a European race at 720p ran at 30 FPS with about 22 % lower GPU clock than at 1080p.

**Saves: Export Save and Import / Restore Save**
- **Saves → Export and restore a save**: for each edition, **Export Save** copies that edition's save and its backups
  to any folder you choose, in a new folder `CTR-port-Save-Backup-<date>` with a manifest (edition, date, app version,
  every file's size and SHA-256). Every copy is read back and compared.
- **Import / Restore Save** reads such a folder, checks every file, refuses a backup of the other edition or a damaged,
  incomplete or unknown one, and shows its details before asking you. Your current save is backed up first (as a manual
  backup on the same page), and if anything fails your previous save stays.
- The earlier **Export saves to a folder…** (everything at once) is still there. Its folders cannot be restored with
  the new button (they have no manifest).

**Fixes**
- Arabic: the test save path was shown garbled; the European edition was described as "untested".
- Game setup no longer says the app holds an internal copy when the game runs from its own folder and no copy exists.

**Tested**
- On the REDMAGIC 9 Pro: the European edition from its own folder at 1080p (30 FPS, no crash in the race intro) and at
  720p (a test build with the same code), Button Toggle, the 13-language picker and the Arabic layout, and moving both
  editions into `game/CTR-Port/US` and `EU` with the app recognising them.
- This build, installed over 0.9.0-beta on the same phone: settings, saves, mods and game folders kept (112 files
  identical); the new icon on the home screen; Export Save (USA: 37 files, every fingerprint matched again on the phone);
  Import / Restore Save refusing the USA backup for the European edition and showing a valid backup's details (not
  restored). Also covered by automated tests (43 save checks, 21 European resolution checks).

**Known limitations**
- Europe is still **experimental** (one phone). The eleven partial languages show English for instructions and errors;
  **Exit Game** in the pause menu is always English. Long sessions (over 30 minutes) are not tested with this build.

---

<div dir="rtl">

## ‏0.9.1-beta (‏2026-12-21)، نسخة تجريبية عامة (للاختبار المجتمعي)

**هذه نسخة لاختبار المجتمع، وليست إصدارًا مستقرًا.** تُثبَّت فوق 0.9.0-beta، وتبقى الإعدادات والحفظ والمودات وإعداد اللعبة.

**أيقونة جديدة**
- أيقونة تشغيل جديدة لـ **CTR port** (متكيفة وأحادية اللون ودائرية، بكل كثافات الشاشة).

**النسخة الأوروبية: دقة 720p**
- يمكن للنسخة الأوروبية (CUSA14876) الآن استعمال **دقة 720p** (إعداد «الأداء») مثل الأمريكية. تُحدَّد مواضع الرقعة في ملفك
  التنفيذي الأوروبي نفسه ببصمات الكود (يجب أن تطابق كل منها مرة واحدة)، لا بنسخ عناوين الأمريكية، ولا يستعمل التطبيق الملفات إلا
  للملف التنفيذي الذي صُنعت منه بالضبط (SHA-256).
- اصنع ملفات الأوروبية مرة واحدة على الكمبيوتر بـ `tools/mods/make_packages.py` من `eboot.bin` الأوروبي، وضع المجلد الجديد
  `graphics-CUSA14876/` في مجلد ملفات التطبيق ([الطريقة](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.1-beta/tools/mods/README.md)). بدونها تعمل الأوروبية بدقة 1080p كما كانت.
  رقعة ضبابية الحركة والمودات تبقى للأمريكية فقط.
- على هاتف الاختبار جرى سباق أوروبي بدقة 720p عند 30 إطارًا بتردد رسوم أقل بنحو 22% من 1080p.

**الحفظ: تصدير الحفظ واستيراده / استعادته**
- **الحفظ ← تصدير الحفظ واستعادته**: لكل نسخة، **«تصدير الحفظ»** ينسخ حفظ تلك النسخة ونسخه الاحتياطية إلى أي مجلد تختاره، داخل
  مجلد جديد `CTR-port-Save-Backup-<التاريخ>` مع قائمة (النسخة، التاريخ، إصدار التطبيق، حجم كل ملف وبصمته SHA-256)، وتُقرأ كل
  نسخة ثانيةً وتُقارن.
- **«استيراد / استعادة الحفظ»** يقرأ مجلدًا كهذا ويتحقق من كل ملف، ويرفض نسخة النسخة الأخرى أو التالفة أو الناقصة أو المجهولة،
  ويعرض تفاصيلها قبل أن يسألك. يُحفظ حفظك الحالي أولًا (نسخة يدوية في الصفحة نفسها)، وإن فشل شيء يبقى حفظك السابق.
- «تصدير الحفظ إلى مجلد…» السابق (كل شيء دفعة واحدة) باقٍ، ولا تُستعاد مجلداته بالزر الجديد (لا قائمة فيها).

**إصلاحات**
- بالعربية: كان مسار حفظ الاختبار يظهر مشوّهًا، وكانت النسخة الأوروبية توصف بأنها «غير مختبرة».
- لم يعد «إعداد اللعبة» يقول إن في التطبيق نسخة داخلية عندما تعمل اللعبة من مجلدها ولا توجد نسخة.

**ما اختُبر**
- على REDMAGIC 9 Pro: الأوروبية من مجلدها بدقة 1080p (30 إطارًا، بلا انهيار في مقدمة السباق) وبدقة 720p (نسخة اختبار بالكود
  نفسه)، والزر بوظيفتين، وقائمة اللغات الثلاث عشرة والواجهة العربية، ونقل النسختين إلى `game/CTR-Port/US` و`EU` مع تعرّف التطبيق عليهما.
- هذه النسخة مثبتة فوق 0.9.0-beta على الهاتف نفسه: بقيت الإعدادات والحفظ والمودات ومجلدات اللعبة (112 ملفًا متطابقة)، وظهرت
  الأيقونة الجديدة على الشاشة الرئيسية، ونجح «تصدير الحفظ» (الأمريكية: 37 ملفًا، طابقت كل البصمات من جديد على الهاتف)، ورفض
  «استيراد / استعادة الحفظ» النسخة الأمريكية للنسخة الأوروبية، وعرض تفاصيل نسخة سليمة (دون استعادة). وتغطيها أيضًا اختبارات آلية
  (43 فحصًا للحفظ، و21 لدقة الأوروبية).

**قيود معروفة**
- الأوروبية ما زالت **تجريبية** (هاتف واحد). اللغات الإحدى عشرة الجزئية تعرض الإرشادات والأخطاء بالإنجليزية، و**Exit Game** في
  قائمة الإيقاف بالإنجليزية دائمًا. الجلسات الطويلة (أكثر من 30 دقيقة) لم تُختبر بهذه النسخة.

</div>

# Changelog 0.8-beta

## 0.8-beta (2026-12-15), public beta

**Language**
- The launcher, the touch controls editor and the in-game menu are in **English or Arabic**:
  - one button switches the language;
  - Arabic is laid out right to left, English left to right;
  - the choice is saved and kept by Restore Defaults.

**App updates**
- New **About** page: installed version, latest version (Beta or Stable as published), update status, **Check for
  Updates**.
- A light check at start (it can be turned off). When a newer version exists: **Update Now / Later / Release Notes**.
- Downloads come only from this repository's GitHub Releases, with progress and Cancel. Each download is checked for:
  - size;
  - SHA-256 (`update.json` / `SHA256SUMS.txt`);
  - package name;
  - a newer version code;
  - Android version;
  - the signing key.
- Installed through Android's own installer, with your confirmation. Never automatic; never a downgrade; settings,
  saves, mods and drivers are kept. Offline, the launcher opens normally.
- New permissions: internet and network state (updates only), and "install packages" (to hand the update to Android's
  installer).

**In the game**
- **👆 Hide controls** at the top centre hides the touch controls; the gamepad keeps working, ☰ stays. Remembered.
- **Device indicators**:
  - FPS, device (surface), battery, CPU and GPU temperatures, RAM, the game's memory;
  - real readings only, N/A when a sensor can't be read;
  - coloured green / white / orange / red, with limits taken from the phone's own thermal trip points, and hysteresis;
  - tap them for the legend; turn them off in Settings → Performance.

**Region**
- The Play page says how the region was detected: `param.sfo`, plus the executable's SHA-256 for USA 1.21.
- **Change region…** sets it by hand when the files don't say. A manual choice never overrides files that name a known
  edition.

**Docs**
- New guides in English and Arabic: Mods, Graphics settings, Touch controls, GPU driver installation.

---

<div dir="rtl">

# سجل التغييرات 0.8-beta

## ‏0.8-beta (‏2026-12-15)، نسخة تجريبية عامة

**اللغة**
- واجهة التشغيل ومحرر أزرار اللمس وقائمة اللعبة **بالعربية أو الإنجليزية**:
  - زر واحد يبدّل اللغة؛
  - العربية من اليمين إلى اليسار، والإنجليزية من اليسار إلى اليمين؛
  - يُحفظ الاختيار، ولا تمسحه استعادة الإعدادات الافتراضية.

**تحديثات التطبيق**
- صفحة **حول** جديدة: الإصدار المثبت، وأحدث إصدار (Beta أو Stable كما نُشر)، وحالة التحديث، وزر **التحقق من التحديثات**.
- تحقق خفيف عند الفتح (يمكن إيقافه). إن وُجد إصدار أحدث تظهر نافذة: **تحديث الآن / لاحقًا / ملاحظات الإصدار**.
- التنزيل من إصدارات هذا المستودع على GitHub فقط، مع شريط تقدم وزر إلغاء. يُتحقق في كل تنزيل من:
  - الحجم؛
  - بصمة SHA-256 (`update.json` / `SHA256SUMS.txt`)؛
  - اسم الحزمة؛
  - رقم إصدار أحدث؛
  - إصدار Android؛
  - مفتاح التوقيع.
- التثبيت عبر مثبّت Android نفسه وبتأكيدك. لا شيء تلقائي، ولا رجوع إلى إصدار أقدم، وتبقى الإعدادات والحفظ والمودات والتعريفات. دون إنترنت تفتح الواجهة عادةً.
- صلاحيات جديدة: الإنترنت وحالة الشبكة (للتحديثات فقط)، و«تثبيت الحزم» (لتسليم التحديث إلى مثبّت Android).

**داخل اللعبة**
- **👆 إخفاء الأزرار** في أعلى المنتصف يخفي أزرار اللمس، وتبقى يد التحكم تعمل ويبقى ☰. يُحفظ الاختيار.
- **مؤشرات الجهاز**:
  - FPS، وحرارة الجهاز (السطح) والبطارية وCPU وGPU، وRAM، وذاكرة اللعبة؛
  - قراءات حقيقية فقط، وN/A إن تعذرت قراءة حساس؛
  - ألوان أخضر / أبيض / برتقالي / أحمر، بحدود من نقاط التقييد الحراري للهاتف نفسه، مع منع التذبذب؛
  - المسها لعرض معنى الألوان، وأوقفها من الإعدادات ← الأداء.

**المنطقة**
- تذكر صفحة اللعب طريقة اكتشاف المنطقة: من `param.sfo`، ومعه بصمة SHA-256 لملف التشغيل في النسخة الأمريكية 1.21.
- **تغيير المنطقة…** يحددها يدويًا حين لا تحددها الملفات، ولا يتجاوز الاختيار اليدوي ملفات تحدد نسخة معروفة.

**التوثيق**
- أدلة جديدة بالعربية والإنجليزية: المودات، وإعدادات الرسوم، وأزرار اللمس، وتثبيت تعريف الرسوم.

</div>

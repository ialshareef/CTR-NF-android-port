<div dir="rtl">

# التثبيت

[English](../en/INSTALLATION.md) · **العربية**

## المتطلبات

| | |
|---|---|
| الهاتف | معالج **Snapdragon بمعالج رسوم Adreno 7xx**. الهاتف الوحيد المختبر هو REDMAGIC 9 Pro (‏Adreno 750). معالجات الرسوم الأخرى لم تُختبر، ولا يُتوقع أن تعمل Mali وPowerVR مع تعريف Turnip المدمج. |
| Android | الإصدار 11 أو أحدث، 64-bit |
| المساحة | قرابة 23 GB متاحة (اللعبة 22 GB، وملفات الإقلاع 62 MB) |
| الكمبيوتر | مرة واحدة فقط، لتجهيز الملفات: OCTR Nitro-Fueled للكمبيوتر، ونسختك من اللعبة، وأداة `adb` |
| نسختك من اللعبة | *CTR Nitro-Fueled* لجهاز PS4، الأمريكية **CUSA13795**، مدموج معها تحديث **1.21** |
| التبريد | اللعبة ثقيلة. عند دقة 1080p ترتفع حرارة سطح الهاتف قرابة 2°C في الدقيقة. للجلسات الطويلة استخدم إعداد **«موفّر 900p»**، الذي استهلك طاقة أقل بنسبة 26% من 1080p في اختبارنا. |

## 1) تثبيت التطبيق

1. نزّل `CTR-NF-Android-0.7-beta.apk` من [صفحة الإصدارات](https://github.com/ialshareef/CTR-NF-android-port/releases).
2. (اختياري) تحقق من بصمة الملف: `certutil -hashfile CTR-NF-Android-0.7-beta.apk SHA256` على Windows، أو
   `sha256sum` على Linux وmacOS. يجب أن تطابق `SHA256SUMS.txt`.
3. ثبّته: إما بفتحه على الهاتف والسماح بالتثبيت من هذا المصدر، أو من الكمبيوتر:
   `adb install -r CTR-NF-Android-0.7-beta.apk`
4. افتح التطبيق **مرة واحدة** ثم أغلقه. هذا ينشئ المجلد `Android/data/dev.ctrnf.testapp/files/`.

**التحديث من 0.5 أو 0.6:** ثبّت الإصدار الجديد فوق القديم (`adb install -r` أو بفتح الملف)، وتبقى ملفاتك وحفظك كما هي.
الإصدار 0.7 موقّع بمفتاح الإصدار الخاص بالمشروع، ويحمل إثباتًا بأنه يخلف مفتاح الاختبار القديم ([التفاصيل](SIGNING.md)).
**لا تلغِ التثبيت لتحدّث أبدًا:** إلغاء التثبيت يحذف مجلد التطبيق كله، ومعه اللعبة والحفظ.

## 2) تجهيز ملفات اللعبة (على الكمبيوتر، مرة واحدة)

كل الملفات تأتي من نسختك أنت:

1. **مجلد اللعبة:** نسختك المفكوكة من CUSA13795 بعد دمج تحديث 1.21، أي المجلد الذي فيه `eboot.bin` و`sce_sys/`.
2. **ملفات الإقلاع:** شغّل **OCTR Nitro-Fueled للكمبيوتر** مرة واحدة على النسخة نفسها حتى تظهر القائمة، ثم أغلقه. بعدها
   انسخ من مجلده:
   - `out/boot-cache/CUSA13795/<رقم طويل>/boot-linked.bin`
   - `out/import_names.txt`
   - `out/content.bin` (ويسجّل أيضًا المحتوى الإضافي الذي تملكه، [انظر الدليل](USER_GUIDE.md#المحتوى-الإضافي))
3. **(اختياري) الدقات والمودات:** من هذا المستودع:
   `python3 tools/mods/make_packages.py /path/to/game/eboot.bin OUT --octr <OCTR checkout>`
   ينتج هذا المجلدين `OUT/mods` و`OUT/graphics`. من دونهما تعمل اللعبة بدقة 1080p فقط وبلا مودات. الأداة ترفض أي
   نسخة غير الأمريكية.

## 3) نسخ الملفات إلى الهاتف

```
adb push <مجلد اللعبة>/.  /sdcard/Android/data/dev.ctrnf.testapp/files/game/
adb shell mkdir -p /sdcard/Android/data/dev.ctrnf.testapp/files/boot
adb push boot-linked.bin import_names.txt content.bin /sdcard/Android/data/dev.ctrnf.testapp/files/boot/
adb push OUT/mods OUT/graphics /sdcard/Android/data/dev.ctrnf.testapp/files/        (اختياري)
```

الشكل النهائي:

```
Android/data/dev.ctrnf.testapp/files/
  game/   eboot.bin, sce_sys/, ...   (22 GB)
  boot/   boot-linked.bin, import_names.txt, content.bin
  mods/ graphics/                    (اختياري)
```

## 4) أول تشغيل

افتح التطبيق. صفحة **«اللعب»** تعرض حالة كل ملف: ملفات اللعبة، والإصدار، والمنطقة، وملفات الإقلاع، والتعريف. عندما
تصبح كلها خضراء اضغط **PLAY**. أول تشغيل يستغرق قرابة 40 ثانية حتى تظهر الصورة. إذا كان شيء ناقصًا يذكره زر PLAY
نفسه، وصفحة **الأدوات ← التحقق من الملفات** تعرض كل ملف على حدة.

</div>

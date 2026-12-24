# Changelog 1.2.1

## 1.2.1 (2026-12-24)

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.2.0 and earlier versions; settings, saves, mods, touch layouts and game
setup are kept. Fixes only, no new game features. What is new since 1.2.0:

- **Picture:** the HUD, smoke and particles no longer vanish or scramble for one picture now and then. In recordings at 720p and 30 FPS: none in
  25 minutes with the fix, 31 in 21 minutes without it. The cause is narrowed down, not found to the line: the renderer now records its work
  on one thread instead of two. Not measured at 45 or 60 FPS or above 720p, where it may cost some speed.
- **Saves:** a restore cut short (the phone turned off) is put right when the app opens and before the game starts, not only on the Saves page;
  before, the game could have begun a new save. Restoring a backup changes the save and its details together or not at all, and a backup is
  compared with the save before it counts. Tried on the phone with a made-up save only.
- **Updates:** a stable version is offered only stable updates unless you turn on **Offer beta versions too**; beta.10 counts as newer than beta.9;
  a file already downloaded is found again. Installing an update from inside the app would have closed it on Android 11 and 12: corrected,
  not tried on such a phone.
- Turning the phone no longer loses a download, a check or the message of a finished backup.
- The start screen no longer waits for the storage that holds the game folder.
- Diagnostics to copy leave out where your game folders are.

Full list: [CHANGELOG](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.2.1/docs/en/CHANGELOG.md).

---

<div dir="rtl">

## ‏1.2.1 (‏2026-12-24)

**اختُبر على طراز هاتف واحد فقط (REDMAGIC 9 Pro).** يُثبَّت فوق 1.2.0 وما قبله، وتبقى الإعدادات والحفظ والمودات وتخطيطات اللمس وإعداد اللعبة.
إصلاحات فقط، بلا مزايا جديدة في اللعبة. الجديد منذ 1.2.0:

- **الصورة:** عدّادات الشاشة والدخان والمؤثرات لم تعد تختفي أو تتشوّه لصورة واحدة بين حين وآخر. في تسجيلات بدقة 720p و30 إطارًا: لا شيء في 25 دقيقة
  مع الإصلاح، و31 مرة في 21 دقيقة بدونه. حُصر السبب ولم يُعرف السطر نفسه: صار برنامج الرسم يسجّل عمله على مسار واحد بدل اثنين. لم يُقس على
  45 أو 60 إطارًا ولا فوق 720p، وقد يكلّف هناك بعض السرعة.
- **الحفظ:** الاستعادة التي انقطعت (انطفأ الهاتف) تُصلَح عند فتح التطبيق وقبل بدء اللعبة، لا من صفحة الحفظ وحدها؛ وكان يمكن للعبة أن تبدأ حفظًا
  جديدًا. استعادة النسخة تغيّر الحفظ وبياناته معًا أو لا تغيّر شيئًا، ولا تُعتمد نسخة احتياطية قبل مطابقتها للحفظ. جُرّب على الهاتف بحفظ مصطنع فقط.
- **التحديثات:** النسخة المستقرة لا تُعرض عليها إلا التحديثات المستقرة ما لم تفعّل **عرض الإصدارات التجريبية أيضًا**؛ و beta.10 أحدث من beta.9؛
  والملف المنزَّل سابقًا يُعثر عليه من جديد. وكان تثبيت التحديث من داخل التطبيق سيغلقه على Android 11 و12: صُحّح، ولم يُجرَّب على هاتف كهذا.
- تدوير الهاتف لا يُضيع التنزيل ولا التحقق ولا رسالة نسخة احتياطية انتهت.
- شاشة البداية لا تنتظر وحدة التخزين التي فيها مجلد اللعبة.
- معلومات التشخيص المنسوخة لا تذكر أماكن مجلدات لعبتك.

القائمة الكاملة: [سجل التغييرات](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.2.1/docs/ar/CHANGELOG.md).

</div>

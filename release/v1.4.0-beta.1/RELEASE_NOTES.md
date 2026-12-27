## CTR port 1.4.0 Beta 1 (pre-release)

> **English** first · العربية أدناه

**This is a beta for testing, not a stable release.** If you just want to play, stay on [1.3.0](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.3.0).

> [!WARNING]
> **This beta replaces 1.3.0. It cannot be installed beside it**, because both have the same package ID (`dev.ctrnf.testapp`).
>
> **Going back can erase your data.** Android refuses 1.3.0 over this beta, so you may have to uninstall the app first. Uninstalling can delete everything the app keeps: saves, settings, mods, added drivers and touch layouts. **Before you install, use Export Save on the Saves & Mods page and keep that folder outside the app.**

You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795** or Europe **CUSA14876**). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

### What's new since 1.3.0
- **Game language:** the game's own texts and voices can have another language than the app (**Settings → Game language**). Europe: English, French, German, Spanish, Italian and Arabic. USA: English, French, Spanish and Portuguese. It stays English until you choose.
- **Added tracks on the European game:** some tracks count on files the European edition keeps elsewhere, and never finished loading. The app now takes those files from your own game. This was seen with **two tracks only**: Neo Bowser City, which now loads on the test phone, and Baku Christmas, tried on OCTR's PC version only. Baku's files are locked, so this app refuses it.
- **Neo Bowser City 1.3.1** can be left without the game stopping. See its limits below.
- **A load that will not finish says so:** it names the mod and the missing file, and offers Exit Game or Wait.
- **Clearer about mods:** a mod with missing files is marked, and tracks locked for OCTR's PC version are refused with that reason.
- **Another edition in the same folder** is noticed by itself. Nothing is moved.

The game's own part (loader, graphics, Turnip) is the same as in 1.3.0. Details: [mods guide](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.1/docs/en/MODS_GUIDE.md) · [changelog](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.1/docs/en/CHANGELOG.md).

### Limits of the Neo Bowser City fix
- It works for **one version of the track only (1.3.1)**, on USA or Europe 1.21. Any other version of the track is not changed.
- If the app finds anything different from what it expects, or another mod changes the same place, it leaves the fix out. The game still starts, but leaving the track may then stop it. **Only the log says so.**
- What was tried: loaded and left twice in one session, on the European edition, with the kart standing at the start. **The track was not driven.**
- The track also carries other versions of 177 of the game's files. OCTR's notes say these caused crashes after repeated races. This app does not change that.
- The European edition needs about 210 MB more storage while the track is on, and at least 700 MB free to make those files.

### Testing status
One phone only: REDMAGIC 9 Pro (Adreno 750), Android 16. With this exact APK:
- Installed over 1.3.0 by cable. Saves, settings and mods were unchanged.
- The main pages were opened by touch, and the list of game languages.
- European edition with a test save, at 720p and about 30 FPS: a short race on Crash Cove in Arabic, not finished, and the Neo Bowser City test above. An added Turnip T30 driver was in use.
- All 50 groups of launcher tests passed.

**Not tested:**
- A whole race to the finish on any track, and repeated races or a long session.
- Any other added track on a phone.
- The USA edition with this APK. Added tracks and the Neo Bowser City fix were checked for it on a computer only.
- Neo Bowser City with the bundled driver in this build.
- Starting with PLAY, and choosing a game language and then playing, in this build. Both were tried in an earlier test app.
- Game languages other than English and Arabic on a phone.
- The Wait button of the new loading message.
- A new install, and updating from inside the app.
- Other phones, other graphics chips and a real controller.
- The app's texts in eleven languages are AI-drafted and not reviewed by native speakers.

### Other known limitations
- A mod may put program code into the game. The app's checks show that it fits your game, not that it is harmless. Turn on only what you trust.
- Shader mods, mods that need another mod and `.xml` patches are not supported. Two tracks, or two mods that change the same part, cannot be on together.
- Online play is not available.
- The limits of [1.3.0](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.3.0) still apply.

### Install
1. **Export your save** (Saves & Mods → Export Save) and keep the folder outside the app.
2. Download `CTR-NF-Android-1.4.0-beta.1.apk` and install it **over** your current version. **Don't uninstall.**
3. The app shows the version as **1.4.0-beta.1** (44).

An older version may also offer this beta as an update. Choose **Later** to stay where you are.

### Please report
- [Crashes or performance problems](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=crash_performance.yml) · [Compatibility issues and other forms](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose)
- For a track, give its name, version and link, your game edition, and whether you finished the race. Never attach game files or saves.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.4.0-beta.1.apk`: `2570c21349dad59597f137e7e199d2d67b593a009cc48e9b5ecd260ca810c049`
- `CTR-NF-Android-1.4.0-beta.1-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `53ef54f11bb3877ca3912f08d940419bd619b521749caf1b633dcceb69a46f35`
- **Source commit:** [`c19d76a38562ec1e1075db8b7bb8f0b1a8783359`](https://github.com/ialshareef/CTR-NF-android-port/commit/c19d76a38562ec1e1075db8b7bb8f0b1a8783359). The source archive holds exactly this commit's files. The tag `v1.4.0-beta.1` points to a later commit, which adds only these notes, the release data, the test evidence and a change to the project's own announcements. The app is the same.
- Package `dev.ctrnf.testapp`, versionCode 44. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as 1.3.0.

---

<div dir="rtl">

## ‏CTR port ‏1.4.0 Beta 1 — نسخة تجريبية

**هذه نسخة تجريبية للاختبار، وليست إصدارًا مستقرًا.** إن كنت تريد اللعب فقط فابقَ على [1.3.0](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.3.0).

**⚠️ هذه النسخة تحل محل 1.3.0 ولا تُثبَّت بجانبها**، لأن لهما معرّف الحزمة نفسه (`dev.ctrnf.testapp`).

**⚠️ الرجوع قد يمسح بياناتك.** يرفض Android تثبيت 1.3.0 فوق هذه النسخة، فقد تضطر إلى حذف التطبيق أولًا. وقد يمسح الحذف كل ما يحفظه التطبيق: الحفظ والإعدادات والمودات والتعريفات المضافة وتخطيطات اللمس. **قبل التثبيت صدّر حفظك من صفحة «الحفظ والمودات»، واحتفظ بالمجلد خارج التطبيق.**

تحتاج نسختك القانونية من CTR Nitro-Fueled لجهاز PS4 بالتحديث **1.21** (الأمريكية **CUSA13795** أو الأوروبية **CUSA14876**). التطبيق لا يحتوي ملفات اللعبة ولا يحمّلها. المشروع غير مرتبط بـ Activision أو Beenox أو Sony.

### الجديد منذ 1.3.0
- **لغة اللعبة:** يمكن أن تكون نصوص اللعبة وأصواتها بلغة غير لغة التطبيق (**الإعدادات ← لغة اللعبة**). الأوروبية: الإنجليزية والفرنسية والألمانية والإسبانية والإيطالية والعربية. الأمريكية: الإنجليزية والفرنسية والإسبانية والبرتغالية. وتبقى الإنجليزية حتى تختار.
- **المضامير المضافة على النسخة الأوروبية:** تعتمد بعض المضامير على ملفات تضعها الأوروبية في مكان آخر، فلم يكن تحميلها ينتهي. صار التطبيق يأخذ هذه الملفات من لعبتك أنت. شوهد ذلك في **مضمارين فقط**: Neo Bowser City الذي صار يُحمَّل على هاتف الاختبار، وBaku Christmas الذي جُرّب على نسخة OCTR للحاسوب فقط. ملفات Baku مقفلة، فيرفضه هذا التطبيق.
- **Neo Bowser City 1.3.1** يمكن الخروج منه دون توقف اللعبة. حدود ذلك أدناه.
- **التحميل الذي لن ينتهي يُعلن ذلك:** تذكر الرسالة المود والملف الناقص، وتعرض الخروج أو الانتظار.
- **وضوح أكثر في المودات:** يُعلَّم المود الذي تنقصه ملفات، وتُرفض المضامير المقفلة لنسخة OCTR للحاسوب مع ذكر السبب.
- **تغيّر نسخة اللعبة في المجلد نفسه** يلاحظه التطبيق وحده، ولا يُنقل شيء.

جزء اللعبة نفسه (المشغّل والرسوم وTurnip) هو نفسه في 1.3.0. التفاصيل: [دليل المودات](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.1/docs/ar/MODS_GUIDE.md) · [سجل التغييرات](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.1/docs/ar/CHANGELOG.md).

### حدود إصلاح Neo Bowser City
- يعمل مع **إصدار واحد من المضمار فقط (1.3.1)**، على النسخة الأمريكية أو الأوروبية 1.21. ولا يتغير شيء في أي إصدار آخر منه.
- إن وجد التطبيق شيئًا غير ما يتوقعه، أو غيّر مود آخر الموضع نفسه، ترك الإصلاح. تبدأ اللعبة، لكن الخروج من المضمار قد يوقفها حينها. **ولا يُذكر ذلك إلا في السجل.**
- ما جُرّب: تحميل المضمار والخروج منه مرتين في جلسة واحدة على النسخة الأوروبية، والسيارة واقفة عند البداية. **لم يُقَد المضمار.**
- يحمل المضمار أيضًا نسخًا أخرى من 177 ملفًا من ملفات اللعبة. تقول ملاحظات OCTR إنها سببت توقفًا بعد سباقات متكررة، وهذا التطبيق لا يغيّر ذلك.
- تحتاج النسخة الأوروبية نحو 210 م.ب إضافية ما دام المضمار مفعّلًا، و700 م.ب فارغة على الأقل لصنع هذه الملفات.

### حالة الاختبار
هاتف واحد فقط: REDMAGIC 9 Pro ‏(Adreno 750)، ‏Android 16. بهذا الملف نفسه:
- ثُبّت فوق 1.3.0 بالكيبل، ولم تتغير ملفات الحفظ ولا الإعدادات ولا المودات.
- فُتحت الصفحات الرئيسية باللمس، وقائمة لغات اللعبة.
- النسخة الأوروبية بحفظ تجريبي، بدقة 720p ونحو 30 إطارًا: سباق قصير غير مكتمل على خليج كراش بالعربية، واختبار Neo Bowser City أعلاه. وكان تعريف Turnip T30 المضاف مستعملًا.
- نجحت مجموعات اختبار الواجهة الـ50 كلها.

**لم يُختبر:**
- سباق كامل حتى خط النهاية على أي مضمار، والسباقات المتكررة أو الجلسات الطويلة.
- أي مضمار مضاف آخر على الهاتف.
- النسخة الأمريكية بهذا الملف. فُحصت لها المضامير المضافة وإصلاح Neo Bowser City على الحاسوب فقط.
- Neo Bowser City بالتعريف المدمج في هذه النسخة.
- البدء بزر «العب»، واختيار لغة اللعبة ثم اللعب بها، في هذه النسخة. جُرّب الاثنان في تطبيق اختبار سابق.
- لغات اللعبة غير الإنجليزية والعربية على الهاتف.
- زر «انتظر» في رسالة التحميل الجديدة.
- التثبيت الجديد، والتحديث من داخل التطبيق.
- الهواتف ومعالجات الرسوم الأخرى، ويد تحكم حقيقية.
- نصوص التطبيق في إحدى عشرة لغة صاغها الذكاء الاصطناعي ولم يراجعها متحدثون أصليون.

### قيود أخرى معروفة
- قد يُدخل المود شيفرة برمجية إلى اللعبة. فحص التطبيق يثبت أنه يناسب لعبتك، لا أنه غير ضار. فعّل ما تثق به فقط.
- مودات التظليل، وما يحتاج مودًا آخر، وملفات `.xml` غير مدعومة. ولا يجتمع مضماران، ولا مودان يغيّران الجزء نفسه.
- اللعب عبر الإنترنت غير متاح.
- قيود [1.3.0](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.3.0) ما زالت قائمة.

### التثبيت
1. **صدّر حفظك** من صفحة «الحفظ والمودات»، واحتفظ بالمجلد خارج التطبيق.
2. حمّل `CTR-NF-Android-1.4.0-beta.1.apk` وثبّته **فوق** إصدارك الحالي. **لا تلغِ التثبيت.**
3. يظهر رقم الإصدار في التطبيق **1.4.0-beta.1** (44).

قد يعرض إصدارك الحالي هذه النسخة كتحديث. اختر **لاحقًا** للبقاء عليه.

### أبلغنا
- [توقف أو مشكلة أداء](https://github.com/ialshareef/CTR-NF-android-port/issues/new?template=crash_performance.yml) · [مشكلات التوافق وبقية النماذج](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose)
- في بلاغ عن مضمار اذكر اسمه وإصداره ورابطه ونسخة لعبتك، وهل أكملت السباق. لا ترفق ملفات اللعبة أو الحفظ أبدًا.

### الملفات والبصمات
البصمات أعلاه في القسم الإنجليزي وفي `SHA256SUMS.txt`.

</div>

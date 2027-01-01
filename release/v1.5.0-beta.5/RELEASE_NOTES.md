## CTR port 1.5.0 Beta 5: extracted games work as they are, no merging

> **English** first · العربية أدناه

Setting up the game takes fewer steps in this beta: if you extracted your own copy on a computer, the app takes the folders as they are. **If you have the base game and update 1.21 in two folders, please try it** and tell us how it went.

**This is a beta, not a stable release.** If you just want to play, stay on [1.4.1](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.4.1).

> [!WARNING]
> **This beta replaces the version you have** (same package, `dev.ctrnf.testapp`). **Going back to 1.4.1 can erase your data:** Android refuses an older version over a newer one, so you may have to uninstall first, and that can delete saves, settings, mods and drivers. **Before you install, use Export Save on the Saves & Mods page and keep that folder outside the app.**

You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21**, merged or in a folder of its own (USA **CUSA13795** or Europe **CUSA14876**). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

### What's new
- **No merging needed.** Keep the base game and update 1.21 in two folders, put both in one folder, and choose that one. The app reads the update over the base game.
- **PS4 PKG Tool's folders work as they are.** Choose the folder that holds both `Image0` and `Sc0`.
- **Nothing is copied or changed,** so it takes no extra space on the phone.
- **Clearer messages** when the folder holds only a PKG file, when the update is missing, and when you chose `Image0` by itself. The app does not open PKG files: extract your own copy on a computer first.

A merged folder works as before, and a game you already added stays added.

### Testing status
- **This exact APK:** installed over a test build on one phone (REDMAGIC 9 Pro, Android 16), with saves and settings unchanged. The European edition in one merged folder started and opened a race.
- **Tried in a test build on that phone, European edition:** the base game as `Image0` and `Sc0` with the update in a second folder. The app read them as version 1.21 and the game started to its title screen. We made those folders by splitting a merged copy.
- **Not tested:** a race from separate folders, folders made by PS4 PKG Tool itself, the USA edition with this version, a race to the finish, a multiplayer room with this version, and other phones.

### Known limitations
- **We are looking for a short flash of the picture** that was seen during a race after changing to 480p or 360p. We could not make it happen again. If you see it, tell us the resolution and the FPS.
- **The right jump button covers part of the boost gauge beside the map.** You can move it in the button editor.
- **CPU usage is the game's share of all cores together,** not the whole phone's: Android does not let apps read that. The CPU clock is the fastest core's.
- **GPU usage and clock need a phone that lets apps read them.** They work on the Adreno 750 we tried; elsewhere they may show N/A.
- **60 FPS is experimental, for short sessions.** The phone heats quickly, and in earlier tests at 480p a GPU error stopped 3 of 17 sessions of the European edition. Go back to 30 FPS if that happens.
- **Rooms always run at 30 FPS,** and everybody in one needs the same version.

### Install
1. **Export your save** (Saves & Mods → Export Save) and keep the folder outside the app.
2. Download `CTR-NF-Android-1.5.0-beta.5.apk` and install it **over** your current version. **Don't uninstall.**
3. The app shows **1.5.0-beta.5** (98).

Guides: [Which folders the app takes](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.5/docs/en/INSTALLATION.md#which-folders-the-app-takes) · [Troubleshooting](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.5/docs/en/TROUBLESHOOTING.md)

### Tell us how it went
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phone, the game's region, the resolution and the FPS. **It worked** is just as useful. Never send game files, saves, an IP address or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.5.0-beta.5.apk`: `d3b7fc545605ab7a9159fb3ffb0a41854d67ca60051e9076aed073623f90dd66`
- `CTR-NF-Android-1.5.0-beta.5-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `e6baf10c829bca87fa02780e53e9a5f62f8ab2c833e581b93d4869ec6a24f941`
- **Source commit:** [`5d9f0ec00fd8447147df5218d3ffc54631f4aa09`](https://github.com/ialshareef/CTR-NF-android-port/commit/5d9f0ec00fd8447147df5218d3ffc54631f4aa09). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes and the release data.
- Package `dev.ctrnf.testapp`, versionCode 98. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port 1.5.0 Beta 5: اللعبة المستخرجة تعمل كما هي دون دمج

إعداد اللعبة أقصر في هذه النسخة: إن استخرجت نسختك على كمبيوتر فالتطبيق يقبل المجلدات كما هي. **إن كانت عندك اللعبة الأساسية وتحديث 1.21 في مجلدين فجرّبها** وأخبرنا بالنتيجة.

**هذه نسخة تجريبية.** إن أردت اللعب فقط فابقَ على 1.4.1. **قبل التثبيت صدّر حفظك** من صفحة الحفظ والمودات واحتفظ به خارج التطبيق، لأن الرجوع إلى 1.4.1 قد يمحو بياناتك. ثبّتها **فوق** نسختك الحالية ولا تحذف التطبيق.

- **لا حاجة إلى الدمج:** ضع اللعبة الأساسية وتحديث 1.21 في مجلدين داخل مجلد واحد، ثم اختر ذلك المجلد. يقرأ التطبيق التحديث فوق اللعبة الأساسية.
- **مجلدات أداة PS4 PKG Tool تعمل كما هي:** اختر المجلد الذي يضم `Image0` و`Sc0` معًا.
- **لا يُنسخ شيء ولا يتغير،** فلا تحتاج إلى مساحة إضافية على الهاتف.
- **رسائل أوضح** إن كان في المجلد ملف PKG فقط، أو كان التحديث ناقصًا، أو اخترت `Image0` وحده. لا يفتح التطبيق ملفات PKG: استخرج نسختك على كمبيوتر أولًا.

المجلد المدموج يعمل كالسابق، واللعبة التي أضفتها تبقى مضافة.

**هذا الملف نفسه:** ثُبّت فوق نسخة اختبار على هاتف واحد (REDMAGIC 9 Pro) دون تغيّر الحفظ والإعدادات، وبدأت النسخة الأوروبية من مجلد مدموج وفتحت سباقًا. **وجُرّب في نسخة اختبار على الهاتف نفسه بالنسخة الأوروبية:** اللعبة الأساسية في `Image0` و`Sc0` والتحديث في مجلد ثانٍ، فقرأها التطبيق كإصدار 1.21 وبدأت اللعبة حتى شاشة البداية. صنعنا هذه المجلدات بتقسيم نسخة مدموجة.

**لم يُختبر:** سباق من مجلدين منفصلين، ومجلدات أخرجتها أداة PS4 PKG Tool نفسها، والنسخة الأمريكية بهذا الإصدار، وسباق حتى النهاية، وغرفة لعب جماعي بهذا الإصدار، والهواتف الأخرى.

**حدود معروفة:** نبحث عن وميض قصير في الصورة شوهد أثناء سباق بعد تغيير الدقة إلى 480p أو 360p، ولم نستطع تكراره؛ إن رأيته فأخبرنا بالدقة وعدد الإطارات. وزر القفز الأيمن يغطي جزءًا من مؤشر الدفعة بجانب الخريطة، ويمكنك نقله من محرر الأزرار. استهلاك المعالج هو ما تستعمله اللعبة من كل الأنوية معًا، لا استهلاك الهاتف كله. واستهلاك الرسوميات وترددها قد يظهران N/A على هواتف لا تسمح بقراءتهما. ويبقى 60 إطارًا تجريبيًا وللجلسات القصيرة: يسخن الهاتف بسرعة، وفي اختبارات سابقة بدقة 480p أوقف خطأ في معالج الرسوم 3 من 17 جلسة للنسخة الأوروبية. والغرف تعمل دائمًا على 30 إطارًا، ويحتاج كل من فيها إلى الإصدار نفسه.

الشرح: [أي المجلدات يقبلها التطبيق](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.5/docs/ar/INSTALLATION.md#أي-المجلدات-يقبلها-التطبيق) و[حل المشكلات](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.5/docs/ar/TROUBLESHOOTING.md). أخبرنا بالنتيجة، ولا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

</div>

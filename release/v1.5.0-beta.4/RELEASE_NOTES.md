## CTR port 1.5.0 Beta 4: the driving view, a pause button and easier button editing

> **English** first · العربية أدناه

Touch play is easier in this beta: a race starts with the driving view, which has the pause button now, and you can change the view while you race. **Please try the touch buttons in a race** and tell us how it went.

**This is a beta, not a stable release.** If you just want to play, stay on [1.4.1](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.4.1).

> [!WARNING]
> **This beta replaces the version you have** (same package, `dev.ctrnf.testapp`). **Going back to 1.4.1 can erase your data:** Android refuses an older version over a newer one, so you may have to uninstall first, and that can delete saves, settings, mods and drivers. **Before you install, use Export Save on the Saves & Mods page and keep that folder outside the app.**

You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795** or Europe **CUSA14876**). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

### What's new
- **The driving view is what a race starts with,** unless you have chosen another. The app accelerates for you in it; you can turn that off in the quick settings.
- **The pause button is in the driving view too.** It opens the game's own pause menu.
- **Change the view during a race:** swipe in from the right edge and choose driving view, all buttons or no buttons. The swipe now works over a button too.
- **The button editor keeps every change at once,** also when the app is closed. **Undo** takes back up to 50 steps.
- **A cleaner screen:** the phone's status bar is hidden on the app's pages, and the menu button ☰ no longer covers the race clock.
- **Small fixes:** a back arrow on the Multiplayer page, the whole main menu visible upright on the test phone, backups shown with date and time, and names in the right order in Arabic.

### Testing status
- **This exact APK:** installed over a test build on one phone (REDMAGIC 9 Pro, Android 16), with saves and settings unchanged. The app was not opened with it.
- **Tried in test builds on that phone, European edition:** the driving view, the pause button, the swipe and the view change in a race, the button editor with Undo and after the app was closed, the hidden status bar, and ☰ beside the race clock. The last test build has the same program code as this APK; some of these were tried in the builds just before it.
- **Not tested:** a race to the finish with this version, the USA edition with this version, a multiplayer room with this version, and other phones.

### Known limitations
- **We are looking for a short flash of the picture** that was seen during a race after changing to 480p or 360p. We could not make it happen again. If you see it, tell us the resolution and the FPS.
- **The right jump button covers part of the boost gauge beside the map.** You can move it in the button editor.
- **CPU usage is the game's share of all cores together,** not the whole phone's: Android does not let apps read that. The CPU clock is the fastest core's.
- **GPU usage and clock need a phone that lets apps read them.** They work on the Adreno 750 we tried; elsewhere they may show N/A.
- **60 FPS is experimental, for short sessions.** The phone heats quickly, and in earlier tests at 480p a GPU error stopped 3 of 17 sessions of the European edition. Go back to 30 FPS if that happens.
- **Rooms always run at 30 FPS,** and everybody in one needs the same version.

### Install
1. **Export your save** (Saves & Mods → Export Save) and keep the folder outside the app.
2. Download `CTR-NF-Android-1.5.0-beta.4.apk` and install it **over** your current version. **Don't uninstall.**
3. The app shows **1.5.0-beta.4** (94).

Guides: [Touch controls](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.4/docs/en/TOUCH_CONTROLS.md) · [Graphics settings](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.4/docs/en/GRAPHICS_SETTINGS.md)

### Tell us how it went
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phone, the game's region, the resolution and the FPS. **It worked** is just as useful. Never send game files, saves, an IP address or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.5.0-beta.4.apk`: `2bd0616fcbc25a3a8ca619772a55e35546f27fce94ddd58bfddb74afc93655be`
- `CTR-NF-Android-1.5.0-beta.4-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `e6c80d458ab03bdbec450105314c7eb13a4a1fa13a5b52315d3adbd66283d27a`
- **Source commit:** [`b16bb9ab7c18e23df3dd7f5c362190b0535f486d`](https://github.com/ialshareef/CTR-NF-android-port/commit/b16bb9ab7c18e23df3dd7f5c362190b0535f486d). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes and the release data.
- Package `dev.ctrnf.testapp`, versionCode 94. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port 1.5.0 Beta 4: عرض القيادة وزر التوقف وتعديل أسهل للأزرار

اللعب باللمس أسهل في هذه النسخة: يبدأ السباق بعرض القيادة، وفيه الآن زر التوقف، ويمكنك تبديل العرض أثناء السباق. **جرّب أزرار اللمس في سباق** وأخبرنا بالنتيجة.

**هذه نسخة تجريبية.** إن أردت اللعب فقط فابقَ على 1.4.1. **قبل التثبيت صدّر حفظك** من صفحة الحفظ والمودات واحتفظ به خارج التطبيق، لأن الرجوع إلى 1.4.1 قد يمحو بياناتك. ثبّتها **فوق** نسختك الحالية ولا تحذف التطبيق.

- **يبدأ السباق بعرض القيادة** ما لم تكن قد اخترت غيره، وفيه يتسارع التطبيق بدلًا منك، ويمكن إيقاف ذلك من القائمة السريعة.
- **زر التوقف موجود في عرض القيادة أيضًا،** ويفتح قائمة الإيقاف في اللعبة نفسها.
- **بدّل العرض أثناء السباق:** اسحب من الحافة اليمنى واختر عرض القيادة أو كل الأزرار أو بلا أزرار. ويعمل السحب الآن فوق الأزرار أيضًا.
- **محرر الأزرار يحفظ كل تعديل فورًا،** حتى إن أُغلق التطبيق، و**تراجع** يعيد حتى 50 خطوة.
- **شاشة أنظف:** شريط الهاتف العلوي مخفي في صفحات التطبيق، وزر القائمة ☰ لم يعد يغطي ساعة السباق.
- **إصلاحات صغيرة:** سهم رجوع في صفحة اللعب الجماعي، والقائمة الرئيسية ظاهرة كاملة عموديًا على هاتف الاختبار، والنسخ الاحتياطية بالتاريخ والوقت، وترتيب الأسماء بالعربية.

**هذا الملف نفسه:** ثُبّت فوق نسخة اختبار على هاتف واحد (REDMAGIC 9 Pro) دون تغيّر الحفظ والإعدادات، ولم يُفتح التطبيق به. **وجُرّب في نسخ اختبار على الهاتف نفسه بالنسخة الأوروبية:** عرض القيادة وزر التوقف والسحب وتبديل العرض في سباق، ومحرر الأزرار، وإخفاء الشريط، ومكان ☰. وآخر نسخة اختبار لها شيفرة هذا الملف نفسها، وبعض ما سبق جُرّب في النسخ التي قبلها مباشرة.

**لم يُختبر:** سباق حتى النهاية بهذا الإصدار، والنسخة الأمريكية بهذا الإصدار، وغرفة لعب جماعي بهذا الإصدار، والهواتف الأخرى.

**حدود معروفة:** نبحث عن وميض قصير في الصورة شوهد أثناء سباق بعد تغيير الدقة إلى 480p أو 360p، ولم نستطع تكراره؛ إن رأيته فأخبرنا بالدقة وعدد الإطارات. وزر القفز الأيمن يغطي جزءًا من مؤشر الدفعة بجانب الخريطة، ويمكنك نقله من محرر الأزرار. استهلاك المعالج هو ما تستعمله اللعبة من كل الأنوية معًا، لا استهلاك الهاتف كله. واستهلاك الرسوميات وترددها قد يظهران N/A على هواتف لا تسمح بقراءتهما. ويبقى 60 إطارًا تجريبيًا وللجلسات القصيرة: يسخن الهاتف بسرعة، وفي اختبارات سابقة بدقة 480p أوقف خطأ في معالج الرسوم 3 من 17 جلسة للنسخة الأوروبية. والغرف تعمل دائمًا على 30 إطارًا، ويحتاج كل من فيها إلى الإصدار نفسه.

الشرح: [أزرار اللمس](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.4/docs/ar/TOUCH_CONTROLS.md) و[إعدادات الرسوم](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.4/docs/ar/GRAPHICS_SETTINGS.md). أخبرنا بالنتيجة، ولا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

</div>

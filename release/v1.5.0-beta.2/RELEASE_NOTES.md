## CTR port 1.5.0 Beta 2: a new card for the readings, quick settings with the app's look

> **English** first · العربية أدناه

The readings over the game are now one small card you can drag anywhere, and the quick settings and the pause menu look like the rest of the app. **Tell us how it looks on your phone,** and whether the GPU's usage and clock show there.

**This is a beta, not a stable release.** If you just want to play, stay on [1.4.1](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.4.1).

> [!WARNING]
> **This beta replaces the version you have** (same package, `dev.ctrnf.testapp`). **Going back to 1.4.1 can erase your data:** Android refuses an older version over a newer one, so you may have to uninstall first, and that can delete saves, settings, mods and drivers. **Before you install, use Export Save on the Saves & Mods page and keep that folder outside the app.**

You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795** or Europe **CUSA14876**). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

### What's new
- **A new card for the readings.** FPS in large golden numbers, and under it a line each for the CPU and the GPU: usage, clock and temperature. Drag it to any place; it stays there. Tap it to see what the colours mean.
- **Fewer readings from the start:** FPS, CPU and GPU, and the ping in rooms. Turn on the others when you want them. What you had chosen yourself is kept.
- **Quick settings with the app's own look:** swipe in from the right edge. The readings are at the top, one touch each. The pause menu has the same moving picture, letters and buttons.
- **From Beta 1:** resolution buttons from 180p to 1080p, and experimental 60 FPS at 180p, 360p and 480p on both editions.

### Testing status
- **Tried on one phone** (REDMAGIC 9 Pro, Adreno 750, European edition): this exact APK, installed over a test build with saves unchanged, in part of a race at 360p with 60 FPS chosen: 59–60 FPS, also with the quick settings open; the pause menu with controller keys. Test builds with the same card and menus: dragging the card, turning readings on and off, Arabic and English, and 30 FPS at 720p.
- **Not tested:** the new readings in a multiplayer room, a whole race to the finish at 60 FPS, long sessions, the USA edition with this version, and other phones.

### Known limitations
- **CPU usage is the game's share of all cores together,** not the whole phone's: Android does not let apps read that. The CPU clock is the fastest core's.
- **GPU usage and clock need a phone that lets apps read them.** They work on the Adreno 750 we tried; elsewhere they may show N/A.
- **60 FPS is experimental, for short sessions.** The phone heats quickly, and in earlier tests at 480p a GPU error stopped 3 of 17 sessions of the European edition. Go back to 30 FPS if that happens.
- **Rooms always run at 30 FPS,** and everybody in one needs the same version.

### Install
1. **Export your save** (Saves & Mods → Export Save) and keep the folder outside the app.
2. Download `CTR-NF-Android-1.5.0-beta.2.apk` and install it **over** your current version. **Don't uninstall.**
3. The app shows **1.5.0-beta.2** (85).

Guide: [Graphics settings](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.2/docs/en/GRAPHICS_SETTINGS.md)

### Tell us how it went
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phone, the game's region, the resolution and the FPS. **It worked** is just as useful. Never send game files, saves, an IP address or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.5.0-beta.2.apk`: `4ad9c077ad8a90f91d8adbd8d0e4b9bd215f05e25f2746b864893077c1d3bf5d`
- `CTR-NF-Android-1.5.0-beta.2-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `c4ab0c8d333eef044eb6e1e88cb92d1553ba906a9b0d391c1ad411db2921fcc0`
- **Source commit:** [`fde90b4e842377a39e312f7233d7caf4faca89b9`](https://github.com/ialshareef/CTR-NF-android-port/commit/fde90b4e842377a39e312f7233d7caf4faca89b9). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes and the release data.
- Package `dev.ctrnf.testapp`, versionCode 85. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port 1.5.0 Beta 2: بطاقة جديدة للقراءات، وقائمة سريعة بطابع التطبيق

صارت القراءات فوق اللعبة بطاقة صغيرة تسحبها إلى أي مكان، وصارت القائمة السريعة وقائمة الإيقاف بمظهر بقية التطبيق. **أخبرنا كيف تبدو على هاتفك،** وهل يظهر فيه استهلاك الرسوميات وترددها.

**هذه نسخة تجريبية.** إن أردت اللعب فقط فابقَ على 1.4.1. **قبل التثبيت صدّر حفظك** من صفحة الحفظ والمودات واحتفظ به خارج التطبيق، لأن الرجوع إلى 1.4.1 قد يمحو بياناتك. ثبّتها **فوق** نسختك الحالية ولا تحذف التطبيق.

- **بطاقة جديدة للقراءات:** عدد الإطارات بأرقام ذهبية كبيرة، وتحته سطر للمعالج وسطر للرسوميات: الاستهلاك والتردد والحرارة. اسحبها إلى أي مكان فتبقى فيه، والمسها لترى معنى الألوان.
- **قراءات أقل في البداية:** FPS وCPU وGPU، والبنق في الغرف. فعّل البقية متى أردت. وما اخترته بنفسك سابقًا باقٍ.
- **القائمة السريعة بطابع التطبيق:** اسحب من الحافة اليمنى. القراءات في أعلاها بلمسة لكل قراءة. ولقائمة الإيقاف الخلفية المتحركة والخط والأزرار نفسها.
- **من التجريبية الأولى:** أزرار الدقة من 180p إلى 1080p، و60 إطارًا تجريبيًا بدقة 180p و360p و480p للنسختين.

**جُرّب على هاتف واحد** (REDMAGIC 9 Pro، Adreno 750، النسخة الأوروبية): هذا الملف نفسه، مثبتًا فوق نسخة اختبار دون تغيّر الحفظ، في جزء من سباق بدقة 360p مع اختيار 60 إطارًا: 59–60 إطارًا، ومنها والقائمة السريعة مفتوحة، وقائمة الإيقاف بأزرار يد التحكم. وفي نسخ اختبار بالبطاقة والقوائم نفسها: سحب البطاقة، وتشغيل القراءات وتعطيلها، والعربية والإنجليزية، و30 إطارًا بدقة 720p.

**لم يُختبر:** القراءات الجديدة داخل غرفة لعب جماعي، وسباق كامل حتى النهاية عند 60 إطارًا، والجلسات الطويلة، والنسخة الأمريكية بهذا الإصدار، والهواتف الأخرى.

**حدود معروفة:** استهلاك المعالج هو ما تستعمله اللعبة من كل الأنوية معًا، لا استهلاك الهاتف كله. واستهلاك الرسوميات وترددها قد يظهران N/A على هواتف لا تسمح بقراءتهما. ويبقى 60 إطارًا تجريبيًا وللجلسات القصيرة: يسخن الهاتف بسرعة، وفي اختبارات سابقة بدقة 480p أوقف خطأ في معالج الرسوم 3 من 17 جلسة للنسخة الأوروبية. والغرف تعمل دائمًا على 30 إطارًا، ويحتاج كل من فيها إلى الإصدار نفسه.

الشرح: [إعدادات الرسوم](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.2/docs/ar/GRAPHICS_SETTINGS.md). أخبرنا بالنتيجة، ولا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

</div>

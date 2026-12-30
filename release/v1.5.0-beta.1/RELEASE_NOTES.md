## CTR port 1.5.0 Beta 1: resolution buttons and 60 FPS at low resolutions

> **English** first · العربية أدناه

Pick the resolution with one touch, from 180p to 1080p, and play at up to 60 FPS at the low ones, on both editions of the game. **Tell us what your phone reaches:** its name, the resolution, and the FPS you see in a race.

**This is a beta, not a stable release.** If you just want to play, stay on [1.4.1](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.4.1).

> [!WARNING]
> **This beta replaces the version you have** (same package, `dev.ctrnf.testapp`). **Going back to 1.4.1 can erase your data:** Android refuses an older version over a newer one, so you may have to uninstall first, and that can delete saves, settings, mods and drivers. **Before you install, use Export Save on the Saves & Mods page and keep that folder outside the app.**

You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795** or Europe **CUSA14876**). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

### What's new
- **Resolution buttons** on the Graphics page: 180p, 360p, 480p, 720p and 1080p. 900p, 1440p and 2160p are under **More resolutions**. The choice you have now is kept, and the game files need no new preparation.
- **60 and 45 FPS at 180p, 360p and 480p, on both editions.** Before, 60 FPS was only at 480p and only on the USA edition. Choosing 60 FPS from a higher resolution takes 360p, and a resolution above 480p goes back to 30 FPS.
- **The detailed performance panel** no longer makes the game stop for a moment every 5 seconds.

**To try it:** Graphics → **360p**, then **60 FPS** under Smoothness. The 3D picture gets softer; menus and numbers stay sharp.

### Measured on one phone (REDMAGIC 9 Pro, Adreno 750)
Races of about a minute on Crash Cove, European edition, 60 FPS chosen:

| Resolution | While driving | Around the start | Picture |
|---|---|---|---|
| 180p | 57–60 FPS | short falls | very blurred |
| **360p** (suggested) | 58–60 FPS | 53–57 FPS | soft |
| 480p | 59–60 FPS | 48–57 FPS | clearer |

On the USA edition only 360p was tried with these changes: 59–60 FPS after the start.

### Testing status
- **This exact APK:** installed over a test build (saves unchanged) and tried on the European edition at 360p with 60 FPS: the menus and the start of a race.
- **The FPS numbers in the release notes** come from test builds with the same app code and game libraries.
- **Not tested:** a whole race to the finish at 60 FPS, long sessions, other tracks, rooms with this version, and other phones.

### Known limitations
- **60 FPS is experimental, for short sessions.** The phone heats quickly: after several races in a row its surface reached 49 °C. Go back to 30 FPS if it gets too hot.
- **A GPU error can stop the game at 60 FPS.** In earlier tests at 480p it stopped 3 of 17 sessions of the European edition. It did not come back in the short races of this beta, but they are too few to call it gone.
- **180p and 360p look soft,** and 60 FPS still falls for a moment around the start of a race.
- **Rooms always run at 30 FPS,** and everybody in one needs the same version.

### Install
1. **Export your save** (Saves & Mods → Export Save) and keep the folder outside the app.
2. Download `CTR-NF-Android-1.5.0-beta.1.apk` and install it **over** your current version. **Don't uninstall.**
3. The app shows **1.5.0-beta.1** (79).

Guide: [Graphics settings](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.1/docs/en/GRAPHICS_SETTINGS.md)

### Tell us how it went
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phone, the game's region, the resolution and the FPS. **It worked** is just as useful. Never send game files, saves, an IP address or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.5.0-beta.1.apk`: `aa5f9595c35f1b6ed7f07eb39569d558e6ad9ce5dcc48df9146fa685e82fcb8a`
- `CTR-NF-Android-1.5.0-beta.1-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `baf4d42867ff7eecb99d03a539f86f3737fca1b893c83b0b88c9dca7cb3ce33d`
- **Source commit:** [`637758001a7483c3000a72a50238018c904708de`](https://github.com/ialshareef/CTR-NF-android-port/commit/637758001a7483c3000a72a50238018c904708de). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes and the release data.
- Package `dev.ctrnf.testapp`, versionCode 79. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port 1.5.0 Beta 1: أزرار الدقة و60 إطارًا بالدقات المنخفضة

اختر الدقة بلمسة واحدة من 180p إلى 1080p، والعب حتى 60 إطارًا بالدقات المنخفضة، على نسختي اللعبة. **أخبرنا بما يبلغه هاتفك:** اسمه، والدقة، وعدد الإطارات في السباق.

**هذه نسخة تجريبية.** إن أردت اللعب فقط فابقَ على 1.4.1. **قبل التثبيت صدّر حفظك** من صفحة الحفظ والمودات واحتفظ به خارج التطبيق، لأن الرجوع إلى 1.4.1 قد يمحو بياناتك. ثبّتها **فوق** نسختك الحالية ولا تحذف التطبيق.

- **أزرار الدقة** في صفحة الرسوم: 180p و360p و480p و720p و1080p، والبقية تحت **دقات أخرى**. اختيارك الحالي باقٍ، ولا حاجة إلى تجهيز ملفات اللعبة من جديد.
- **60 و45 إطارًا بدقة 180p و360p و480p، للنسختين.** كان 60 إطارًا بدقة 480p وللأمريكية وحدها. واختيار 60 من دقة أعلى ينتقل إلى 360p، واختيار دقة أعلى من 480p يعيد حد 30.
- **لوحة القياس التفصيلية** لم تعد توقف اللعبة لحظةً كل 5 ثوانٍ.

**للتجربة:** الرسوم ← **360p**، ثم **60 FPS** تحت السلاسة. تصبح الصورة ثلاثية الأبعاد أنعم، وتبقى القوائم والأرقام واضحة.

**القياس على هاتف واحد** (REDMAGIC 9 Pro، النسخة الأوروبية، سباقات من نحو دقيقة في Crash Cove) أثناء القيادة: 180p بين 57 و60 إطارًا، و**360p (المقترحة) بين 58 و60**، و480p بين 59 و60. وحول الانطلاق تهبط 360p إلى 53–57 و480p إلى 48–57. وعلى الأمريكية جُرّبت 360p وحدها: 59–60 بعد الانطلاق.

**مهم:** يبقى 60 إطارًا تجريبيًا وللجلسات القصيرة. يسخن الهاتف بسرعة: بلغ سطحه 49° بعد عدة سباقات متتالية. وفي اختبارات سابقة بدقة 480p توقفت 3 من 17 جلسة للنسخة الأوروبية بخطأ في معالج الرسوم. لم يتكرر ذلك في سباقات هذه النسخة القصيرة، لكنها أقل من أن تثبت زواله. إن سخن الهاتف كثيرًا أو توقفت اللعبة فارجع إلى 30.

**لم يُختبر:** سباق كامل حتى النهاية عند 60 إطارًا، والجلسات الطويلة، والحلبات الأخرى، والغرف بهذه النسخة، والهواتف الأخرى. والغرف تعمل دائمًا على 30 إطارًا، ويحتاج كل من فيها إلى الإصدار نفسه.

الشرح: [إعدادات الرسوم](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.5.0-beta.1/docs/ar/GRAPHICS_SETTINGS.md). أخبرنا بالنتيجة، ولا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

</div>

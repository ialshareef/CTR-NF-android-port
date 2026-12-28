## CTR port 1.4.0 Beta 4: built on OCTR 0.9.14

> **English** first · العربية أدناه

The part that runs the game now stands on the newest OCTR, and a room with a computer no longer crashes the phone's game. **We still need testers in two different homes** for internet rooms and the public server, and now also your reports of anything in the game that looks or runs differently from before.

**This is a beta, not a stable release.** If you just want to play, stay on [1.3.0](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.3.0).

> [!WARNING]
> **This beta replaces the version you have** (same package, `dev.ctrnf.testapp`). **Going back to 1.3.0 can erase your data:** Android refuses an older version over a newer one, so you may have to uninstall first, and that can delete saves, settings, mods and drivers. **Before you install, use Export Save on the Saves & Mods page and keep that folder outside the app.**

You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795** or Europe **CUSA14876**). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

### What's new since Beta 3
- **OCTR 0.9.14 as the base.** [OCTR](https://github.com/Ryu7w7/OCTR-NitroFueled-PC) is the PC project this port is built on; its own corrections since the version used until now come with it. In short races on the test phone the speed was the same as before (30 FPS). OCTR's online service is not part of this app.
- **A room with a computer no longer crashes the phone's game** when the vote falls on a track that only the PC version has. The phone goes back to its lobby instead, without a message that says why. Phones cannot play those tracks.
- **Matchmaking with a computer:** the computer waits up to two and a half minutes for a phone to open the lobby, so that the vote shows tracks everybody has.
- **Pictures that stay half loaded:** freshly loaded pictures are looked at a second time and loaded again if they changed. This is meant for a red square seen once in a track's preview online. We have not seen it since, but it was rare, so we cannot say that it is gone.

**In a room everybody needs the same version,** so update together.

> [!IMPORTANT]
> **The players of a room can learn each other's internet address (IP).** On the public server these are strangers. With a room code, play only with people you trust and never post the code in public.

Guides: [Race over the internet](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.4/docs/en/INTERNET_ROOMS.md) · [Multiplayer on the same Wi-Fi](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.4/docs/en/WIFI_MULTIPLAYER.md)

### Tested, and not tested
- Tried on one phone (REDMAGIC 9 Pro, Android 16) with the European edition, in test builds with the same app code and libraries: short local races, and short races with one computer over Wi-Fi, in an internet room and on the public server, all in one home.
- **Not tested:** a whole race to the finish with this version, long sessions, the USA edition on the phone, other phones, strangers on the public server, two homes, two phones, more than two players over the internet, and mobile data.
- **Known:** if two separate lobbies open in one room, they do not merge. One of the players leaves and searches again.
- The internet service has a free share per day for everybody together. When it is used up, no internet room opens until the next day (00:00 UTC). It may change or end during the experiment.

### Install
1. **Export your save** (Saves & Mods → Export Save) and keep the folder outside the app.
2. Download `CTR-NF-Android-1.4.0-beta.4.apk` and install it **over** your current version. **Don't uninstall.**
3. The app shows **1.4.0-beta.4** (52).

### Tell us how it went
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phone, the game's region, and what you saw. For online races also each player's country, Wi-Fi or mobile data, and **the ping**. **It worked** is just as useful. Never send game files, saves, an IP address or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.4.0-beta.4.apk`: `7d702eb033d8043a9cf4165cbf056bfa9ac9f53e2323c79420bbd1cec8f9b2cc`
- `CTR-NF-Android-1.4.0-beta.4-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `ab1ccbd0a6ba10402d91a15bd29972c1154abd04b550e4cf74663b77dee7821f`
- **Source commit:** [`9a46bb7b1c6651dbe1354d0c4c721cad39ef53b3`](https://github.com/ialshareef/CTR-NF-android-port/commit/9a46bb7b1c6651dbe1354d0c4c721cad39ef53b3). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes and the release data.
- Package `dev.ctrnf.testapp`, versionCode 52. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port 1.4.0 Beta 4: على أساس OCTR 0.9.14

الجزء الذي يشغّل اللعبة صار مبنيًا على أحدث إصدار من OCTR، ولم تعد الغرفة التي فيها حاسوب توقف لعبة الهاتف. **ما زلنا نحتاج مجرّبين في منزلين مختلفين** لغرف الإنترنت والخادم العام، ونريد أيضًا أن تخبرونا بأي شيء في اللعبة يظهر أو يعمل بشكل مختلف عن السابق.

**هذه نسخة تجريبية.** إن أردت اللعب فقط فابقَ على 1.3.0. **قبل التثبيت صدّر حفظك** من صفحة الحفظ والمودات واحتفظ به خارج التطبيق، لأن الرجوع إلى 1.3.0 قد يمحو بياناتك. ثبّتها **فوق** نسختك الحالية ولا تحذف التطبيق.

- **أساس OCTR 0.9.14:** مشروع الحاسوب الذي يقوم عليه هذا التطبيق، ومعه إصلاحاته منذ الإصدار المستعمل حتى الآن. في سباقات قصيرة على هاتف الاختبار بقيت السرعة كما كانت (30 إطارًا). خدمة OCTR للعب عبر الإنترنت ليست جزءًا من هذا التطبيق.
- **الغرفة التي فيها حاسوب لم تعد توقف لعبة الهاتف** حين يقع التصويت على حلبة لا توجد إلا في نسخة الحاسوب. يعود الهاتف إلى ردهته دون رسالة توضح السبب، ولا يمكن لعب هذه الحلبات على الهاتف.
- **Matchmaking مع حاسوب:** ينتظر الحاسوب حتى دقيقتين ونصف ليفتح الهاتف الردهة، فتظهر في التصويت حلبات يملكها الجميع.
- **الصور التي تبقى ناقصة:** تُفحص الصور المحمّلة حديثًا مرة ثانية ويُعاد تحميلها إن تغيّرت. المقصود مربع أحمر ظهر مرة في معاينة حلبة. لم نره منذ ذلك، لكنه كان نادرًا فلا نستطيع القول إنه انتهى.

**يحتاج كل من في الغرفة إلى الإصدار نفسه،** فحدّثوا معًا.

**مهم:** يمكن للاعبي الغرفة معرفة عنوان الإنترنت (IP) لبعضهم. في الخادم العام هؤلاء غرباء. وفي غرف الرمز العب مع من تثق بهم ولا تنشر الرمز علنًا.

**ما جُرّب:** هاتف واحد بالنسخة الأوروبية، في نسخ اختبار بكود التطبيق والمكتبات نفسها: سباقات محلية قصيرة، وسباقات قصيرة مع حاسوب عبر الواي فاي وفي غرفة إنترنت وعلى الخادم العام، كلها في منزل واحد.

**لم يُجرَّب:** سباق كامل حتى النهاية بهذه النسخة، والجلسات الطويلة، والنسخة الأمريكية على الهاتف، والهواتف الأخرى، والغرباء على الخادم العام، ومنزلان، وهاتفان، وأكثر من لاعبين عبر الإنترنت، وبيانات الهاتف. **ومعروف** أن ردهتين منفصلتين في غرفة واحدة لا تندمجان: يخرج أحد اللاعبين ويبحث من جديد. وللخدمة حصة يومية مجانية مشتركة بين الجميع، وقد تتغير أو تتوقف خلال التجربة.

الشرح: [السباق عبر الإنترنت](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.4/docs/ar/INTERNET_ROOMS.md) · [اللعب الجماعي على الواي فاي نفسه](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.4/docs/ar/WIFI_MULTIPLAYER.md). أخبرنا بالنتيجة، ولا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

</div>

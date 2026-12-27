## CTR port 1.4.0 Beta 3: race friends over the internet

> **English** first · العربية أدناه

**We need testers in two different homes.** This beta lets friends race over the internet with a room code: no account, no other app. It was tried with one phone and one computer **in the same home** only, so whether it works between two homes, and with which ping, is what we want to learn from you.

**This is a beta, not a stable release.** If you just want to play, stay on [1.3.0](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.3.0).

> [!WARNING]
> **This beta replaces the version you have** (same package, `dev.ctrnf.testapp`). **Going back to 1.3.0 can erase your data:** Android refuses an older version over a newer one, so you may have to uninstall first, and that can delete saves, settings, mods and drivers. **Before you install, use Export Save on the Saves & Mods page and keep that folder outside the app.**

You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795** or Europe **CUSA14876**). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

### What's new
- **Internet rooms (experiment):** Wi-Fi race → Create internet room → Copy the code, and send it to your friends privately. They copy it and choose Paste a copied code. Then race in the game's own Private Match.
- **Direct where possible:** the phones connect to each other directly to keep the ping low. Where a router does not allow it, a relay carries the race.
- **The app's service or your own:** nothing to set up. If you do not want to depend on the shared daily limit, enter the address of a relay you run yourself; friends set nothing, it is in the room's code.
- **The connection at a glance** in internet rooms: ping with signal bars, jitter, loss, direct or relay, and a warning when something is wrong.
- **Choose each reading:** Graphics → Readings over the game (overlay), or the quick settings while playing.
- **Your main save is not touched.** Rooms have a save of their own. Mods are off and the game runs at 30 FPS in a room.

> [!IMPORTANT]
> **The players of a room can learn each other's internet address (IP).** Play only with people you trust, and never post a room code in public. What is sent is encrypted, and the relay cannot read it.

Guide: [Race over the internet](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.3/docs/en/INTERNET_ROOMS.md). Friends in the same place: [Wi-Fi race](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.3/docs/en/WIFI_MULTIPLAYER.md). The game's own part (loader, graphics, Turnip) is the same as in 1.3.0.

### Known limitations
- The service has a free share per day for everybody together. When it is used up, no internet room opens until the next day (00:00 UTC). It may change or end during the experiment.
- **Not tested:** two homes, two phones, more than two players, mobile data, and a whole race with the direct connection.
- When a phone loses the internet for some seconds, the players are usually separated.
- The limits of 1.4.0-beta.2 still apply. The app's texts in eleven languages are AI-drafted.

### Install
1. **Export your save** (Saves & Mods → Export Save) and keep the folder outside the app.
2. Download `CTR-NF-Android-1.4.0-beta.3.apk` and install it **over** your current version. **Don't uninstall.**
3. The app shows **1.4.0-beta.3** (46).

### Tell us how it went
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phones, the game's region, each player's country, Wi-Fi or mobile data, **the ping you saw**, and how far you came. **It worked** is just as useful. Never send game files, saves, an IP address or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.4.0-beta.3.apk`: `0f6e23f05d60bb95aec3208476a83d206fa148739449bd538037de1e5ae883f7`
- `CTR-NF-Android-1.4.0-beta.3-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `62fe88474b67563692b71281d4428f1e2b1fed118a58b683024953085bece3ef`
- **Source commit:** [`40df6013c1d4eab2c7dea63d1ed4f4aaf473751a`](https://github.com/ialshareef/CTR-NF-android-port/commit/40df6013c1d4eab2c7dea63d1ed4f4aaf473751a). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes, the release data and a remark in the relay's README.
- Package `dev.ctrnf.testapp`, versionCode 46. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port 1.4.0 Beta 3: سابِق أصدقاءك عبر الإنترنت

**نحتاج مجرّبين في منزلين مختلفين.** تتيح هذه النسخة سباق الأصدقاء عبر الإنترنت برمز غرفة، دون حساب أو تطبيق آخر. جُرّبت بهاتف وحاسوب **في المنزل نفسه** فقط، ونريد أن نعرف منكم هل تعمل بين منزلين وبأي بنق.

**هذه نسخة تجريبية.** إن أردت اللعب فقط فابقَ على 1.3.0. **قبل التثبيت صدّر حفظك** من صفحة الحفظ والمودات واحتفظ به خارج التطبيق، لأن الرجوع إلى 1.3.0 قد يمحو بياناتك. ثبّتها **فوق** نسختك الحالية ولا تحذف التطبيق.

- **غرف الإنترنت (تجربة):** سباق واي فاي ← إنشاء غرفة عبر الإنترنت ← نسخ الرمز، ثم أرسله إلى أصدقائك في رسالة خاصة ليلصقوه. بعدها تسابقوا في Private Match داخل اللعبة.
- **اتصال مباشر حين يمكن:** لخفض البنق. وإن لم يسمح الراوتر مرّ السباق عبر خدمة وسيطة.
- **خدمة التطبيق أو خدمتك:** لا يلزم أي إعداد. وإن لم ترد الاعتماد على الحصة اليومية المشتركة فاكتب عنوان خدمة وسيطة تشغّلها بنفسك، ولا يضبط أصدقاؤك شيئًا لأن العنوان داخل رمز الغرفة.
- **حالة الاتصال أمامك** في غرف الإنترنت: البنق مع أعمدة الإشارة، والتذبذب، وفقد البيانات، ونوع الاتصال، وتنبيه عند وجود مشكلة.
- **اختر كل قراءة:** الرسوم ← القراءات فوق اللعبة (Overlay)، أو من القائمة السريعة أثناء اللعب.
- **حفظك الأساسي لا يُمس.** المودات متوقفة في الغرفة، وتعمل اللعبة بـ30 إطارًا.

**مهم:** يمكن للاعبي الغرفة معرفة عنوان الإنترنت (IP) لبعضهم. العب مع من تثق بهم، ولا تنشر الرمز علنًا. البيانات مشفّرة ولا تستطيع الخدمة الوسيطة قراءتها.

**الحدود:** للخدمة حصة يومية مجانية مشتركة بين الجميع، وقد تتغير أو تتوقف خلال التجربة. لم يُجرَّب اللعب بين منزلين أو هاتفين، ولا بأكثر من لاعبين، ولا ببيانات الهاتف، ولا سباق كامل بالاتصال المباشر.

الشرح الكامل: [السباق عبر الإنترنت](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.3/docs/ar/INTERNET_ROOMS.md). أخبرنا بالنتيجة وبالبنق الذي رأيته، ولا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

</div>

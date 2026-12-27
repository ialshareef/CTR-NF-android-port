## CTR port 1.4.0 Beta 2: race friends on the same Wi-Fi

> **English** first · العربية أدناه

**We need testers.** This beta brings the first local multiplayer: each player on their own phone, no internet, no account, no public server. It was tried with **one phone and one computer only**. Two phones together were never tried, so your result is news to us.

**This is a beta, not a stable release.** If you just want to play, stay on [1.3.0](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.3.0).

> [!WARNING]
> **This beta replaces the version you have** (same package, `dev.ctrnf.testapp`). **Going back to 1.3.0 can erase your data:** Android refuses an older version over a newer one, so you may have to uninstall first, and that can delete saves, settings, mods and drivers. **Before you install, use Export Save on the Saves & Mods page and keep that folder outside the app.**

You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795** or Europe **CUSA14876**). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

### What's new
- **We need testers:** it was tried with one phone and one computer, never with two phones. Try it with a friend and tell us how it went, also when it worked.
- **Wi-Fi race:** one phone opens a room, the others scan its code, and you race in the game's own Private Match.
- **You need:** this same beta on every phone, the same Wi-Fi (or one phone's hotspot), and for each player their own copy of the game, all USA or all Europe.
- **Host:** Wi-Fi race → Create room → when all are ready, Start race. In the game: Online → Private Match → Go to Lobby, wait for the others, start.
- **Others:** Wi-Fi race → Join: scan the code → Ready. In the game: Online → Friends → the host's name → Join.
- **Your main save is not touched.** Rooms have a save of their own. Mods are off and the game runs at 30 FPS in a room.
- **Next:** play over the internet by a room code. It is a plan, with no date: first Wi-Fi races must work well, and it needs a service we may use or our own.

Full guide and plan: [Wi-Fi race](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.2/docs/en/WIFI_MULTIPLAYER.md). Everything from [1.4.0-beta.1](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.4.0-beta.1) is included (game language, added tracks on the European game). The game's own part (loader, graphics, Turnip) is the same as in 1.3.0.

### Testing status
One phone (REDMAGIC 9 Pro, Android 16) and a computer running OCTR's PC version:
- **This beta, European edition, phone as a guest:** scanned the code, the game opened by itself, joined the Private Match. One race on Crash Cove ran to its end on both screens and on to the podium. The two karts stayed near the start: it tried the connection, not the driving. Afterwards only the look of the menu entry was changed.
- **A separate test app with the same Wi-Fi code, USA edition, phone as the host:** a player finished a three-lap race, with an app call in the middle of it.
- Installed over 1.4.0-beta.1: saves, settings and mods were unchanged.
- All launcher tests passed, and the tests of the rooms.

**Not tested:**
- Two phones with each other, and more than two players.
- A phone's hotspot.
- Other phones, cups, battles, long sessions, and a phone call.

### Known limitations
- If Wi-Fi drops during a race, the players are separated and each goes on alone. Meet again in a new Private Match.
- There is no pause in a room. After 3 minutes away from the game it is closed.
- Use Private Match, not Matchmaking.
- When the first racer finishes, the others have 20 seconds. The host can choose Game Settings → Difficulty → No AI.
- Guest Wi-Fi networks often keep devices apart; rooms do not work there.
- The game's own traffic is not encrypted on your Wi-Fi. Play on a network you trust.
- Long play warms the phone: 46 °C on the surface at most in these tests. Take breaks.
- There is no play over the internet.
- The limits of 1.4.0-beta.1 and 1.3.0 still apply. The app's texts in eleven languages are AI-drafted.

### Install
1. **Export your save** (Saves & Mods → Export Save) and keep the folder outside the app.
2. Download `CTR-NF-Android-1.4.0-beta.2.apk` and install it **over** your current version. **Don't uninstall.**
3. The app shows **1.4.0-beta.2** (45).

### Tell us how it went
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phones and who hosted, the game's region, home Wi-Fi or hotspot, how many players, how far you came (scan, room, lobby, race, finish), and what went wrong. **It worked** is just as useful. Never send game files, saves or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.4.0-beta.2.apk`: `5910b5a336308955fa8a5e81655087f69d93eb6ccdc386a039eddfcd39d81bcc`
- `CTR-NF-Android-1.4.0-beta.2-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `e99ac0fe3a99e81e2d10c44fb3ac04503597d94814540edf3c0c2ad98134fe06`
- **Source commit:** [`d07d705b2c7062761d7a502bda43691692e12f83`](https://github.com/ialshareef/CTR-NF-android-port/commit/d07d705b2c7062761d7a502bda43691692e12f83). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes and the release data.
- Package `dev.ctrnf.testapp`, versionCode 45. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port ‏1.4.0 Beta 2 — سباق الأصدقاء على الواي فاي

**نحتاج مجرّبين.** تضيف هذه النسخة أول لعب جماعي محلي: كل لاعب على هاتفه، بلا إنترنت ولا حساب ولا خادم عام. جُرّبت **بهاتف واحد وحاسوب واحد فقط**، ولم يُجرَّب هاتفان معًا، فنتيجتك مهمة لنا.

**هذه نسخة تجريبية وليست مستقرة.** إن كنت تريد اللعب فقط فابقَ على [1.3.0](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.3.0).

**⚠️ تحل هذه النسخة محل نسختك الحالية، والرجوع إلى 1.3.0 قد يمسح بياناتك:** يرفض Android تثبيت إصدار أقدم، فقد تضطر إلى حذف التطبيق أولًا، وقد يمسح ذلك الحفظ والإعدادات والمودات والتعريفات. **قبل التثبيت صدّر حفظك من صفحة «الحفظ والمودات» واحتفظ بالمجلد خارج التطبيق.**

تحتاج نسختك القانونية من CTR Nitro-Fueled لجهاز PS4 بالتحديث **1.21** (الأمريكية **CUSA13795** أو الأوروبية **CUSA14876**). التطبيق لا يحتوي ملفات اللعبة ولا يحمّلها. المشروع غير مرتبط بـ Activision أو Beenox أو Sony.

### الجديد
- **سباق واي فاي:** يفتح هاتف غرفة، ويمسح البقية رمزها، وتتسابقون في Private Match داخل اللعبة.
- **تحتاجون:** هذه النسخة نفسها على كل هاتف، وشبكة الواي فاي نفسها (أو نقطة اتصال أحد الهواتف)، ولكل لاعب نسخته من اللعبة، كلها أمريكية أو كلها أوروبية.
- **المضيف:** سباق واي فاي ← إنشاء غرفة ← حين يجهز الجميع: ابدأ السباق. داخل اللعبة: Online ← Private Match ← Go to Lobby، انتظر البقية ثم ابدأ.
- **البقية:** سباق واي فاي ← الانضمام بمسح الرمز ← جاهز. داخل اللعبة: Online ← Friends ← اسم المضيف ← Join.
- **حفظك الأساسي لا يُمس.** للغرف حفظ خاص. والمودات متوقفة في الغرفة، وتعمل اللعبة بـ30 إطارًا.
- **القادم:** اللعب عبر الإنترنت برمز غرفة. هذه خطة بلا موعد: يجب أولًا أن يعمل سباق الواي فاي جيدًا، ويلزم خدمة يُسمح لنا باستعمالها أو خدمة خاصة بنا.

الشرح الكامل والخطة: [سباق الواي فاي](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.2/docs/ar/WIFI_MULTIPLAYER.md). وتشمل هذه النسخة كل ما في [1.4.0-beta.1](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.4.0-beta.1).

### حالة الاختبار
هاتف واحد (REDMAGIC 9 Pro، ‏Android 16) وحاسوب يشغّل نسخة OCTR:
- **هذه النسخة، بالأوروبية، والهاتف ضيف:** مُسح الرمز، وفُتحت اللعبة وحدها، وانضم الهاتف إلى الغرفة، واكتمل سباق على خليج كراش حتى منصة التتويج على الشاشتين. بقيت العربتان قرب البداية: كانت تجربة للاتصال لا للقيادة. وبعدها تغيّر شكل زر القائمة فقط.
- **تطبيق اختبار منفصل بشيفرة الواي فاي نفسها، بالأمريكية، والهاتف مضيف:** أنهى لاعب سباقًا من ثلاث لفات، وفي منتصفه مكالمة من تطبيق.
- ثُبّتت فوق 1.4.0-beta.1 وبقي الحفظ والإعدادات والمودات كما هي.

**لم يُختبر:** هاتفان معًا، وأكثر من لاعبين، ونقطة اتصال الهاتف، والهواتف الأخرى، والكؤوس والمعارك، والجلسات الطويلة، والمكالمة الهاتفية العادية.

### قيود معروفة
- إن انقطع الواي فاي أثناء السباق انفصل اللاعبون وأكمل كلٌّ وحده. اجتمعوا في Private Match جديدة.
- لا إيقاف مؤقت في الغرفة، وتُغلق اللعبة بعد 3 دقائق من الغياب عنها.
- استعملوا Private Match لا Matchmaking.
- حين يصل أول متسابق يبقى للبقية 20 ثانية. يمكن للمضيف اختيار Game Settings ← Difficulty ← No AI.
- شبكات الضيوف تعزل الأجهزة غالبًا فلا تعمل الغرف عليها.
- اتصال اللعبة نفسها غير مشفّر على شبكتك. العبوا على شبكة تثقون بها.
- اللعب الطويل يسخّن الهاتف: أعلى ما سُجّل 46 درجة على السطح. خذوا استراحات.
- لا يوجد لعب عبر الإنترنت.

### التثبيت
1. **صدّر حفظك** من صفحة «الحفظ والمودات».
2. حمّل `CTR-NF-Android-1.4.0-beta.2.apk` وثبّته **فوق** إصدارك الحالي. **لا تلغِ التثبيت.**
3. يظهر رقم الإصدار **1.4.0-beta.2** (45).

### أخبرنا بنتيجتك
[افتح بلاغًا](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) أو اكتب في [Discord](https://discord.gg/XZSWypEPZ7): الهواتف ومن كان المضيف، ومنطقة اللعبة، وواي فاي منزلي أم نقطة اتصال، وعدد اللاعبين، وأين وصلتم، وما الذي تعطل. **«نجحت» مفيدة أيضًا.** لا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

البصمات في القسم الإنجليزي أعلاه وفي `SHA256SUMS.txt`.

</div>

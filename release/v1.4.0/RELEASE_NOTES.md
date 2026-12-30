## CTR port 1.4.0

> **English** first · العربية أدناه

**Community release, tested on one phone model only (REDMAGIC 9 Pro).** You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795** supported; Europe **CUSA14876** except 60 FPS). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

> [!WARNING]
> **Export your save before you update** (Saves & Mods → Export Save) and keep that folder outside the app. Android refuses an older version over a newer one, so going back to 1.3.0 means uninstalling, and that can delete saves, settings, mods and drivers.

> [!IMPORTANT]
> **The players of a room can learn each other's internet address (IP).** On the public server these are strangers. With a room code, play only with people you trust and never post the code in public. Everybody in a room needs the same app version.

### What's new
- **Race friends on the same Wi-Fi.** One phone opens a room, the others scan its code. No internet, no account, no other app. Not yet tried between two phones. [Guide](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0/docs/en/WIFI_MULTIPLAYER.md).
- **Internet rooms and a public server, as an experiment.** With a room code, or with whoever is online. Tried in one home only. **Players in a room can learn each other's IP address.** [Guide](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0/docs/en/INTERNET_ROOMS.md).
- **Steer by tilting the phone,** with three sensitivities and an Auto-drive button. Turn it on under Controls → Touch controls. [Guide](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0/docs/en/TOUCH_CONTROLS.md).
- **Driving view and a clean screen.** Few buttons in a race, only the useful ones in menus, and none while the game loads. New racing icons.
- **Game language.** The game's texts and voices can have another language than the app: Settings → Game language.
- **Added tracks on the European game** find the files they expect from the USA game in your own copy. A load that will not finish says so.
- **Choose each reading over the game:** FPS, ping, temperatures, memory.
- **Now based on OCTR 0.9.14.** The speed in short races is the same as before.

New permissions, used only for rooms: camera (to read the code), notifications, Wi-Fi state, and a background service that keeps a room open.

**If you used the 1.4.0 betas:** this holds all five. New since Beta 5: after leaving a battle, the menus showed the driving buttons without the arrows; that is corrected.

Full list: [CHANGELOG.md](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0/docs/en/CHANGELOG.md).

### Supported game editions
| Edition | Title ID | Version | Status |
|---|---|---|---|
| USA | CUSA13795 | 1.21 | Supported |
| Europe | CUSA14876 | 1.21 | Supported, except 60 FPS |
| Any other | | | Refused; the app shows why |

### Install
- **On 0.8-beta or newer:** open the app; it offers 1.4.0 (or **Check for Updates** on the Settings page). Your settings, language, saves, mods, touch layouts and game setup are kept.
- **Otherwise:** download `CTR-NF-Android-1.4.0.apk` and install it over your current version. **Don't uninstall**: that deletes the game files and saves inside the app.
- **New install:** the app starts in the phone's language; change it with 🌐. **Performance** (720p, 30 FPS) is the recommended setting. Step by step: [Installation](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0/docs/en/INSTALLATION.md).

### Testing status
Only one phone was used: REDMAGIC 9 Pro (Adreno 750), Android 16.
- **This exact APK:** installed over Beta 5 (settings, saves and mods unchanged) and tried with the European edition: the opening, the menus, a battle and the menus after it, and about half a minute of one local race at 30 FPS, with short drops to 25–29.
- **Beta 5, which differs only in the correction above:** a Wi-Fi room with one computer; both met through Matchmaking and raced for more than four minutes at about 30 FPS without a break (ended before the finish). A battle against computer players.
- **Test builds of the betas:** tilt, the driving view and auto-drive in short local races; internet rooms and the public server with one phone and one computer in the same home; a short race on the USA edition.
- **Automated tests:** all launcher test programs passed.
- **Not tested:** two phones in one room, or rooms between two homes.
- **Not tested:** a whole race to the finish line, the results screen with the new buttons, the Calm and Fast tilt sensitivities, and long sessions with this version.
- **Not tested:** the USA edition's races with this version, and other phones.

### Known limitations
- **Two separate lobbies in one room do not merge.** One of the players leaves and searches again.
- **The internet service has a free share per day** for everybody together. When it is used up, no internet room opens until the next day (00:00 UTC). It may change or end during the experiment.
- **A mod may put program code into the game.** Turn on only what you trust. Not every mod works.
- **Sticky Hold, tilt and the driving view** work in races only, not in battles and the adventure hub.
- **45 and 60 FPS heat the phone.** 60 FPS stays experimental and USA-only: in our European tests the game stopped with a GPU error in 3 of 17 sessions. For long sessions use 30 FPS at 720p.
- **1440p is very slow, and 2160p is not available** on the test phone.
- The texts in eleven of the 13 languages are AI-drafted and not reviewed by native speakers. The menu's backgrounds are AI-generated and not official Activision art.
- The source also holds preparation for OCTR's own online service. **It is not in this APK and cannot connect to it.**

### Feedback
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phone, the game's region, and what you saw. **It worked** is just as useful. Never send game files, saves, an IP address or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.4.0.apk`: `5ad5adfd55bdf83c2a733ae0c6eb87c0ccbcb61328059f94e22db8bc1e984a67`
- `CTR-NF-Android-1.4.0-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `c27722efcb81d830fa04627c902115a18c810ac712b039da6a05799c1eb9d1b2`
- **Source commit:** [`dc8dc6990f13f82a568fdb83ff2ec46b26438b9d`](https://github.com/ialshareef/CTR-NF-android-port/commit/dc8dc6990f13f82a568fdb83ff2ec46b26438b9d). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes and the release data.
- Package `dev.ctrnf.testapp`, versionCode 70. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port ‏1.4.0

**إصدار مجتمعي، اختُبر على طراز هاتف واحد فقط (REDMAGIC 9 Pro).** تحتاج نسختك القانونية من CTR Nitro-Fueled لجهاز PS4 بالتحديث **1.21** (الأمريكية **CUSA13795** مدعومة، والأوروبية **CUSA14876** مدعومة عدا 60 إطارًا). التطبيق لا يحتوي ملفات اللعبة ولا يحمّلها، وغير مرتبط بـ Activision أو Beenox أو Sony.

**قبل التحديث صدّر حفظك** من صفحة الحفظ والمودات واحتفظ به خارج التطبيق. الرجوع إلى 1.3.0 يتطلب إلغاء التثبيت، وقد يمحو ذلك الحفظ والإعدادات والمودات والتعريفات. ثبّته **فوق** نسختك الحالية ولا تحذف التطبيق.

### الجديد
- **سابِق أصدقاءك على الواي فاي نفسه.** يفتح هاتف غرفة ويمسح البقية رمزها، دون إنترنت ولا حساب ولا تطبيق آخر. لم يُجرَّب بعد بين هاتفين. [الشرح](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0/docs/ar/WIFI_MULTIPLAYER.md).
- **غرف الإنترنت والخادم العام، تجربةً.** برمز غرفة، أو مع أي شخص متصل. جُرّبت في منزل واحد فقط. [الشرح](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0/docs/ar/INTERNET_ROOMS.md).
- **التوجيه بميلان الهاتف،** بثلاث درجات حساسية وزر القيادة الآلية. فعّله من التحكم ← أزرار اللمس. [الشرح](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0/docs/ar/TOUCH_CONTROLS.md).
- **عرض القيادة وشاشة أنظف.** أزرار قليلة في السباق، والمفيد فقط في القوائم، ولا شيء أثناء التحميل. وأيقونات سباق جديدة.
- **لغة اللعبة.** يمكن أن تكون نصوص اللعبة وأصواتها بلغة غير لغة التطبيق: الإعدادات ← لغة اللعبة.
- **المضامير المضافة على النسخة الأوروبية** تجد في لعبتك الملفات التي تتوقعها من الأمريكية. والتحميل الذي لن ينتهي يخبرك.
- **اختر كل قراءة فوق اللعبة:** الإطارات والبنق والحرارة والذاكرة.
- **مبني الآن على OCTR 0.9.14.** والسرعة في السباقات القصيرة كما كانت.

أذونات جديدة للغرف فقط: الكاميرا (لقراءة الرمز)، والإشعارات، وحالة الواي فاي، وخدمة خلفية تُبقي الغرفة مفتوحة.

**مهم:** يمكن للاعبي الغرفة معرفة عنوان الإنترنت (IP) لبعضهم، وهم غرباء في الخادم العام. في غرف الرمز العب مع من تثق بهم ولا تنشر الرمز علنًا. ويحتاج كل من في الغرفة إلى الإصدار نفسه.

**إن استعملت نسخ 1.4.0 التجريبية:** هنا كل ما فيها. والجديد منذ Beta 5: كانت القوائم بعد الخروج من معركة تعرض أزرار القيادة دون الأسهم، وأُصلح ذلك.

### حالة الاختبار
- **هذا الملف نفسه:** ثُبّت فوق Beta 5 (ولم تتغير الإعدادات ولا الحفظ ولا المودات) وجُرّب بالنسخة الأوروبية: المقدمة، والقوائم، ومعركة والقوائم بعدها، ونحو نصف دقيقة من سباق محلي بمعدل 30 إطارًا مع هبوطات قصيرة إلى 25–29.
- **‏Beta 5، ولا يختلف إلا بالإصلاح أعلاه:** غرفة واي فاي مع حاسوب، التقيا عبر Matchmaking وتسابقا أكثر من أربع دقائق بنحو 30 إطارًا دون انقطاع (أُنهي السباق قبل خط النهاية). ومعركة ضد لاعبين آليين.
- **نسخ الاختبار:** الميلان وعرض القيادة والقيادة الآلية في سباقات محلية قصيرة، وغرف الإنترنت والخادم العام بهاتف وحاسوب في المنزل نفسه، وسباق قصير بالنسخة الأمريكية.
- **لم يُختبر:** هاتفان في غرفة واحدة، والغرف بين منزلين، وسباق كامل حتى خط النهاية، وشاشة النتائج بالأزرار الجديدة، ودرجتا الميلان الهادئة والسريعة، والجلسات الطويلة، وسباقات الأمريكية بهذه النسخة، والهواتف الأخرى.

### قيود معروفة
- **ردهتان منفصلتان في غرفة واحدة لا تندمجان.** يخرج أحد اللاعبين ويبحث من جديد.
- **لخدمة الإنترنت حصة يومية مجانية مشتركة،** وقد تتغير أو تتوقف خلال التجربة.
- **قد يُدخل المود شيفرة برمجية إلى اللعبة.** فعّل ما تثق به فقط، ولا تعمل كل المودات.
- **التثبيت باللمس والميلان وعرض القيادة** للسباقات فقط، لا للمعارك ولا لساحة المغامرة.
- **45 و60 إطارًا يسخّنان الهاتف،** و60 تجريبي وللأمريكية فقط. للجلسات الطويلة استعمل 30 إطارًا بدقة 720p.
- في المصدر أيضًا تجهيز لخدمة OCTR للعب عبر الإنترنت، **لكنه ليس في هذا التطبيق ولا يمكنه الاتصال بها.**

البصمات في القسم الإنجليزي أعلاه وفي `SHA256SUMS.txt`. أخبرنا بالنتيجة، ولا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

</div>

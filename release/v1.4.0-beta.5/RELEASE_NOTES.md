## CTR port 1.4.0 Beta 5: tilt steering and a cleaner screen

> **English** first · العربية أدناه

Steer by tilting the phone, drive with only a few buttons, and see the game without a pad drawn over it when you don't need one. **Tell us how it feels on your phone:** the tilt, and the places of the buttons.

**This is a beta, not a stable release.** If you just want to play, stay on [1.3.0](https://github.com/ialshareef/CTR-NF-android-port/releases/tag/v1.3.0).

> [!WARNING]
> **This beta replaces the version you have** (same package, `dev.ctrnf.testapp`). **Going back to 1.3.0 can erase your data:** Android refuses an older version over a newer one, so you may have to uninstall first, and that can delete saves, settings, mods and drivers. **Before you install, use Export Save on the Saves & Mods page and keep that folder outside the app.**

You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795** or Europe **CUSA14876**). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

### What's new since Beta 4
- **Steer by tilting the phone,** in races. It is off until you turn it on: **Controls → Touch controls**, or swipe in from the right edge during a race. Three sensitivities. An **Auto-drive** button then keeps the gas pressed after one touch.
- **Driving view:** only a jump and drift to each side, the weapon, the brake and the camera, with auto-accelerate. The small button at the top goes round all the buttons, the driving view and no buttons.
- **A clean screen:** the menus show only the buttons they use, the opening and the scenes only △ (to skip), and loading screens nothing. Need another button? Touch the screen, and they appear for four seconds. In a race the arrows are gone while the left stick is shown. All of it can be turned off.
- **Racing icons on the buttons.** L1 and R1 show a drift to their own side. The plain look can be chosen instead.
- **The left stick's first place moved to the right,** so that it leaves the racers' pictures free. A place you chose yourself stays as it is.
- **Hiding the buttons** no longer lets go of a button that Sticky Hold keeps pressed.
- **Rooms:** the game's clock no longer goes back when the phone corrects its time, which could throw the other players out. An invitation that the game gave up can be asked for again.

**In a room everybody needs the same version,** so update together.

> [!IMPORTANT]
> **The players of a room can learn each other's internet address (IP).** On the public server these are strangers. With a room code, play only with people you trust and never post the code in public.

Guides: [Touch controls](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.5/docs/en/TOUCH_CONTROLS.md) · [Race over the internet](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.5/docs/en/INTERNET_ROOMS.md) · [Multiplayer on the same Wi-Fi](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.5/docs/en/WIFI_MULTIPLAYER.md)

### Tested, and not tested
- Tried on one phone (REDMAGIC 9 Pro, Android 16) with the European edition, with this version: the opening, the menus and the start of a local race, at about 30 FPS. In test builds with the same app code and game libraries: the first scenes of the adventure, and short local races with tilt, the driving view and auto-drive.
- **Not tested on the phone:** battles and the results screen with the new buttons, the Calm and Fast sensitivities, a room with this version, a whole race to the finish, long sessions, the USA edition's races, and other phones.
- **Known:** if two separate lobbies open in one room, they do not merge. One of the players leaves and searches again.
- The internet service has a free share per day for everybody together. When it is used up, no internet room opens until the next day (00:00 UTC). It may change or end during the experiment.
- The source also holds preparation for OCTR's own online service. **It is not in this APK and cannot connect to it.**

### Install
1. **Export your save** (Saves & Mods → Export Save) and keep the folder outside the app.
2. Download `CTR-NF-Android-1.4.0-beta.5.apk` and install it **over** your current version. **Don't uninstall.**
3. The app shows **1.4.0-beta.5** (69).

### Tell us how it went
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phone, the game's region, and what you saw. **It worked** is just as useful. Never send game files, saves, an IP address or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.4.0-beta.5.apk`: `3ddda3338a16917ab003f49e7510f68d75d4eeaec89f9f8f979d543aa206a3ff`
- `CTR-NF-Android-1.4.0-beta.5-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `b12b0a961a4f7ad9ac0559f4d3b93dddf721116e94ccd489b1bb83da56da36c0`
- **Source commit:** [`ebb6f82bc82c359c05a15de1f47083e96639c977`](https://github.com/ialshareef/CTR-NF-android-port/commit/ebb6f82bc82c359c05a15de1f47083e96639c977). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes and the release data.
- Package `dev.ctrnf.testapp`, versionCode 69. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port 1.4.0 Beta 5: التوجيه بالميلان وشاشة أنظف

وجّه سيارتك بميلان الهاتف، وقُد بأزرار قليلة، وشاهد اللعبة دون أزرار فوقها حين لا تحتاجها. **أخبرنا كيف تجدها على هاتفك:** الميلان، وأماكن الأزرار.

**هذه نسخة تجريبية.** إن أردت اللعب فقط فابقَ على 1.3.0. **قبل التثبيت صدّر حفظك** من صفحة الحفظ والمودات واحتفظ به خارج التطبيق، لأن الرجوع إلى 1.3.0 قد يمحو بياناتك. ثبّتها **فوق** نسختك الحالية ولا تحذف التطبيق.

- **التوجيه بميلان الهاتف** أثناء السباق. مطفأ حتى تفعّله من **التحكم ← أزرار اللمس**، أو بالسحب من الحافة اليمنى أثناء السباق. وله ثلاث درجات حساسية، ومعه زر **القيادة الآلية** الذي يبقي التسارع مضغوطًا بلمسة واحدة.
- **عرض القيادة:** القفز والدرفت إلى الجهتين، والسلاح، والفرامل، والكاميرا فقط، مع تسارع تلقائي. والزر الصغير أعلى الشاشة يتنقل بين كل الأزرار وعرض القيادة وبلا أزرار.
- **شاشة أنظف:** تعرض القوائم ما تستعمله من الأزرار فقط، والمقدمة والمشاهد △ وحده للتخطي، والتحميل لا شيء. تحتاج زرًا آخر؟ المس الشاشة فتظهر الأزرار أربع ثوانٍ. وفي السباق تختفي الأسهم ما دامت العصا اليسرى ظاهرة. ويمكن إطفاء كل ذلك.
- **أيقونات سباق على الأزرار،** وكل من L1 وR1 يعرض الدرفت إلى جهته. ويمكن اختيار الشكل البسيط بدلًا منها.
- **انتقل المكان الأول للعصا اليسرى إلى اليمين** حتى لا تغطي صور المتسابقين. أما المكان الذي اخترته بنفسك فيبقى كما هو.
- **إخفاء الأزرار** لم يعد يُفلت الزر المثبّت باللمس.
- **الغرف:** لم تعد ساعة اللعبة ترجع إلى الوراء حين يصحح الهاتف وقته، وكان ذلك قد يُخرج اللاعبين الآخرين. ويمكن طلب الدعوة التي تركتها اللعبة مرة أخرى.

**يحتاج كل من في الغرفة إلى الإصدار نفسه،** فحدّثوا معًا.

**مهم:** يمكن للاعبي الغرفة معرفة عنوان الإنترنت (IP) لبعضهم. في الخادم العام هؤلاء غرباء. وفي غرف الرمز العب مع من تثق بهم ولا تنشر الرمز علنًا.

**ما جُرّب:** هاتف واحد بالنسخة الأوروبية. بهذه النسخة: المقدمة، والقوائم، وبداية سباق محلي بنحو 30 إطارًا. وفي نسخ اختبار بكود التطبيق ومكتبات اللعبة نفسها: أول مشاهد المغامرة، وسباقات محلية قصيرة بالميلان وعرض القيادة والقيادة الآلية.

**لم يُجرَّب على الهاتف:** المعارك وشاشة النتائج بالأزرار الجديدة، ودرجتا الحساسية الهادئة والسريعة، وغرفة بهذه النسخة، وسباق كامل حتى النهاية، والجلسات الطويلة، وسباقات النسخة الأمريكية، والهواتف الأخرى. **ومعروف** أن ردهتين منفصلتين في غرفة واحدة لا تندمجان: يخرج أحد اللاعبين ويبحث من جديد. وللخدمة حصة يومية مجانية مشتركة بين الجميع، وقد تتغير أو تتوقف خلال التجربة.

في المصدر أيضًا تجهيز لخدمة OCTR للعب عبر الإنترنت، **لكنه ليس في هذا التطبيق ولا يمكنه الاتصال بها.**

الشرح: [أزرار اللمس](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.5/docs/ar/TOUCH_CONTROLS.md) · [السباق عبر الإنترنت](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.5/docs/ar/INTERNET_ROOMS.md) · [اللعب الجماعي على الواي فاي نفسه](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.0-beta.5/docs/ar/WIFI_MULTIPLAYER.md). أخبرنا بالنتيجة، ولا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

</div>

## CTR port 1.4.1

> **English** first · العربية أدناه

**Community release, tested on one phone model only (REDMAGIC 9 Pro).** You need your own legal copy of CTR Nitro-Fueled for PS4 with update **1.21** (USA **CUSA13795**, or Europe **CUSA14876** without 60 FPS). The app contains no game files and downloads none. Not affiliated with Activision, Beenox or Sony.

> [!WARNING]
> **Export your save before you update** (Saves & Mods → Export Save) and keep that folder outside the app. Android refuses an older version over a newer one, so going back means uninstalling, and that can delete saves, settings, mods and drivers.

### What's new
- **The preferred graphics driver is named.** If you use a driver that was slower in our test, or one we did not try, the main menu and the drivers page say which one we recommend, and one tap takes it. You can keep yours. So far this is for the Adreno 750 only. In a heavy scene of the European game, Turnip T30 held about 20 FPS and the bundled driver 30.
- **The European edition is now described as supported and tested,** like the USA one. 60 FPS stays USA-only.
- **Arabic main menu:** it no longer opens at the wrong side for a moment.

The part that runs the game is the same as in 1.4.0.

**For less heat and smoother motion:** keep **Performance** (720p, 30 FPS) and turn **Frame pacing** on, both on the Graphics page. The coolest choice is **Custom → 480p** at 30 FPS with motion blur off: about 1.5 W less in a heavy scene, with a softer picture. [Measurements](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.1/analysis/USA_PACING_AND_HEAT_20261230.md).

Full list: [CHANGELOG.md](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.1/docs/en/CHANGELOG.md).

### Supported game editions
| Edition | Title ID | Version | Status |
|---|---|---|---|
| USA | CUSA13795 | 1.21 | Supported and tested |
| Europe | CUSA14876 | 1.21 | Supported and tested, except 60 FPS |
| Any other | | | Refused; the app shows why |

### Install
- **On 0.8-beta or newer:** open the app; it offers 1.4.1 (or **Check for Updates** on the Settings page). Your settings, language, saves, mods, touch layouts and game setup are kept.
- **Otherwise:** download `CTR-NF-Android-1.4.1.apk` and install it over your current version. **Don't uninstall**: that deletes the game files and saves inside the app.
- **New install:** the app starts in the phone's language; change it with 🌐. Step by step: [Installation](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.1/docs/en/INSTALLATION.md).

### Testing status
Only one phone was used: REDMAGIC 9 Pro (Adreno 750), Android 16.
- **This exact APK:** installed over a test build of 1.4.1 (saves unchanged) and tried with the European edition: the menus and about a minute in the adventure hub, standing in its heavy scene and driving, at 30 FPS. No graphics error.
- **Test builds with the same game part and the same app changes:** both editions held 30 FPS in the heavy hub scene. On the USA edition the start of a Crash Cove race was driven repeatedly at about 30 FPS.
- **Automated tests:** all launcher test programs passed.
- **Not tested:** a whole race to the finish line, and long sessions.
- **Not tested:** rooms with this version, or 1.4.1 together with 1.4.0; two phones in one room.
- **Not tested:** other phones.

### Known limitations
- **In a room, give everybody the same version.** The part for rooms did not change, but 1.4.0 with 1.4.1 was not tried.
- **The players of a room can learn each other's internet address (IP).** On the public server these are strangers. Never post a room code in public.
- **Two separate lobbies in one room do not merge.** One of the players leaves and searches again.
- **The internet service has a free share per day** for everybody together. When it is used up, no internet room opens until the next day (00:00 UTC).
- **Short stutters** remain while loading and when effects appear for the first time.
- **A mod may put program code into the game.** Turn on only what you trust. Not every mod works.
- **Sticky Hold, tilt and the driving view** work in races only, not in battles and the adventure hub.
- **45 and 60 FPS heat the phone.** 60 FPS stays experimental and USA-only: in our European tests the game stopped with a GPU error in 3 of 17 sessions.
- **1440p is very slow, and 2160p is not available** on the test phone.
- The texts in eleven of the 13 languages are AI-drafted and not reviewed by native speakers. The menu's backgrounds are AI-generated and not official Activision art.
- The source also holds preparation for OCTR's own online service. **It is not in this APK and cannot connect to it.**

### Feedback
[Open an issue](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose) or write on [Discord](https://discord.gg/XZSWypEPZ7): the phone, the game's region, and what you saw. **It worked** is just as useful. Never send game files, saves, an IP address or a room code.

### Files and checksums (SHA-256)
- `CTR-NF-Android-1.4.1.apk`: `ea8b9e6cbf50bb4108a5e2fd39cdba388b1d833afb58d397d178d4d83e4ca85b`
- `CTR-NF-Android-1.4.1-source.tar.xz` (complete corresponding source, GPL-2.0-or-later, with the parts' own licences inside): `edffffb4cb93756afbc0b11631e37786cea5fe8cc93d9f35c41807ad41366b51`
- **Source commit:** [`6ea0226f66bcde878ff094302f5d3bcf8521c431`](https://github.com/ialshareef/CTR-NF-android-port/commit/6ea0226f66bcde878ff094302f5d3bcf8521c431). The archive holds exactly this commit's files. The tag points to a later commit that adds only these notes and the release data.
- Package `dev.ctrnf.testapp`, versionCode 75. Signing certificate SHA-256 `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b`, the same as before.

---

<div dir="rtl">

## ‏CTR port ‏1.4.1

**إصدار مجتمعي، اختُبر على طراز هاتف واحد فقط (REDMAGIC 9 Pro).** تحتاج نسختك القانونية من CTR Nitro-Fueled لجهاز PS4 بالتحديث **1.21** (الأمريكية **CUSA13795**، أو الأوروبية **CUSA14876** دون خيار 60 إطارًا). التطبيق لا يحتوي ملفات اللعبة ولا يحمّلها، وغير مرتبط بـ Activision أو Beenox أو Sony.

**قبل التحديث صدّر حفظك** من صفحة الحفظ والمودات واحتفظ به خارج التطبيق. ثبّته **فوق** نسختك الحالية ولا تحذف التطبيق.

### الجديد
- **التطبيق يسمّي تعريف الرسوم المفضّل.** إن كنت تستعمل تعريفًا كان أبطأ في اختبارنا، أو لم نجرّبه، تذكر القائمة الرئيسية وصفحة التعريفات ما نوصي به، وتأخذه بلمسة. ويمكنك إبقاء تعريفك. وهذا الآن لمعالج Adreno 750 وحده. في مشهد ثقيل من النسخة الأوروبية ثبت Turnip T30 على نحو 20 إطارًا، والمدمج على 30.
- **النسخة الأوروبية توصف الآن بأنها مدعومة ومختبرة** مثل الأمريكية. ويبقى خيار 60 إطارًا للأمريكية وحدها.
- **القائمة الرئيسية بالعربية:** لم تعد تظهر في الجهة الخطأ لحظةً عند فتحها.

الجزء الذي يشغّل اللعبة هو نفسه في 1.4.0.

**لحرارة أقل وحركة أنعم:** أبقِ **الأداء** (720p، ‏30 إطارًا) وشغّل **انتظام الإطارات**، وكلاهما في صفحة الرسوم. وأبرد اختيار هو **مخصص ← 480p** عند 30 إطارًا دون ضبابية الحركة: أقل بنحو 1.5 واط في مشهد ثقيل، بصورة أقل وضوحًا. [القياسات](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.4.1/analysis/USA_PACING_AND_HEAT_20261230.md).

### حالة الاختبار
- **هذا الملف نفسه:** ثُبّت فوق نسخة اختبار من 1.4.1 (ولم يتغير الحفظ) وجُرّب بالنسخة الأوروبية: القوائم، ونحو دقيقة في ساحة المغامرة وقوفًا في مشهدها الثقيل وقيادةً، بمعدل 30 إطارًا ودون خطأ رسوم.
- **نسخ اختبار بالجزء نفسه الذي يشغّل اللعبة وبتعديلات التطبيق نفسها:** ثبتت النسختان على 30 إطارًا في المشهد الثقيل بساحة المغامرة، وقيدت بداية سباق خليج كراش بالأمريكية عدة مرات بنحو 30 إطارًا.
- **لم يُختبر:** سباق كامل حتى خط النهاية، والجلسات الطويلة، والغرف بهذه النسخة أو بين 1.4.1 و1.4.0، وهاتفان في غرفة واحدة، والهواتف الأخرى.

### قيود معروفة
- **في الغرف استعملوا الإصدار نفسه.** ويمكن للاعبي الغرفة معرفة عنوان الإنترنت (IP) لبعضهم، فلا تنشر رمز الغرفة علنًا.
- **يبقى تقطيع قصير** عند التحميل وعند أول ظهور للمؤثرات.
- **45 و60 إطارًا يسخّنان الهاتف،** و60 تجريبي وللأمريكية فقط.
- **قد يُدخل المود شيفرة برمجية إلى اللعبة.** فعّل ما تثق به فقط.
- في المصدر أيضًا تجهيز لخدمة OCTR للعب عبر الإنترنت، **لكنه ليس في هذا التطبيق ولا يمكنه الاتصال بها.**

البصمات في القسم الإنجليزي أعلاه وفي `SHA256SUMS.txt`. أخبرنا بالنتيجة، ولا ترسل ملفات اللعبة ولا الحفظ ولا رمز الغرفة.

</div>

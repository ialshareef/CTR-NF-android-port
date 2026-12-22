# Changelog 0.9.6-beta

## 0.9.6-beta (2026-12-22), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.5-beta; settings, saves, mods and
game setup are kept. The game's native libraries are the same as in 0.9.5-beta; only the launcher changed.

**European edition (CUSA14876), still experimental**
- **Mods:** the *Unlock Everything* mod now works, made from **your own** European executable with
  `tools/mods/make_packages.py` (folder `mods-CUSA14876`). Each edition has its own mods and its own on/off choices, and a
  mod made for the other edition is refused with the reason.
- **Motion blur** can be turned off (before, the setting had no effect on this edition).
- **60 FPS is not available:** in our tests the game stopped with a GPU error in 2 of 8 sessions, and the kart did not
  drive quite the same as at 30 FPS. The app says so instead of offering it.

**Both editions**
- The 1440p choice now says how slow it is: 19 FPS in a race on the test phone (measured on the European edition).

**Languages**
- Long words and page titles are no longer cut in the middle, and the second line of an achievement or a status name
  starts under the first. In Arabic, folder names and file types inside brackets are in the right order.
- With a large font size or on a narrow screen: the message shown when the game stops has a line of its own above its
  buttons, page names in the menu stay on one line, and the Play page's columns go one under the other when there is
  little room.
- **Every text of the app is now in the language you choose**, in all 13 languages: instructions, explanations, error
  messages, trophy descriptions, and the names and descriptions of the project's own mods. Before, eleven languages
  showed these in English. AI-drafted, not yet reviewed by native speakers: corrections are welcome.
- Still as written: licences, the run log, Android's own messages, the trophies' official names, and other people's mods.

**While playing**
- **Quick settings:** swipe inward from the right edge for touch controls, device indicators, the measurement panel and the
  volume, without stopping the game.
- **Measurement panel** (Settings → Performance, off by default): small and fixed at the top left, with a live graph of the
  real frame times. Touch controls under it still work.
- **FPS indicator:** N/A while the game is paused, then the speed counted from the first frames after you continue.
- Two parts of the app can no longer overwrite each other's settings, and each settings change is written to
  `settings-changes.log` with its time and source.

**Know this about the 60 FPS option on the USA edition**
- It is unchanged and still opt-in, but the European tests used the same settings, so the GPU error may happen there too.
  The kart may also behave slightly differently than at 30 FPS. The recommended setting stays Performance (720p, 30 FPS).

**Tested**
- The quick settings, the panel (English and Arabic) and the N/A while paused: on the REDMAGIC 9 Pro, on earlier test builds.
- FPS after a pause, on the same phone (USA edition, 720p, test save): N/A for the whole of all six pauses. In the five
  where the game was then left running, the number was back in a picture taken 1.2 to 2 seconds after continuing (about
  10 seconds before): three times on the title screen (30 or 31), twice in a race (29 and 30). The graph went on without
  counting the pause as a drop, and started empty after a game restart.
- That test build showed 58 FPS for a moment while the game was starting. Those were black frames from before the game's
  first picture, not its speed; this release does not count them. Checked with an earlier build of this release, before the translations, on the same phone: "…"
  while starting, then 30, with no false number in 64 pictures.
- The same APK in two short races (USA edition, 720p, test save): N/A in three pauses, 30 again in pictures taken 1.5 to
  2.1 seconds after continuing; 30.0 FPS on average in the race without a pause; accelerating and steering by touch, and
  the ☰ button under the panel, work. Not confirmed inside a race: L1, L2 and L3 under the panel (they passed a separate
  check of the game screen on the phone). The panel covers the race timer and some of the racers' pictures.
- The settings fix: automated tests only.
- Languages: seen on the phone in Traditional Chinese (all pages) and in part in Arabic, German, French, Portuguese,
  Russian and Japanese, on earlier builds of this release. Italian, Korean, Polish, Spanish and Simplified Chinese: the
  main pages seen with this APK, upright and sideways. The messages over the game and the change for narrow screens:
  only measured on a computer, with the phone's own fonts, not seen on a phone.
- On the REDMAGIC 9 Pro, with test saves, on an earlier test build without the "While playing" changes: switching
  editions, the mod and motion-blur switches, and PLAY. European races: 720p 29.9 FPS, 900p 28.9 FPS. USA 720p race (on
  0.9.5 code): 30.0 FPS. Not tested: long European sessions, other phones.

---

<div dir="rtl">

## ‏0.9.6-beta (‏2026-12-22)، نسخة تجريبية عامة (للاختبار المجتمعي)

**هذه نسخة لاختبار المجتمع، وليست إصدارًا مستقرًا.** تُثبَّت فوق 0.9.5-beta، وتبقى الإعدادات والحفظ والمودات وإعداد اللعبة.
مكتبات اللعبة نفسها كما في 0.9.5-beta، وتغيّرت واجهة التشغيل فقط.

**النسخة الأوروبية (CUSA14876)، ما زالت تجريبية**
- **المودات:** يعمل الآن مود *فتح كل شيء*، ويُصنع من ملفك التنفيذي الأوروبي **نفسه** بالأداة `tools/mods/make_packages.py`
  (مجلد `mods-CUSA14876`). لكل نسخة موداتها واختياراتها، ويُرفض مود النسخة الأخرى مع ذكر السبب.
- يمكن إيقاف **ضبابية الحركة** (لم يكن للإعداد أثر على هذه النسخة من قبل).
- **60 إطارًا غير متاح:** توقفت اللعبة في اختباراتنا بخطأ في معالج الرسوم في جلستين من 8، ولم تطابق القيادة تمامًا القيادة
  عند 30 إطارًا. يوضح التطبيق ذلك بدل عرض الخيار.

**النسختان**
- يذكر خيار 1440p الآن مدى بطئه: 19 إطارًا في سباق على هاتف الاختبار (قيس على النسخة الأوروبية).

**اللغات**
- لم تعد الكلمات الطويلة وعناوين الصفحات تنقطع في وسطها. ومع الخط الكبير أو الشاشة الضيقة: لرسالة توقف اللعبة سطر خاص فوق
  أزرارها، وتبقى أسماء الصفحات في القائمة على سطر واحد، ويصير عمودا صفحة اللعب أحدهما تحت الآخر عند ضيق المكان.
- **تظهر كل نصوص التطبيق الآن باللغة التي تختارها**، في اللغات الثلاث عشرة كلها: التعليمات والشروح ورسائل الخطأ وأوصاف
  الجوائز، وأسماء مودات المشروع وأوصافها. كانت إحدى عشرة لغة تعرضها بالإنجليزية. صاغها الذكاء الاصطناعي ولم يراجعها متحدثون
  أصليون بعد، والتصحيحات مرحَّب بها.
- تبقى كما كُتبت: الرخص، وسجل التشغيل، ورسائل Android نفسه، والأسماء الرسمية للجوائز، ومودات الآخرين.

**أثناء اللعب**
- **القائمة السريعة:** اسحب من الحافة اليمنى إلى الداخل للوصول إلى أزرار اللمس ومؤشرات الجهاز ولوحة القياس ومستوى الصوت،
  دون إيقاف اللعبة.
- **لوحة القياس** (الإعدادات ← الأداء، متوقفة افتراضيًا): صغيرة وثابتة أعلى اليسار، مع رسم حي لأزمنة الإطارات الحقيقية.
  تبقى أزرار اللمس التي تحتها تعمل.
- **مؤشر FPS:** يعرض N/A أثناء الإيقاف المؤقت، ثم السرعة المحسوبة من أول الإطارات بعد المتابعة.
- لم يعد جزءان من التطبيق يكتب أحدهما فوق إعدادات الآخر، ويُسجَّل كل تغيير في `settings-changes.log` مع وقته ومصدره.

**تنبيه عن خيار 60 إطارًا في النسخة الأمريكية**
- لم يتغير وما زال اختياريًا، لكن الاختبارات الأوروبية استعملت الإعدادات نفسها، فقد يحدث خطأ معالج الرسوم فيها أيضًا. وقد
  يختلف سلوك السيارة قليلًا عنه عند 30 إطارًا. يبقى الإعداد الموصى به «الأداء» (720p، ‏30 إطارًا).

**ما اختُبر**
- القائمة السريعة واللوحة (بالعربية والإنجليزية) وN/A أثناء الإيقاف: على REDMAGIC 9 Pro بنسخ اختبار سابقة. 
- ‏FPS بعد الإيقاف، على الهاتف نفسه (النسخة الأمريكية، 720p، حفظ اختباري): بقي N/A طوال 6 مرات إيقاف. وفي المرات الخمس
  التي تُركت فيها اللعبة تكمل، ظهر الرقم في لقطة بين 1.2 وثانيتين بعد المتابعة (نحو 10 ثوانٍ سابقًا): 3 مرات في شاشة البداية
  (30 أو 31)، ومرتين في سباق (29 و30). تابع الرسم دون أن يحسب الإيقاف هبوطًا، وبدأ فارغًا بعد إعادة تشغيل اللعبة.
- عرضت نسخة الاختبار تلك 58 إطارًا للحظة أثناء بدء اللعبة. كانت إطارات سوداء تسبق أول صورة للعبة، وليست سرعتها، ولا
  يحسبها هذا الإصدار. فُحص ذلك ببناء سابق لهذا الإصدار، قبل الترجمات، على الهاتف نفسه: «…» أثناء البدء ثم 30، دون رقم خاطئ في 64 لقطة.
- الملف نفسه في سباقين قصيرين (النسخة الأمريكية، 720p، حفظ اختباري): N/A في 3 مرات إيقاف، وعودة 30 في لقطات بين 1.5
  و2.1 ثانية بعد المتابعة، و30.0 إطارًا في المتوسط في السباق الذي لم يُوقَف. يعمل التسارع والتوجيه باللمس وزر ☰ تحت
  اللوحة. لم يتأكد داخل السباق عمل L1 وL2 وL3 تحت اللوحة (نجحت في فحص منفصل لشاشة اللعبة على الهاتف). تغطي اللوحة مؤقت
  السباق وصور بعض المتسابقين.
- إصلاح الإعدادات: باختبارات آلية فقط.
- اللغات: شوهدت على الهاتف بالصينية التقليدية (كل الصفحات)، وجزئيًا بالعربية والألمانية والفرنسية والبرتغالية والروسية
  واليابانية، ببناءات سابقة لهذا الإصدار. وشوهدت الصفحات الرئيسية بالإيطالية والكورية والبولندية والإسبانية والصينية
  المبسطة بهذا الملف نفسه، طوليًا وأفقيًا. أما الرسائل فوق اللعبة وتغيير الشاشة الضيقة فقيست على الكمبيوتر فقط بخطوط
  الهاتف نفسه، ولم تُشاهد على هاتف.
- على REDMAGIC 9 Pro بحفظ اختباري، وعلى نسخة اختبار سابقة دون تغييرات «أثناء اللعب»: التبديل بين النسختين، ومفتاحا المود
  وضبابية الحركة، وPLAY. سباقات أوروبية: 720p ‏29.9 إطارًا، و900p ‏28.9 إطارًا. سباق أمريكي 720p (بكود 0.9.5): 30.0 إطارًا.
  لم يُختبر: الجلسات الأوروبية الطويلة، والهواتف الأخرى.

</div>

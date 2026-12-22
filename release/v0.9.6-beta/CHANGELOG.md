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

**Know this about the 60 FPS option on the USA edition**
- It is unchanged and still opt-in, but the European tests used the same settings, so the GPU error may happen there too.
  The kart may also behave slightly differently than at 30 FPS. The recommended setting stays Performance (720p, 30 FPS).

**Tested**
- On the REDMAGIC 9 Pro, with test saves, on a test build with the same launcher code except the 1440p text: switching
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

**تنبيه عن خيار 60 إطارًا في النسخة الأمريكية**
- لم يتغير وما زال اختياريًا، لكن الاختبارات الأوروبية استعملت الإعدادات نفسها، فقد يحدث خطأ معالج الرسوم فيها أيضًا. وقد
  يختلف سلوك السيارة قليلًا عنه عند 30 إطارًا. يبقى الإعداد الموصى به «الأداء» (720p، ‏30 إطارًا).

**ما اختُبر**
- على REDMAGIC 9 Pro بحفظ اختباري، وعلى نسخة اختبار بكود الواجهة نفسه عدا نص 1440p: التبديل بين النسختين، ومفتاحا المود
  وضبابية الحركة، وPLAY. سباقات أوروبية: 720p ‏29.9 إطارًا، و900p ‏28.9 إطارًا. سباق أمريكي 720p (بكود 0.9.5): 30.0 إطارًا.
  لم يُختبر: الجلسات الأوروبية الطويلة، والهواتف الأخرى.

</div>

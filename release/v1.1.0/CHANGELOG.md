# Changelog 1.1.0

## 1.1.0 (2026-12-23)

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.0.0; settings, saves, mods, touch layouts and game setup are
kept. The game's native libraries are the same as in 1.0.0.

**No computer needed:** **Game setup → Prepare game files** makes the boot files, the resolution files and the *Unlock Everything*
mod on the phone, from your own copy, for both editions. Your game folder is only read, files already right are left alone, and
replaced ones are kept. Compared on a computer: byte for byte the same as the computer tools' files. Importing boot files still
works.

**Suggested resolution:** on a phone with an Adreno 7xx where no graphics settings were ever chosen, the Play page suggests 720p with
one tap. Nothing changes by itself.

**Measurement panel:** a one-line view (FPS and surface temperature), drag it to any corner, and both choices are remembered. Tap changes
the view; the quick settings have the same choices.

**The app by controller:** move, select, go back and turn the pages with a gamepad, in the pages, the dialogs, the pause menu and the
screen after the game ends. What is chosen has a white frame.

**45 FPS (experimental):** **Graphics → Smoothness** now has one *Frame limit* choice: 30 (the default), 45 or 60 FPS. 45 renders at 480p,
works on both editions and heats the phone less than 60. Motion is even only on a 90 Hz screen: the game asks for it, and where the phone
stays at 60, choose 90 Hz in its display settings.
Measured with the kart standing still on one track: no GPU error in 10 races of up to 9 minutes on the two editions together. Long play
still gets hot (about 50 °C at the surface after 9 minutes), and above 30 FPS the kart may not drive exactly the same after touching a wall.

**GPU driver page:** the phone's own driver is shown with the reason it cannot be used, drivers older than the bundled one are
marked, and deleting one asks first.

**Shader cache as a file:** **Graphics → Advanced: GPU driver** exports this edition's shader cache to one `.zip` and imports it again,
for example after reinstalling the app. Every file in it is checked before the present cache is replaced; a damaged, cut-short or
foreign file changes nothing. Tried on the test phone (USA edition): 1,644 files,
17 MB in a 4.8 MB file, the same again after importing it, and the game loaded all 561 pipelines from it.

---

<div dir="rtl">

## ‏1.1.0 (‏2026-12-23)

**اختُبر على طراز هاتف واحد فقط (REDMAGIC 9 Pro).** يُثبَّت فوق 1.0.0، وتبقى الإعدادات والحفظ والمودات وتخطيطات اللمس وإعداد
اللعبة. مكتبات اللعبة نفسها كما في 1.0.0.

**لا حاجة إلى كمبيوتر:** زر **«إعداد اللعبة» ← «جهّز ملفات اللعبة»** يصنع ملفات الإقلاع وملفات الدقة ومود *فتح كل شيء* على
الهاتف من نسختك أنت، وللنسختين. مجلد لعبتك يُقرأ فقط، والملفات السليمة تُترك كما هي، والمستبدلة تُحفظ. قورنت على الكمبيوتر:
مطابقة بايتًا ببايت لملفات أدوات الكمبيوتر. واستيراد ملفات الإقلاع باقٍ.

**اقتراح الدقة:** على هاتف بمعالج رسوم Adreno 7xx لم تُختر فيه إعدادات رسوم من قبل، تقترح صفحة اللعب دقة 720p بضغطة واحدة. لا يتغير شيء
وحده.

**لوحة القياس:** عرض من سطر واحد (الإطارات وحرارة السطح)، واسحبها إلى أي زاوية، ويُحفظ الاختياران. الضغطة تبدّل العرض، والخيارات نفسها
في القائمة السريعة.

**التطبيق بيد التحكم:** تنقّل واختر وارجع وبدّل الصفحات باليد، في الصفحات والنوافذ وقائمة الإيقاف وشاشة نهاية اللعبة. ويظهر إطار أبيض
حول العنصر المحدد.

**45 إطارًا (تجريبي):** في **الرسوم ← السلاسة** صار *حد الإطارات* خيارًا واحدًا: 30 (الافتراضي) أو 45 أو 60. يعمل 45 بدقة 480p وعلى
النسختين، ويسخّن الهاتف أقل من 60. ولا تنتظم الحركة إلا على شاشة 90 هرتز: تطلبها اللعبة، فإن بقي الهاتف على 60
فاختر 90 من إعدادات شاشته. قيس والسيارة واقفة على حلبة
واحدة، وأكملت النسختان معًا 10 سباقات حتى 9 دقائق دون خطأ في معالج
الرسوم. واللعب الطويل ما زال يسخّن الهاتف (نحو 50° للسطح بعد 9 دقائق)، وقد لا تتطابق القيادة تمامًا فوق 30 إطارًا بعد ملامسة جدار.

**صفحة تعريف الرسوم:** يظهر تعريف الهاتف نفسه مع سبب تعذّر استعماله، وتُميَّز التعريفات الأقدم من المدمج، والحذف يسأل أولًا.

**ذاكرة الـ Shaders في ملف:** من **الرسوم ← متقدم: تعريف الرسوم** تُصدَّر ذاكرة هذه النسخة إلى ملف `.zip` واحد وتُستورد منه، مثلًا بعد
إعادة تثبيت التطبيق. يُفحص كل ملف قبل استبدال الذاكرة الحالية، والملف التالف أو الناقص أو الغريب لا يغيّر شيئًا. جُرّبت على هاتف
الاختبار (النسخة الأمريكية): 1644 ملفًا بحجم 17 MB في ملف من 4.8 MB، وبقيت مطابقة بعد استيرادها، وحمّلت اللعبة منها 561 عنصرًا كلها.

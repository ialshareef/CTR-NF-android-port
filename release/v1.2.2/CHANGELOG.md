# Changelog 1.2.2

## 1.2.2 (2026-12-25)

**Tested on one phone model only (REDMAGIC 9 Pro).** It installs over 1.2.1 and earlier versions; settings, saves, mods, touch layouts and game
setup are kept. No new game features. What is new since 1.2.1:

- **European edition (CUSA14876):** no longer called experimental. Its executable was compared with the USA one: the same game code, built less than a
  minute earlier, with one function compiled differently. The app says instead that it was tested less and has no 60 FPS.
- 60 FPS stays unavailable on it: the game still stopped with a GPU error in 1 of 9 new test sessions (3 of 17 in all). The picture fix of 1.2.1 does
  not prevent that. The USA edition runs the same code, so its 60 FPS option may stop the same way.
- **Measurement panel:** a second line, in blue, shows FPS beside the frame time over the same 8 seconds, each with its own scale. FPS is each frame's
  own time, so a drop is not averaged away. The panel looks for a place that covers no touch control, no indicator and nothing of the race display,
  gets smaller when there is little room, and can be dragged to any place that is free of controls. The detailed view adds waits for the GPU, CPU time, shader compile time and
  the time between pictures on the screen; where the whole of it has no place, these times are shown alone. In some languages with enlarged
  letters the compact view is shown instead.
- **Two experimental measurements**, off by default, under the panel's switch: visual flash detection (looks at small copies of the real pictures, only
  in races) and real GPU time. Tried on one phone (REDMAGIC 9 Pro) in short races at 720p and 30 FPS; no real flash
  happened there, so finding one was only checked on earlier recordings.

Full list: [CHANGELOG](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.2.2/docs/en/CHANGELOG.md).

---

<div dir="rtl">

## ‏1.2.2 (‏2026-12-25)

**اختُبر على طراز هاتف واحد فقط (REDMAGIC 9 Pro).** يُثبَّت فوق 1.2.1 وما قبله، وتبقى الإعدادات والحفظ والمودات وتخطيطات اللمس وإعداد اللعبة.
بلا مزايا جديدة في اللعبة. الجديد منذ 1.2.1:

- **النسخة الأوروبية (CUSA14876):** لم تعد توصف بأنها تجريبية. قورن ملفها التنفيذي بالأمريكي: كود اللعبة نفسه، بُني قبله بأقل من دقيقة، ودالة واحدة
  تختلف في الترجمة. ويذكر التطبيق بدل ذلك أن اختباراتها أقل وأنها دون 60 إطارًا.
- يبقى 60 إطارًا غير متاح لها: توقفت اللعبة بخطأ في معالج الرسوم في جلسة من 9 جلسات اختبار جديدة (3 من 17 في المجموع)، وإصلاح الصورة في 1.2.1 لا
  يمنع ذلك. والأمريكية تشغّل الكود نفسه، فقد يتوقف خيار 60 إطارًا فيها بالطريقة نفسها.
- **لوحة القياس:** خط ثانٍ أزرق يعرض عدد الإطارات في الثانية بجانب زمن الإطار، على الثواني الثماني نفسها، ولكل منهما مقياسه. يُحسب العدد من زمن كل إطار
  نفسه، فلا يخفي المتوسط أي هبوط. وتختار اللوحة مكانًا لا يغطي أزرار اللمس ولا المؤشرات ولا عدّادات السباق، وتصغر إن ضاق المكان، ويمكن سحبها إلى أي مكان خالٍ من الأزرار.
  ويضيف العرض التفصيلي انتظار GPU وزمن CPU وزمن ترجمة المظللات والزمن بين صورة وأخرى على الشاشة؛ وإن لم يتسع
  المكان له كله ظهرت هذه الأزمنة وحدها. وفي بعض اللغات مع تكبير الخط يظهر العرض المختصر بدلًا منها.
- **قياسان تجريبيان** متوقفان افتراضيًا تحت مفتاح اللوحة: كشف الومضات في الصورة (يفحص نسخًا صغيرة من الصور الحقيقية، أثناء السباق فقط)، وزمن GPU الحقيقي.
  جُرّبا على هاتف واحد (REDMAGIC 9 Pro) في سباقات قصيرة بدقة 720p و30 إطارًا. لم تحدث فيها ومضة حقيقية، فالتقاط الومضات مُختبَر على تسجيلات سابقة فقط.

القائمة الكاملة: [سجل التغييرات](https://github.com/ialshareef/CTR-NF-android-port/blob/v1.2.2/docs/ar/CHANGELOG.md).

</div>

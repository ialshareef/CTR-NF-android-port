# Changelog 0.9.5-beta

## 0.9.5-beta (2026-12-22), public beta (community testing build)

**This is a community testing build, not a stable release.** It installs over 0.9.4-beta; settings, saves, mods and
game setup are kept. Your graphics setting is not changed.

**New: an experimental 60 FPS option** (Settings → Graphics → **60 FPS**, opt-in)
- 480p rendering, no motion blur, and the game's 30 FPS limit lifted. USA edition only; greyed out on the European
  edition.
- Measured on the REDMAGIC 9 Pro (3–4 minute races): **58.3–59.7 FPS on average**, about 99% of seconds at 55 FPS or
  more in most races. 720p could only reach about 45 FPS, which is why the option uses 480p (softer image).
- **Not proven stable.** An earlier version of this option (vblank at 480 Hz, as the 60 FPS mod uses) stopped with a
  GPU error ("device lost") in 3 of 9 races. The option now keeps vblank at 60 Hz: 10 races without that error since.
  That is good evidence, not proof; no session longer than 4 minutes was tested.
- **Heat:** the phone warms about 3.5 times faster than at 30 FPS (about +7 °C in a 3-minute race) and reaches 52 °C
  skin temperature after roughly 4–5 minutes. It also drains the battery faster than a USB charger refills it. Use it
  for short sessions; the default (Performance, 720p, 30 FPS) stays the recommended setting.
- The 60 FPS mod still works as before (it keeps vblank at 480 Hz and wins if both are on).

**Tested**
- On the REDMAGIC 9 Pro, installed over 0.9.4-beta: saves, mods and settings unchanged. The figures above, on a test
  save; real driving and the race clock at 60 FPS are not tested yet. Automated: 25 mod and graphics checks, 2,459
  translation checks.

---

<div dir="rtl">

## ‏0.9.5-beta (‏2026-12-22)، نسخة تجريبية عامة (للاختبار المجتمعي)

**هذه نسخة لاختبار المجتمع، وليست إصدارًا مستقرًا.** تُثبَّت فوق 0.9.4-beta، وتبقى الإعدادات والحفظ والمودات وإعداد اللعبة.
لا يتغيّر إعداد الرسوم الذي اخترته.

**جديد: خيار 60 FPS تجريبي** (الإعدادات ← الرسوم ← **60 FPS**، اختياري)
- تصيير 480p دون ضبابية الحركة، مع رفع حد اللعبة البالغ 30 إطارًا. للنسخة الأمريكية فقط، ويظهر رماديًا في الأوروبية.
- القياس على REDMAGIC 9 Pro (سباقات من 3 إلى 4 دقائق): **من 58.3 إلى 59.7 إطارًا في المتوسط**، ونحو 99% من الثواني
  فوق 55 إطارًا في أغلب السباقات. لم تتجاوز 720p نحو 45 إطارًا، لذلك يستعمل الخيار 480p (صورة أنعم).
- **ثباته غير مثبت.** نسخة سابقة من الخيار (تردد vblank ‏480 هرتز كما في مود 60 FPS) توقفت بخطأ في معالج الرسوم
  («device lost») في 3 من 9 سباقات. صار الخيار يُبقي vblank على 60 هرتز: 10 سباقات دون هذا الخطأ منذ ذلك. هذا دليل
  قوي لا برهان، ولم تُختبر جلسة أطول من 4 دقائق.
- **الحرارة:** يسخن الهاتف أسرع بنحو 3.5 مرات من 30 إطارًا (نحو +7 °م في سباق 3 دقائق)، ويبلغ سطحه 52 °م بعد 4 إلى 5
  دقائق تقريبًا، ويستنزف البطارية أسرع مما يشحنها شاحن USB. استعمله لجلسات قصيرة؛ يبقى الإعداد الافتراضي (الأداء،
  720p، ‏30 إطارًا) هو الموصى به.
- مود 60 FPS يعمل كما كان (يُبقي vblank على 480 هرتز، ويغلب إذا فُعّل الاثنان).

**ما اختُبر**
- على REDMAGIC 9 Pro فوق 0.9.4-beta: بقي الحفظ والمودات والإعدادات كما هي. الأرقام أعلاه على حفظ اختباري؛ لم تُختبر
  القيادة الفعلية ولا ساعة السباق عند 60 إطارًا بعد. آليًا: 25 فحصًا للمودات والرسوم و2,459 فحصًا للترجمات.

</div>

# تقرير الرفع إلى GitHub (‏2026-12-14)

| البند | القيمة |
|---|---|
| المستودع | https://github.com/ialshareef/CTR-NF-android-port (عام) |
| الفرع | `main`، وهو الفرع الافتراضي للمستودع |
| الالتزام | `2b59cb8769814319b6d26e29604dfcbfd598deea`: ‏«CTR Android port: GPU diagnostics and performance investigation» |
| الالتزامات المرفوعة | 6: الخمسة السابقة (`d911c44` إلى `bd2badc`)، والالتزام الجديد |
| الدفع | `git push -u origin main`، دفع عادي. لم يُستخدم `--force` ولا `reset --hard` |
| هوية الالتزامات | `CTRNF Android Dev <dev@localhost>`، دون بريد شخصي |

## حالة المستودع قبل الرفع
- **المستودع البعيد كان فارغًا.** أُنشئ في 2026-12-14 09:47 UTC، وحجمه 0، والطلب `GET /commits` أعاد 409 (‏«Git Repository is empty»).
  لذلك لم يكن هناك تاريخ يُدمج أو يُحفظ.
- **المستودع المحلي لم يكن مرتبطًا بأي remote.** أُضيف `origin` ولم يُستبدل أي إعداد.

## المشروع الذي رُفع
- **رُفع المستودع المحلي** `CTR NF android port`، وفيه التحليل والرقع والتطبيق والاختبارات. اسمه يطابق اسم مستودع GitHub.
- **لم تُرفع نسخة العمل في WSL** (`~/Projects/octr-android`، الفرع `android`). هي نسخة من OCTR بحجم 100 ميغابايت، وفيها كود upstream كاملًا.
  المشروع يحفظ عمله عليها رقعًا في `port/patches/`.
  - الرقع 0001 إلى 0018 كانت مُصدَّرة من قبل.
  - التعديلات الـ23 غير الملتزم بها صُدِّرت في الرقعة الجديدة `0019-Graphics-Adreno-diagnostics-and-performance-counters.patch`، بـ`git diff` مع الملف الجديد `bb_perf_hooks.h`.
  - **تحققت من أن 0019 تُطبَّق نظيفة** (`git apply --check`) على نسخة مستخرجة من HEAD في مجلد مؤقت.
  - **نسخة العمل لم تتغير،** ولا التزام فيها.

## الأعداد (الالتزام الجديد)
| | العدد |
|---|---|
| ملفات مضافة | 121 |
| ملفات معدلة | 4 (`.gitignore`، و`tests/README.md`، وملفا `apksigner.txt`) |
| ملفات محذوفة | 0 |
| الأسطر | ‏+22563 / −3 |
| حجم الملفات المرفوعة كلها | نحو 6.6 ميغابايت، وأكبر ملف نحو 1 ميغابايت (نص) |

## أهم ما رُفع
- **الرقع** `port/patches/0001`–`0019`: بناء المحمّل لـ ARM64، والجسر مع FEX، ومكتبة الرسوم لـ Android، ومن 0019:
  - أدوات تشخيص Adreno
  - Dynamic State Re-emission (`BB_REEMIT_*`)
  - تجارب المزامنة (`BB_SPLIT/WAIT_BEFORE_3053` و`BB_AHB_CPU_FENCE`)
  - تجارب نقل الصور وضغطها
  - عدّادات الأداء `BB_PERF`
- **تطبيق الاختبار** `port/app/`:
  - Turnip افتراضيًا عند وجوده في الحزمة
  - نظام مراقبة الأداء والحرارة (`Monitor.java`) واللوحة على الشاشة (`PerfOverlay.java`)
  - الأزرار والصوت
  - `build.sh`
- **التحليل** `analysis/`: تقارير `ADRENO_*` التسعة، و`TURNIP_DRIVER_TEST.md`، وخطط النقل، والتدقيق، و`AUTONOMOUS_PROJECT_STATUS.md`.
- **الاختبارات** `tests/`:
  - `bridge/` و`present/` و`picture/` و`gpu/`
  - `gpu/build-turnip.sh`: بناء Mesa Turnip من المصدر الرسمي
  - `perf/`: ‏`adb-monitor.sh`، و`pull-session.sh`، و`race.sh` و`overhead.sh` و`thermal.sh` مع بوابات الحرارة
- **إعدادات Android وVulkan:** ‏`AndroidManifest.xml` لكل تطبيق، ومحمّل التعريف في الرقع (`vk_driver_loader`)، وإعدادات `BB_*` الموثقة في README.

## ما استُبعد ولماذا
| المستبعد | السبب |
|---|---|
| `sources/` (‏779 ميغابايت) | مصادر مرجعية لأطراف أخرى: OCTR وBBA وBloodborne-Android. ليست من عمل المشروع، وتبقى «النسخة المرجعية» دون تعديل. كانت في `.gitignore` من قبل |
| `apk app/` و`analysis/reference_apks/v0.4.0/` و`v0.5.14/` | ملفات APK مرجعية لطرف آخر ومحتوياتها المستخرجة، وفيها Turnip جاهز غير موثوق. رُفعت البيانات الوصفية النصية فقط (`analysis/reference_apks/metadata/`، وهي في التاريخ منذ `2f4f9ad`) |
| `*.apk`، و`*.aab`، و`build/` | مخرجات بناء. لا نشر لأي APK |
| `.claude/` | إعدادات Claude Code المحلية. أُضيف إلى `.gitignore` |
| `*.keystore`، و`*.jks` | مفاتيح توقيع. أُضيفت إلى `.gitignore`. مفتاح الاختبار يُولَّد محليًا عند البناء، ولم يكن في المستودع |
| ملفات اللعبة (`CUSA*/`، و`eboot.bin`، و`sce_sys/`، و`*.pkg`، وحفظ اللعبة) | محمية بحقوق الملكية. هي على الهاتف فقط، وليست في هذا المجلد، و`.gitignore` يستبعدها |
| مكتبة Turnip المبنية (`libvulkan_freedreno.so`)، و`libbbgpu.so`، و`liboctr.so` | ثنائيات مبنية. يعاد بناؤها بالنصوص البرمجية |
| سجلات اللعبة، وصور المباريات، وجلسات المراقبة (في مجلد مؤقت خارج المستودع) | فيها إخراج اللعبة وصورها (أصول محمية). النتائج ملخَّصة في التقارير |

## فحص الملفات الحساسة
- **أسماء الملفات:** لا APK، ولا `.so`، ولا مفاتيح، ولا keystore، ولا ملفات لعبة أو ROM أو PAK أو حفظ.
- **المحتوى:**
  - لا كلمات مرور ولا رموز ولا مفاتيح خاصة.
  - البريد الوحيد هو `noreply@anthropic.com` في سطور Co-Authored-By داخل الرقع.
  - `-storepass android` في `tests/bridge/app/build-apk.sh` هي كلمة مرور مفتاح التصحيح العامة المعروفة في Android، لمفتاح يُولَّد محليًا.
- **الصور الخمس** (`port/results/stage4-5`، و`tests/present/result-*`) لقطات من برنامج الاختبار الخاص بنا: مربع ومثلث وشاشة خطأ، ولا شيء من اللعبة.
  و`port/results/stage5/game.log` سجل برنامج الاختبار نفسه.
- **البيانات الشخصية:** استُبدلت قبل الرفع، دون أن يتغير المعنى، وبعد نسخة احتياطية في مجلد النسخ الاحتياطية المؤقت (`publish-20261214`):
  - مسار WSL الذي فيه اسم المستخدم صار `~/Projects/OCTR-NitroFueled-PC`، في ملفين.
  - مسارات Windows إلى المجلد المؤقت صارت `<scratchpad>`، ومسار المجلد صار `<repo>`، في 6 ملفات.
  - مسار SDK صار `<ANDROID_SDK>` في ملفي `apksigner.txt`.

## مشكلات
- **اسم مستخدم Windows باقٍ في التاريخ.** هو جزء من مسار Android SDK في ملفي `analysis/reference_apks/metadata/*.apksigner.txt`، في الالتزام القديم `2f4f9ad` وما بعده.
  - أُزيل من النسخة الحالية، ويبقى في الالتزامات الثلاثة الأقدم.
  - حذفه منها يتطلب إعادة كتابة التاريخ ثم دفعًا قسريًا، وهذا ممنوع، فتركته.
  - ليس سرًا: هو اسم حساب Windows، لا بريد ولا كلمة مرور.
- **أداة `gh` غير مثبتة.** التحقق تم عبر `git ls-remote` وواجهة GitHub العامة (`api.github.com`).
- **المصادقة** تمت بـ Git Credential Manager في المتصفح، ولم تمر أي بيانات اعتماد عبري.

## التحقق من GitHub
- `git ls-remote origin`: ‏`refs/heads/main` = ‏`2b59cb8769814319b6d26e29604dfcbfd598deea`، مطابق للمحلي.
- `GET /repos/ialshareef/CTR-NF-android-port/commits/main` يعيد الـ sha نفسه، بتاريخ 2026-12-14T09:53:52Z.
- `GET /contents/port/patches` يعرض 19 رقعة.
- `git status -sb`: ‏`main...origin/main`، دون فرق.

العمل المحلي مستمر. اختبارات الحرارة B وC وD كانت تعمل على الهاتف أثناء الرفع، ولم تتأثر.

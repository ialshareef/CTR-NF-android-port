# Install 0.9.1-beta · تثبيت 0.9.1-beta

**Community testing build, not a stable release.** · **نسخة لاختبار المجتمع، وليست إصدارًا مستقرًا.**

Needs: an ARM64 phone with Android 11 or newer (tested only on a Snapdragon 8 Gen 3 / Adreno 750 phone), about 25 GB
free for the game, and **your own legal copy** of CTR Nitro-Fueled for PS4 with update 1.21 (USA CUSA13795 supported,
Europe CUSA14876 experimental). The app contains no game files and downloads none.
المتطلبات: هاتف ARM64 بنظام Android 11 أو أحدث (اختُبر على هاتف Snapdragon 8 Gen 3 / Adreno 750 فقط)، ونحو 25 GB فارغة
للعبة، و**نسختك القانونية** من CTR Nitro-Fueled لجهاز PS4 بالتحديث 1.21 (الأمريكية CUSA13795 مدعومة، والأوروبية CUSA14876
تجريبية). التطبيق لا يحتوي ملفات اللعبة ولا يحمّلها.

1. **Check the download / تحقق من الملف:** `CTR-NF-Android-0.9.1-beta.apk` must match its line in `SHA256SUMS.txt`
   (`sha256sum -c SHA256SUMS.txt --ignore-missing`, or `certutil -hashfile CTR-NF-Android-0.9.1-beta.apk SHA256` on
   Windows). Package `dev.ctrnf.testapp`, version 0.9.1-beta (versionCode 10), signing certificate SHA-256
   `525fc201c68c81e02880a216b93b9e7c67231c18056b6cdacdb5354d2318529b` (the same key as 0.7-beta to 0.9.0-beta).
   يجب أن يطابق `CTR-NF-Android-0.9.1-beta.apk` سطره في `SHA256SUMS.txt`. الحزمة `dev.ctrnf.testapp`، الإصدار
   0.9.1-beta (versionCode 10)، وبصمة شهادة التوقيع أعلاه (المفتاح نفسه من 0.7-beta إلى 0.9.0-beta).
2. **Already on 0.8-beta or newer / لديك 0.8-beta أو أحدث:** open the app; it offers 0.9.1-beta (or **About → Check
   for Updates**). Or install the APK over your current version. **Don't uninstall**: that deletes the game files and
   saves inside the app. Your settings, saves, mods and game setup are kept.
   افتح التطبيق وسيعرض 0.9.1-beta (أو **حول ← التحقق من التحديثات**)، أو ثبّت الملف فوق الإصدار الحالي. **لا تلغِ
   التثبيت**، لأنه يحذف ملفات اللعبة والحفظ داخل التطبيق. تبقى إعداداتك وحفظك وموداتك وإعداد لعبتك.
3. **New install / تثبيت جديد:** install the APK (Android asks to allow installs from your browser or file manager),
   then open **CTR port**. The app follows the phone's language; change it with **🌐**.
   ثبّت الملف (يطلب Android السماح بالتثبيت من المتصفح أو مدير الملفات)، ثم افتح **CTR port**. يتبع التطبيق لغة الهاتف،
   وتغيّرها من **🌐**.
4. **Your game / لعبتك:** recommended layout `game/CTR-Port/US` and `game/CTR-Port/EU` on the phone's storage (create
   the folders yourself and copy your game into them). In **Game setup → Edition folders**, choose the folder of your
   edition. The game is read in place; nothing is copied or changed.
   الترتيب المقترح `game/CTR-Port/US` و`game/CTR-Port/EU` على ذاكرة الهاتف (أنشئ المجلدات وانسخ لعبتك إليها). من
   **«إعداد اللعبة» ← «مجلدات النسخ»** اختر مجلد نسختك. تُقرأ اللعبة في مكانها، ولا يُنسخ شيء ولا يتغير.
5. **Boot files / ملفات الإقلاع:** made once on a computer from your game (OCTR Nitro-Fueled, or
   `tools/prepare/prepare_boot.py`), then **Game setup → Import boot files from a folder…**. Then **PLAY**.
   تُصنع مرة واحدة على الكمبيوتر من لعبتك، ثم **«استيراد ملفات الإقلاع من مجلد…»**، ثم **PLAY**.

Before updating, a copy of your saves off the phone is a good idea: **Saves → Export saves to a folder…**.
قبل التحديث يُستحسن حفظ نسخة من الحفظ خارج الهاتف: **«الحفظ» ← «تصدير الحفظ إلى مجلد…»**.

Problems: [Troubleshooting](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.1-beta/docs/en/TROUBLESHOOTING.md) ·
[حل المشكلات](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.1-beta/docs/ar/TROUBLESHOOTING.md) ·
[Report a bug / بلاغ خلل](https://github.com/ialshareef/CTR-NF-android-port/issues/new/choose)

Full guide / الدليل الكامل: [English](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.1-beta/docs/en/INSTALLATION.md) ·
[العربية](https://github.com/ialshareef/CTR-NF-android-port/blob/v0.9.1-beta/docs/ar/INSTALLATION.md)

**New in 0.9.1-beta / الجديد في 0.9.1-beta:** before updating you can also use **Saves → Export Save** for each edition;
the backup can be put back with **Import / Restore Save**. European players: 720p needs files made once on a computer
from your own `eboot.bin` (see the changelog).
قبل التحديث يمكنك أيضًا استعمال **«الحفظ» ← «تصدير الحفظ»** لكل نسخة، وتُعاد النسخة بـ **«استيراد / استعادة الحفظ»**. لاعبو
النسخة الأوروبية: دقة 720p تحتاج ملفات تُصنع مرة واحدة على الكمبيوتر من `eboot.bin` الخاص بك (انظر سجل التغييرات).

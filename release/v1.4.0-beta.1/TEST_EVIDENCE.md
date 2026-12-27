# Test evidence for 1.4.0-beta.1

> English first · الملخص العربي في الأسفل

Lines from the logs of 2026-12-27, on one phone (REDMAGIC 9 Pro, Android 16). The full logs are kept privately; only the lines that matter are here.

## From the source to the APK

| Step | Result |
|---|---|
| Source commit `c19d76a38562ec1e1075db8b7bb8f0b1a8783359` against the source archive | The same 689 files |
| App built from the archive alone, against the APK | All 94 entries the same |
| APK on the phone against this APK | Same SHA-256 |

To check it yourself: compare the archive's `ctr-nf-android-port` folder with that commit, build with `port/app/build.sh` ([build guide](../../docs/BUILD_GUIDE.md)) and compare the entries of the two APKs. The signature differs without the project's key.

## Neo Bowser City 1.3.1, European edition, test save

The number before each line is its line in the log.

```text
   2  A| mods: nbc: its track can be left (a handle that is none is passed over)
   5  A| settings: graphics performance 720p, motion blur off; mod nbc 1.3.1; mod unlock-everything 1.0
3995  LOADING LEVEL: 'octane/t929_neo_bowser_city/t929_neo_bowser_city'
4228  level finished loading in 6.81 secs (127.20)
5533  LOADING LEVEL: 'octane/octane_startscreen/octane_startscreen'
5710  level finished loading in 5.57 secs (167.62)
7035  LOADING LEVEL: 'octane/t929_neo_bowser_city/t929_neo_bowser_city'
7257  level finished loading in 6.94 secs (210.85)
8619  LOADING LEVEL: 'octane/octane_startscreen/octane_startscreen'
8802  level finished loading in 5.57 secs (248.21)
9640  A| ended with code 137
```

Code 137 is the app's own Exit Game. An added Turnip T30 driver was in use. The kart stood at the start; the track was not driven.

## Crash Cove, European edition in Arabic, test save

```text
3553  LOADING LEVEL: 'octane/t111_crash_cove/t111_crash_cove'
3865  level finished loading in 9.40 secs (121.64)
6724  LOADING LEVEL: 'octane/octane_startscreen/octane_startscreen'
6932  level finished loading in 5.85 secs (188.72)
```

The race was left before the finish.

## Baku Christmas

No phone log. With the same missing files supplied it loaded on OCTR's PC version, European edition. Its files are locked for that version, so this app refuses it.

## The entry in crash.txt

```text
--- Sun Dec 27 02:57:12 GMT+03:00 2026 (GameActivityStub) phone maker's game assistant, ignored
java.lang.NullPointerException: Attempt to invoke virtual method 'void android.view.KeyMapObserver.stop(android.app.Activity)' on a null object reference
	at com.zte.gameassist.app.GameActivityStub.unregisterObserver(GameActivityStub.java:137)
	at com.zte.gameassist.app.GameActivityStub.-$$Nest$munregisterObserver(Unknown Source:0)
	at com.zte.gameassist.app.GameActivityStub$WorkHandler.handleMessage(GameActivityStub.java:60)
	at android.os.Handler.dispatchMessage(Handler.java:110)
	at android.os.Looper.loopOnce(Looper.java:282)
	at android.os.Looper.loop(Looper.java:397)
	at android.os.HandlerThread.run(HandlerThread.java:85)
```

No line is this app's. The class is in the phone's own system framework.

## Automated tests

50 groups of launcher tests, 0 failures, on this code before the APK was built.

---

<div dir="rtl">

## الملخص العربي

- **من المصدر إلى التطبيق:** ملفات حفظة المصدر الـ689 مطابقة لأرشيف المصدر، والتطبيق المبني من الأرشيف وحده مطابق لملف التطبيق في محتوياته الـ94.
- **Neo Bowser City:** حُمّل مرتين (6.81 و6.94 ثانية) وخُرج منه مرتين (5.57 ثانية كل مرة)، والسيارة واقفة عند البداية. لم يُقَد المضمار.
- **خليج كراش بالعربية:** حُمّل في 9.40 ثانية، وتُرك السباق قبل نهايته.
- **Baku Christmas:** لا سجل له على الهاتف. جُرّب على نسخة OCTR للحاسوب فقط، ويرفضه التطبيق لأن ملفاته مقفلة.
- **`crash.txt`:** كل أسطر الخطأ من كود الشركة المصنّعة أو Android.

</div>

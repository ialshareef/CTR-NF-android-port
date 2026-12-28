#!/usr/bin/env bash
# test-app.sh COMMIT RELEASED.apk KEYSTORE RELAY_URL OUT.apk : internet rooms in the separate test app (dev.ctrnf.mptest), beside the
# published one. Native libraries and assets are the released APK's (assets/i18n and licenses: this commit's); works in ~/mp-poc/app10 only.
# The relay's address goes into this build and is not kept in the repository.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); W=~/mp-poc/app10; ID=dev.ctrnf.mptest; rel=$2 ks=$3 url=$4 out=$5
[[ $url == wss://* ]] || { echo "the relay must be wss://"; exit 1; }
mkdir -p $W; rm -rf $W/src $W/pub $W/apk; mkdir $W/src $W/pub $W/apk
git -c safe.directory='*' -c core.autocrlf=false -C "${REPO:-$R}" archive "$1" port/app | tar -x -C $W/src; A=$W/src/port/app
python3 -I - $A "$url" <<'PY'
import sys
A,url=sys.argv[1:]
def sub(f,*rs):
    s=open(f'{A}/{f}',encoding='utf-8',newline='').read().replace('\r\n','\n')
    for a,b,n in rs:
        if s.count(a)!=n: sys.exit(f'{f}: {s.count(a)} times: {a}')
        s=s.replace(a,b)
    open(f'{A}/{f}','w',encoding='utf-8',newline='\n').write(s)
sub('AndroidManifest.xml',('android:versionCode="53" android:versionName="1.4.0-beta.5-test1"','android:versionCode="18" android:versionName="0.0.18-net7"',1),('android:label="CTR port"','android:label="CTR MP TEST"',2),('android:name="ctrnf.relay" android:value="wss://ctr-rooms.ctrport.workers.dev"',f'android:name="ctrnf.relay" android:value="{url}"',1))
sub('MainActivity.java',('"dev.ctrnf.testapp.COMMAND"','"dev.ctrnf.mptest.COMMAND"',1))
sub('Updater.java',('static Result check(Context c) {','static Result check(Context c) { return new Result(); } // TEST APP: never offers a release\n    static Result checkOff(Context c) {',1))
PY
python3 -I -c 'import zipfile,sys;zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])' "$rel" $W/pub
cd $W/apk; cp -r ../pub/assets ../pub/lib .; cp $A/i18n/strings.txt assets/i18n/strings.txt; mkdir classes
sdk=~/Android/Sdk; T=$(ls -d $sdk/build-tools/* | sort -V | tail -1); jar=$(ls -d $sdk/platforms/android-* | sort -V | tail -1)/android.jar
"$T/aapt2" compile --dir $A/res -o res.zip
"$T/aapt2" link --rename-manifest-package $ID --rename-resources-package $ID --manifest $A/AndroidManifest.xml -A assets --auto-add-overlay -R res.zip -I "$jar" -o base.apk
javac -Xlint:-options --release 11 -cp "$jar" -d classes $A/*.java ~/Projects/ctr-bridge-build/bba/tools/android/frontend/src/ro/cobrabm/fexdroid/BbPresent.java 2>&1 | { grep -v "^Note" || true; }
"$T/d8" --release --min-api 30 --lib "$jar" --output . $(find classes -name '*.class')
zip -q base.apk classes.dex lib/arm64-v8a/*
"$T/zipalign" -f 4 base.apk aligned.apk
"$T/apksigner" sign --ks "$ks" --ks-pass pass:android --out "$out" aligned.apk
echo "== identity"; "$T/aapt2" dump badging "$out" | grep -E "^package|application-label:|launchable" | cut -c1-150; "$T/apksigner" verify --print-certs "$out" | grep SHA-256
echo "== against the released APK"; mkdir n; python3 -I -c 'import zipfile,sys;zipfile.ZipFile(sys.argv[1]).extractall("n")' "$out"; diff -rq ../pub n || true
"$T/zipalign" -c 4 "$out" && sha256sum "$out"

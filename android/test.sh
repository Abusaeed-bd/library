#!/bin/bash
# Installs the debug app and its tests on the running emulator and collects screenshots,
# then opens the shrunken release build to be sure it starts.
cd "$(dirname "$0")/app/build/outputs/apk"
P=io.github.abusaeedbd.library
adb install -r -t debug/app-debug.apk && adb install -r -t androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tee /tmp/out/test.log
mkdir -p /tmp/out/pics && adb exec-out run-as $P tar c -C files pics | tar x -C /tmp/out || true
adb logcat -d -t 400 '*:E' > /tmp/out/logcat.txt

{ adb uninstall $P
keytool -genkeypair -keystore /tmp/t.jks -alias t -keyalg RSA -validity 9 -storepass android -keypass android -dname CN=t
"$(ls -d $ANDROID_HOME/build-tools/* | tail -1)/apksigner" sign --ks /tmp/t.jks --ks-pass pass:android --out /tmp/release.apk release/*.apk
adb install /tmp/release.apk; adb logcat -c
adb shell am start -W -a android.intent.action.VIEW -d 'https://abusaeed-bd.github.io/library/?b=BK-0001' $P; } 2>&1 | tee /tmp/out/release-steps.txt; sleep 8
adb exec-out screencap -p > /tmp/out/pics/20_release.png
adb logcat -d | grep -E 'FATAL|AndroidRuntime' > /tmp/out/release.log
echo "release running: $(adb shell pidof $P)" | tee -a /tmp/out/test.log
adb shell pidof $P && [ ! -s /tmp/out/release.log ] && grep -q '^OK (' /tmp/out/test.log

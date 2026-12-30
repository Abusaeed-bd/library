#!/bin/bash
# Installs the debug app and its tests on the running emulator and collects screenshots.
cd "$(dirname "$0")/app/build/outputs/apk"
P=io.github.abusaeedbd.library
adb install -r -t debug/app-debug.apk && adb install -r -t androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w $P.test/androidx.test.runner.AndroidJUnitRunner | tee /tmp/out/test.log
mkdir -p /tmp/out/pics && adb exec-out run-as $P tar c -C files pics | tar x -C /tmp/out || true
adb logcat -d -t 400 '*:E' > /tmp/out/logcat.txt
grep -q '^OK (' /tmp/out/test.log

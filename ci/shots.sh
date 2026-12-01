#!/bin/bash
# Runs INSIDE the emulator-runner script step on the CI host. $1 = locale (e.g. ar-MA).
set -x
adb install -r app.apk
adb root || true
sleep 3
adb shell setprop persist.sys.locale "$1"
adb shell setprop ctl.restart zygote || true
sleep 25
adb wait-for-device
sleep 5
SIZE=$(adb shell wm size | tr -d '\r' | awk '/Physical size/{print $3}')
W=${SIZE%x*}; H=${SIZE#*x}
echo "screen ${W}x${H}"
tap() { adb shell input tap "$1" "$2"; sleep 2; }
shot() { adb exec-out screencap -p > "shots/$1"; }
mkdir -p shots
NX=$((W/2)); NY=$((H*81/100))
# seed docs BEFORE first launch (package dir exists after install)
adb shell mkdir -p /data/data/com.temzit.vault/files/docs
adb push seed/index.json /data/data/com.temzit.vault/files/index.json
adb push seed/doc1.png /data/data/com.temzit.vault/files/docs/doc1.png
adb push seed/doc2.pdf /data/data/com.temzit.vault/files/docs/doc2.pdf
# intro: 4 pages
adb shell monkey -p com.temzit.vault -c android.intent.category.LAUNCHER 1
sleep 5
shot 01_intro_p1.png
tap $NX $NY; shot 02_intro_p2.png
tap $NX $NY; shot 03_intro_p3.png
tap $NX $NY; shot 04_intro_p4.png
tap $NX $NY; sleep 3; shot 05_main_docs.png
# bottom nav tabs
tap $((W/2)) $((H*96/100)); shot 06_main_center.png
tap $((W*25/100)) $((H*96/100)); shot 07_tab_left.png
tap $((W*75/100)) $((H*96/100)); shot 08_tab_right.png
tap $((W/2)) $((H*96/100))
# open first document card
tap $((W/2)) $((H*32/100)); sleep 3; shot 09_viewer.png
adb shell input keyevent KEYCODE_BACK; sleep 2
# rotation: phones must stay portrait (app locks); tablets rotate
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
sleep 3
adb shell monkey -p com.temzit.vault -c android.intent.category.LAUNCHER 1
sleep 4
shot 10_rotated.png
adb shell settings put system user_rotation 0

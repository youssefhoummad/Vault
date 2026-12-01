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
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard
mkdir -p shots
tap_label() {
  adb shell uiautomator dump /sdcard/uidump.xml >/dev/null 2>&1
  adb shell cat /sdcard/uidump.xml > /tmp/ui.xml 2>/dev/null
  C=$(python3 ci/tap.py "$1") || { echo "TAP MISS: $1"; return 1; }
  echo "TAP $1 -> $C"
  adb shell input tap $C
  sleep 2
}
shot() { adb exec-out screencap -p > "shots/$1"; }
focus() { adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" || true; }
# seed docs BEFORE first launch (package dir exists after install)
adb shell mkdir -p /data/data/com.temzit.vault/files/docs
adb push seed/index.json /data/data/com.temzit.vault/files/index.json
adb push seed/doc1.png /data/data/com.temzit.vault/files/docs/doc1.png
adb push seed/doc2.pdf /data/data/com.temzit.vault/files/docs/doc2.pdf
# pushed files are root-owned with wrong SELinux label; hand them to the app uid or the app cannot read them
UG=$(adb shell stat -c '%u:%g' /data/data/com.temzit.vault | tr -d '\r')
adb shell chown -R "$UG" /data/data/com.temzit.vault/files
adb shell restorecon -R /data/data/com.temzit.vault/files
adb shell ls -la /data/data/com.temzit.vault/files /data/data/com.temzit.vault/files/docs
# intro: 4 pages
adb shell monkey -p com.temzit.vault -c android.intent.category.LAUNCHER 1
sleep 5
focus
shot 01_intro_p1.png
tap_label 'التالي|Next'; shot 02_intro_p2.png
tap_label 'التالي|Next'; shot 03_intro_p3.png
tap_label 'التالي|Next'; shot 04_intro_p4.png
tap_label 'ابدأ الاستخدام|Get started'; sleep 3; focus; shot 05_main_docs.png
# bottom nav tabs
tap_label 'حسب الأشخاص|By person'; shot 06_tab_people.png
tap_label 'تاريخ الانتهاء|Expiry'; shot 07_tab_expiry.png
tap_label 'حسب النوع|By type'; shot 08_tab_type.png
# open first document card (title is stored Arabic in both locales)
tap_label 'بطاقة التعريف الوطنية'; sleep 3; focus; shot 09_viewer.png
adb shell input keyevent KEYCODE_BACK; sleep 2
# rotation: phones must stay portrait (app locks); tablets rotate
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
sleep 3
adb shell monkey -p com.temzit.vault -c android.intent.category.LAUNCHER 1
sleep 4
focus
shot 10_rotated.png
adb shell settings put system user_rotation 0

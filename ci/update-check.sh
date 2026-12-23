#!/bin/bash
# Runs on the CI emulator host. Proves that the new build installs over the published one
# without losing the vault, then photographs the app.
#   $1 = published (old) APK, $2 = new APK, $3 = locale, $4 = output dir
set -u
PKG=com.temzit.vault
OLD=$1
NEW=$2
LOC=${3:-ar-MA}
OUT=${4:-shots}
mkdir -p "$OUT"

fail() { echo "FAIL: $*" >&2; echo "$*" > "$OUT/FAILED.txt"; exit 1; }
shot() { adb exec-out screencap -p > "$OUT/$1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null; }
tap_label() {
  dump
  C=$(python3 ci/tap.py "$1") || { echo "TAP MISS: $1"; return 1; }
  echo "TAP $1 -> $C"
  adb shell input tap $C
  sleep 2
}
vc() { adb shell dumpsys package $PKG | grep -m1 versionCode | tr -d '\r'; }
firstinstall() { adb shell dumpsys package $PKG | grep -m1 firstInstallTime | tr -d '\r'; }
filesums() { adb shell "cd /data/data/$PKG/files && sha256sum index.json docs/*" | tr -d '\r'; }

echo "== locale $LOC"
adb root || true
sleep 3
adb wait-for-device
adb shell setprop persist.sys.locale "$LOC"
adb shell settings put system system_locales "$LOC" || true
adb shell setprop ctl.restart zygote || true
sleep 25
adb wait-for-device
sleep 5
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard

echo "== install the published build"
adb install -r "$OLD" || fail "could not install the published APK"
adb root || true
sleep 3
adb wait-for-device
echo "old: $(vc)"

echo "== seed four documents into the published build"
adb shell mkdir -p /data/data/$PKG/files/docs
adb push seed/index.json /data/data/$PKG/files/index.json >/dev/null || fail "push index"
adb push seed/doc1.png /data/data/$PKG/files/docs/doc1.png >/dev/null || fail "push png"
adb push seed/doc2.pdf /data/data/$PKG/files/docs/doc2.pdf >/dev/null || fail "push pdf"
UG=$(adb shell stat -c '%u:%g' /data/data/$PKG | tr -d '\r')
adb shell chown -R "$UG" /data/data/$PKG/files
adb shell restorecon -R /data/data/$PKG/files
BEFORE_SUMS=$(filesums)
echo "$BEFORE_SUMS"

echo "== open the published build"
adb logcat -c
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 6
# first run: through the introduction (four steps)
tap_label 'التالي|Next' || true; tap_label 'التالي|Next' || true
tap_label 'التالي|Next' || true; tap_label 'ابدأ الاستخدام|Get started' || true
sleep 3
dump
grep -q 'بطاقة التعريف الوطنية' /tmp/ui.xml || fail "the published build does not show the seeded documents"
shot 01_before_update.png
OLD_FIRST=$(firstinstall)

echo "== install the new build in place (fails outright if the certificate differs)"
adb install -r "$NEW" || fail "in-place update refused: different certificate or lower versionCode"
NEW_VC=$(vc)
NEW_FIRST=$(firstinstall)
echo "new: $NEW_VC / $NEW_FIRST (was $OLD_FIRST)"
[ "$OLD_FIRST" = "$NEW_FIRST" ] || fail "firstInstallTime changed: this was a reinstall, not an update"
echo "$NEW_VC" | grep -q "versionCode=29" || fail "unexpected versionCode after update: $NEW_VC"

echo "== the vault contents must be byte-identical after the update"
AFTER_SUMS=$(filesums)
if [ "$BEFORE_SUMS" != "$AFTER_SUMS" ]; then
  echo "before:"; echo "$BEFORE_SUMS"; echo "after:"; echo "$AFTER_SUMS"
  fail "stored documents changed during the update"
fi

echo "== reopen the updated build"
adb shell am force-stop $PKG
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 6
dump
# the header count is the honest check: the fourth card sits below the fold on a phone
grep -qE '4 وثيقة|4 documents' /tmp/ui.xml || fail "after the update the app does not report 4 documents"
grep -q 'بطاقة التعريف الوطنية' /tmp/ui.xml || fail "after the update the first document is missing from the list"
if grep -qE 'التالي|Next' /tmp/ui.xml; then fail "the introduction came back after the update"; fi
shot 02_after_update.png

echo "== a normal save must rewrite the index and keep a recovery copy"
tap_label 'حسب النوع|By type' || true
dump
C=$(python3 ci/tap.py 'بطاقة التعريف الوطنية') || fail "the document card is not on screen"
adb shell input swipe $C $C 1200          # long press opens the edit form
sleep 3
dump
grep -q 'اسم الوثيقة' /tmp/ui.xml || fail "the edit form did not open"
tap_label 'حفظ|Save' || true
sleep 3
adb shell "ls -la /data/data/$PKG/files" | tr -d '\r' > /tmp/ls.txt
cat /tmp/ls.txt
grep -q 'index.json.bak' /tmp/ls.txt || fail "no recovery copy of the index was written"
dump
grep -q 'بطاقة التعريف الوطنية' /tmp/ui.xml || fail "the document disappeared after a save"
shot 03_after_save.png

echo "== a damaged index must not empty the vault"
adb shell am force-stop $PKG
adb shell "echo 'not json at all' > /data/data/$PKG/files/index.json"   # break the JSON for real
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 6
dump
grep -qE '4 وثيقة|4 documents' /tmp/ui.xml || fail "damaged index: the vault came up with fewer documents"
grep -q 'بطاقة التعريف الوطنية' /tmp/ui.xml || fail "damaged index: the documents are not shown"
adb shell "ls /data/data/$PKG/files" | tr -d '\r' > /tmp/ls2.txt
cat /tmp/ls2.txt
grep -q 'index.json.bad' /tmp/ls2.txt || fail "the damaged index was not preserved"
shot 04_damaged_index_recovered.png

echo "== photographs"
tap_label 'حسب الأشخاص|By person' || true; shot 05_tab_people.png
tap_label 'تاريخ الانتهاء|Expiry' || true; shot 06_tab_expiry.png
tap_label 'حسب النوع|By type' || true; shot 07_tab_type.png
tap_label 'بطاقة التعريف الوطنية' || true; sleep 3; shot 08_viewer.png
WH=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | head -1); W=${WH%x*}; H=${WH#*x}
adb shell input tap $((W/2)) $((H/2)); sleep 2; shot 09_viewer_bar.png
tap_label 'مشاركة|Share' || true; sleep 2
tap_label 'حجب أجزاء|with redaction' || true; sleep 3; shot 10_redact.png
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_label 'بحث|Search' || true; sleep 2; shot 11_search.png
tap_label 'القائمة|Menu' || true; sleep 2; shot 12_menu.png
tap_label 'الإعدادات|Settings' || true; sleep 3; shot 13_settings.png
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_label 'القائمة|Menu' || true; sleep 2
tap_label 'حول التطبيق|About' || true; sleep 2; shot 14_about.png
adb shell input keyevent KEYCODE_BACK; sleep 1
tap_label 'القائمة|Menu' || true; sleep 2
tap_label 'تصدير|Export' || true; sleep 3; shot 15_export_dialog.png
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
# English, from the in-app switch
tap_label 'القائمة|Menu' || true; sleep 2
tap_label 'الإعدادات|Settings' || true; sleep 3
tap_label 'English' || true; sleep 3; shot 16_settings_english.png
adb shell input keyevent KEYCODE_BACK; sleep 2; shot 17_list_english.png

echo "== no crash in the log"
adb logcat -d > /tmp/logcat.txt
if grep -qE 'FATAL EXCEPTION|E AndroidRuntime.*com\.temzit\.vault' /tmp/logcat.txt; then
  grep -A20 -E 'FATAL EXCEPTION|E AndroidRuntime' /tmp/logcat.txt | head -60 > "$OUT/CRASH.txt"
  fail "the app crashed during the run"
fi

echo "OK: update kept every document, no crash"
echo "OK: update kept every document, no crash" > "$OUT/PASSED.txt"

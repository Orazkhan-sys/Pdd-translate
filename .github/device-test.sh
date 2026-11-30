set -euo pipefail
app=$(find inputs -name app-debug.apk)
tests=$(find inputs -name app-debug-androidTest.apk)
adb install -r -t "$app"
adb install -r -t "$tests"
adb shell input keyevent 82
adb shell wm dismiss-keyguard
adb shell am instrument -w -r com.example.pddtranslator.preview.test/androidx.test.runner.AndroidJUnitRunner | tee device-result.txt
grep -F 'OK (' device-result.txt
# Installation over an existing package with the same signer must preserve private app data.
adb shell run-as com.example.pddtranslator.preview sh -c "'echo available > files/update-check'"
adb install -r "$app"
adb shell run-as com.example.pddtranslator.preview cat files/update-check | grep -F available

#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
image='system-images;android-33;google_apis;x86_64'
sdkmanager "emulator" "$image" > /tmp/sdk.log
echo no | avdmanager create avd -n thor -k "$image" --force
emulator -avd thor -gpu swiftshader -no-window -no-audio -no-boot-anim -no-snapshot > /tmp/avd.log 2>&1 &
trap 'adb logcat -b crash -d || true; tail -25 /tmp/avd.log; adb emu kill || true' EXIT
timeout 150 adb wait-for-device
for i in {1..100}; do
    if [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; then break; fi
    sleep 2
done
adb shell input keyevent 82
adb install ThorHub-0.1.0-alpha.apk
adb shell am start -W -n dev.thorhub.alpha/dev.thorhub.app.MainActivity
verify() {
  sleep 2
  adb shell uiautomator dump /sdcard/hub.xml
  adb exec-out cat /sdcard/hub.xml > /tmp/hub.xml
  grep -oE 'text="[^"]+"' /tmp/hub.xml | head -40 || true
  grep -q "$1" /tmp/hub.xml
}
verify "ThorHub"
adb shell input keyevent KEYCODE_BUTTON_L1
verify "Choose folder"
adb shell input keyevent KEYCODE_BUTTON_L1
verify "Orbit Drift"
adb shell input keyevent KEYCODE_DPAD_RIGHT
adb shell input keyevent KEYCODE_BUTTON_Y
verify "Search current tab"
adb shell input keyevent KEYCODE_BACK
adb shell input keyevent KEYCODE_BACK
adb shell am start -W -n dev.thorhub.alpha/dev.thorhub.app.MainActivity
verify "ThorHub"
adb shell settings put global overlay_display_devices 1280x720/240
sleep 4
verify "Show ThorHub"
adb shell input keyevent KEYCODE_DPAD_DOWN
adb shell input keyevent KEYCODE_DPAD_CENTER
sleep 2
adb shell input keyevent KEYCODE_BUTTON_X
sleep 3
adb shell settings delete global overlay_display_devices
verify "ThorHub"
test -z "$(adb logcat -b crash -d | grep dev.thorhub.alpha || true)"

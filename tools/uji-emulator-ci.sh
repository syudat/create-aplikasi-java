#!/bin/bash
set -x
SDK="$ANDROID_HOME"
SDKM=$(ls -d "$SDK"/cmdline-tools/*/bin/sdkmanager | head -n1)
yes | "$SDKM" --licenses > /dev/null 2>&1 || true
"$SDKM" "emulator" "system-images;android-29;default;x86_64" || exit 0
export PATH="$SDK/emulator:$SDK/platform-tools:$PATH"
echo no | "$SDK"/cmdline-tools/latest/bin/avdmanager create avd -n uji -k "system-images;android-29;default;x86_64" -d pixel_4 --force || exit 0
emulator -avd uji -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot &
adb wait-for-device
for i in $(seq 1 120); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 10
done
adb shell getprop sys.boot_completed
APK=$(find app/build/outputs/apk -name '*.apk' | head -n1)
echo "APK=$APK"
adb install -r "$APK"
adb shell am start -n com.pembuataplikasi/com.androlua.JavaHomeActivity
# Tunggu AutoUjiEmulator selesai (maks 90 menit), cetak baris UJI-PLUS berkala
for i in $(seq 1 180); do
  adb logcat -d -s UJI-PLUS > /tmp/uji-plus.log 2>/dev/null
  grep -q "SELESAI semua uji" /tmp/uji-plus.log && break
  sleep 30
done
echo "===== HASIL UJI-PLUS ====="
cat /tmp/uji-plus.log
adb emu kill || true
exit 0

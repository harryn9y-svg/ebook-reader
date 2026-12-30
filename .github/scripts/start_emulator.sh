#!/usr/bin/env bash
# Creates and boots an Android 16 emulator with the SDK tools already on the GitHub runner.
set -euo pipefail
bin="$ANDROID_HOME/cmdline-tools/latest/bin"
export PATH="$bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
printf '%s\n' "$bin" "$ANDROID_HOME/platform-tools" "$ANDROID_HOME/emulator" >> "$GITHUB_PATH"

# The emulator wants several GB for its data partition; drop toolchains this job never uses.
sudo rm -rf /usr/share/dotnet /opt/ghc /usr/local/.ghcup /usr/share/swift
df -h "$HOME" | tail -1

# The plain Android image runs far fewer background services than the Google one, which overloads 2 cores.
api=${EMULATOR_API:-36}
image="system-images;android-$api;default;x86_64"
sdkmanager --list 2>/dev/null | grep -q "$image" || image="system-images;android-$api;google_apis;x86_64"
echo "$image"

(yes 2>/dev/null || true) | sdkmanager --install platform-tools emulator "$image" > /dev/null
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME" emulator-results
echo no | avdmanager create avd --force --name test --package "$image" --device pixel_6

# Same layout as a phone 411 dp wide, with a quarter of the pixels to draw in software.
sed -i -E '/^(hw.lcd.(width|height|density)|skin\.|showDeviceFrame|hw.ramSize|hw.cpu.ncore)/d' "$ANDROID_AVD_HOME/test.avd/config.ini"
printf '%s\n' hw.lcd.width="${EMULATOR_WIDTH:-540}" hw.lcd.height="${EMULATOR_HEIGHT:-1200}" hw.lcd.density="${EMULATOR_DENSITY:-210}" hw.ramSize="${EMULATOR_RAM:-3072}" hw.cpu.ncore=2 >> "$ANDROID_AVD_HOME/test.avd/config.ini"

emulator -accel-check
nohup emulator -avd test -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim -partition-size 4096 \
  > emulator-results/emulator.txt 2>&1 &
pid=$!

booted() { [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; }
until booted; do
  if ! kill -0 "$pid" 2>/dev/null || [ "$SECONDS" -gt 480 ]; then
    tail -50 emulator-results/emulator.txt
    exit 1
  fi
  sleep 3
done
# The first boot keeps working in the background for a while; wait until that calms down.
for _ in $(seq 40); do
  load=$(adb shell cat /proc/loadavg | cut -d. -f1)
  echo "Tải máy ảo: $load"
  [ "${load:-99}" -lt 3 ] && break
  sleep 8
done
adb shell input keyevent 82
adb shell wm size
echo "Android $(adb shell getprop ro.build.version.release) đã khởi động"

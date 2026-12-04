#!/usr/bin/env bash
set -euo pipefail

if [ -f "${HOME}/.config/light-dnd/env.sh" ]; then
  # shellcheck source=/dev/null
  source "${HOME}/.config/light-dnd/env.sh"
elif [ -f /etc/profile.d/light-dnd.sh ]; then
  # shellcheck source=/dev/null
  source /etc/profile.d/light-dnd.sh
else
  export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk-amd64}"
  export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
  export ANDROID_SDK_ROOT="${ANDROID_HOME}"
  export PATH="${JAVA_HOME}/bin:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools:${ANDROID_HOME}/emulator:${PATH}"
fi

USER_NAME="$(id -un)"
if [ -e /dev/kvm ] && [ ! -w /dev/kvm ]; then
  if sudo -n true >/dev/null 2>&1; then
    sudo setfacl -m "u:${USER_NAME}:rw" /dev/kvm || sudo chmod a+rw /dev/kvm
  fi
fi

if adb devices 2>/dev/null | grep -E 'emulator-[0-9]+[[:space:]]+device' >/dev/null; then
  echo "emulator already running"
  exit 0
fi

wait_boot() {
  adb wait-for-device
  local i boot
  for i in $(seq 1 60); do
    boot="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')"
    if [ "${boot}" = "1" ]; then
      return 0
    fi
    sleep 2
  done
  echo "emulator did not finish booting" >&2
  return 1
}

install_lightos() {
  local apk=""
  for candidate in \
    /opt/light-os/LightOSEmulator.apk \
    "${HOME}/.local/share/light-os/LightOSEmulator.apk"
  do
    if [ -f "${candidate}" ]; then
      apk="${candidate}"
      break
    fi
  done
  if [ -z "${apk}" ]; then
    echo "LightOS emulator apk not found; skipping system install"
    return 0
  fi
  if adb shell pm path com.thelightphone.sdk.emulator 2>/dev/null | grep -q '^package:'; then
    echo "LightOS emulator already installed"
    return 0
  fi
  adb root || true
  adb remount || true
  adb reboot || true
  wait_boot
  adb root
  adb remount
  adb shell mkdir -p /system/priv-app/LightOSEmulator
  adb push "${apk}" /system/priv-app/LightOSEmulator/LightOSEmulator.apk
  adb shell chmod 644 /system/priv-app/LightOSEmulator/LightOSEmulator.apk
  adb reboot || true
  wait_boot
}

display="${DISPLAY:-:1}"
display_num="${display#:}"
display_num="${display_num%%.*}"
window_args=(-scale 0.55)
# A socket file can linger after the X server is gone. Connect before using it.
if ! python3 - "${display_num}" <<'PY'
import socket, sys
s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
s.settimeout(1)
try:
    s.connect("/tmp/.X11-unix/X" + sys.argv[1])
except OSError:
    sys.exit(1)
PY
then
  export QT_QPA_PLATFORM=offscreen
  unset DISPLAY
  window_args=(-no-window)
else
  export DISPLAY=":${display_num}"
fi

emulator \
  -avd lp3 \
  -writable-system \
  -no-snapshot \
  -gpu swiftshader_indirect \
  -no-metrics \
  -no-boot-anim \
  -accel on \
  -memory 2048 \
  -partition-size 2048 \
  "${window_args[@]}" &
emu_pid=$!
wait_boot
install_lightos
wait "${emu_pid}"

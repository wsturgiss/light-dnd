#!/usr/bin/env bash
set -euo pipefail

[ ! -d '/agent/repos/light-dnd' ] || cd '/agent/repos/light-dnd' || exit $?

export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk
export PATH="${JAVA_HOME}/bin:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools:${ANDROID_HOME}/emulator:${PATH}"

export DEBIAN_FRONTEND=noninteractive
sudo apt-get update
# JDK 21 runs Gradle (JDK 26 breaks Android jlink). The Light plugin
# compiles with jvmToolchain(17), so a JDK 17 install must be on disk too.
sudo apt-get install -y --no-install-recommends \
  openjdk-21-jdk \
  openjdk-17-jdk \
  unzip \
  curl \
  ca-certificates \
  openssl \
  acl \
  libnss3 \
  libxcomposite1 \
  libxcursor1 \
  libxi6 \
  libxtst6 \
  libxrandr2 \
  libasound2t64 \
  libpulse0 \
  libgl1 \
  libxkbfile1 \
  libx11-xcb1

if [ ! -x "${JAVA_HOME}/bin/java" ]; then
  echo "JDK 21 is required at ${JAVA_HOME} (newer JDKs break Android jlink)" >&2
  exit 1
fi

# /dev/kvm is often gid 103 without a named group in this image.
if [ -e /dev/kvm ]; then
  kvm_gid="$(stat -c '%g' /dev/kvm)"
  if ! getent group kvm >/dev/null; then
    sudo groupadd -g "${kvm_gid}" kvm 2>/dev/null || sudo groupadd kvm
  fi
  sudo usermod -aG kvm ubuntu || true
  sudo setfacl -m "u:ubuntu:rw" /dev/kvm || sudo chmod a+rw /dev/kvm
fi

if [ ! -x "${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager" ]; then
  sudo mkdir -p "${ANDROID_HOME}"
  sudo chown -R ubuntu:ubuntu "${ANDROID_HOME}"
  tmp="$(mktemp -d)"
  curl -fsSL -o "${tmp}/cmdtools.zip" \
    https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip
  unzip -q "${tmp}/cmdtools.zip" -d "${tmp}"
  mkdir -p "${ANDROID_HOME}/cmdline-tools"
  rm -rf "${ANDROID_HOME}/cmdline-tools/latest"
  mv "${tmp}/cmdline-tools" "${ANDROID_HOME}/cmdline-tools/latest"
  rm -rf "${tmp}"
fi
sudo chown -R ubuntu:ubuntu "${ANDROID_HOME}"

set +o pipefail
yes | sdkmanager --licenses >/dev/null || true
set -o pipefail

sdkmanager --install \
  "platform-tools" \
  "emulator" \
  "platforms;android-36" \
  "build-tools;35.0.0" \
  "build-tools;36.0.0"

# LP3-like image: API 34, no Play Store, test-keys (required for the LightOS emulator).
# `default` is AOSP. aosp_atd and google_apis are fallbacks, still without Play.
image_id=""
for candidate in \
  "system-images;android-34;default;x86_64" \
  "system-images;android-34;aosp_atd;x86_64" \
  "system-images;android-34;google_apis;x86_64"
do
  if sdkmanager --install "${candidate}"; then
    image_id="${candidate}"
    break
  fi
done
if [ -z "${image_id}" ]; then
  echo "No API 34 x86_64 system image could be installed" >&2
  exit 1
fi
echo "Using system image ${image_id}"

sudo ln -sfn "${ANDROID_HOME}/platform-tools/adb" /usr/local/bin/adb
sudo ln -sfn "${ANDROID_HOME}/cmdline-tools/latest/bin/sdkmanager" /usr/local/bin/sdkmanager
sudo ln -sfn "${ANDROID_HOME}/cmdline-tools/latest/bin/avdmanager" /usr/local/bin/avdmanager
sudo ln -sfn "${ANDROID_HOME}/emulator/emulator" /usr/local/bin/emulator

sudo tee /etc/profile.d/light-dnd.sh >/dev/null <<'EOF'
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk
export PATH="${JAVA_HOME}/bin:${ANDROID_HOME}/cmdline-tools/latest/bin:${ANDROID_HOME}/platform-tools:${ANDROID_HOME}/emulator:${PATH}"
EOF
sudo chmod 644 /etc/profile.d/light-dnd.sh

if ! grep -q '^sdk.dir=' local.properties 2>/dev/null; then
  echo "sdk.dir=${ANDROID_HOME}" >> local.properties
fi

# Public AOSP platform test key. Only works on emulator images signed with test-keys.
if [ ! -f sdk/emulator/keys/platform.jks ]; then
  mkdir -p sdk/emulator/keys
  keytmp="$(mktemp -d)"
  curl -fsSL -o "${keytmp}/platform.x509.pem" \
    https://raw.githubusercontent.com/wfairclough/android_aosp_keys/refs/heads/master/platform.x509.pem
  curl -fsSL -o "${keytmp}/platform.pk8" \
    https://raw.githubusercontent.com/wfairclough/android_aosp_keys/refs/heads/master/platform.pk8
  openssl pkcs8 -inform DER -nocrypt -in "${keytmp}/platform.pk8" -out "${keytmp}/platform.pem"
  openssl pkcs12 -export \
    -in "${keytmp}/platform.x509.pem" \
    -inkey "${keytmp}/platform.pem" \
    -name platform \
    -out "${keytmp}/platform.p12" \
    -passout pass:android
  keytool -importkeystore \
    -srckeystore "${keytmp}/platform.p12" \
    -srcstoretype PKCS12 \
    -srcstorepass android \
    -destkeystore sdk/emulator/keys/platform.jks \
    -deststoretype JKS \
    -deststorepass android
  rm -rf "${keytmp}"
fi

# 1080x1240 at 3.92" is the Light Phone III panel (about 420 dpi).
sysdir="$(printf '%s/' "${image_id}" | tr ';' '/')"
cfg="${HOME}/.android/avd/lp3.avd/config.ini"
if [ ! -f "${cfg}" ] || ! grep -Fq "image.sysdir.1=${sysdir}" "${cfg}"; then
  avdmanager delete avd -n lp3 >/dev/null 2>&1 || true
  echo no | avdmanager create avd -n lp3 -k "${image_id}" --force
  cat >> "${cfg}" <<'EOF'
hw.lcd.width=1080
hw.lcd.height=1240
hw.lcd.density=420
hw.keyboard=yes
hw.ramSize=2048
hw.initialOrientation=portrait
showDeviceFrame=no
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader_indirect
EOF
fi

chmod +x ./gradlew
./gradlew -DlightSdk.toolOnly=true :tool:assembleDebug --no-daemon --stacktrace
./gradlew :sdk:emulator:assembleDebug --no-daemon --stacktrace
sudo mkdir -p /opt/light-os
sudo cp sdk/emulator/build/outputs/apk/debug/emulator-debug.apk /opt/light-os/LightOSEmulator.apk
sudo chmod 644 /opt/light-os/LightOSEmulator.apk

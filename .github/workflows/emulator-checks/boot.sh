#!/usr/bin/env bash
# Boots a fresh emulator for one job of emulator-checks (emulator-checks T4): installs the Google Play x86_64 image of
# API $API, creates a pixel_6 AVD with a 6 GB data partition, 4 GB RAM and no hardware keyboard, and boots it headless
# with KVM and SwiftShader. The image and the emulator that the cache restored are used as they are; sdkmanager
# downloads only what is not installed in the revision cache-key.sh read (emulator-image-cache T3). The emulator's
# output goes to $EVIDENCE/emulator.log, the image, the revisions and the build to $EVIDENCE/image.txt.
#
# Environment: API (34 or 37), EVIDENCE (the job's evidence folder), ANDROID_HOME (the runner image's SDK), IMAGE,
# IMAGE_REVISION and EMULATOR_REVISION (the outputs image, image-revision and emulator-revision of cache-key.sh).
set -euo pipefail
: "${API:?}" "${EVIDENCE:?}" "${IMAGE:?}" "${IMAGE_REVISION:?}" "${EMULATOR_REVISION:?}"
mkdir -p "$EVIDENCE"

# KVM for the runner user.
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules >/dev/null
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm

# The emulator's shared libraries, which the runner image lacks.
sudo apt-get update -qq >/dev/null
for p in libpulse0 libnss3 libxcomposite1 libxcursor1 libxdamage1 libxi6 libxtst6 libgl1 libegl1 libxkbfile1 libbsd0 \
  libasound2t64 libdrm2 libgbm1 libxshmfence1; do
  sudo apt-get install -y -qq "$p" >/dev/null 2>&1 || echo "apt: $p not installed"
done

sdk="$ANDROID_HOME/cmdline-tools/latest/bin"
yes | "$sdk/sdkmanager" --licenses >/dev/null || true
image=$IMAGE
echo "image: $image" | tee "$EVIDENCE/image.txt"
# revisions ‹when›: whether the emulator and the image are installed in the expected revisions, into image.txt;
# returns 1 when one is not.
revisions() {
  local installed rc=0 package expected found
  installed=$("$sdk/sdkmanager" --list_installed 2>/dev/null)
  for package in "emulator=$EMULATOR_REVISION" "$image=$IMAGE_REVISION"; do
    expected=${package#*=}
    package=${package%%=*}
    found=$(awk -F'|' -v p="$package" '{ gsub(/[ \t\r]/, "", $1); gsub(/[ \t\r]/, "", $2) } $1 == p { print $2; exit }' <<< "$installed")
    if [ "$found" = "$expected" ]; then
      echo "$1: $package $expected installed" | tee -a "$EVIDENCE/image.txt"
    else
      echo "$1: $package $expected not installed (installed: ${found:-none})" | tee -a "$EVIDENCE/image.txt"
      rc=1
    fi
  done
  return "$rc"
}
revisions "before sdkmanager" || echo "sdkmanager downloads what is not installed" | tee -a "$EVIDENCE/image.txt"
"$sdk/sdkmanager" "emulator" "platform-tools" "$image" >/dev/null
# What the job saves in the cache under the key of these revisions (T2).
revisions "after sdkmanager" || { echo "::error::sdkmanager installed other revisions than the cache key's"; exit 1; }
ldd "$ANDROID_HOME/emulator/qemu/linux-x86_64/qemu-system-x86_64" | grep "not found" | grep -v -E "AndroidEmu|libandroid-emu|libemugl|libc\+\+|libglib2_linux|libprotobuf|libabseil" || true
"$ANDROID_HOME/emulator/emulator" -version | head -n1 | tee -a "$EVIDENCE/image.txt"

# One AVD folder for avdmanager and the emulator (avdmanager alone would use the XDG folder).
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | "$sdk/avdmanager" create avd -n checks -k "$image" -d pixel_6 --force
# A larger data partition and RAM for Chrome; the hardware keyboard off so the soft keyboard behaves as on a phone.
cfg="$ANDROID_AVD_HOME/checks.avd/config.ini"
{
  echo "disk.dataPartition.size=6G"
  echo "hw.ramSize=4096"
  echo "hw.keyboard=no"
  echo "hw.camera.back=none"
  echo "hw.camera.front=none"
} >> "$cfg"

adb="$ANDROID_HOME/platform-tools/adb"
# Every adb call below goes through adbr (except the first wait for the device, which is itself the wait). On a
# connection error ("device offline", "no devices/emulators found", "device '…' not found", "error: closed"), and on a
# shell call that exits 0 with no output while adb get-state does not answer "device" (emulator-checks-split T4), it
# waits for the device (at most 60 s) and tries again, up to 3 tries in all, each retry logged; any other error ends
# the script as before (set -e). Its output is adb's standard output; adb's error output goes to standard error.
adbr() {
  local try out rc err msg state
  err=$(mktemp)
  for try in 1 2 3; do
    rc=0
    out=$("$adb" "$@" 2>"$err") || rc=$?
    msg="$(cat "$err") $out"
    state=device
    if [ "$rc" -eq 0 ] && [ "$1" = shell ] && [ -z "$out" ]; then
      state=$("$adb" get-state 2>&1 | tr -d '\r' | tail -n 1) || true
    fi
    if [ "$rc" -eq 0 ] && [ "$state" = device ]; then
      rm -f "$err"
      printf '%s\n' "$out"
      return 0
    fi
    if [ "$rc" -eq 0 ]; then
      echo "adbr: adb $* returned nothing while get-state answered ${state:-nothing} (try $try of 3)" >&2
    elif grep -q -E "device offline|no devices/emulators found|device '.*' not found|error: closed" <<< "$msg"; then
      echo "adbr: adb $* failed on try $try of 3 ($(tr '\n' ' ' <<< "$msg" | cut -c1-160))" >&2
    else
      cat "$err" >&2
      rm -f "$err"
      printf '%s\n' "$out"
      return "$rc"
    fi
    if [ "$try" -lt 3 ]; then
      echo "adbr: waiting for the device (at most 60 s), then try $((try + 1))" >&2
      timeout 60 "$adb" wait-for-device || true
      sleep 2
    fi
  done
  cat "$err" >&2
  rm -f "$err"
  printf '%s\n' "$out"
  return "$rc"
}

# The adb server writes its key before the emulator starts, so the image trusts it (else "device unauthorized").
adbr start-server >/dev/null
[ -s "$HOME/.android/adbkey" ] || { echo "::error::adb wrote no key"; exit 1; }

# G5 only: the back camera shows a picture file, which G5 replaces with the QR code a check scans (F4); every
# other group keeps the cameras off.
camera=()
if [ "${GROUP:-}" = "G5" ]; then
  mkdir -p _camera
  python3 -c 'import sys; sys.path.insert(0, ".github/workflows/emulator-checks"); import qr; open("_camera/scene.png", "wb").write(qr.scene(None))'
  camera=(-camera-back "imagefile:$PWD/_camera/scene.png")
  echo "camera: back imagefile:$PWD/_camera/scene.png" | tee -a "$EVIDENCE/image.txt"
fi

nohup "$ANDROID_HOME/emulator/emulator" -avd checks -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swiftshader_indirect -cores 4 "${camera[@]}" > "$EVIDENCE/emulator.log" 2>&1 &

timeout 300 "$adb" wait-for-device || { tail -n 30 "$EVIDENCE/emulator.log"; echo "::error::no emulator device"; exit 1; }
for _ in $(seq 1 180); do
  if [ "$(adbr shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then break; fi
  sleep 2
done
# adb may drop the connection right after the boot ("error: closed", "device offline", or a read that returns nothing
# while the device is offline); adbr waits and retries.
prop() {
  adbr shell getprop "$1"
}
[ "$(prop sys.boot_completed | tr -d '\r')" = "1" ] || { echo "::error::the emulator did not boot"; exit 1; }
prop ro.build.fingerprint | tee -a "$EVIDENCE/image.txt"
prop ro.build.version.sdk | tee -a "$EVIDENCE/image.txt"
# design M29: the Play Store is turned off before any group starts, so it installs no update during the job (an
# update of Google Play services kills every process that loaded its code, Chrome too) and every job runs the
# image's own versions. No check uses the Play Store.
vending=$(adbr shell pm disable-user --user 0 com.android.vending | tr -d '\r')
echo "Play Store: $vending" | tee -a "$EVIDENCE/image.txt"
case "$vending" in
  *"new state: disabled-user"*) ;;
  *) echo "::warning::the Play Store could not be turned off: $vending" ;;
esac
if [ "${#camera[@]}" -gt 0 ]; then
  grep -i -E "camera|imagefile" "$EVIDENCE/emulator.log" | head -n 20 | tee -a "$EVIDENCE/image.txt" || true
  adbr shell dumpsys media.camera | grep -i -E "number of camera|camera id|facing|device version" | head -n 12 \
    | tee -a "$EVIDENCE/image.txt" || true
fi
# Let the launcher and Play services settle.
sleep 30

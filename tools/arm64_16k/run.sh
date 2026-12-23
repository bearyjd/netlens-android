#!/bin/bash
# Loads the arm64-v8a libraries of a built APK on a real 16 KB ARM kernel, and runs iperf there.
# Usage: ANDROID_HOME=... JAVA_HOME=... tools/arm64_16k/run.sh <foss release apk> <empty work folder>
#
# No phone or KVM needed: QEMU emulates the CPU in software. It boots the 16 KB kernel from Google's
# Android 15 arm64 image with a small init, then starts Android's own runtime (dalvikvm) and linker.
# It is not a full Android boot: the app's screens and binding to a Wi-Fi network are not covered.
# API 35 on purpose: Android 16 can run 4 KB-aligned libraries in a compatibility mode.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); apk=$(realpath "$1"); mkdir -p "$2"; work=$(realpath "$2")
image=arm64-v8a-ps16k-35_r05.zip
sha1=9d834fe640beff22d25025a8028b98ab4366be4d
export PATH="$JAVA_HOME/bin:$PATH"
cd "$work"
[ -f image.zip ] || curl -sSf -o image.zip "https://dl.google.com/android/repository/sys-img/google_apis/$image"
echo "$sha1  image.zip" | sha1sum -c -
[ -d img ] || unzip -q image.zip -d img
gzip -dc img/arm64-v8a/kernel-ranchu > Image
rm -rf guest classes; mkdir -p guest classes parts

platform="$ANDROID_HOME/platforms/android-35/android.jar"
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
javac -nowarn --release 11 -cp "$platform" -d classes "$here/LoadCheck.java"
find classes -name '*.class' -print0 | xargs -0 "$tools/d8" --min-api 29 --lib "$platform" --output guest/main.jar
cp "$apk" guest/app.apk
# Controls: the 4 KB one must be refused, otherwise a pass would prove nothing.
cc=$(ls "$ANDROID_HOME"/ndk/*/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang | sort -V | tail -1)
echo 'static int v = 7; int control(void) { return ++v; }' > control.c
"$cc" -shared -Wl,-z,max-page-size=4096 -o guest/libcontrol4k.so control.c
"$cc" -shared -Wl,-z,max-page-size=16384 -o guest/libcontrol16k.so control.c

podman build -q -t netlens-arm64-16k "$here" >/dev/null
podman run --rm -v "$work:/w:Z" -v "$here:/t:ro,z" netlens-arm64-16k bash /t/pack.sh
podman run --rm -v "$work:/w:Z" netlens-arm64-16k timeout 900 qemu-system-aarch64 \
  -M virt,gic-version=3 -cpu max,pauth-impdef=on -accel tcg,thread=multi -smp 6 -m 6G \
  -nographic -no-reboot -nic none -kernel /w/Image -initrd /w/initrd.gz \
  -append "console=ttyAMA0 rdinit=/init loglevel=5 panic=5" > boot.log 2>&1 || true
grep -aE '^(PASS|FAIL|RESULT)' boot.log | tr -d '\r' || true
tr -d '\r' < boot.log | grep -aqx 'RESULT ALL PASS' || { echo "Failed; see $work/boot.log"; exit 1; }

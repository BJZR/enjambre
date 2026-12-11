#!/usr/bin/env bash
set -euo pipefail

# Compila Enjambre. Uso:
#   ./build.sh              -> compatible (Android 6+) y universal (Android 8+)
#   ./build.sh compatible   -> solo compatible
#   ./build.sh universal    -> solo universal
#
# El APK es 100% Kotlin/Dalvik: no hay código nativo, así que corre en
# cualquier CPU (arm64, armv7, x86, x86_64).

export JAVA_HOME="${JAVA_HOME:-/data/user/0/com.oc.ide/files/usr/lib/jvm/java-17-openjdk}"
export PATH="$JAVA_HOME/bin:/data/user/0/com.oc.ide/files/usr/bin:$PATH"

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${SDK:-/data/user/0/com.oc.ide/files/.tools/sdk}"
PLATFORM="$SDK/platforms/android-35/android.jar"
BUILD_TOOLS="$SDK/build-tools/android-15"
AAPT2="${AAPT2:-/data/user/0/com.oc.ide/files/usr/bin/aapt2}"
D8="${D8:-/data/user/0/com.oc.ide/files/usr/bin/d8}"
APKSIGNER_JAR="${APKSIGNER_JAR:-/data/user/0/com.oc.ide/files/usr/share/java/apksigner.jar}"
KOTLINC="${KOTLINC:-/data/user/0/com.oc.ide/files/.tools/kotlinc/bin/kotlinc}"
KOTLIN_STDLIB="${KOTLIN_STDLIB:-/data/user/0/com.oc.ide/files/.tools/kotlinc/lib/kotlin-stdlib.jar}"
ZIPALIGN="${ZIPALIGN:-$BUILD_TOOLS/zipalign}"

KS="$ROOT/enjambre.keystore"
KS_ALIAS="enjambre"
KS_PASS="enjambre"
VERSION="1.0.0"

APP="$ROOT/app/src/main"
SRC="$APP/java"
BUILD="$ROOT/build"
DIST="$ROOT/dist"
mkdir -p "$DIST" "$ROOT/docs/download"

if [ ! -f "$KS" ]; then
  echo "==> Generando keystore"
  keytool -genkeypair -v \
    -keystore "$KS" \
    -alias "$KS_ALIAS" \
    -storepass "$KS_PASS" \
    -keypass "$KS_PASS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Enjambre, O=BJZR, C=ES" >/dev/null 2>&1
fi

build_variant() {
  local MIN="$1"
  local OUT="$2"
  local NAME="$3"

  echo "==> [$NAME] minSdk=$MIN"
  local B="$BUILD/$NAME"
  rm -rf "$B"
  mkdir -p "$B/res" "$B/classes" "$B/apk" "$B/gen"

  echo "    recursos"
  "$AAPT2" compile --dir "$APP/res" -o "$B/res/res.zip"
  "$AAPT2" link \
    -o "$B/apk/base.apk" \
    -I "$PLATFORM" \
    --manifest "$APP/AndroidManifest.xml" \
    --min-sdk-version "$MIN" \
    --target-sdk-version 35 \
    --version-code 1 \
    --version-name "$VERSION" \
    --auto-add-overlay \
    "$B/res/res.zip"

  echo "    kotlin"
  mapfile -t SRCS < <(find "$SRC" -name "*.kt" | sort)
  "$KOTLINC" \
    -classpath "$PLATFORM:$KOTLIN_STDLIB" \
    -d "$B/classes" \
    -jvm-target 17 \
    -no-reflect \
    -no-stdlib \
    -nowarn \
    "${SRCS[@]}"

  echo "    dex"
  mapfile -t CLASSES < <(find "$B/classes" -name "*.class")
  "$D8" --lib "$PLATFORM" --min-api "$MIN" --output "$B/apk" "$KOTLIN_STDLIB" "${CLASSES[@]}"

  echo "    empaquetando"
  cd "$B/apk"
  cp base.apk "enjambre-unsigned.apk"
  zip -q -u -j "enjambre-unsigned.apk" classes.dex

  local APK_IN="enjambre-unsigned.apk"
  if [ -x "$ZIPALIGN" ] && "$ZIPALIGN" -h >/dev/null 2>&1; then
    if "$ZIPALIGN" -f 4 "$APK_IN" "enjambre-aligned.apk" >/dev/null 2>&1; then
      echo "    zipalign ok"
      APK_IN="enjambre-aligned.apk"
    fi
  fi

  echo "    firmando"
  "$JAVA_HOME/bin/java" -jar "$APKSIGNER_JAR" sign \
    --ks "$KS" \
    --ks-key-alias "$KS_ALIAS" \
    --ks-pass "pass:$KS_PASS" \
    --key-pass "pass:$KS_PASS" \
    --out "$DIST/$OUT" \
    "$APK_IN"

  cp "$DIST/$OUT" "$ROOT/docs/download/$OUT"
  ls -lh "$DIST/$OUT"
}

TARGET="${1:-all}"
if [ "$TARGET" = "all" ] || [ "$TARGET" = "compatible" ]; then
  build_variant 23 "enjambre-${VERSION}-compatible.apk" "compatible"
fi
if [ "$TARGET" = "all" ] || [ "$TARGET" = "universal" ]; then
  build_variant 26 "enjambre-${VERSION}-universal.apk" "universal"
fi

echo "==> Listo"

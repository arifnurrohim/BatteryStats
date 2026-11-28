#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

PROJ="$(cd "$(dirname "$0")" && pwd)"
SDK_JAR="${ANDROID_JAR:-/data/data/com.termux/files/home/.build-tools/android-35/android.jar}"
BUILD="$PROJ/build"
APK="$PROJ/BatteryStats.apk"
LIBS="$PROJ/libs"
SHIZUKU_JARS=(
    "$LIBS/shizuku-api.jar"
    "$LIBS/shizuku-provider.jar"
    "$LIBS/shizuku-aidl.jar"
    "$LIBS/shizuku-shared.jar"
    "$LIBS/annotation-1.3.0.jar"
)
CLASSPATH="$SDK_JAR:$(IFS=:; echo "${SHIZUKU_JARS[*]}")"

# Optional signing config, e.g. env_BatteryStats (KEYSTORE, KEY_ALIAS, STORE_PASS, KEY_PASS).
ENV_FILE="${ENV_FILE:-$PROJ/env_BatteryStats}"
if [ -f "$ENV_FILE" ]; then
    set -a
    . "$ENV_FILE"
    set +a
fi

KEYSTORE="${KEYSTORE:-release.keystore}"
case "$KEYSTORE" in
    /*) KS_PATH="$KEYSTORE" ;;
    *)  KS_PATH="$PROJ/$KEYSTORE" ;;
esac
KEY_ALIAS="${KEY_ALIAS:-battery}"
STORE_PASS="${STORE_PASS:-batterystats}"
KEY_PASS="${KEY_PASS:-$STORE_PASS}"

if [ ! -f "$SDK_JAR" ]; then
    echo "android.jar not found: $SDK_JAR" >&2
    exit 1
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/flat" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex"

echo "[1/6] compiling resources"
aapt2 compile --dir "$PROJ/res" -o "$BUILD/flat"

echo "[2/6] linking resources"
aapt2 link \
    -o "$BUILD/base.apk" \
    -I "$SDK_JAR" \
    --manifest "$PROJ/AndroidManifest.xml" \
    --java "$BUILD/gen" \
    --min-sdk-version 26 \
    --target-sdk-version 34 \
    --auto-add-overlay \
    $(find "$BUILD/flat" -name '*.flat')

echo "[3/6] compiling java"
javac -source 8 -target 8 \
    -classpath "$CLASSPATH" \
    -d "$BUILD/classes" \
    $(find "$PROJ/src" "$BUILD/gen" -name '*.java')

echo "[4/6] dexing"
d8 --release --lib "$SDK_JAR" --min-api 26 \
    --output "$BUILD/dex" \
    $(find "$BUILD/classes" -name '*.class') \
    "${SHIZUKU_JARS[@]}"

cp "$BUILD/base.apk" "$BUILD/app.apk"
(cd "$BUILD/dex" && zip -q -u "$BUILD/app.apk" classes.dex)

echo "[5/6] aligning"
zipalign -f 4 "$BUILD/app.apk" "$BUILD/aligned.apk"

echo "[6/6] signing"
if [ ! -f "$KS_PATH" ]; then
    keytool -genkeypair \
        -keystore "$KS_PATH" \
        -alias "$KEY_ALIAS" \
        -keyalg RSA \
        -keysize 2048 \
        -validity 10000 \
        -storepass "$STORE_PASS" \
        -keypass "$KEY_PASS" \
        -dname "CN=Arif Nur Rohim, OU=BatteryStats, O=arifnurrohim.my.id, L=Indonesia, ST=Indonesia, C=ID" \
        >/dev/null 2>&1
fi

# Fall back to the keystore's real alias if the configured one is absent.
if ! keytool -list -keystore "$KS_PATH" -storepass "$STORE_PASS" -alias "$KEY_ALIAS" >/dev/null 2>&1; then
    DETECTED_ALIAS="$(keytool -list -keystore "$KS_PATH" -storepass "$STORE_PASS" 2>/dev/null \
        | sed -n 's/^\([^,]*\),.*PrivateKeyEntry.*/\1/p' | head -n1)"
    if [ -n "$DETECTED_ALIAS" ]; then
        echo "Alias '$KEY_ALIAS' not found in $KEYSTORE; using '$DETECTED_ALIAS'"
        KEY_ALIAS="$DETECTED_ALIAS"
    fi
fi

apksigner sign \
    --ks "$KS_PATH" \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "pass:$STORE_PASS" \
    --key-pass "pass:$KEY_PASS" \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --out "$APK" \
    "$BUILD/aligned.apk"

echo
echo "Built: $APK"
ls -lh "$APK"

#!/usr/bin/env bash
# Build tv-picture-key.apk without Gradle, using only JDK + Android SDK build-tools.
#
# Requirements:
#   - JDK 17 (JAVA_HOME or javac/keytool/jar on PATH)
#   - Android SDK with build-tools;34.0.0 and platforms;android-34
#     (set ANDROID_SDK to the SDK root, e.g. C:/Android/Sdk)
#
# Output: dist/tv-picture-key.apk
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
: "${ANDROID_SDK:?Please set ANDROID_SDK to your Android SDK path}"

BT_VERSION="${BT_VERSION:-34.0.0}"
PLATFORM_DIR="${PLATFORM_DIR:-android-34}"
BT="$ANDROID_SDK/build-tools/$BT_VERSION"
PLATFORM_JAR="$ANDROID_SDK/platforms/$PLATFORM_DIR/android.jar"

[ -f "$PLATFORM_JAR" ] || { echo "android.jar not found: $PLATFORM_JAR" >&2; exit 1; }

EXE=""
[ -f "$BT/aapt2.exe" ] && EXE=".exe"

if [ -n "${JAVA_HOME:-}" ]; then
  JAVA="$JAVA_HOME/bin/java$EXE"
  JAVAC="$JAVA_HOME/bin/javac$EXE"
  KEYTOOL="$JAVA_HOME/bin/keytool$EXE"
else
  JAVA="java"; JAVAC="javac"; KEYTOOL="keytool"
fi

OUT="$ROOT/build"
DIST="$ROOT/dist"
rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex" "$DIST"

echo "[1/6] aapt2 compile + link"
"$BT/aapt2$EXE" compile --dir "$ROOT/app/src/main/res" -o "$OUT/res.zip"
"$BT/aapt2$EXE" link \
  -o "$OUT/base-unsigned.apk" \
  -I "$PLATFORM_JAR" \
  --manifest "$ROOT/app/src/main/AndroidManifest.xml" \
  --java "$OUT/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 34 \
  --version-code 1 --version-name 1.0.0 \
  "$OUT/res.zip"

echo "[2/6] javac"
# javac / d8 are Windows-native binaries, so feed them paths relative to the project root
# (POSIX absolute paths like /d/... are not understood when passed through an @argfile).
(
  cd "$ROOT"
  find app/src/main/java build/gen -name '*.java' > build/sources.txt
  "$JAVAC" -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
    -bootclasspath "$PLATFORM_JAR" \
    -d build/classes @build/sources.txt

  echo "[3/6] d8 (dex)"
  find build/classes -name '*.class' > build/classes.txt
  "$JAVA" -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 \
    --lib "$PLATFORM_JAR" --min-api 26 --output build/dex @build/classes.txt
)

echo "[4/6] add classes.dex to APK"
python - "$OUT/base-unsigned.apk" "$OUT/dex/classes.dex" <<'PY'
import shutil, sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
tmp = apk + ".tmp"
with zipfile.ZipFile(apk) as zin, zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        if item.filename == "classes.dex":
            continue
        zout.writestr(item, zin.read(item.filename))
    zout.write(dex, "classes.dex")
shutil.move(tmp, apk)
PY

echo "[5/6] zipalign"
"$BT/zipalign$EXE" -f -p 4 "$OUT/base-unsigned.apk" "$OUT/base-aligned.apk"

echo "[6/6] sign"
KEYSTORE="$ROOT/.keystore/debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  mkdir -p "$(dirname "$KEYSTORE")"
  "$KEYTOOL" -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=TV Picture Key Debug,O=Debug,C=CN" >/dev/null 2>&1
fi
"$JAVA" -cp "$BT/lib/apksigner.jar" com.android.apksigner.ApkSignerTool sign \
  --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out "$DIST/tv-picture-key.apk" "$OUT/base-aligned.apk"
"$JAVA" -cp "$BT/lib/apksigner.jar" com.android.apksigner.ApkSignerTool verify --print-certs \
  "$DIST/tv-picture-key.apk" | head -5

echo "Done: $DIST/tv-picture-key.apk"

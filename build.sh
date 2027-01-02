#!/usr/bin/env bash
# LiDroid v0.1 构建脚本（Linux）
# 需要：JDK 17、Android SDK 的 android-34 平台与 build-tools 34.0.0
set -euo pipefail

PROJ="$(cd "$(dirname "$0")" && pwd)"
JAVA_HOME="${JAVA_HOME:-/home/user/sdkdl/jdk/jdk-17.0.21.1+2}"
SDK="${LIDROID_SDK:-/home/user/sdk}"
BT="$SDK/bt/android-14"
ANDROID_JAR="$SDK/plat/android-34/android.jar"
export JAVA_HOME

if [ ! -x "$JAVA_HOME/bin/javac" ]; then
  echo "找不到 JDK: $JAVA_HOME" >&2
  exit 1
fi
for p in "$BT/aapt2" "$BT/zipalign" "$BT/apksigner" "$BT/lib/d8.jar" "$ANDROID_JAR"; do
  if [ ! -e "$p" ]; then
    echo "找不到构建工具: $p" >&2
    exit 1
  fi
done

OUT="$PROJ/build"
rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"
mkdir -p "$PROJ/app/assets"   # git 不保存空目录，克隆下来后自己补上

"$BT/aapt2" compile --dir "$PROJ/app/res" -o "$OUT/res.zip"

"$BT/aapt2" link -o "$OUT/base.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$PROJ/app/AndroidManifest.xml" \
  -A "$PROJ/app/assets" \
  --java "$OUT/gen" \
  --min-sdk-version 26 \
  --target-sdk-version 28 \
  --version-code 7 \
  --version-name "0.1" \
  --auto-add-overlay "$OUT/res.zip"

mapfile -t SOURCES < <(find "$PROJ/app/src" "$OUT/gen" -name '*.java' | sort)
"$JAVA_HOME/bin/javac" -encoding UTF-8 --release 8 -nowarn -classpath "$ANDROID_JAR" -d "$OUT/classes" "${SOURCES[@]}"

mapfile -t CLASSES < <(find "$OUT/classes" -name '*.class' | sort)
"$JAVA_HOME/bin/java" -cp "$BT/lib/d8.jar" com.android.tools.r8.D8 \
  --release --min-api 26 --lib "$ANDROID_JAR" --output "$OUT/dex" "${CLASSES[@]}"

python3 - "$OUT/base.apk" "$OUT/dex/classes.dex" "$OUT/unaligned.apk" <<'PY'
import sys, zipfile
base, dex, dst = sys.argv[1], sys.argv[2], sys.argv[3]
with zipfile.ZipFile(base, 'r') as zin, zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED) as zout:
    for item in zin.infolist():
        zout.writestr(item, zin.read(item.filename))
    with open(dex, 'rb') as f:
        zout.writestr('classes.dex', f.read(), zipfile.ZIP_DEFLATED)
PY

"$BT/zipalign" -f -p 4 "$OUT/unaligned.apk" "$OUT/aligned.apk"

KEYSTORE="$PROJ/lidroid.keystore"
if [ ! -f "$KEYSTORE" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" -alias lidroid \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass lidroid123 -keypass lidroid123 \
    -dname 'CN=LiDroid v0.1, O=XJW, C=CN' >/dev/null 2>&1
fi

APK="$PROJ/LiDroid-0.1-test.apk"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:lidroid123 --key-pass pass:lidroid123 \
  --out "$APK" "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs "$APK"
echo "OK -> $APK ($(du -h "$APK" | cut -f1))"

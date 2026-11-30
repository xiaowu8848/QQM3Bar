#!/system/bin/sh
# 一键构建 QQ M3 Bar（无需 Gradle / Android SDK）。
#
# 依赖（已随 DSH Mobile 的扩展预装，任何原生 Termux 环境也可自行安装）：
#   android-buildtools : aapt2 / d8 / zipalign / apksigner + OpenJDK
#   archivers          : zip / unzip
# 用法：
#   ./build.sh              # 构建并签名（使用 keystore/qqm3.keystore，没有就新建）
#   ./build.sh --clean      # 先清理 build/
set -eu

ROOT=$(cd "$(dirname "$0")" && pwd)
APP="$ROOT/app"
BUILD="$ROOT/build"
OUT="$BUILD/out"
KEYSTORE="$ROOT/keystore/qqm3.keystore"
KEY_ALIAS="qqm3"
KEY_PASS="qqm3bar"

if [ "${1:-}" = "--clean" ]; then
  rm -rf "$BUILD"
fi

mkdir -p "$BUILD/classes" "$BUILD/gen" "$BUILD/dex" "$OUT" "$(dirname "$KEYSTORE")"

echo "==> 1/7 定位工具链"
AAPT2=$(command -v aapt2) || { echo "缺少 aapt2（安装 android-buildtools 扩展）"; exit 1; }
D8=$(command -v d8) || { echo "缺少 d8"; exit 1; }
ZIPALIGN=$(command -v zipalign) || { echo "缺少 zipalign"; exit 1; }
APKSIGNER=$(command -v apksigner) || { echo "缺少 apksigner"; exit 1; }
JAVAC=$(command -v javac) || { echo "缺少 javac（安装 openjdk 扩展）"; exit 1; }
KEYTOOL=$(command -v keytool) || { echo "缺少 keytool"; exit 1; }
ZIP=$(command -v zip) || { echo "缺少 zip（安装 archivers 扩展）"; exit 1; }

ANDROID_JAR="${ANDROID_JAR:-$HOME/android.jar}"
if [ ! -f "$ANDROID_JAR" ]; then
  echo "缺少 android.jar，可用 ANDROID_JAR=... 覆盖"
  exit 1
fi
FRAMEWORK_RES="${FRAMEWORK_RES:-/system/framework/framework-res.apk}"
if [ ! -f "$FRAMEWORK_RES" ]; then
  echo "缺少 framework-res.apk，可用 FRAMEWORK_RES=... 覆盖"
  exit 1
fi

LIBS="$ROOT/libs/api82.jar"
if [ ! -f "$LIBS" ]; then
  echo "缺少 $LIBS（Xposed API stub，见 README 的「获取依赖」）"
  exit 1
fi

echo "==> 2/7 编译 Java"
rm -rf "$BUILD/classes"
mkdir -p "$BUILD/classes"
"$JAVAC" -source 8 -target 8 -nowarn \
  -bootclasspath "$ANDROID_JAR" \
  -cp "$LIBS" \
  -d "$BUILD/classes" \
  $(find "$APP/src/main/java" -name '*.java')

echo "==> 3/7 转 dex（d8）"
rm -rf "$BUILD/dex"
mkdir -p "$BUILD/dex"
"$D8" --lib "$ANDROID_JAR" --min-api 21 --release \
  --output "$BUILD/dex" \
  $(find "$BUILD/classes" -name '*.class')

echo "==> 4/7 资源编译（aapt2 compile + link）"
rm -rf "$BUILD/gen"
mkdir -p "$BUILD/gen"
if [ -d "$APP/src/main/res" ]; then
  "$AAPT2" compile --dir "$APP/src/main/res" -o "$BUILD/gen"
  FLATS=$(ls "$BUILD/gen"/*.flat 2>/dev/null || true)
else
  FLATS=""
fi
"$AAPT2" link \
  -o "$OUT/app-base.apk" \
  --manifest "$APP/src/main/AndroidManifest.xml" \
  -I "$FRAMEWORK_RES" \
  --min-sdk-version 21 --target-sdk-version 33 \
  --java "$BUILD/gen" \
  $FLATS

echo "==> 5/7 塞入 dex 与 assets"
cp "$OUT/app-base.apk" "$OUT/unsigned.apk"
(cd "$BUILD/dex" && "$ZIP" -q -j "$OUT/unsigned.apk" classes.dex)
(cd "$APP/src/main" && "$ZIP" -q -r "$OUT/unsigned.apk" assets)

echo "==> 6/7 zipalign"
"$ZIPALIGN" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "==> 7/7 签名"
if [ ! -f "$KEYSTORE" ]; then
  echo "    生成新密钥 $KEYSTORE"
  "$KEYTOOL" -genkeypair -keystore "$KEYSTORE" -alias "$KEY_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KEY_PASS" -keypass "$KEY_PASS" \
    -dname "CN=QQ M3 Bar, O=xiaowu8848, C=CN"
fi
"$APKSIGNER" sign \
  --ks "$KEYSTORE" --ks-pass "pass:$KEY_PASS" --key-pass "pass:$KEY_PASS" \
  --out "$OUT/qqm3bar.apk" "$OUT/aligned.apk"
"$APKSIGNER" verify --print-certs "$OUT/qqm3bar.apk" | head -5

echo
echo "构建完成: $OUT/qqm3bar.apk"
ls -la "$OUT/qqm3bar.apk"

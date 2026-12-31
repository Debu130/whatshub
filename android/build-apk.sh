#!/usr/bin/env bash
set -euo pipefail

# Deterministic zero-dependency APK builder using Android SDK build-tools
# (aapt2 -> javac -> d8 -> zipalign -> apksigner).

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SDK_ROOT="${ANDROID_HOME:-/opt/android-sdk}"
BUILD_TOOLS="${SDK_ROOT}/build-tools/35.0.0"
PLATFORM_JAR="${SDK_ROOT}/platforms/android-35/android.jar"

SRC_DIR="${SCRIPT_DIR}/app/src/main/java"
RES_DIR="${SCRIPT_DIR}/app/src/main/res"
MANIFEST="${SCRIPT_DIR}/app/src/main/AndroidManifest.xml"

OUT_DIR="${SCRIPT_DIR}/build"
GEN_DIR="${OUT_DIR}/gen"
OBJ_DIR="${OUT_DIR}/obj"
DEX_DIR="${OUT_DIR}/dex"
APK_OUT="${OUT_DIR}/WhatsHub-v1.1.0.apk"
KEYSTORE="${OUT_DIR}/debug.keystore"

rm -rf "${OUT_DIR}"
mkdir -p "${GEN_DIR}" "${OBJ_DIR}" "${DEX_DIR}"

echo "[1/6] Compiling Android resources with aapt2..."
"${BUILD_TOOLS}/aapt2" compile --dir "${RES_DIR}" -o "${OUT_DIR}/res.zip"

echo "[2/6] Linking resources & generating R.java..."
"${BUILD_TOOLS}/aapt2" link \
  -o "${OUT_DIR}/unaligned.apk" \
  -I "${PLATFORM_JAR}" \
  --manifest "${MANIFEST}" \
  --java "${GEN_DIR}" \
  --min-sdk-version 28 \
  --target-sdk-version 35 \
  --version-code 2 \
  --version-name "1.1.0" \
  "${OUT_DIR}/res.zip"

echo "[3/6] Compiling Java sources..."
mapfile -t JAVA_FILES < <(find "${SRC_DIR}" "${GEN_DIR}" -name '*.java' | sort)
javac \
  --release 17 \
  -encoding UTF-8 \
  -classpath "${PLATFORM_JAR}" \
  -d "${OBJ_DIR}" \
  "${JAVA_FILES[@]}"

echo "[4/6] Converting bytecode to classes.dex with d8..."
mapfile -t CLASS_FILES < <(find "${OBJ_DIR}" -name '*.class' | sort)
"${BUILD_TOOLS}/d8" \
  --min-api 28 \
  --lib "${PLATFORM_JAR}" \
  --output "${DEX_DIR}" \
  "${CLASS_FILES[@]}"

# Add classes.dex to the APK root
(cd "${DEX_DIR}" && zip -q -u "${OUT_DIR}/unaligned.apk" classes.dex)

echo "[5/6] Zipaligning APK..."
"${BUILD_TOOLS}/zipalign" -f -p 4 "${OUT_DIR}/unaligned.apk" "${OUT_DIR}/aligned.apk"

echo "[6/6] Signing APK..."
if [ ! -f "${KEYSTORE}" ]; then
  keytool -genkeypair -v \
    -keystore "${KEYSTORE}" \
    -storepass android \
    -keypass android \
    -alias whatshub \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=WhatsHub, OU=OpenSource, O=WhatsHub, L=Global, S=NA, C=IN" >/dev/null 2>&1
fi

"${BUILD_TOOLS}/apksigner" sign \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --ks "${KEYSTORE}" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --ks-key-alias whatshub \
  --out "${APK_OUT}" \
  "${OUT_DIR}/aligned.apk"

"${BUILD_TOOLS}/apksigner" verify --verbose "${APK_OUT}" | head -n 6
ls -lh "${APK_OUT}"
echo "APK_BUILD_OK=${APK_OUT}"

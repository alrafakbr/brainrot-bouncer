#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

TOOLS_DIR="${TOOLS_DIR:-$HOME/.local/android-tools}"
BIN_DIR="${BIN_DIR:-$HOME/.local/bin}"
JAVAC="$TOOLS_DIR/jdk17/bin/javac"
R8_JAR="$TOOLS_DIR/r8.jar"
ANDROID_JAR="$TOOLS_DIR/android.jar"
APKTOOL="$BIN_DIR/apktool"
SIGNER="$BIN_DIR/uber-apk-signer"

rm -rf dex_build dist
mkdir -p dex_build/classes dex_build/dex dist

echo "[1/5] Compiling custom Java sources..."
"$JAVAC" --release 11 -cp "$ANDROID_JAR" -d dex_build/classes \
  java_src/block/custom/*.java \
  compile_stubs/block/libraries/usage/appfeature/*.java
rm -rf dex_build/classes/block/libraries

echo "[2/5] Dexing with D8..."
java -cp "$R8_JAR" com.android.tools.r8.D8 --release --min-api 23 \
  --lib "$ANDROID_JAR" --output dex_build/dex \
  $(find dex_build/classes -name '*.class')

echo "[3/5] Disassembling custom classes to smali_classes5..."
python3 -c "
import zipfile
with zipfile.ZipFile('original.apk', 'r') as zin, zipfile.ZipFile('dex_build/custom.apk', 'w') as zout:
    zout.writestr('AndroidManifest.xml', zin.read('AndroidManifest.xml'))
    zout.write('dex_build/dex/classes.dex', 'classes.dex')
"
"$APKTOOL" d -f -r dex_build/custom.apk -o dex_build/custom_out
rm -rf apktool_out/smali_classes5/block/custom
mkdir -p apktool_out/smali_classes5/block/custom
cp -r dex_build/custom_out/smali/block/custom/* apktool_out/smali_classes5/block/custom/

echo "[4/5] Building APK..."
"$APKTOOL" b apktool_out -o dist/BrainrotBouncer-unsigned.apk

echo "[5/5] Aligning and signing APK..."
"$SIGNER" -a dist/BrainrotBouncer-unsigned.apk -o dist/
cp dist/BrainrotBouncer-aligned-debugSigned.apk "$ROOT_DIR/BrainrotBouncer.apk"
rm -rf dex_build

echo "Done: $ROOT_DIR/BrainrotBouncer.apk"

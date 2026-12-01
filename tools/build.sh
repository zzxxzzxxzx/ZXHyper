#!/usr/bin/env bash
# Build, sign and (optionally) install ZXHyper without Gradle.
# Usage: tools/build.sh [--install]
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK:-${ANDROID_SDK_ROOT:-${LOCALAPPDATA:-}/Android/Sdk}}"
BT="${ANDROID_BUILD_TOOLS:-$SDK/build-tools/36.0.0}"
JAR="${ANDROID_PLATFORM_JAR:-$SDK/platforms/android-36.1/android.jar}"
if [[ ! -f "$JAR" && -d "$SDK/platforms" ]]; then
  JAR="$(find "$SDK/platforms" -maxdepth 2 -name android.jar | sort -V | tail -n 1)"
fi
EXE=""; [[ -f "$BT/aapt2.exe" ]] && EXE=".exe"
D8="$BT/d8"; [[ -f "$BT/d8.bat" ]] && D8="$BT/d8.bat"
SIGN="$BT/apksigner"; [[ -f "$BT/apksigner.bat" ]] && SIGN="$BT/apksigner.bat"

PY="python3"; command -v python3 >/dev/null || PY="python"
"$PY" tools/sync_games.py   # data/games.json -> res/raw, README
rm -rf build/res build/gen build/classes build/dex
mkdir -p build/res build/gen build/classes build/dex
"$BT/aapt2$EXE" compile --dir res -o build/res/res.zip
"$BT/aapt2$EXE" link -o build/unsigned.apk -I "$JAR" --manifest AndroidManifest.xml \
  --java build/gen build/res/res.zip --auto-add-overlay
javac -nowarn -source 11 -target 11 -classpath "$JAR" -d build/classes \
  $(find src build/gen -name '*.java') 2>&1 | grep -v "^warning\|^Note:\|^1 warning" || true
[[ -f build/classes/com/zxhyper/app/ui/MainActivity.class ]] || { echo "javac failed"; exit 1; }
"$D8" --min-api 26 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
cp build/unsigned.apk build/unaligned.apk
(cd build/dex && jar uf ../unaligned.apk classes.dex)
"$BT/zipalign$EXE" -f 4 build/unaligned.apk build/aligned.apk

# Independent ZXHyper signing (never reuse upstream Hyper120 keys).
KEYDIR="${ZXHYPER_KEYS:-$HOME/.zxhyper-signing}"
command -v cygpath >/dev/null && KEYDIR="$(cygpath -m "$KEYDIR")"   # Java on Windows needs C:/ paths
if [[ -f "$KEYDIR/release.jks" && -f "$KEYDIR/release.pass" ]]; then
  KEY_ALIAS="${ZXHYPER_KEY_ALIAS:-zxhyper}"
  "$SIGN" sign --ks "$KEYDIR/release.jks" --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "file:$KEYDIR/release.pass" --key-pass "file:$KEYDIR/release.pass" \
    --out build/ZXHyper.apk build/aligned.apk
  echo "signed with ZXHyper release key"
else
  if [[ ! -f build/debug.jks ]]; then
    keytool -genkeypair -noprompt -keystore build/debug.jks -storepass android -keypass android \
      -alias zxhyperdebug -keyalg RSA -keysize 2048 -validity 10000 \
      -dname "CN=ZXHyper Debug, O=ZXHyper, C=US"
  fi
  "$SIGN" sign --ks build/debug.jks --ks-pass pass:android --key-pass pass:android \
    --out build/ZXHyper.apk build/aligned.apk
  echo "signed with local ZXHyper debug key"
fi
echo "built build/ZXHyper.apk"
if [[ "${1:-}" == "--install" ]]; then
  "$SDK/platform-tools/adb$EXE" install -r build/ZXHyper.apk
fi

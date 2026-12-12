#!/usr/bin/env bash
# Usage: bash scripts/build.sh [--release]
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT=$PWD
B=.build
SDK=${ANDROID_SDK:-${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}}
: "${SDK:?Set ANDROID_SDK to your Android SDK directory}"
BT="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-35/android.jar"
AAPT2="$BT/aapt2"; ZIPALIGN="$BT/zipalign"
P=:
if command -v cygpath >/dev/null; then
 P=';'; AAPT2+=.exe; ZIPALIGN+=.exe
fi
w(){ if [[ $P == ';' ]]; then cygpath -aw "$1"; else realpath -m "$1"; fi; }
[[ -f "$ANDROID_JAR" && -x "$AAPT2" && -x "$ZIPALIGN" ]] || { echo 'Install platforms;android-35 and build-tools;35.0.0' >&2; exit 1; }
case "${1:-}" in
 --release)
  : "${RELEASE_KEYSTORE:?Set RELEASE_KEYSTORE to the private release PKCS12 path}"
  : "${PENPROBE_SIGN_PASS:?Set PENPROBE_SIGN_PASS via a local secret store or prompt}"
  KS=$RELEASE_KEYSTORE; ALIAS=${RELEASE_ALIAS:-penprobe}; NAME=PenProbe-1.0.0; OUT=$B/release; MANIFEST=AndroidManifest.xml
  [[ -f "$KS" ]] || { echo 'Release keystore not found' >&2; exit 1; }
  ;;
 '')
  KS=$B/keys/penprobe-debug.p12; ALIAS=penprobe; NAME=PenProbe-1.0.0-debug; OUT=$B/out; MANIFEST=$OUT/AndroidManifest.xml
  export PENPROBE_SIGN_PASS=penprobe-local-debug
  mkdir -p "$B/keys"
  [[ -f "$KS" ]] || keytool -genkeypair -alias "$ALIAS" -keystore "$(w "$KS")" -storetype PKCS12 -storepass:env PENPROBE_SIGN_PASS -keyalg RSA -keysize 2048 -validity 3650 -dname CN=PenProbeDebug
  ;;
 *) echo 'Usage: bash scripts/build.sh [--release]' >&2; exit 2;;
esac
export PENPROBE_SIGN_PASS
bash scripts/fetch-deps.sh
rm -rf "$OUT"; mkdir -p "$OUT"/{classes,dex,jars,tools,assets}
if [[ $MANIFEST != AndroidManifest.xml ]]; then
 sed 's/local\.pad\.penprobe\.release/local.pad.penprobe.v5debug/g;s/versionName="1\.0\.0"/versionName="1.0.0-debug"/;s/android:label="笔模式"/android:label="笔模式（调试）"/' AndroidManifest.xml > "$MANIFEST"
fi
LIBCP=$(w "$ANDROID_JAR")
DEX_INPUTS=()
for n in api shared provider aidl; do
 jar="$OUT/jars/$n.jar"
 unzip -p "$B/$n.aar" classes.jar > "$jar"
 DEX_INPUTS+=("$(w "$jar")")
 LIBCP+="$P$(w "$jar")"
done
java -jar "$B/ecj.jar" -encoding UTF-8 -proc:none -warn:none -1.8 -classpath "$LIBCP" -d "$(w "$OUT/classes")" src/*.java
while IFS= read -r -d '' cls; do DEX_INPUTS+=("$(w "$cls")"); done < <(find "$OUT/classes" -name '*.class' -print0)
java -cp "$(w "$B/r8.jar")" com.android.tools.r8.D8 --min-api 30 --lib "$(w "$ANDROID_JAR")" --output "$(w "$OUT/dex")" "${DEX_INPUTS[@]}"
cp third_party/SHIZUKU-LICENSE.txt "$OUT/assets/"
"$AAPT2" link -I "$(w "$ANDROID_JAR")" -A "$(w "$OUT/assets")" --manifest "$(w "$MANIFEST")" -o "$(w "$OUT/base.apk")"
(cd "$OUT/dex" && jar --update --file "$(w "$ROOT/$OUT/base.apk")" classes.dex)
"$ZIPALIGN" -f 4 "$(w "$OUT/base.apk")" "$(w "$OUT/aligned.apk")"
javac -encoding UTF-8 -cp "$(w "$B/sign.jar")" -d "$(w "$OUT/tools")" tools/SignApk.java
java -cp "$(w "$B/sign.jar")$P$(w "$OUT/tools")" SignApk "$(w "$OUT/aligned.apk")" "$(w "$OUT/$NAME.apk")" "$(w "$KS")" "$ALIAS"
"$ZIPALIGN" -c 4 "$(w "$OUT/$NAME.apk")"
(cd "$OUT" && sha256sum "$NAME.apk" > "$NAME.apk.sha256" && sha256sum -c "$NAME.apk.sha256")

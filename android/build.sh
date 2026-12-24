#!/bin/bash
# Builds build/quick-login.apk. The signing key stays outside git: KEYSTORE=/path/key.jks KEYPASS=... ./build.sh
# Without one, a throwaway key is made in build/ (updates then need an uninstall first).
# SSID, ACAD and CHECK can be overridden to try the app against a test network.
# ACAD is the address acad itself uses to send people to the login page; its front page takes about 5 seconds longer.
set -euo pipefail
cd "$(dirname "$0")"
source ./tools.sh
SSID=${SSID:-Student-5G}; ACAD=${ACAD:-https://acad.xmu.edu.my/mobile/auth?service=https%3A%2F%2Facad.xmu.edu.my%2Fmobile%2F%23%2Ftabbar%2Findex}; CHECK=${CHECK:-http://connectivitycheck.gstatic.com/generate_204}
OUT=${OUT:-build/quick-login.apk}
W=build/work; rm -rf $W; mkdir -p $W/{gen/com/omes/quicklogin,classes}
quiet() { "$@" 2> >(grep -v -e '^Picked up' -e 'bootstrap' >&2); }

cat > $W/gen/com/omes/quicklogin/BuildInfo.java <<J
package com.omes.quicklogin;
/** Made by build.sh. */
final class BuildInfo {
    static final String SSID = "$SSID", ACAD = "$ACAD", ACAD_ORIGIN = "$(sed -E 's|^(https?://[^/]+).*|\1|' <<<"$ACAD")", CHECK = "$CHECK";
    private BuildInfo() {}
}
J
aapt2 compile --dir res -o $W/res.zip
aapt2 link -o $W/app.zip -I "$ANDROID_JAR" --manifest AndroidManifest.xml -A assets --java $W/gen --auto-add-overlay \
  --min-sdk-version 24 --target-sdk-version 28 --version-code "${VERSION_CODE:-6}" --version-name "${VERSION_NAME:-1.5}" $W/res.zip
quiet javac -nowarn -Xlint:-options --release 8 -encoding UTF-8 -cp "$ANDROID_JAR" -d $W/classes src/com/omes/quicklogin/*.java $(find $W/gen -name '*.java')
quiet java -cp "$TOOLS/dx.jar" com.android.dx.command.Main --dex --min-sdk-version=24 --output=$W/classes.dex $W/classes ||
  quiet java -jar "$TOOLS/dx.jar" --dex --min-sdk-version=24 --output=$W/classes.dex $W/classes
(cd $W && zip -q app.zip classes.dex)
zipalign -f 4 $W/app.zip $W/aligned.apk
if [ -z "${KEYSTORE:-}" ]; then
  KEYSTORE=build/throwaway.jks; KEYPASS=throwaway
  [ -f $KEYSTORE ] || quiet keytool -genkeypair -keystore $KEYSTORE -storepass $KEYPASS -alias app -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Quick Login"
fi
KEYPASS=$KEYPASS quiet apksigner sign --ks "$KEYSTORE" --ks-pass env:KEYPASS --min-sdk-version 24 --out "$OUT" $W/aligned.apk
quiet apksigner verify --min-sdk-version 24 "$OUT"
echo "Built $OUT"

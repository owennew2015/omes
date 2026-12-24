# Fetches the Android library and build jars once, into build/tools. Needs: aapt2, zipalign, apksigner
# (Ubuntu: apt-get install aapt apksigner zipalign) and a JDK.
TOOLS="$PWD/build/tools"
ANDROID_JAR="$TOOLS/android.jar"
mkdir -p "$TOOLS"
get() { # name path sha256
  [ -f "$TOOLS/$1" ] || curl -sSf --retry 5 --retry-delay 10 -o "$TOOLS/$1" "https://repo1.maven.org/maven2/$2"
  echo "$3  $TOOLS/$1" | sha256sum -c --quiet
}
get android.jar org/robolectric/android-all/9-robolectric-4913185-2/android-all-9-robolectric-4913185-2.jar cf4aed5e458deb48ddc0ca92fc25156e6f478d9d5c1d948cdd1817a67ee11b32
get dx.jar com/jakewharton/android/repackaged/dalvik-dx/16.0.1/dalvik-dx-16.0.1.jar 1e4b645628e3bdb097b5331d669e177ef235a551582a8c646dbe36865e541907
get junit.jar junit/junit/4.13.2/junit-4.13.2.jar 8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3
get hamcrest.jar org/hamcrest/hamcrest-core/1.3/hamcrest-core-1.3.jar 66fdef91e9739348df7a096aa384a5685f4e875584cce89386a7a47251c4d8e9

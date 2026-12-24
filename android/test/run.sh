#!/bin/bash
# Runs all checks: the page script (Chromium) and the app logic (JUnit).
set -euo pipefail
cd "$(dirname "$0")/.."
source ./tools.sh
rm -rf build/test && mkdir -p build/test
LOGIC=(Account AccountList Arrival HostPolicy Page SignIn Wifi WifiJoin)
javac -nowarn -d build/test -cp "$ANDROID_JAR:$TOOLS/junit.jar" $(printf "src/com/omes/quicklogin/%s.java " "${LOGIC[@]}") test/java/com/omes/quicklogin/*.java 2>&1 | grep -v '^Picked up' || true
java -cp "build/test:$TOOLS/junit.jar:$TOOLS/hamcrest.jar:$ANDROID_JAR" org.junit.runner.JUnitCore \
  com.omes.quicklogin.SignInTest com.omes.quicklogin.ArrivalTest com.omes.quicklogin.WifiJoinTest com.omes.quicklogin.AccountListTest 2>&1 | grep -v '^Picked up'
(cd test/js && { [ -d node_modules ] || npm ci --silent; } && npm test --silent)

# Quick Login

A small Android app: tap a saved account's name and it forgets and rejoins **Student-5G**, signs in on
the Wi-Fi page if there is one, then opens **acad.xmu.edu.my** in the phone's browser. The browser can save and
fill in the acad login. (Signing in inside the app failed on the owner's phone: its connections were cut off.)

## Install
1. Open `quick-login.apk` on the phone. Allow your browser or file app to install apps if asked.
2. Play Protect warns that the app was built for an older Android version. That is expected: Android
   only lets apps written for Android 9 or lower forget and rejoin Wi-Fi networks.
3. Open the app, tap **Add account**, and enter a name, student ID and password.
4. Tap the name. Allow location ("Precise", "While using the app"); Android hides Wi-Fi names without it.
5. If the phone asks "Save this network?", tap **Save**. Android 11 and newer ask this when the phone doesn't let
   the app change the Wi-Fi itself (Xiaomi phones), or when Student-5G was saved by hand before. Saving replaces the
   account that was there, so nothing has to be forgotten. There is no "Trust" question.
   On Android 10 and older the app asks you to forget Student-5G by hand once instead.

## Good to know
- Passwords are encrypted on the phone and are not in this repository or in backups. Anyone who can
  unlock the phone can use the saved accounts.
- Login is pressed once per tap. If the site shows a verification question, finish it on the page.
- Only add accounts you are allowed to use.

## Build and test
    sudo apt-get install aapt apksigner zipalign    # plus a JDK
    KEYSTORE=/path/key.jks KEYPASS=... ./build.sh    # build/quick-login.apk
    test/run.sh                                      # needs Node and Playwright's Chromium

Updates install over the old version only if signed with the same key.

`src/` holds the app; `assets/page.js` is the script that fills in login pages. Design notes:
`../docs/superpowers/specs/2026-12-24-quick-login-design.md`.

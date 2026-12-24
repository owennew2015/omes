# Quick Login

A small Android app: tap a saved account's name and it forgets and rejoins **Student-5G**, signs in on
the Wi-Fi page, then opens **acad.xmu.edu.my** signed in with the same account.

## Install
1. Open `quick-login.apk` on the phone. Allow your browser or file app to install apps if asked.
2. Play Protect warns that the app was built for an older Android version. That is expected: Android
   only lets apps written for Android 9 or lower forget and rejoin Wi-Fi networks.
3. Open the app, tap **Add account**, and enter a name, student ID and password.
4. Tap the name. Allow location ("Precise", "While using the app"); Android hides Wi-Fi names without it.
5. First time only: if the phone already has Student-5G saved, the app asks you to forget it by hand.
   After that it forgets and rejoins it by itself, with no "Trust" question.
6. Xiaomi phones can block apps from changing the Wi-Fi. If the app says so, allow **Change Wi-Fi connectivity**
   for it under Settings > Apps > Permissions > Other permissions.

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

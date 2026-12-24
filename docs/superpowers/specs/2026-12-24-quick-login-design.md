# Quick Login (Android) - design

**Why:** signing in to the campus Wi-Fi and then to acad.xmu.edu.my means typing the same details
twice, every time. One tap on an account name should do both.

## What it does
- Main screen: saved accounts by name. Add, edit, delete. Each has a name, student ID, password, and
  optionally a different password for acad.
- Tapping a name: forget Student-5G -> join it again -> sign in on the Wi-Fi page -> open
  acad.xmu.edu.my and sign in. The page stays open inside the app, ready to use.
- On failure it stops and names the step and the reason.

## Rules
- Passwords are encrypted with a key held in the Android Keystore, are left out of phone backups, and
  are never in this (public) repository.
- Login is pressed at most once per page per tap. The site adds a verification question after a few
  wrong tries, so there are no automatic retries. Verification questions, codes and password-change
  pages are left for the person to complete.
- Details are filled in automatically only on `https://cas.xmu.edu.my` and `https://acad.xmu.edu.my`. Any other address is shown to
  the person first and used only after they allow it (then remembered). An open network called
  "Student-5G" can be faked by anyone, so this matters.
- Cookies and site storage are cleared at the start of each tap, so accounts never mix.

## Constraints
- Android lets an app forget only networks that app added. If the phone already has Student-5G saved,
  the person must forget it once by hand; the app detects this and opens Wi-Fi settings.
- Forget/join only works for apps targeting Android 9 (API 28) or lower. minSdk 24, targetSdk 28.
  Cost: Play Protect warns that the app was built for an older Android version.
- Reading the current Wi-Fi name needs the location permission and location switched on.
- Student-5G has one Wi-Fi password shared by all students (2025 and 2026 student handbooks); the
  sign-in page with the student ID comes after joining. The app is built with that password, which is
  not in this repository, and offers a box to correct it if joining fails.
- The Wi-Fi sign-in page cannot be reached from outside campus, so it is untested until used there.

## Approaches
1. **Own small app (chosen)** - real one-tap flow; installed from a file.
2. Ready-made automation app - hand set-up, needs screen control, brittle.
3. No app (saved Wi-Fi + password manager) - several taps; page blocks password suggestions.

## Not included
"Student" (non-5G) network, staff Wi-Fi, file downloads from acad, Play Store release.

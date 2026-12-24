# Quick Login Implementation Plan

**Goal:** an installable Android app that signs in to Student-5G and acad.xmu.edu.my with one tap per saved account.

**Architecture:** plain-Java decision logic (`SignIn`, `WifiJoin`, `HostPolicy`, `AccountList`) with no
Android calls, so it runs in ordinary unit tests; thin Android classes around it. Page handling is one
script, `assets/page.js`, tested in Chromium against a React/antd copy of the login form.

**Tech Stack:** Java 8, framework APIs only, aapt2 + dx + apksigner via `android/build.sh`, JUnit 4, Playwright.

**Spec:** docs/superpowers/specs/2026-12-24-quick-login-design.md

## Global Constraints
- package `com.omes.quicklogin`, minSdk 24, targetSdk 28, network name exactly `Student-5G`
- no passwords, keys or built files committed

## Review Focus
1. Student-5G already saved by the phone -> told to forget it once, not a generic error
2. Wrong password -> stops after one press and shows the page's reason
3. Switching accounts -> previous account's session is gone
4. Password containing quotes, backslashes or `</script>` -> typed exactly
5. Unknown or lookalike address (`cas.xmu.edu.my.evil.com`) -> never filled without asking

## Tasks
- [ ] 1. `page.js`: `inspect` -> `{origin, login, ready, error}`; `fill(user, pass, origin)`; `press(origin)`. Tests: `test/page.test.js`
- [ ] 2. `HostPolicy.check(origin, trusted)` -> AUTO / ASK; `SignIn.next(now, page)` -> WAIT / FILL / PRESS / ASK / REJECTED / NEEDS_PERSON / TIMEOUT
- [ ] 3. `WifiJoin.next(now)` over a `Wifi` interface -> WORKING / JOINED / failure reason
- [ ] 4. `AccountList` (JSON) + `Vault` (Keystore AES-GCM) + `MainActivity` + `EditActivity`
- [ ] 5. `LoginActivity` + `PhoneWifi` joining it together; `build.sh`; sign and verify the APK

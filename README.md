# 🏆 Mission 90 — Weight Loss Journey

Native Android app (Kotlin) with a native Home Screen widget. Works fully offline. All data stays on the phone (SQLite).

## Install
1. Download `Mission90-release.apk` (from the Releases page of this repo, or the file you were sent).
2. Open it on the phone. If Android asks, allow "Install unknown apps" for your browser / file manager.
3. Tap Install, then open **Mission 90** once.

Debug and release APKs use the same signing key and app id, so either one installs over the other and keeps your data. Install only one of them.

## Add the widget (Vivo / Android 13)
1. Long-press an empty spot on the Home Screen.
2. Tap **Widgets** (on some Vivo launchers: **Add tools / Widgets** at the bottom).
3. Find **Mission 90** and drag it to the Home Screen.
4. Long-press the widget and drag its edges to resize. Small = key numbers; tall = full dashboard + history.

Every size shows **current weight, lost and remaining**.
- Tap the widget: opens the app on the full weight history (Back = dashboard).
- Tap **🎤**: say your weight (e.g. "128.5", "128 point 5", "128 ونص"). The add screen opens with the weight filled in; tick the official box and tap Save.
- Tap **+**: type a new weight.
Voice uses the phone's Google speech service.
If the widget does not refresh on Vivo: Settings > Battery > Background power consumption > Mission 90 > allow.

## Rules built in
- Official weigh-in = after waking, after bathroom, before food/drink, before exercise (any clock time). You tick a confirmation box.
- Extra readings are stored in a separate table and never change current weight, lost, remaining, progress or history.
- One official weight per date. Saving a second one asks before replacing.
- All numbers are calculated from the stored history (exact 2-decimal maths). Progress is capped 0–100 %, remaining never below 0.

## Build
GitHub Actions builds on every push to `main` (`.github/workflows/build.yml`): unit tests, debug + release APK, signature check, GitHub Release.
Local build (needs Android SDK + Gradle 8.11): `gradle assembleRelease`.

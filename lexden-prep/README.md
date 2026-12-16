# Lexden Prep (Android)

Offline JAMB, WAEC and NECO practice app by Lexden Digital.
Built for the Infinix Smart 7 HD (Android 12, about 2 GB RAM). minSdk 26, targetSdk 31.

- Package: `com.lexden.prep`, version 1.0.0 (versionCode 1)
- APK size: about 70 KB. It uses only the Android framework: no libraries, no background services.
- No permissions at all, including no INTERNET permission. No ads, analytics, login or network code.
- 348 original questions: English Language 50, Mathematics 51, Biology 49, Chemistry 51,
  Physics 49, Economics 48, Government 50. All are tagged for JAMB, WAEC and NECO.

## Features

- Home: choose the exam (JAMB / WAEC / NECO) and a subject.
- Practice: timed multiple choice (A to D) with a countdown, Previous / Next, a question palette
  (strip plus a full grid), and Submit. It submits itself when time runs out.
- Result: score, percentage, time used, and a review of every question with the correct answer
  and an explanation, with an optional "mistakes only" filter.
- Study: untimed, shows the answer and explanation right after each answer.
- Progress: attempt history, per-subject average (practice mode), weak subjects (below 50%), reset.
- Settings: timer (5 to 60 minutes), questions per test (10 / 20 / 40), shuffle on/off,
  dark mode (follow system / off / on).
- About: version, "by Lexden Digital", and a note that the questions are original practice material,
  not official past questions.
- Splash screen, adaptive "LD" launcher icon, portrait only, and dark mode.
- A test in progress survives Android closing the app in the background (common on 2 GB phones):
  the answers and the timer are restored, and the clock keeps running while the app is closed.

## Build

Needs JDK 17 or newer and the Android SDK (platform 34, build-tools 34.0.0).

```
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease lintRelease
```

The signed APK is written to `app/build/outputs/apk/release/app-release.apk`.

`settings.gradle` lists Google's Maven Central mirror before Maven Central, because Maven Central
sometimes refuses build machines with "429 Too Many Requests".

## Signing (keep these safe)

- `lexden-prep-release.jks` is the release keystore (PKCS12). Alias: `lexden-prep`.
- `keystore.properties` holds the passwords. For a PKCS12 keystore the key password is the same
  as the store password.
- Every future update must be signed with this same keystore. If you lose it, phones that have the
  app must uninstall it (losing their progress) before they can install a new version.
- Do not commit either file to a public repository (`.gitignore` excludes them).

For an update, raise `versionCode` (and `versionName`) in `app/build.gradle`, then build again.

## Adding questions

Edit `app/src/main/assets/questions.json`. No code change is needed.

- To add a question, append an object to a subject's `questions` array:
  `id` (unique), `exams` (any of "JAMB", "WAEC", "NECO"), `topic`, `q`,
  `options` (`A` to `D`), `answer` (one of A to D) and `explanation` (one or two sentences).
- To add a subject, append an object with `id`, `name` and `questions` to `subjects`.
- Do not mention option letters in explanations, so options can be reordered safely.
- Check the file before building: `python3 tools/check_questions.py`.
  The app also skips a malformed question instead of crashing.

## Install on the phone

1. Copy `lexden-prep.apk` to the phone (WhatsApp to yourself, USB cable, or Bluetooth).
2. Open it from Files (or the chat). If Android asks, allow "Install unknown apps" for that app.
3. Tap Install, then Open.

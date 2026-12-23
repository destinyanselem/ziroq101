# Lexden Prep (Android)

Offline-first JAMB, WAEC and NECO practice and study app by Lexden Digital.
Built for the Infinix Smart 7 HD (Android 12, about 2 GB RAM). minSdk 26, targetSdk 35 (Android 15),
so Google Play Protect does not flag it as built for an old version of Android.

- Package: `com.lexden.prep`, version 1.4.0 (versionCode 5)
- APK size: about 900 KB. It uses only the Android framework: no libraries, no background services.
- No permissions are declared; everything works offline. No ads, analytics or login.
- 4,136 original objective questions: English Language 373, Mathematics 356, Biology 354,
  Chemistry 346, Physics 341, Economics 349, Government 299, Civic Education 338,
  Computer Studies 340, Agricultural Science 341, Geography 344, Animal Husbandry 355.
  None are official past questions. Civic Education and Animal Husbandry are WAEC/NECO only.
  - Most are JAMB-style and tagged for JAMB, WAEC and NECO; the rest are WAEC/NECO-style
    objective questions (tagged WAEC and NECO only).
  - Every question is rated Easy, Medium or Hard. In 1.4.0 the ratings were redone: "Hard" now means
    several steps, or telling apart ideas that examiners report students confuse.
- 194 WAEC/NECO-style theory and practical questions with marking schemes, in all twelve subjects,
  sorted into the sections of the real papers.
- 151 study lessons covering the SS1 to SS3 syllabus: Mathematics 16, Chemistry 16, Physics 16,
  Biology 15, Geography 14, Agricultural Science 13, Animal Husbandry 13, English 12,
  Economics 12, Civic Education 12, Computer Studies 12.
- A virtual lab with six practicals.

## Features

- Home: a CBT Mock card, then the exam (JAMB / WAEC / NECO), the difficulty
  (Mixed / Easy / Medium / Hard) and a subject for practice.
- Difficulty: Mixed is like the real exam. Easy, Medium or Hard uses questions at that level first;
  if a subject has too few, the nearest level fills the rest (Medium before Easy for Hard). Each
  question shows its level. Practice/Study and CBT have separate difficulty settings.
- CBT Mock, in two forms:
  - Full UTME mock: Use of English (60 questions) plus three subjects the student picks (40 each),
    180 questions on one 2-hour timer. Each subject is scored out of 100, the total out of 400.
  - Single subject in JAMB CBT, WAEC objective or NECO objective style: 20, 40, 50 or 60 questions,
    at exam pace (JAMB 40 seconds a question; WAEC/NECO about 50 questions an hour) or 15 to 60
    minutes. Choosing WAEC or NECO starts from the usual 50 questions.
  - Subject tabs, a numbered question grid, Previous / Next that run on across subjects, a basic
    calculator (digits, + − × ÷, %, C and delete, like the simple one in the exam software),
    auto-submit at zero, and keyboard shortcuts (A to D, N next, P previous, S submit).
  - Passage questions stay together and come first. The result shows per-subject scores and a
    review per subject. Mocks count towards the per-subject averages in Progress.
- Practice: timed multiple choice (A to D) with a countdown, the same calculator, Previous / Next, a question palette
  (strip plus a full grid), and Submit. It submits itself when time runs out.
- Result: score, percentage, time used, and a review of every question with the correct answer
  and an explanation, with an optional "mistakes only" filter.
- Study: untimed, shows the answer and explanation right after each answer.
- Progress: attempt history, UTME mock best and latest score, per-subject average (Practice and CBT),
  weak subjects (below 50%), reset.
- Settings: timer (5 to 60 minutes), questions per test (10 / 20 / 40), difficulty, shuffle on/off,
  dark mode (follow system / off / on), and "Your questions" (import, save a template, remove).
- About: version, "by Lexden Digital", and a note that the questions are original practice material,
  not official past questions.
- Study (Home › Study): lessons for eleven subjects. Each lesson gives the big idea, an
  everyday picture, clear steps and worked examples, a memory hook, the usual exam trap, then three
  quick checks with instant feedback. Finishing a lesson schedules a review (tomorrow if a check was
  missed, otherwise in a week, then every two weeks); due reviews appear at the top of Study. Each
  lesson links to practice questions on its topics and to the matching lab.
- WAEC / NECO full exam (Home): one subject, all its papers.
  - Paper 1 objective, Paper 2 theory with its sections and rules ("answer any three"), then Paper 3
    (practical in written form, or orals for English), with the times and marks of the WAEC syllabus.
    NECO uses the same pattern in the app; its exact times are not confirmed.
  - The student types the answers. The app marks each point, says why a mark was lost, and shows
    a total, an estimated grade and the marked scripts. Tapping a point corrects the marking.
  - Answers are saved while typing. The clock of a theory paper stops while it is closed.
- Theory questions (Study › subject, or a subject on Home): one question at a time, marked by the app
  or, for answers on paper, by ticking the marking scheme.
- Virtual lab (Home › Virtual lab):
  - Chemistry bench (free play): about 40 reagents (acids, alkalis, test reagents, salt solutions,
    indicators and solids). Add a few drops or an excess, heat, shake, test the gas (splints,
    limewater, litmus, HCl rod, anhydrous CuSO₄, smell) and do flame tests. A rules engine gives
    the real observations: hydroxide precipitates and their behaviour in excess NaOH or NH₃,
    anion tests, metals and acids, displacement, redox colour changes, thermal decomposition,
    indicator colours. Each step is written as observation, inference and equation.
  - Salt analysis practical: an unknown salt X as in the WAEC/NECO practical; test it, then
    identify the cation and the anion.
  - Titration: burette with tap and drop controls, indicator colour change at the end point, a
    titre table (rough plus accurate), the concordant average and a concentration answer check
    with full working (HCl or H₂SO₄ against NaOH).
  - Electric circuits: 1 to 4 cells, two bulbs in series or parallel, ammeter, voltmeter, switch
    and fuse (which blows above its rating), and an Ohm's-law V–I graph.
  - Simple pendulum: a swinging pendulum, your own stopwatch timing of 20 oscillations, a table,
    the T²–l graph and g from its slope.
  - Generator: a coil turning between magnets with speed, turns and field controls, slip rings or
    a split-ring commutator, a live e.m.f. trace and a bulb.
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
- Optional question fields: `passage` (the `id` of an entry in the subject's `passages` array,
  each `{id, title, text}`), `year` and `source`, which are shown as a label, and `difficulty`
  (`easy`, `medium` or `hard`; a question without one counts as medium).
- Do not mention option letters in explanations, so options can be reordered safely.
- Or write lines in `tools/new_questions/<subject>.txt` and run `python3 tools/merge_new_questions.py`
  (it shuffles the options and skips near-duplicates).
- Check the file before building: `python3 tools/check_questions.py`.

## Lessons and theory questions

- Lessons are written in `tools/lessons/<subject>.txt` (the format is described at the top of
  `tools/build_lessons.py`) and built into `app/src/main/assets/lessons.json` with
  `python3 tools/build_lessons.py`.
- Theory questions are written in `tools/theory/<subject>.txt` and built into
  `app/src/main/assets/theory.json` with `python3 tools/build_theory.py`.
  The app also skips a malformed question instead of crashing.

- A `{key}` after a point tells the marker what to look for; see the top of `tools/build_theory.py`.
- After changing lessons or theory, run `python3 tools/build_words.py` (needs the `wbritish` and
  `wamerican` packages), which rebuilds the spelling list `words.txt`. Its licence is in `NOTICE.txt`.

## How typed answers are marked

`Marker.java` works on the phone with rules, not AI. For each point of the scheme it looks for the
idea: key words, synonyms, word forms, numbers (1% tolerance), equations. It also applies habits that
examiners report: a named term must be spelt correctly, physics and chemistry values need units,
"explain" needs more than a name, contrasts must be the right way round, right results with working
earn the method marks, and summaries must not be copied. Essays get Content 10, Organisation 10,
Expression 20 and Mechanical Accuracy 10, capped at 44 because rules cannot judge style.

It is a guide. `python3 tools/marker_test/run.py 0 answers3.tsv` compares it with hand-marked answers.
On its first run over the 65 answers in that file, before any fixes, it gave exactly the expected mark
for 55 and was within one mark for 61. (It has since been fixed using that file, so a run today
scores higher and is no longer a fair test.) The expected marks were set by the developer from the
schemes, not by a WAEC examiner. On the essay samples in `tools/marker_test/essays` there are only five scripts, so treat essay marks
as rough estimates.

## Importing questions on the phone

Students can add their own questions (for example past questions they own, or a teacher's set)
without rebuilding the app: Settings › Your questions › Import questions. Nothing needs a
permission; the file is chosen with Android's file picker.

- Text format: tap "Save a template file" for an example. `SUBJECT:`, `EXAM:`, `YEAR:`,
  `SOURCE:`, `TOPIC:` and `DIFFICULTY:` (Easy, Medium or Hard) lines apply to the questions below them; each question has `Q:`, `A:` to `D:`
  (`A.` and `A)` also work), `ANS:`, and optional `EXP:`. Blank lines separate questions.
- JSON format: the same layout as `questions.json`, or a list of questions that each have a `subject`.
- Subject names such as "Use of English", "Maths" and "Govt" go into the built-in subjects; any
  other name (for example "Literature in English") becomes a new subject, which can then be a
  UTME mock subject.
- Imported questions are saved in the app's private storage (`files/imported.json`) and can be
  removed from Settings. Incomplete questions are skipped and listed before importing.

## Install on the phone

1. Copy `lexden-prep.apk` to the phone (WhatsApp to yourself, USB cable, or Bluetooth).
2. Open it from Files (or the chat). If Android asks, allow "Install unknown apps" for that app.
3. Tap Install, then Open.
4. If Google Play Protect shows a warning, tap "More details", then "Install anyway". Apps
   installed from outside the Play Store can still be scanned; version 1.2.0 targets Android 15,
   which removes the "built for an older version of Android" reason for the warning.

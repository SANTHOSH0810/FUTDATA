# FUT DATA

Author: Santhosh Palanisamy

A university submission for **T120M159 — Technologies for Mobile Devices**.

FUT DATA is an Android app (Kotlin, Jetpack Compose, Room) for importing
StatsBomb open-data football match files and exploring them: matches,
players, shots, and an on-device Expected Goals (xG) model trained on the
same open data. A companion Python pipeline under `ml/` trains the xG
model; the trained coefficients are shipped as assets and ported into the
app so matches can be scored fully offline.

## Features

- Import StatsBomb open-data match (events) and lineup JSON files
- xG scored for every shot automatically on import
- Own on-device xG model, with a "Try it" screen to test arbitrary shots
- Match summary card: 5 plain-language sentences chosen by fixed rules,
  no AI
- Deserved result: a 10,000-run Monte Carlo simulation of the match from
  each shot's xG, with a luck-vs-skill verdict against the actual result
- Team stats
- Pass network visualization
- Player heatmap
- xA (Expected Assists)
- Log a Match: manual entry for matches not in StatsBomb's open data
- Portrait and landscape layouts throughout

## Tech stack

- Kotlin, Jetpack Compose (Material 3)
- Room (local persistence)
- Min SDK 26, target/compile SDK 37
- Gradle 9.6.0, Android Gradle Plugin 9.4.1, Kotlin 2.2.10

## Requirements

- Android Studio: a recent stable release (use the latest), compatible
  with AGP 9.4.1
- JDK 17 or newer (required by AGP 9.x / Gradle 9.x)
- Android SDK Platform 37, with the Android SDK Build-Tools matching it
  (installed automatically by Android Studio on first sync)

## Build and run

**From Android Studio:**
1. Open the project root in Android Studio.
2. Let Gradle sync (downloads dependencies automatically).
3. Press **Run** on the `app` configuration.

On the Home screen, tap **Import Match File** and choose a StatsBomb
events JSON file, or tap **Log a Match** to enter a match manually.

**From the command line:**
```
./gradlew assembleDebug
```
The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

A sample match to try the app is in sample_data/.

## Running tests

```
./gradlew test
```
Runs the JVM unit tests, including `XgModelTest` (verifies the Kotlin xG
port matches the Python model's output exactly), `StatsBombParserTest`,
`DeservedResultCalculatorTest`, `GoalProbabilityCalculatorTest`, and
`MatchSummarySelectorTest`.

Instrumented tests (require a device/emulator):
```
./gradlew connectedAndroidTest
```
**WARNING:** these uninstall the app and delete its data; run only on an
emulator, never on a phone.

## Install the APK

1. Copy `FUT_DATA.apk` to an Android 8.0+ phone.
2. Allow installs from unknown sources when prompted.
3. Tap the APK to install.

The APK is also attached to the repository's Releases.

## Project structure

```
app/src/main/java/com/santhosh/futdata/
  data/        Room entities/DAOs, StatsBomb JSON parser, repository
  ml/          XgModel.kt — on-device port of the trained xG model
  ui/          Compose screens (home, matches, players, logmatch, tryit, ...)
ml/
  scripts/     download_data.py, build_dataset.py, train.py,
               verify_kotlin_match.py
  output/      coefficients.json, metrics.json, calibration.png
app/src/main/assets/
  coefficients.json, metrics.json   — the trained model, bundled into the app
```

## The xG model

- Training script: `ml/scripts/train.py` (logistic regression on distance,
  angle, is_header, and shot-type one-hot features), run after
  `download_data.py` and `build_dataset.py`.
- Trained output: `ml/output/coefficients.json` / `metrics.json`, copied
  into `app/src/main/assets/` for the app to load.
- On-device port: `app/src/main/java/com/santhosh/futdata/ml/XgModel.kt`,
  which replicates the Python feature math exactly. Penalties are scored
  as a fixed 0.76 rather than through the model.

## Importing a match

Match data comes from [StatsBomb's open-data repository](https://github.com/statsbomb/open-data)
(covering World Cup 2018/2022 and Euro 2020/2024, among other
competitions). For a given `match_id`, download:

- `data/events/{match_id}.json` — the match's event stream (required;
  pass this to the app's import screen)
- `data/lineups/{match_id}.json` — the full squad lineup for both teams
  (optional; fills in players not already found in the events file)

Both are plain JSON files from the StatsBomb open-data repo and can be
imported as-is, with no conversion needed.

## Credits

Match data provided by [StatsBomb](https://statsbomb.com/) via their
[open-data](https://github.com/statsbomb/open-data) project, used under
its accompanying license.

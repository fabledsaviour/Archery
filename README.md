# Archery Tracker

An Android app for scoring World Archery target rounds for one archer.

## What it does

- **Start a round** from presets (Portsmouth at 20yd, WA 18m, 25m, 720 rounds at 70/60/50m, compound 50m, 1440) or a custom round.
- **Score each end** by pressing where the arrow landed on the target face, or with a keypad (X, 10–1, M).
  Arrows on a line score the higher ring. Undo, remove an arrow, or tap any end on the scorecard to fix it.
- **Round summary** with total, average per arrow, hits, 10s and Xs, a full scorecard, and your **grouping**:
  every placed arrow on the face, the group centre and average spread in cm.
- **Import past rounds** from a CSV file (tap the upload icon on the home screen). In Google Sheets or Excel,
  export the sheet with one round per row as CSV. Columns are found by name: `Date`, `Round Type` and `Score` are
  required; `Session Type`, `Arrows Shot`, `Golds`, `Notes` and `End1`…`End20` are used when present.
  Importing the same file twice skips rounds already there.
- **History** of every round, and a **Dashboard** tab: personal bests, recent form, score over time with a 10-round average, scores by year and by session type, and how your score changes from end to end through a round. Imported rounds are included.
- **Round summary** when you finish: first half against second half (fatigue or a second wind), how your group changed, and best and weakest ends.
- **Magnifier** while placing an arrow, so you can see exactly where it will go.
- **Indoor or outdoor** on every round, chosen when starting or editing it. The dashboard can show indoor and outdoor scores separately.
- **Profile** tab: name, club, bow type, draw length, limb weight and weight on the fingers, brace height, tiller, arrow details, and crawl or sight marks for each distance. The mark for the distance you are shooting shows on the scoring screen.

Everything is stored on the phone (Room database). No account or internet needed. Android 8.0+.

## Building

Open the folder in Android Studio, or run:

```
./gradlew assembleDebug        # APK in app/build/outputs/apk/debug/
./gradlew testDebugUnitTest    # scoring tests and screen renders
```

Every push to `main` builds the APK on GitHub Actions and publishes it as a Release.
The newest build is always at
<https://github.com/fabledsaviour/archery/releases/latest/download/archery-tracker.apk>:
open that link on your phone, then open the downloaded file to install.

Screenshots of the main screens are in `app/screenshots/`. To refresh them:
`./gradlew testDebugUnitTest -Droborazzi.test.record=true`.

## Code layout

- `domain/` – rounds, target faces, scoring geometry, summaries and grouping (plain Kotlin, unit tested)
- `data/` – Room entities and DAO
- `ui/` – Jetpack Compose screens: home, new round, scoring, round summary, dashboard

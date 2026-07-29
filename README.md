# CaloryTrack

<p align="center">
  <strong>A local-first Android food journal for turning LLM-estimated nutrition into useful daily records.</strong>
</p>

<p align="center">
  <img alt="Android" src="https://img.shields.io/badge/Android-9%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Health Connect" src="https://img.shields.io/badge/Health%20Connect-supported-1A73E8">
  <img alt="License" src="https://img.shields.io/badge/license-MIT-blue">
</p>

CaloryTrack is a small personal-use app for the part after nutrition estimation: importing structured meal data, reviewing a day, tracking trends, backing it up, and optionally writing it to Android Health Connect.

> [!IMPORTANT]
> CaloryTrack does **not** recognize food, calculate calories, or contact an AI service. Describe your food to a capable LLM such as ChatGPT, Claude, or Gemini, ask it to use the prompt copied from the app, then paste the returned JSON into CaloryTrack. Nutrition produced by an LLM is an estimate, not medical advice.

## See it in action

<table>
  <tr>
    <td align="center"><strong>Today at a glance</strong></td>
    <td align="center"><strong>Paste-first logging</strong></td>
    <td align="center"><strong>Weekly patterns</strong></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/today.png" alt="Today screen with fabricated meal data" width="280"></td>
    <td><img src="docs/screenshots/add-meal.png" alt="Add Meal screen in Paste JSON mode" width="280"></td>
    <td><img src="docs/screenshots/week.png" alt="Weekly journal with fabricated data" width="280"></td>
  </tr>
</table>

All screenshots use fabricated data.

## How it works

```mermaid
flowchart LR
    A["Describe a meal or day"] --> B["LLM of your choice"]
    B --> C["Strict CaloryTrack JSON"]
    C --> D["Paste and review"]
    D --> E["Local food journal"]
    E --> F["Optional Health Connect sync"]
```

1. Tap **Add** and copy the built-in nutrition-estimation prompt.
2. Give that prompt and your meal description to the LLM you already use.
3. Paste the returned JSON. CaloryTrack validates it immediately.
4. Save the meals, then either review the day or use the confirmed quick-sync action.

Manual entry remains available as a fallback, but the default flow is optimized for pasted JSON.

## What it includes

- Paste-first JSON import with live validation
- Multiple meals and food items in one import
- Per-item calories, macros, fiber, sugars, sodium, and confidence
- Daily journal with meal-level review
- Seven-day calorie and protein trends
- Review-first and confirmation-protected quick sync to Health Connect
- Local JSON backup, restore, and export
- Local Room database; no account and no app-operated cloud service

## JSON contract

The LLM prompt asks for schema version 1. A minimal fictional example looks like this:

```json
{
  "schema_version": 1,
  "date": "2026-01-15",
  "meals": [
    {
      "meal_type": "breakfast",
      "meal_name": "Oats and fruit",
      "items": [
        {
          "name": "Oats with milk and banana",
          "quantity": "1 bowl",
          "calories": 410,
          "protein_g": 17,
          "carbs_g": 69,
          "fat_g": 9,
          "fiber_g": 8,
          "sugar_g": 21,
          "added_sugar_g": 0,
          "sodium_mg": 160,
          "confidence": 0.78
        }
      ],
      "assumptions": ["Medium banana"],
      "review_questions": []
    }
  ]
}
```

## Privacy

CaloryTrack is deliberately local-first:

- Journal data lives in the app's local Room database.
- The app does not send meal descriptions or nutrition data to an LLM.
- Health Connect receives records only after an explicit review or confirmed sync.
- Exported backups remain under your control.
- This public repository contains no personal food journal or device backup data.

Treat exported backups as sensitive health-related information. Do not attach real backups to public issues.

## Build

Requirements:

- Android Studio with JDK 17
- Android SDK 36
- Android 9 (API 28) or newer device/emulator

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

On Windows PowerShell:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Project map

| Area | Responsibility |
|---|---|
| `ui/` | Jetpack Compose screens and interaction flows |
| `data/ImportParser.kt` | Strict JSON parsing and validation |
| `data/PromptTemplates.kt` | Copyable LLM prompt and context |
| `data/local/` | Room entities, DAOs, migrations, backup/restore |
| `health/` | Health Connect permission and record writing |
| `AppState.kt` | Application state and use-case coordination |

## Scope

This is an opinionated personal tool, not a calorie database, meal-recognition system, diet prescription service, or replacement for a dietitian. The estimates are only as good as the details supplied to the chosen LLM and the model's nutrition reasoning.

See [CONTRIBUTING.md](CONTRIBUTING.md) before proposing a change. Security and privacy reports belong in [SECURITY.md](SECURITY.md).

## License

[MIT](LICENSE)

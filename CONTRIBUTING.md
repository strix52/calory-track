# Contributing

CaloryTrack is a personal-use app with a deliberately narrow workflow. Focused fixes and improvements are welcome.

## Before opening a change

- Keep the app local-first; do not add analytics, accounts, or automatic cloud uploads.
- Do not commit or attach real food journals, backup files, device identifiers, credentials, or Health Connect data.
- Preserve strict JSON validation and make schema changes backward-compatible.
- Keep Health Connect writes behind an explicit user action.

## Development

1. Create a focused branch.
2. Run `.\gradlew.bat testDebugUnitTest`.
3. Run `.\gradlew.bat assembleDebug`.
4. Exercise the changed flow on an Android emulator.

In a pull request, explain the user-facing change, how it was tested, and whether it affects the JSON schema, local data, backup compatibility, or Health Connect.

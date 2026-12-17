# Contributing to react-native-better-toasts

Thank you for your interest in contributing!

## Development setup

1. Install [Bun](https://bun.sh/) 1.3+ and Node.js 22+.
2. Clone the repository and install dependencies:

   ```bash
   bun install
   ```

3. Check the JS layer:

   ```bash
   bun run typecheck
   bun run test        # Jest unit tests for src/
   bun run build       # react-native-builder-bob -> lib/
   ```

4. Native unit tests (text fitting):

   ```bash
   swift test --package-path ios
   (cd example && npx expo prebuild --platform android --no-install)
   cd example/android && ./gradlew :react-native-better-toasts:testDebugUnitTest
   ```

## The Nitro spec

The native interface is declared in `src/specs/BetterToasts.nitro.ts`. After
changing it, regenerate the bindings and commit them:

```bash
bun run codegen
```

`nitrogen/generated` must match the spec: CI runs codegen again and fails on
any difference. Keep `nitrogen` and `react-native-nitro-modules` on the same
version.

## Running the example app

The example is an Expo app that resolves the library from `../src`, so JS
changes show up without a rebuild. Native changes need one:

```bash
cd example
npx expo prebuild --clean
npx expo run:ios       # or run:android
```

It has a button for every variant and a native `pageSheet` modal for the
"toast above a modal" case. Check both light and dark mode.

## Building the native code like CI

```bash
cd example
npx expo prebuild --platform ios
cd ios && xcodebuild -workspace BetterToastsExample.xcworkspace \
  -scheme BetterToastsExample -configuration Debug \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build

cd .. && npx expo prebuild --platform android --no-install
cd android && ./gradlew assembleDebug -PreactNativeArchitectures=x86_64
```

## End-to-end tests

[Maestro](https://maestro.mobile.dev) flows in `example/.maestro` cover
showing, replacing, every dismiss reason, the action button, updates,
`toastPromise`, the queue, the bottom position and the native modal. They run
against a Release build (the JS bundle is embedded) in the `E2E` workflow on
an iOS simulator and an Android emulator. Locally, with the app installed on a
booted simulator or emulator:

```bash
maestro test example/.maestro
```

## What to check by hand

Native UI is not covered by unit tests. For a change in `ios/` or `android/`,
check on both platforms, and attach screenshots or a short video to the pull
request:

- every preset, a long title and message, the loading toast and its timeout;
- the action button, an update in place, the bottom position with the keyboard
  open, a custom icon and tint, glass and solid on iOS 26;
- a toast above the native modal;
- light and dark mode, the largest text size;
- VoiceOver or TalkBack, Reduce Motion or "Remove animations" when you touch
  accessibility or motion.

## Commit conventions

[Conventional Commits](https://www.conventionalcommits.org/): `feat:`, `fix:`,
`docs:`, `chore:`, `refactor:`, `test:`. Breaking changes carry `!` and a
`BREAKING CHANGE:` footer. Add user-facing changes to `CHANGELOG.md` under
`Unreleased`.

# Troubleshooting

## Nothing happens, and the console says the native module is not available

The app is running without the native code of this library:

- **Expo Go** cannot load it. Use a
  [development build](https://docs.expo.dev/develop/development-builds/introduction/).
- **The app was not rebuilt** after installing. Run `npx expo prebuild` (Expo)
  or `pod install` (bare iOS), then build the app again. A JS reload is not
  enough.
- **`react-native-nitro-modules` is missing.** It is a peer dependency: install
  it next to this library.

## The toast never shows on Android

- A toast needs a foreground Activity. Calls made while the app is in the
  background are skipped with a warning. The library logs under the
  `BetterToasts` tag: run `adb logcat -s BetterToasts`.
- An app built only for `arm64-v8a` does not start on an `x86_64` emulator
  (for example in CI or on cloud emulators). Build with
  `-PreactNativeArchitectures=x86_64,arm64-v8a`.

## The toast is behind a sheet or a modal

- **iOS:** the toast uses a window above the alert level, so it should be
  above every sheet and modal. If it is not, check whether the sheet is
  presented in another window scene (iPad, CarPlay).
- **Android:** a `Dialog` that opened after the toast is drawn above it. Show
  the toast after the dialog opens. See [Limitations](limitations.md).

## Build errors after upgrading `react-native-nitro-modules`

The generated code in `nitrogen/generated` comes from one nitrogen version.
If the app uses a much newer `react-native-nitro-modules` and the build fails
in generated files, upgrade this library, or open an issue with the versions
of React Native, `react-native-nitro-modules` and this library.

## New Architecture errors

Nitro Modules need the New Architecture. On React Native 0.76+ it is on by
default; check that `newArchEnabled` is not set to `false` in
`android/gradle.properties` or in the Expo config.

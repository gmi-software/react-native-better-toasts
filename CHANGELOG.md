# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.0] - 2026-12-17

### Added

- `showToast`, `showLoading` and `dismissAll`, compatible with the options of
  burnt's `toast` and `alert` for the common cases.
- Ids: `showToast` and `showLoading` return an id. `updateToast(id, …)`
  changes a toast in place (for example a spinner into a success toast),
  `dismissToast(id)` hides one, `isToastActive(id)` checks one. Showing an id
  that is on screen updates it.
- `toastPromise(promise, { loading, success, error })`.
- Action button (`action: { label, onPress }`), `onPress`, and `onDismiss`
  with the reason (`timeout`, `tap`, `swipe`, `action`, `replaced`,
  `programmatic`, `unavailable`).
- `position: 'bottom'`, above the home indicator, navigation bar and keyboard.
- `queue: true` to wait for the toast on screen instead of replacing it.
- Theming: `icon` (SF Symbol / drawable), `tint`, and app-wide defaults with
  `configure()`.
- iOS 26: Liquid Glass background (`material: 'glass'`, the default), solid on
  older iOS, with Reduce Transparency and on Android.
- iOS: a pill drawn in its own `UIWindow` above native modals and sheets.
  SF Symbols icons, spinner, haptics, VoiceOver, Dynamic Type, Reduce Motion,
  dark mode.
- Android: the same pill in Material 3 style, in a window attached to the
  current Activity (above a React Native `Modal`), with TalkBack, haptics,
  system bar and keyboard insets and dark mode.
- Long texts: 2-line title, 3-line message, shortened at a word boundary.
- Tests: Jest for the JS layer, XCTest and JUnit for text fitting, Maestro
  end-to-end flows on iOS and Android in CI.
- Built with nitrogen 0.37.2 for `react-native-nitro-modules` 0.37.2+.

[Unreleased]: https://github.com/gmi-software/react-native-better-toasts/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/gmi-software/react-native-better-toasts/releases/tag/v0.1.0

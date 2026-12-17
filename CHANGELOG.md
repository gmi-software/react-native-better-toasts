# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.0] - 2026-12-17

### Added

- `showToast`, `showLoading` and `dismissAll`.
- iOS: a pill that slides in from the top, drawn in its own `UIWindow` above
  native modals and sheets. SF Symbols icons, spinner, haptics, VoiceOver
  announcement, Dynamic Type, Reduce Motion, dark mode.
- Android: the same pill in Material 3 style, in a window attached to the
  current Activity (above a React Native `Modal`), with TalkBack announcement,
  haptics, status bar insets and dark mode.
- Tap or swipe up to close. A new toast replaces the one on screen.
- Long texts: 2-line title, 3-line message, shortened at a word boundary.
- Built with nitrogen 0.37.2 for `react-native-nitro-modules` 0.37.2+.

[Unreleased]: https://github.com/gmi-software/react-native-better-toasts/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/gmi-software/react-native-better-toasts/releases/tag/v0.1.0

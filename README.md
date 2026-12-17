# react-native-better-toasts

[![CI](https://github.com/gmi-software/react-native-better-toasts/actions/workflows/ci.yml/badge.svg)](https://github.com/gmi-software/react-native-better-toasts/actions/workflows/ci.yml)
[![npm](https://img.shields.io/npm/v/react-native-better-toasts.svg)](https://www.npmjs.com/package/react-native-better-toasts)

Native toasts for React Native, built with [Nitro Modules](https://nitro.margelo.com).

- **iOS:** a small pill that slides in from the top, like the system indicators.
  SF Symbols icons, a spinner for loading, haptics through `UINotificationFeedbackGenerator`.
  It is drawn in its own `UIWindow`, so it stays visible above native modals,
  form sheets and bottom sheets.
- **Android:** the same pill in Material 3 style, drawn in a small window
  attached to the current Activity (no "draw over other apps" permission).
  It is added above an open `Dialog`, which includes a React Native `Modal`.
- One toast at a time: a new toast replaces the one on screen.
- Tap or swipe up to close. A loading toast ignores touches and lets them through.
- Accessibility: VoiceOver / TalkBack announcements, Dynamic Type / font scale
  (capped), Reduce Motion / "Remove animations", light and dark mode.
- Long texts: the title wraps to 2 lines and the message to 3. Text that is
  still too long is shortened at a word boundary and ends with "…".
- No third-party native dependencies.

## Requirements

- React Native 0.76+ with the New Architecture (tested on Expo SDK 55 / RN 0.83.4)
- `react-native-nitro-modules` 0.37.2 or newer. The generated code in `nitrogen/`
  comes from nitrogen 0.37.2. When you upgrade Nitro, run `bun run codegen`
  with the matching nitrogen version and release a new version of this package.
- iOS 15.1+, Android minSdk 24+

## Installation

```sh
bun add react-native-better-toasts react-native-nitro-modules
# Expo: rebuild the native app
npx expo prebuild && npx expo run:ios
```

There is no config plugin. Autolinking handles iOS and Android. It does not work
in Expo Go, because it contains native code; use a development build.

## API

```ts
import { showToast, showLoading, dismissAll } from 'react-native-better-toasts'

showToast({ title: 'Zapisano zmiany', haptic: 'success' })
showToast({ title: 'Coś poszło nie tak', message: 'Spróbuj ponownie', preset: 'error', haptic: 'error' })

showLoading({ title: 'Zapisywanie…', timeout: 20 })
// later
showToast({ title: 'Gotowe' }) // replaces the spinner
// or
dismissAll()
```

All three functions are synchronous and return nothing. They can be called from
any screen, including inside native modals and sheets. Calls are forwarded to
the main thread.

### `showToast(options: ToastOptions): void`

| Option     | Type                                          | Default                          |
| ---------- | --------------------------------------------- | -------------------------------- |
| `title`    | `string`                                      | required                         |
| `message`  | `string`                                      | none                             |
| `preset`   | `'success' \| 'error' \| 'none'`              | `'success'`                      |
| `haptic`   | `'success' \| 'error' \| 'warning' \| 'none'` | `'none'`                         |
| `duration` | `number` (seconds)                            | `3`, or `4` when `message` is set |

`duration` is limited to 1–30 seconds. When VoiceOver or TalkBack is on, a toast
stays at least 5 seconds.

### `showLoading(options: LoadingOptions): void`

| Option    | Type               | Notes                                                       |
| --------- | ------------------ | ----------------------------------------------------------- |
| `title`   | `string`           | required                                                    |
| `message` | `string`           | optional                                                    |
| `timeout` | `number` (seconds) | required. Hard cap so the spinner can never hang. Max 120; invalid values become 30. |

The spinner stays until `dismissAll()`, the next `showToast()` /
`showLoading()`, or `timeout`, whichever comes first.

### `dismissAll(): void`

Hides the toast or spinner on screen, if any.

### Edge cases

- Text is trimmed. If both `title` and `message` are empty, nothing is shown.
  If only `message` is set, it is shown as the title.
- If the native module is missing (for example in Jest), the calls do nothing.
  In development they log one warning.

### Jest

```js
jest.mock('react-native-better-toasts', () => ({
  showToast: jest.fn(),
  showLoading: jest.fn(),
  dismissAll: jest.fn(),
}))
```

## How it works

| | iOS | Android |
| --- | --- | --- |
| Surface | `UIWindow` at `.alert + 1`, never key. Touches outside the pill pass through. Status bar style and orientation come from the app's top view controller. | `TYPE_APPLICATION` window added through the Activity's `WindowManager` (the same way a `Dialog` is added), `FLAG_NOT_FOCUSABLE`, hardware accelerated, with an exact width measured from the pill. A loading toast also uses `FLAG_NOT_TOUCHABLE`. |
| Shadow | `CALayer` shadow | Drawn by the window's root view (`Paint.setShadowLayer`, API 28+). On older versions it uses elevation. |
| Position | Below the safe area top (Dynamic Island / notch) | Below the status bar / display cutout inset (edge-to-edge safe) |
| Icons | `checkmark.circle.fill`, `xmark.circle.fill` (bounce on iOS 17+), `UIActivityIndicatorView` | Material Icons `check_circle`, `cancel` (vector drawables), indeterminate `ProgressBar` |
| Haptics | `UINotificationFeedbackGenerator` (`.success`, `.error`, `.warning`) | `HapticFeedbackConstants.CONFIRM` / `REJECT` (API 30+), `LONG_PRESS` for warning |
| Screen reader | Queued `UIAccessibility` announcement. The pill is an accessibility element, and activate or escape closes it. | `announceForAccessibility`. The pill is clickable and has a content description. |
| Motion | Spring slide. Cross-fade when Reduce Motion is on. | M3 emphasized easing. No animation when animator scale is 0. |
| Text size | Dynamic Type, capped at 23 pt title / 20 pt message | `sp` sizes, capped at 23 dp / 20 dp |

### Known limitations

- **Android:** a Dialog that opens *after* a toast appears is drawn above that
  toast. The next toast is drawn above the Dialog again.
- **Android:** a toast needs a foreground Activity. It is removed when its
  Activity is destroyed.
- **Android:** the toast window is slightly larger than the pill (16 dp margin
  for the shadow, plus the status bar). Touches in that margin do not reach the
  app while a toast is visible.
- **iOS:** the toast window belongs to the foreground window scene. With
  multiple scenes (iPad), it appears in the active one.
- Text is shortened when the toast first appears. If the user changes the font
  size while it is on screen, the text is not fitted again.

## Development

```sh
bun install
bun run codegen      # nitrogen -> nitrogen/generated
bun run typecheck
bun run test         # Jest unit tests for the JS layer
bun run build        # bob -> lib/

cd example
npx expo prebuild --clean
npx expo run:ios     # or run:android
```

The example is an Expo SDK 55 app (React Native 0.83.4, nitro 0.37.2). It has buttons for every variant, including a
native `pageSheet` modal for the "toast above modal" case.

## Releasing

See [RELEASING.md](RELEASING.md) and [CHANGELOG.md](CHANGELOG.md).

## License

MIT. The Android icons are Material Icons (Apache License 2.0).

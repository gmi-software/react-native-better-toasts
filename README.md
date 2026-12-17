<img width="2170" height="725" alt="react-native-better-toasts" src="./assets/react-native-better-toasts.png" />

<div align="center">

**Your toasts are a plain system `Toast` on Android, and the loading spinner only exists on iOS? Show the same native pill on both platforms.**

A replacement for **[burnt](https://github.com/nandorojo/burnt)**: an iOS-style pill on iOS and a Material 3 pill on Android, drawn natively through **[Nitro Modules](https://nitro.margelo.com)** in a window of their own, so they stay visible above native modals and sheets. Success, error and loading toasts, an action button, promise toasts, in-place updates, top or bottom, a queue, Liquid Glass on iOS 26. Haptics, VoiceOver and TalkBack, Dynamic Type, dark mode. No third-party native dependencies.

[![npm version](https://img.shields.io/npm/v/react-native-better-toasts.svg)](https://www.npmjs.com/package/react-native-better-toasts)
[![npm downloads](https://img.shields.io/npm/dw/react-native-better-toasts.svg)](https://www.npmjs.com/package/react-native-better-toasts)
[![GitHub stars](https://img.shields.io/github/stars/gmi-software/react-native-better-toasts?style=flat)](https://github.com/gmi-software/react-native-better-toasts/stargazers)
[![New Architecture](https://img.shields.io/badge/New_Architecture-required-0F52FF.svg)](https://reactnative.dev/architecture/landing-page)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](./LICENSE)
[![CI](https://github.com/gmi-software/react-native-better-toasts/actions/workflows/ci.yml/badge.svg)](https://github.com/gmi-software/react-native-better-toasts/actions/workflows/ci.yml)
[![E2E](https://github.com/gmi-software/react-native-better-toasts/actions/workflows/e2e.yml/badge.svg)](https://github.com/gmi-software/react-native-better-toasts/actions/workflows/e2e.yml)

[Migration](#migration) • [Installation](#installation) • [Usage](#usage) • [Documentation](#documentation) • [Example app](./example)

</div>

<div align="center">
  <img src="./assets/montage.gif" alt="The example app on iOS and Android side by side. Both platforms show the same sequence: a success toast, an error toast with a message, a toast without an icon, a long Polish title and message shortened at a word boundary, a loading spinner replaced by a success toast, then an error toast and a spinner shown above an open native modal" width="540" />
  <br />
  <sub>The example app, release builds on EAS Simulator: iPhone 17 Pro with iOS 26.5, and a Pixel 9 emulator with Android 15. Both run the same script. Plays at 1.3× speed.</sub>
</div>

## Why

| | burnt 0.13 | react-native-better-toasts |
| --- | --- | --- |
| Android | Wraps the system `ToastAndroid`: one line of text, no icon | The same pill as on iOS, in Material 3 style, with icon, title and message |
| Loading spinner | `Burnt.alert` on iOS, falls back to a plain toast on Android | `showLoading` on both platforms, with a required `timeout` so it can never hang |
| Action button ("Undo") | No | `action: { label, onPress }` |
| Update a toast in place | No | `updateToast(id, …)` and `toastPromise()` |
| Callbacks | No | `onPress`, and `onDismiss` with the reason |
| Position, queue | Top, replace | Top or bottom (above the keyboard), replace or queue |
| Native dependencies | SPIndicator and AlertKit on iOS | None |

- **Above everything.** On iOS the pill lives in its own `UIWindow`, above native modals, form sheets and bottom sheets. On Android it is a window added above an open `Dialog`, which includes a React Native `Modal`, and needs no "draw over other apps" permission.
- **Looks native.** Liquid Glass on iOS 26, the familiar pill on older iOS, Material 3 on Android. Your accent color and an SF Symbol or drawable when you need them, nothing more.
- **Long texts.** The title wraps to 2 lines and the message to 3. Longer text is shortened at a word boundary, never in the middle of a word.
- **Accessibility.** VoiceOver and TalkBack announce every toast and every update, and the action button is reachable on its own. A toast stays at least 5 seconds while a screen reader is on, 10 with an action. Text follows Dynamic Type and the font scale, capped so the pill still fits. With Reduce Motion on iOS the pill fades instead of sliding; with "Remove animations" on Android it appears without animation.
- **Predictable.** One toast at a time: a new one replaces the toast on screen in place, or waits with `queue: true`. Tap or swipe to close. A loading toast without an action lets touches through, so the screen under it stays usable.

## Migration

Remove `burnt`, [install](#installation) this library, then:

```diff
- import * as Burnt from 'burnt';
+ import { dismissAll, showLoading, showToast } from 'react-native-better-toasts';

- Burnt.toast({ title: 'Saved', preset: 'done', haptic: 'success' });
+ showToast({ title: 'Saved', preset: 'success', haptic: 'success' });

- Burnt.alert({ preset: 'spinner', title: 'Uploading…', duration: 30 });
+ showLoading({ title: 'Uploading…', timeout: 30 });

- Burnt.dismissAllAlerts();
+ dismissAll();
```

`preset: 'done'` becomes `'success'`, `duration` stays in seconds, and the calls return the toast id instead of a promise. [Migrating from burnt](docs/migrating-from-burnt.md) maps every option and lists what is not supported.

## Installation

iOS 15.1+ and Android 7.0+ (API 24), React Native **0.76+** with the **New Architecture**, and `react-native-nitro-modules` 0.37.2+. Expo SDK 55+ needs a [development build](https://docs.expo.dev/develop/development-builds/introduction/); Expo Go does not work.

```bash
npm install react-native-better-toasts react-native-nitro-modules
cd ios && pod install && cd ..
```

Rebuild the native app after installing. With Expo, install with `npx expo install` instead. No config plugin is needed: run `npx expo prebuild`, then `npx expo run:ios` or `run:android`. Tested with Expo SDK 55 and React Native 0.83.

## Usage

```tsx
import {
  showToast,
  toastPromise,
  updateToast,
  showLoading,
} from 'react-native-better-toasts';

showToast({ title: 'Changes saved', haptic: 'success' });

showToast({
  title: 'Something went wrong',
  message: 'Check your connection and try again',
  preset: 'error',
  haptic: 'error',
});

// An action button
showToast({
  title: 'Meal deleted',
  preset: 'none',
  action: { label: 'Undo', onPress: restoreMeal },
});

// A spinner that turns into the result, in place
await toastPromise(uploadPhoto(), {
  loading: 'Uploading…',
  success: 'Photo uploaded',
  error: (e) => ({ title: 'Upload failed', message: String(e) }),
});

// Or by hand, with progress
const id = showLoading({ title: 'Uploading photos', message: '0 of 4', timeout: 60 });
updateToast(id, { message: '1 of 4' });
updateToast(id, { title: 'Photos uploaded', message: undefined, preset: 'success' });
```

The calls are synchronous (except `toastPromise`) and safe from any screen, including inside native modals and sheets. The synchronous calls never throw: without the native module, for example in Jest, they do nothing. `toastPromise` resolves or rejects like the promise it wraps, so handle its rejection as you would the original call's.

| Function | |
| --- | --- |
| `showToast(options)` | Shows a toast, returns its id. `title`, `message`, `preset` (`'success'`, `'error'`, `'none'`), `haptic`, `duration`, `action`, `onPress`, `onDismiss`, `position`, `queue`, `icon`, `tint`, `material`, `id` |
| `showLoading(options)` | Shows a spinner, returns its id. Required `timeout` in seconds (at most 120) |
| `updateToast(id, update)` | Changes a toast on screen or in the queue, in place |
| `toastPromise(promise, messages)` | Spinner while pending, then success or error in the same toast |
| `dismissToast(id)`, `dismissAll()` | Hide one toast, or the toast on screen and the queue |
| `configure(defaults)` | App-wide `position`, `tint`, `material`, `haptic`, `queue` |

Every option, default and limit is in the [API reference](docs/api.md).

## Documentation

| | |
| --- | --- |
| [API reference](docs/api.md) | Every function, option, default and limit, and how replacing and dismissing work |
| [Migrating from burnt](docs/migrating-from-burnt.md) | Every option of `Burnt.toast` and `Burnt.alert`, and what is not supported |
| [Testing](docs/testing.md) | Mocking the module in Jest, simulating taps and dismissals, end-to-end tests with Maestro |
| [Limitations](docs/limitations.md) | Known platform constraints |
| [Troubleshooting](docs/troubleshooting.md) | Expo Go, toasts that never show, Nitro version mismatches |
| [Architecture](ARCHITECTURE.md) | Windows, threading, text fitting, accessibility and motion on each platform |
| [Example app](./example) | Every feature, a native modal, light and dark mode, and the Maestro flows |

## Contributing

See [CONTRIBUTING.md](./CONTRIBUTING.md) for the toolchain, native builds, tests and commit conventions. Releases are described in [RELEASING.md](./RELEASING.md) and [CHANGELOG.md](./CHANGELOG.md). Report vulnerabilities privately, see [SECURITY.md](./SECURITY.md).

## License

MIT, see [LICENSE](./LICENSE). The Android icons are Material Icons (Apache License 2.0).

---

<div align="center">

Built and maintained by [GMI Software](https://gmi.software/open-source). If it saves your toasts, a ⭐ helps other React Native developers find it.

</div>

# Migrating from burnt

Written against burnt 0.13.

## The minimal change

```diff
- import * as Burnt from 'burnt';
+ import { dismissAll, showLoading, showToast } from 'react-native-better-toasts';

- Burnt.toast({ title: 'Saved', preset: 'done' });
+ showToast({ title: 'Saved' });
```

Then remove `burnt` from `package.json`, reinstall pods and rebuild the app.
If burnt was the only library that used them, SPIndicator and AlertKit leave
the iOS build with it.

## `Burnt.toast(options)` → `showToast(options)`

| burnt                       | react-native-better-toasts | Notes                                                    |
| --------------------------- | -------------------------- | -------------------------------------------------------- |
| `title`                     | `title`                    |                                                          |
| `message`                   | `message`                  |                                                          |
| `preset: 'done'`            | `preset: 'success'`        | `'success'` is also the default                          |
| `preset: 'error'`           | `preset: 'error'`          |                                                          |
| `preset: 'none'`            | `preset: 'none'`           |                                                          |
| `preset: 'custom'`, `icon`  | `icon: { ios, android }`   | SF Symbol on iOS, drawable on Android; color with `tint` |
| `haptic`                    | `haptic`                   | Same values. Now also on Android                         |
| `duration`                  | `duration`                 | Seconds, clamped to 1–30. Default 3, or 4 with a message |
| `shouldDismissByDrag`       | always on                  | Tap, or swipe up (top) / down (bottom)                   |
| `from: 'top' \| 'bottom'`   | `position`                 | `'bottom'` also stays above the keyboard                 |
| `layout`                    | not supported              | Sizes follow Dynamic Type and the font scale             |
| returns `Promise<void>`     | returns the toast id       | Drop any `await`; use the id with `updateToast`          |

## `Burnt.alert(options)`

`Burnt.alert` is a centered alert on iOS and falls back to a toast on Android.

| burnt                                     | react-native-better-toasts                              |
| ----------------------------------------- | ------------------------------------------------------- |
| `Burnt.alert({ preset: 'spinner', ... })` | `showLoading({ title, message, timeout })`              |
| `duration` of the spinner                 | `timeout`, required, at most 120 seconds               |
| `Burnt.alert({ preset: 'done' })`         | `showToast({ title, preset: 'success' })`               |
| `Burnt.alert({ preset: 'error' })`        | `showToast({ title, preset: 'error' })`                 |
| `Burnt.alert({ preset: 'heart' })`        | `showToast({ title, icon: { ios: 'heart.fill', android: '…' } })` |
| `Burnt.dismissAllAlerts()`                | `dismissAll()`, which also hides toasts                 |

The alert style is gone: every message is a toast, at the top of the screen
unless it sets `position: 'bottom'`.

## What changes silently

- **Android looks different.** burnt shows the system `ToastAndroid`, with only
  the title. You now get the pill with an icon, the title and the message.
  Check long texts on Android: the message is shown there for the first time.
- **One toast at a time.** A new toast replaces the one on screen. If your code
  showed two in a row, only the second stays, unless you pass `queue: true`.
- **Spinners must end.** `showLoading` requires a `timeout`. Pick the longest
  time the task can take; the spinner hides itself after it.
- **Text is shortened.** Titles over 2 lines and messages over 3 end with "…"
  at a word boundary.

## Jest

Replace the burnt mock:

```diff
- jest.mock('burnt', () => ({ toast: jest.fn(), alert: jest.fn(), dismissAllAlerts: jest.fn() }));
+ jest.mock('react-native-better-toasts', () => ({
+   showToast: jest.fn(),
+   showLoading: jest.fn(),
+   dismissAll: jest.fn(),
+ }));
```

See [Testing with Jest](testing.md).

# API reference

```ts
import {
  dismissAll,
  showLoading,
  showToast,
  type LoadingOptions,
  type ToastHaptic,
  type ToastOptions,
  type ToastPreset,
} from 'react-native-better-toasts';
```

All three functions are synchronous and return `void`. They can be called from
any screen and any JS context that runs on the JS thread, including screens
inside native modals and sheets. The work is forwarded to the main thread.

## `showToast(options: ToastOptions): void`

Shows a toast. If a toast or a spinner is already on screen, the new toast
replaces it in place instead of sliding in again.

| Option     | Type                                          | Default                            |
| ---------- | --------------------------------------------- | ---------------------------------- |
| `title`    | `string`                                      | required                           |
| `message`  | `string`                                      | none                               |
| `preset`   | `'success' \| 'error' \| 'none'`              | `'success'`                        |
| `haptic`   | `'success' \| 'error' \| 'warning' \| 'none'` | `'none'`                           |
| `duration` | `number`, seconds                             | `3`, or `4` when `message` is set  |

- `preset` picks the icon: a green check, a red cross, or no icon. Without an
  icon the text is centered.
- `haptic` plays once, when the toast appears.
- `duration` is clamped to 1–30 seconds. `0`, negative numbers, `NaN` and
  `Infinity` fall back to the default.
- While VoiceOver or TalkBack is on, a toast stays at least 5 seconds.
- Dragging the toast pauses its timer; it restarts with at least 1.5 seconds
  left when the finger lifts.

## `showLoading(options: LoadingOptions): void`

Shows a toast with a spinner. It stays until the first of:

- `dismissAll()`,
- the next `showToast()` or `showLoading()`, which replaces it,
- `timeout` seconds.

| Option    | Type              | Notes                                                                   |
| --------- | ----------------- | ----------------------------------------------------------------------- |
| `title`   | `string`          | required                                                                |
| `message` | `string`          | optional                                                                |
| `timeout` | `number`, seconds | required, at most 120. `0`, negative numbers, `NaN` and `Infinity` become 30 |

A loading toast cannot be tapped or swiped away and lets touches through to
the screen under it, so a spinner that outlives its task never blocks the app.

## `dismissAll(): void`

Hides the toast or spinner on screen with the exit animation. Does nothing when
nothing is shown.

## Text

- `title` and `message` are trimmed.
- If both are empty, nothing is shown.
- If only `message` is set, it is shown as the title.
- The title wraps to at most 2 lines and the message to at most 3. Longer text
  is shortened at the last word boundary that fits and ends with "…". A single
  word wider than the toast is cut by the system.

## Gestures

- **Tap** closes the toast.
- **Swipe up** closes it. Dragging down stretches it a little and springs back.
- VoiceOver: activating the toast, or the escape gesture, closes it. TalkBack:
  double tap closes it.

## Constants

The limits are exported for apps that want to show them or test against them:

| Constant                        | Value |
| ------------------------------- | ----- |
| `DEFAULT_DURATION`              | 3     |
| `DEFAULT_DURATION_WITH_MESSAGE` | 4     |
| `MIN_DURATION`                  | 1     |
| `MAX_DURATION`                  | 30    |
| `DEFAULT_LOADING_TIMEOUT`       | 30    |
| `MAX_LOADING_TIMEOUT`           | 120   |

## Appearance

The toast follows the app's light or dark appearance: on iOS the interface
style of the app's window (including `overrideUserInterfaceStyle`), on Android
the night mode of the current Activity. There are no style props: the toast is
meant to look like part of the system.

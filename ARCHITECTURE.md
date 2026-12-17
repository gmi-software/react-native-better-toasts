# Architecture

```
showToast / showLoading / updateToast /       src/index.ts
dismissToast / dismissAll / toastPromise      src/promise.ts
        │  ids, queue, callbacks             src/manager.ts
        │  defaults, trimming, limits        src/resolve.ts
        ▼
BetterToasts HybridObject (Nitro)            src/specs/BetterToasts.nitro.ts
        │  show · dismiss · dismissAll  ▲ events: press · action · dismiss
        │  JS thread → main thread      │
        ├── iOS      HybridBetterToasts.swift → ToastPresenter → ToastWindow / ToastView
        └── Android  HybridBetterToasts.kt    → ToastPresenter → window + ToastShadowLayout / ToastView
```

## JS layer

`src/resolve.ts` fills in the defaults of the public options (and of
`configure()`) and clamps them, so native code always receives complete
`NativeToastOptions`. A spinner is a toast with the preset `loading`. The Nitro
object is created lazily on the first call, so importing the package never
touches native code. If creating it fails, every toast settles at once with
`onDismiss('unavailable')`.

`src/manager.ts` owns everything with state:

- **Ids.** Each showing gets an internal key (`<id>#<n>`) that native code
  sees. The app's id maps to the key of the toast that is on screen or queued.
  Showing an id again after its toast was replaced gets a new key, so the late
  `dismiss` event of the replaced toast cannot end the new one.
- **Callbacks.** The manager registers one event listener on the Nitro object
  and routes `press`, `action` and `dismiss` events to the callbacks of the
  toast with that key. Errors in callbacks are rethrown asynchronously so the
  state stays consistent.
- **Queue.** Native code shows one toast at a time and never queues. A toast
  with `queue` waits in the manager until the `dismiss` event of the toast on
  screen arrives. The queue behaves the same on both platforms.
- **Updates.** `updateToast` merges the change into the stored options,
  resolves them again and sends `show` with the same key, which native code
  treats as an update in place.

`src/promise.ts` builds `toastPromise` on top of `showLoading` and
`updateToast`.

The spec in `src/specs/BetterToasts.nitro.ts` is compiled by
[nitrogen](https://nitro.margelo.com) into `nitrogen/generated`, which is
committed. Run `bun run codegen` after changing it.

## Native contract

- `show(options)` with the key of the toast on screen updates it in place;
  any other key replaces it (the old one ends with `replaced`).
- Exactly one `dismiss` event is sent for every key that was shown, when the
  toast starts to leave, with the reason. A toast that cannot be shown ends
  with `unavailable` at once.
- A tap sends `press`, then `dismiss` with `tap`; the action button sends
  `action`, then `dismiss` with `action`.
- A key whose `dismiss` was sent is never shown again. JS may send an update
  for it before that event arrives (for example a progress update right after
  the user pressed "Cancel"); native code drops such an update.

## Threading

Calls arrive on the JS thread and return at once. Each platform hops to the
main thread (`DispatchQueue.main` / a main-looper `Handler`) and does all UI
work there. One presenter per platform holds the toast on screen, its timer
and its window.

## iOS

| | |
| --- | --- |
| Window | `ToastWindow`, a `UIWindow` at `.alert + 1` in the foreground window scene. A bottom toast is constrained above the safe area and the window's `keyboardLayoutGuide`, which tracks the keyboard although the window never becomes key. It never becomes key, and its `hitTest` returns `nil` outside the pill, so touches pass through to the app. Its root controller forwards status bar style, status bar visibility and supported orientations to the app's top view controller, so showing a toast changes neither. |
| Appearance | The window copies `overrideUserInterfaceStyle` from the app's window. Colors are dynamic `UIColor`s. |
| Pill | `ToastView`: an icon (SF Symbols `checkmark.circle.fill` / `xmark.circle.fill`, a custom SF Symbol or asset image, with a bounce on iOS 17+) or a `UIActivityIndicatorView`, a stack of title and message, and an optional action `UIButton`. Background: `UIGlassEffect` (Liquid Glass) on iOS 26+ unless `material` is `solid` or Reduce Transparency is on, otherwise an opaque surface with a continuous corner curve and a `CALayer` shadow. |
| Motion | Spring slide from the attached edge. A replacement on the same edge cross-fades and scales in place; on the other edge the old toast leaves to its edge. An update in place cross-fades the content and springs the pill to its new size. Reduce Motion: fades only. |
| Gestures | Tap sends `press` and closes. A pan follows the finger towards the attached edge (and resists the other way); a short flick or a third of the height closes. The timer pauses while dragging. |
| Haptics | `UINotificationFeedbackGenerator`. |
| VoiceOver | Title and message form one element; the action button is a second element and also a custom action of the pill. The text is posted as a queued announcement 0.1 s after it appears or changes. `accessibilityActivate` and the escape gesture close it. A toast stays at least 5 s, 10 s with an action. |
| Text size | `UIFontMetrics` scaling, capped at 23 pt (title) and 20 pt (message). |

## Android

| | |
| --- | --- |
| Window | One `TYPE_APPLICATION` window per edge, added through the Activity's `WindowManager`, the same way a `Dialog` adds its window, so it needs no permission and is stacked above any open `Dialog`. Flags: not focusable, not touch-modal (touches outside the window reach the app), hardware accelerated. A toast that takes no touches (a spinner without action) adds `FLAG_NOT_TOUCHABLE`. A window is removed when its toast is gone, and re-added for the next one so it lands above dialogs opened since. |
| Size | The window gets an exact width: the pill is measured first. A `WRAP_CONTENT` window would be measured at the narrow dialog width and wrap the text earlier than the text fitter assumed. |
| Position | Top: below the status bar and display cutout. Bottom: above the larger of the navigation bar, the cutout and the keyboard (IME), read from the Activity's decor view on every layout, because the toast window is not focusable and gets no IME insets itself. |
| Pill | `ToastView` draws its own surface and holds one row: a vector icon (Material Icons `check_circle` / `cancel`, or a custom drawable) or an indeterminate `ProgressBar`, the title and message, and an optional action `Button` in the tint or the theme's `colorPrimary` / `colorAccent`, adjusted to a contrast of at least 4.5. Material 3 neutral surface colors, in light and dark. |
| Shadow | `ToastShadowLayout`, the window's root view, draws a blurred rounded rectangle behind each pill with `Paint.setShadowLayer` (hardware accelerated from API 28). Elevation shadows depend on the light position and are barely visible at the top of the screen. API 24–27 use elevation. |
| Motion | Material 3 emphasized easing, from the attached edge. An update in place cross-fades the row and animates the pill's size; the window keeps its size until the change ends. With animations turned off, changes happen at once. |
| Haptics | `HapticFeedbackConstants.CONFIRM` / `REJECT` on API 30+ (`VIRTUAL_KEY` / `LONG_PRESS` before), `LONG_PRESS` for warnings. |
| TalkBack | `announceForAccessibility` on show and update. The pill has a content description and is clickable, so a double tap closes it; the action is a separate button. The duration is at least `getRecommendedTimeoutMillis` (API 29+), and while TalkBack is on at least 5 s, 10 s with an action. |
| Text size | `sp` sizes, capped at 23 dp (title) and 20 dp (message). |
| Lifecycle | The window belongs to the Activity it was added to and is removed when that Activity is destroyed; its toast ends with `unavailable`. |

## Text fitting

`ToastTextFitter` (Swift and Kotlin) measures the text at the pill's width with
the platform's text layout (`NSString.boundingRect`, `StaticLayout`). If it
needs more lines than allowed (2 for the title, 3 for the message), it binary
searches for the longest prefix that ends at a word boundary and still fits
with "…", and trims trailing punctuation before the ellipsis. The system's own
truncation is only a fallback for a single word wider than the pill.

The search itself lives in `ToastTextTrimming` on both platforms, a pure
function of the text and a `fits` predicate, so it is unit tested without a
device (`swift test --package-path ios`, `testDebugUnitTest` on Android).

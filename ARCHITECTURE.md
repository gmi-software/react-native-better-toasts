# Architecture

```
showToast / showLoading / dismissAll         src/index.ts
        │  defaults, trimming, limits        src/resolve.ts
        ▼
BetterToasts HybridObject (Nitro)            src/specs/BetterToasts.nitro.ts
        │  JS thread → main thread
        ├── iOS      HybridBetterToasts.swift → ToastPresenter → ToastWindow / ToastView
        └── Android  HybridBetterToasts.kt    → ToastPresenter → window + ToastShadowLayout / ToastView
```

## JS layer

`src/resolve.ts` fills in the defaults of the public options and clamps them,
so native code always receives complete options (`NativeToastOptions`,
`NativeLoadingOptions`). The Nitro object is created lazily on the first call,
so importing the package never touches native code. If creating it fails, the
functions become no-ops.

The spec in `src/specs/BetterToasts.nitro.ts` is compiled by
[nitrogen](https://nitro.margelo.com) into `nitrogen/generated`, which is
committed. Run `bun run codegen` after changing it.

## Threading

Calls arrive on the JS thread and return at once. Each platform hops to the
main thread (`DispatchQueue.main` / a main-looper `Handler`) and does all UI
work there. One presenter per platform holds the toast on screen, its timer
and its window.

## iOS

| | |
| --- | --- |
| Window | `ToastWindow`, a `UIWindow` at `.alert + 1` in the foreground window scene. It never becomes key, and its `hitTest` returns `nil` outside the pill, so touches pass through to the app. Its root controller forwards status bar style, status bar visibility and supported orientations to the app's top view controller, so showing a toast changes neither. |
| Appearance | The window copies `overrideUserInterfaceStyle` from the app's window. Colors are dynamic `UIColor`s. |
| Pill | `ToastView`: an `UIImageView` (SF Symbols `checkmark.circle.fill` / `xmark.circle.fill`, with a bounce on iOS 17+) or a `UIActivityIndicatorView`, then a stack of title and message. Continuous corner curve, `CALayer` shadow. |
| Motion | Spring slide from above the top edge. A replacement cross-fades and scales in place. Reduce Motion: fades only. |
| Gestures | Tap closes. A pan follows the finger upwards (and resists downwards); a short flick or a third of the height closes. The timer pauses while dragging. |
| Haptics | `UINotificationFeedbackGenerator`. |
| VoiceOver | The pill is one accessibility element. Its text is posted as a queued announcement 0.1 s after it appears, so the screen change that triggered it does not cut it off. `accessibilityActivate` and the escape gesture close it. |
| Text size | `UIFontMetrics` scaling, capped at 23 pt (title) and 20 pt (message). |

## Android

| | |
| --- | --- |
| Window | A `TYPE_APPLICATION` window added through the Activity's `WindowManager`, the same way a `Dialog` adds its window, so it needs no permission and is stacked above any open `Dialog`. Flags: not focusable, not touch-modal (touches outside the window reach the app), hardware accelerated. A loading toast adds `FLAG_NOT_TOUCHABLE`. The window is removed when no toast is left, and re-added for the next one so it lands above dialogs opened since. |
| Size | The window gets an exact width: the pill is measured first. A `WRAP_CONTENT` window would be measured at the narrow dialog width and wrap the text earlier than the text fitter assumed. |
| Position | Below the status bar and display cutout insets, edge-to-edge safe. |
| Pill | `ToastView`: a vector icon (Material Icons `check_circle` / `cancel`) or an indeterminate `ProgressBar`, then title and message. Material 3 neutral surface colors, in light and dark. |
| Shadow | `ToastShadowLayout`, the window's root view, draws a blurred rounded rectangle behind each pill with `Paint.setShadowLayer` (hardware accelerated from API 28). Elevation shadows depend on the light position and are barely visible at the top of the screen. API 24–27 use elevation. |
| Motion | Material 3 emphasized easing. With animations turned off, toasts appear and disappear at once. |
| Haptics | `HapticFeedbackConstants.CONFIRM` / `REJECT` on API 30+ (`VIRTUAL_KEY` / `LONG_PRESS` before), `LONG_PRESS` for warnings. |
| TalkBack | `announceForAccessibility`. The pill has a content description and is clickable, so a double tap closes it. |
| Text size | `sp` sizes, capped at 23 dp (title) and 20 dp (message). |
| Lifecycle | The window belongs to the Activity it was added to and is removed when that Activity is destroyed. |

## Text fitting

`ToastTextFitter` (Swift and Kotlin) measures the text at the pill's width with
the platform's text layout (`NSString.boundingRect`, `StaticLayout`). If it
needs more lines than allowed (2 for the title, 3 for the message), it binary
searches for the longest prefix that ends at a word boundary and still fits
with "…", and trims trailing punctuation before the ellipsis. The system's own
truncation is only a fallback for a single word wider than the pill.

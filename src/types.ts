import type { ColorValue } from 'react-native'

export type ToastPreset = 'success' | 'error' | 'none'
export type ToastHaptic = 'success' | 'error' | 'warning' | 'none'

/** Edge of the screen the toast is attached to. */
export type ToastPosition = 'top' | 'bottom'

/**
 * Background of the toast. `'glass'` is Liquid Glass on iOS 26 and later;
 * older iOS versions and Android always draw `'solid'`.
 */
export type ToastMaterial = 'glass' | 'solid'

/** Why a toast left the screen. */
export type ToastDismissReason =
  /** Its duration, or a loading toast's timeout, ran out. */
  | 'timeout'
  /** The user tapped it. */
  | 'tap'
  /** The user swiped it away. */
  | 'swipe'
  /** The user pressed its action button. */
  | 'action'
  /** A toast with another id took its place. */
  | 'replaced'
  /** `dismissToast()` or `dismissAll()`. */
  | 'programmatic'
  /**
   * It could not be shown: no native module, no foreground window or
   * Activity, or its window went away.
   */
  | 'unavailable'

/** A button on the trailing edge of the toast, such as "Undo". */
export type ToastAction = {
  /** Short label, one line. */
  label: string
  /** Called when the button is pressed. The toast closes afterwards. */
  onPress: () => void
}

/** A platform icon that replaces the preset icon. */
export type ToastIcon = {
  /** An SF Symbol name, or an image in the app's asset catalog. */
  ios?: string
  /** A drawable resource name in the app (or an `android.R.drawable` name). */
  android?: string
}

type SharedOptions = {
  /**
   * Identifies the toast. Showing a toast with the id of a toast that is on
   * screen or waiting in the queue updates it instead of adding a new one.
   * Generated when omitted.
   */
  id?: string
  title: string
  message?: string
  /** Haptic feedback when the toast appears. Default `'none'`. */
  haptic?: ToastHaptic
  /** Default `'top'`. */
  position?: ToastPosition
  /** Default `'glass'` (Liquid Glass on iOS 26+, solid elsewhere). */
  material?: ToastMaterial
  /** Color of the icon, spinner and action label. Platform default when unset. */
  tint?: ColorValue
  /** A trailing button. Toasts with an action stay 6 s by default. */
  action?: ToastAction
  /** Called once when the toast leaves the screen, with the reason. */
  onDismiss?: (reason: ToastDismissReason) => void
  /**
   * Wait until the toast on screen is gone instead of replacing it.
   * Default `false`.
   */
  queue?: boolean
}

export type ToastOptions = SharedOptions & {
  /** Icon. Default `'success'`. */
  preset?: ToastPreset
  /** Replaces the preset icon. Falls back to the preset when not found. */
  icon?: ToastIcon
  /**
   * Seconds on screen. Default 3, 4 when `message` is set, 6 when `action`
   * is set.
   */
  duration?: number
  /** Called when the user taps the toast. The toast closes afterwards. */
  onPress?: () => void
}

export type LoadingOptions = SharedOptions & {
  /** Seconds; hard cap so a spinner can never hang. */
  timeout: number
}

/**
 * Changes to a toast that is on screen or queued. Unset fields keep their
 * value. A loading toast stays a spinner until the update sets `preset` or
 * `loading: false`.
 */
export type ToastUpdate = Partial<Omit<ToastOptions, 'id' | 'queue'>> & {
  /** Turn the toast into a spinner (`true`) or end the spinner (`false`). */
  loading?: boolean
  /** Safety timeout of the spinner, in seconds. */
  timeout?: number
}

/** App-wide defaults, applied under the options of every toast. */
export type ToastDefaults = {
  haptic?: ToastHaptic
  position?: ToastPosition
  material?: ToastMaterial
  tint?: ColorValue
  queue?: boolean
}

/** Text or options for one stage of `toastPromise`. */
export type ToastPromiseContent<T> =
  | string
  | Omit<ToastOptions, 'id' | 'queue'>
  | ((value: T) => string | Omit<ToastOptions, 'id' | 'queue'>)

export type ToastPromiseMessages<T> = {
  /** Shown while the promise is pending. */
  loading: string | Omit<LoadingOptions, 'id' | 'timeout'>
  /** Shown when it resolves. Default preset `'success'`. */
  success: ToastPromiseContent<T>
  /** Shown when it rejects. Default preset `'error'`. */
  error: ToastPromiseContent<unknown>
}

export type ToastPromiseOptions = {
  id?: string
  /** Safety timeout of the spinner, in seconds. Default 30. */
  timeout?: number
  position?: ToastPosition
  queue?: boolean
}

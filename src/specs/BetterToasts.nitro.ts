import type { HybridObject } from 'react-native-nitro-modules'

/** Icon shown on the left of the toast. `loading` is a spinner. */
export type NativeToastPreset = 'success' | 'error' | 'none' | 'loading'

/** Haptic feedback played when the toast appears. */
export type NativeToastHaptic = 'success' | 'error' | 'warning' | 'none'

/** Edge of the screen the toast is attached to. */
export type NativeToastPosition = 'top' | 'bottom'

/**
 * Background of the pill. `glass` uses Liquid Glass on iOS 26 and later and
 * falls back to `solid` everywhere else.
 */
export type NativeToastMaterial = 'glass' | 'solid'

/** Why a toast left the screen. */
export type NativeToastDismissReason =
  /** Its duration (or a loading toast's timeout) ran out. */
  | 'timeout'
  /** The user tapped the toast. */
  | 'tap'
  /** The user swiped it away. */
  | 'swipe'
  /** The user pressed its action button. */
  | 'action'
  /** A toast with another id took its place. */
  | 'replaced'
  /** `dismiss(id)` or `dismissAll()`. */
  | 'programmatic'
  /** It could not be shown (no foreground window or Activity), or its window went away. */
  | 'unavailable'

export type NativeToastEventType = 'press' | 'action' | 'dismiss'

export interface NativeToastEvent {
  id: string
  type: NativeToastEventType
  /** Set for `dismiss` events only. */
  reason?: NativeToastDismissReason
}

/**
 * Fully resolved options passed to native code.
 * The public JS API fills in every default before calling native.
 */
export interface NativeToastOptions {
  /**
   * Identifies the toast. Showing a toast with the id of the toast on
   * screen updates that toast in place instead of replacing it.
   */
  id: string
  title: string
  message?: string
  preset: NativeToastPreset
  haptic: NativeToastHaptic
  /**
   * Seconds the toast stays on screen. For `loading`, the safety timeout
   * after which the spinner hides itself.
   */
  duration: number
  position: NativeToastPosition
  material: NativeToastMaterial
  /** Label of a trailing action button. No button when unset. */
  actionLabel?: string
  /**
   * Platform icon that replaces the preset icon: an SF Symbol or asset
   * catalog image on iOS, a drawable resource name on Android. Ignored for
   * `loading`, and when the icon cannot be found.
   */
  iconName?: string
  /** Icon and action color as a 32-bit ARGB integer. Platform default when unset. */
  tint?: number
}

export interface BetterToasts extends HybridObject<{
  ios: 'swift'
  android: 'kotlin'
}> {
  /**
   * Shows a toast, or updates it in place when the toast on screen has the
   * same id. A different id replaces the toast on screen.
   */
  show(options: NativeToastOptions): void
  /** Hides the toast with this id, if it is on screen. */
  dismiss(id: string): void
  /** Hides whatever is on screen. */
  dismissAll(): void
  /**
   * Receives taps, action presses and dismissals. Exactly one `dismiss`
   * event is sent for every id that was shown (an in-place update keeps
   * the id alive).
   */
  setEventListener(listener: (event: NativeToastEvent) => void): void
}

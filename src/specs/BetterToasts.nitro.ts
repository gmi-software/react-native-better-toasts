import type { HybridObject } from 'react-native-nitro-modules'

/** Icon shown on the left of the toast. */
export type NativeToastPreset = 'success' | 'error' | 'none'

/** Haptic feedback played when the toast appears. */
export type NativeToastHaptic = 'success' | 'error' | 'warning' | 'none'

/**
 * Fully resolved options passed to native code.
 * The public JS API (`showToast`) fills in defaults before calling native.
 */
export interface NativeToastOptions {
  title: string
  message?: string
  preset: NativeToastPreset
  haptic: NativeToastHaptic
  /** Seconds the toast stays on screen. */
  duration: number
}

export interface NativeLoadingOptions {
  title: string
  message?: string
  /** Seconds after which the spinner hides itself. */
  timeout: number
}

export interface BetterToasts
  extends HybridObject<{ ios: 'swift'; android: 'kotlin' }> {
  /** Shows a toast. Replaces any toast or loading indicator on screen. */
  show(options: NativeToastOptions): void
  /** Shows a spinner toast. Replaces any toast or loading indicator on screen. */
  showLoading(options: NativeLoadingOptions): void
  /** Hides whatever is on screen. */
  dismissAll(): void
}

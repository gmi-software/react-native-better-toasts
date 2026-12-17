export type ToastPreset = 'success' | 'error' | 'none'
export type ToastHaptic = 'success' | 'error' | 'warning' | 'none'

export type ToastOptions = {
  title: string
  message?: string
  /** Icon. Default `'success'`. */
  preset?: ToastPreset
  /** Haptic feedback when the toast appears. Default `'none'`. */
  haptic?: ToastHaptic
  /** Seconds on screen. Default 3, or 4 when `message` is set. */
  duration?: number
}

export type LoadingOptions = {
  title: string
  message?: string
  /** Seconds; hard cap so a spinner can never hang. */
  timeout: number
}

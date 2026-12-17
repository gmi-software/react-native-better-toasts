import type {
  NativeLoadingOptions,
  NativeToastOptions,
} from './specs/BetterToasts.nitro'
import type { LoadingOptions, ToastOptions } from './types'

export const DEFAULT_DURATION = 3
export const DEFAULT_DURATION_WITH_MESSAGE = 4
/** Shortest and longest time a toast may stay on screen, in seconds. */
export const MIN_DURATION = 1
export const MAX_DURATION = 30
/** Longest time a loading indicator may stay on screen, in seconds. */
export const MAX_LOADING_TIMEOUT = 120
export const DEFAULT_LOADING_TIMEOUT = 30

const PRESETS = new Set(['success', 'error', 'none'])
const HAPTICS = new Set(['success', 'error', 'warning', 'none'])

const clean = (value: unknown): string =>
  typeof value === 'string' ? value.trim() : ''

const clamp = (value: number, min: number, max: number): number =>
  Math.min(max, Math.max(min, value))

/**
 * Fills in defaults and sanitises options for native code.
 * Returns `null` when there is nothing to show (empty title and message).
 */
export function resolveToastOptions(
  options: ToastOptions
): NativeToastOptions | null {
  const title = clean(options?.title)
  const message = clean(options?.message)
  if (!title && !message) return null

  const preset =
    options.preset && PRESETS.has(options.preset) ? options.preset : 'success'
  const haptic =
    options.haptic && HAPTICS.has(options.haptic) ? options.haptic : 'none'

  const fallback = message ? DEFAULT_DURATION_WITH_MESSAGE : DEFAULT_DURATION
  const duration =
    typeof options.duration === 'number' &&
    Number.isFinite(options.duration) &&
    options.duration > 0
      ? clamp(options.duration, MIN_DURATION, MAX_DURATION)
      : fallback

  // A toast with only a message promotes it to the title so it still renders.
  return title
    ? { title, message: message || undefined, preset, haptic, duration }
    : { title: message, message: undefined, preset, haptic, duration }
}

export function resolveLoadingOptions(
  options: LoadingOptions
): NativeLoadingOptions | null {
  const title = clean(options?.title)
  const message = clean(options?.message)
  if (!title && !message) return null

  const timeout =
    typeof options.timeout === 'number' &&
    Number.isFinite(options.timeout) &&
    options.timeout > 0
      ? Math.min(options.timeout, MAX_LOADING_TIMEOUT)
      : DEFAULT_LOADING_TIMEOUT

  return title
    ? { title, message: message || undefined, timeout }
    : { title: message, message: undefined, timeout }
}

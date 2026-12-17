import { Platform, processColor } from 'react-native'
import type { ColorValue } from 'react-native'
import type { NativeToastOptions } from './specs/BetterToasts.nitro'
import type { LoadingOptions, ToastDefaults, ToastOptions } from './types'

export const DEFAULT_DURATION = 3
export const DEFAULT_DURATION_WITH_MESSAGE = 4
export const DEFAULT_DURATION_WITH_ACTION = 6
/** Shortest and longest time a toast may stay on screen, in seconds. */
export const MIN_DURATION = 1
export const MAX_DURATION = 30
/** Longest time a loading indicator may stay on screen, in seconds. */
export const MAX_LOADING_TIMEOUT = 120
export const DEFAULT_LOADING_TIMEOUT = 30

const PRESETS = new Set(['success', 'error', 'none'])
const HAPTICS = new Set(['success', 'error', 'warning', 'none'])
const POSITIONS = new Set(['top', 'bottom'])
const MATERIALS = new Set(['glass', 'solid'])

const clean = (value: unknown): string =>
  typeof value === 'string' ? value.trim() : ''

const clamp = (value: number, min: number, max: number): number =>
  Math.min(max, Math.max(min, value))

const isPositive = (value: unknown): value is number =>
  typeof value === 'number' && Number.isFinite(value) && value > 0

function pick<T extends string>(
  allowed: Set<string>,
  fallback: T,
  ...values: unknown[]
): T {
  for (const value of values) {
    if (typeof value === 'string' && allowed.has(value)) return value as T
  }
  return fallback
}

/** A color as an unsigned 0xAARRGGBB number, or `undefined`. */
export function resolveTint(color: ColorValue | undefined): number | undefined {
  if (color === undefined || color === null) return undefined
  const processed = processColor(color)
  // Platform colors (PlatformColor, DynamicColorIOS) come back as objects
  // and are not supported.
  return typeof processed === 'number' ? processed >>> 0 : undefined
}

type Shared = Omit<
  NativeToastOptions,
  'preset' | 'duration' | 'iconName' | 'id'
>

function resolveShared(
  options: ToastOptions | LoadingOptions,
  defaults: ToastDefaults
): Shared | null {
  const title = clean(options?.title)
  const message = clean(options?.message)
  if (!title && !message) return null

  const actionLabel =
    options.action && typeof options.action.onPress === 'function'
      ? clean(options.action.label) || undefined
      : undefined

  return {
    // A toast with only a message promotes it to the title so it still renders.
    title: title || message,
    message: title ? message || undefined : undefined,
    haptic: pick(HAPTICS, 'none', options.haptic, defaults.haptic),
    position: pick(POSITIONS, 'top', options.position, defaults.position),
    material: pick(MATERIALS, 'glass', options.material, defaults.material),
    actionLabel,
    tint: resolveTint(options.tint ?? defaults.tint),
  }
}

/**
 * Fills in defaults and sanitises options for native code.
 * Returns `null` when there is nothing to show (empty title and message).
 */
export function resolveToastOptions(
  id: string,
  options: ToastOptions,
  defaults: ToastDefaults = {}
): NativeToastOptions | null {
  const shared = resolveShared(options, defaults)
  if (!shared) return null

  const fallback = shared.actionLabel
    ? DEFAULT_DURATION_WITH_ACTION
    : shared.message
      ? DEFAULT_DURATION_WITH_MESSAGE
      : DEFAULT_DURATION
  const duration = isPositive(options.duration)
    ? clamp(options.duration, MIN_DURATION, MAX_DURATION)
    : fallback

  const icon = options.icon
  const iconName = clean(Platform.OS === 'ios' ? icon?.ios : icon?.android)

  return {
    id,
    ...shared,
    preset: pick(PRESETS, 'success', options.preset),
    duration,
    iconName: iconName || undefined,
  }
}

export function resolveLoadingOptions(
  id: string,
  options: LoadingOptions,
  defaults: ToastDefaults = {}
): NativeToastOptions | null {
  const shared = resolveShared(options, defaults)
  if (!shared) return null

  const duration = isPositive(options.timeout)
    ? Math.min(options.timeout, MAX_LOADING_TIMEOUT)
    : DEFAULT_LOADING_TIMEOUT

  return { id, ...shared, preset: 'loading', duration, iconName: undefined }
}

import { NitroModules } from 'react-native-nitro-modules'
import type { BetterToasts } from './specs/BetterToasts.nitro'
import { resolveLoadingOptions, resolveToastOptions } from './resolve'
import type { LoadingOptions, ToastOptions } from './types'

export type {
  LoadingOptions,
  ToastHaptic,
  ToastOptions,
  ToastPreset,
} from './types'
export {
  DEFAULT_DURATION,
  DEFAULT_DURATION_WITH_MESSAGE,
  DEFAULT_LOADING_TIMEOUT,
  MAX_DURATION,
  MAX_LOADING_TIMEOUT,
  MIN_DURATION,
} from './resolve'

let hybrid: BetterToasts | null | undefined

/**
 * Created lazily so that importing the package never throws
 * (for example in Jest or in a build without the native module).
 */
function getNative(): BetterToasts | null {
  if (hybrid !== undefined) return hybrid
  try {
    hybrid = NitroModules.createHybridObject<BetterToasts>('BetterToasts')
  } catch (error) {
    hybrid = null
    if (__DEV__) {
      console.warn(
        '[react-native-better-toasts] Native module is not available. ' +
          'Rebuild the app after installing the package.',
        error
      )
    }
  }
  return hybrid
}

/** Shows a toast. Replaces whatever toast or spinner is on screen. */
export function showToast(options: ToastOptions): void {
  const resolved = resolveToastOptions(options)
  if (!resolved) return
  getNative()?.show(resolved)
}

/**
 * Shows a spinner toast until `dismissAll()`, the next `showToast()`,
 * or `timeout` seconds, whichever comes first.
 */
export function showLoading(options: LoadingOptions): void {
  const resolved = resolveLoadingOptions(options)
  if (!resolved) return
  getNative()?.showLoading(resolved)
}

/** Hides the toast or spinner on screen, if any. */
export function dismissAll(): void {
  getNative()?.dismissAll()
}


import { NitroModules } from 'react-native-nitro-modules'
import { ToastManager } from './manager'
import { toastPromise as runToastPromise } from './promise'
import type { BetterToasts } from './specs/BetterToasts.nitro'
import type {
  LoadingOptions,
  ToastDefaults,
  ToastOptions,
  ToastPromiseMessages,
  ToastPromiseOptions,
  ToastUpdate,
} from './types'

export type {
  LoadingOptions,
  ToastAction,
  ToastDefaults,
  ToastDismissReason,
  ToastHaptic,
  ToastIcon,
  ToastMaterial,
  ToastOptions,
  ToastPosition,
  ToastPreset,
  ToastPromiseContent,
  ToastPromiseMessages,
  ToastPromiseOptions,
  ToastUpdate,
} from './types'
export {
  DEFAULT_DURATION,
  DEFAULT_DURATION_WITH_ACTION,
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

const manager = new ToastManager(getNative)

/**
 * Shows a toast and returns its id. Replaces the toast on screen, unless
 * `queue` is set. With the id of a toast that is on screen or queued, it
 * updates that toast instead.
 */
export function showToast(options: ToastOptions): string {
  return manager.show(options)
}

/**
 * Shows a spinner toast until it is updated or dismissed, the next toast
 * replaces it, or `timeout` seconds pass. Returns its id.
 */
export function showLoading(options: LoadingOptions): string {
  return manager.showLoading(options)
}

/**
 * Changes a toast that is on screen or queued, in place. Returns `false`
 * when no such toast is active any more.
 *
 * ```ts
 * const id = showLoading({ title: 'Saving…', timeout: 30 })
 * updateToast(id, { title: 'Saved', preset: 'success' })
 * ```
 */
export function updateToast(id: string, update: ToastUpdate): boolean {
  return manager.update(id, update)
}

/** Hides the toast with this id, or removes it from the queue. */
export function dismissToast(id: string): void {
  manager.dismiss(id)
}

/** Hides the toast on screen and empties the queue. */
export function dismissAll(): void {
  manager.dismissAll()
}

/** Whether a toast with this id is on screen or waiting in the queue. */
export function isToastActive(id: string): boolean {
  return manager.isActive(id)
}

/**
 * Sets app-wide defaults, applied under the options of every later toast.
 * Calls merge: `configure({ position: 'bottom' })` keeps an earlier `tint`.
 */
export function configure(defaults: ToastDefaults): void {
  manager.configure(defaults)
}

/**
 * Shows a spinner while `promise` is pending, then turns the same toast into
 * a success or an error toast. Returns the promise's result, or rethrows
 * its error.
 *
 * ```ts
 * await toastPromise(save(), {
 *   loading: 'Saving…',
 *   success: 'Saved',
 *   error: (e) => ({ title: 'Could not save', message: String(e) }),
 * })
 * ```
 */
export function toastPromise<T>(
  promise: Promise<T> | (() => Promise<T>),
  messages: ToastPromiseMessages<T>,
  options?: ToastPromiseOptions
): Promise<T> {
  return runToastPromise(manager, promise, messages, options)
}

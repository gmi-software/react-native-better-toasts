import type { ToastManager } from './manager'
import type {
  ToastOptions,
  ToastPromiseContent,
  ToastPromiseMessages,
  ToastPromiseOptions,
  ToastUpdate,
} from './types'

/**
 * Shows a spinner while `promise` is pending, then turns the same toast into
 * a success or error toast. Resolves or rejects like the promise.
 */
export async function toastPromise<T>(
  manager: ToastManager,
  promise: Promise<T> | (() => Promise<T>),
  messages: ToastPromiseMessages<T>,
  options: ToastPromiseOptions = {}
): Promise<T> {
  const loading =
    typeof messages.loading === 'string'
      ? { title: messages.loading }
      : messages.loading
  const id = manager.showLoading({
    ...loading,
    id: options.id,
    position: options.position ?? loading.position,
    queue: options.queue ?? loading.queue,
    timeout: options.timeout ?? 0,
  })

  // The spinner this call showed. The app may show another toast with the
  // same id while the promise is pending; that one must not be dismissed.
  const spinner = manager.showingOf(id)

  const settle = (patch: ToastUpdate) => {
    if (manager.update(id, patch)) return
    const current = manager.showingOf(id)
    if (current === undefined) {
      // The spinner is gone (replaced, or its timeout ran out): show the
      // result as a new toast.
      manager.show({
        ...(patch as ToastOptions),
        id,
        position: patch.position ?? options.position ?? loading.position,
      })
    } else if (current === spinner) {
      // The result has no text to show: just end the spinner.
      manager.dismiss(id)
    }
  }

  try {
    const value = await (typeof promise === 'function' ? promise() : promise)
    settle(content(messages.success, value, 'success'))
    return value
  } catch (error) {
    settle(content(messages.error, error, 'error'))
    throw error
  }
}

function content<V>(
  stage: ToastPromiseContent<V>,
  value: V,
  preset: 'success' | 'error'
): ToastUpdate {
  const resolved = typeof stage === 'function' ? stage(value) : stage
  const options: ToastUpdate =
    typeof resolved === 'string' ? { title: resolved } : { ...resolved }
  // A message from the loading stage must not linger under the result.
  return { message: undefined, preset, ...options, loading: false }
}

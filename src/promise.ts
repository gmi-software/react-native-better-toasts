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

  const settle = (patch: ToastUpdate) => {
    // The spinner may be gone already (replaced, or its timeout ran out):
    // show the result as a new toast then.
    if (manager.update(id, patch)) return
    if (manager.isActive(id)) {
      // The result has no text to show: just end the spinner.
      manager.dismiss(id)
    } else {
      manager.show({
        ...(patch as ToastOptions),
        id,
        position: patch.position ?? options.position ?? loading.position,
      })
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

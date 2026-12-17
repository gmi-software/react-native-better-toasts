import { resolveLoadingOptions, resolveToastOptions } from './resolve'
import type {
  BetterToasts,
  NativeToastEvent,
  NativeToastOptions,
} from './specs/BetterToasts.nitro'
import type {
  LoadingOptions,
  ToastDefaults,
  ToastDismissReason,
  ToastOptions,
  ToastUpdate,
} from './types'

type Content =
  | { kind: 'toast'; options: ToastOptions }
  | { kind: 'loading'; options: LoadingOptions }

type Entry = Content & {
  /** The id the app sees. */
  id: string
  /**
   * The id native code sees, unique per showing. Showing an id again after
   * its toast was replaced must not be confused with the `dismiss` event of
   * the replaced one, which may still be on its way.
   */
  key: string
  /**
   * The app-wide defaults when this showing started, so a later
   * `configure()` does not change a toast that is already active.
   */
  defaults: ToastDefaults
}

/**
 * Keeps track of what is on screen and what waits in the queue, and routes
 * native events to the callbacks of each toast.
 *
 * Native code shows one toast at a time and sends exactly one `dismiss`
 * event for every key it showed. The queue lives here, so it behaves the
 * same on both platforms.
 */
export class ToastManager {
  /** Every entry whose `onDismiss` has not run yet, by key. */
  private readonly entries = new Map<string, Entry>()
  /** Keys waiting for the toast on screen to go away. */
  private readonly queue: string[] = []
  private visibleKey: string | null = null
  private counter = 0
  private defaults: ToastDefaults = {}
  private listening = false

  constructor(private readonly getNative: () => BetterToasts | null) {}

  configure(defaults: ToastDefaults): void {
    this.defaults = { ...this.defaults, ...defaults }
  }

  show(options: ToastOptions): string {
    return this.add({ kind: 'toast', options })
  }

  showLoading(options: LoadingOptions): string {
    return this.add({ kind: 'loading', options })
  }

  update(id: string, patch: ToastUpdate): boolean {
    const entry = this.live(id)
    if (!entry) return false

    const next = applyUpdate(entry, patch)
    const resolved = this.resolve(next)
    if (!resolved) return false
    this.entries.set(entry.key, next)

    if (this.visibleKey === entry.key) {
      // Only play a haptic for an update that asks for one, or for the
      // result of a spinner, not for every progress update.
      const endsSpinner = entry.kind === 'loading' && next.kind === 'toast'
      if (patch.haptic === undefined && !endsSpinner) resolved.haptic = 'none'
      this.native()?.show(resolved)
    }
    return true
  }

  dismiss(id: string): void {
    const entry = this.live(id)
    if (!entry) return
    const queued = this.queue.indexOf(entry.key)
    if (queued !== -1) {
      this.queue.splice(queued, 1)
      this.finish(entry.key, 'programmatic')
    } else {
      this.native()?.dismiss(entry.key)
    }
  }

  dismissAll(): void {
    for (const key of this.queue.splice(0)) this.finish(key, 'programmatic')
    if (this.visibleKey !== null) this.native()?.dismissAll()
  }

  /**
   * Internal key of the showing with this id that is on screen or queued.
   * Tells one showing of an id from a later one that reuses it.
   */
  showingOf(id: string): string | undefined {
    return this.live(id)?.key
  }

  /** Whether a toast with this id is on screen or waiting in the queue. */
  isActive(id: string): boolean {
    return this.live(id) !== undefined
  }

  /** Handles an event from native code. */
  handleEvent = (event: NativeToastEvent): void => {
    const entry = this.entries.get(event.id)
    if (!entry) return
    switch (event.type) {
      case 'press':
        if (entry.kind === 'toast') safely(entry.options.onPress)
        break
      case 'action':
        safely(entry.options.action?.onPress)
        break
      case 'dismiss':
        if (this.visibleKey === entry.key) this.visibleKey = null
        this.finish(entry.key, event.reason ?? 'programmatic')
        this.presentNext()
        break
    }
  }

  private add(content: Content): string {
    const id = clean(content.options?.id) || this.generateId()

    const existing = this.live(id)
    if (existing) {
      // Same id again: update the toast on screen or in the queue. The
      // showing goes on, so it keeps its `onDismiss` unless a new one is set.
      const options = {
        ...content.options,
        onDismiss: content.options.onDismiss ?? existing.options.onDismiss,
      }
      const next = {
        ...content,
        options,
        id,
        key: existing.key,
        defaults: existing.defaults,
      } as Entry
      const resolved = this.resolve(next)
      if (!resolved) return id
      this.entries.set(existing.key, next)
      if (this.visibleKey === existing.key) this.native()?.show(resolved)
      return id
    }

    const entry: Entry = {
      ...content,
      id,
      key: `${id}#${++this.counter}`,
      defaults: { ...this.defaults },
    }
    const resolved = this.resolve(entry)
    if (!resolved) return id
    this.entries.set(entry.key, entry)

    const waits = entry.options.queue ?? this.defaults.queue ?? false
    if (waits && (this.visibleKey !== null || this.queue.length > 0)) {
      this.queue.push(entry.key)
    } else {
      this.present(entry.key, resolved)
    }
    return id
  }

  /** A generated id that no active toast uses, even one with an explicit id. */
  private generateId(): string {
    let id: string
    do {
      id = `toast-${++this.counter}`
    } while (this.live(id))
    return id
  }

  private present(key: string, resolved: NativeToastOptions): void {
    const native = this.native()
    if (!native) {
      // Without native code nothing is ever shown. Settle the toast so that
      // callers waiting for `onDismiss`, and the queue, do not hang.
      Promise.resolve().then(() => {
        this.finish(key, 'unavailable')
        this.presentNext()
      })
      return
    }
    // The toast on screen, if any, is replaced. Native reports it as
    // `replaced` and `handleEvent` settles it.
    this.visibleKey = key
    native.show(resolved)
  }

  private presentNext(): void {
    while (this.visibleKey === null && this.queue.length > 0) {
      const key = this.queue.shift()!
      const entry = this.entries.get(key)
      const resolved = entry && this.resolve(entry)
      if (resolved) {
        this.present(key, resolved)
        return
      }
      this.entries.delete(key)
    }
  }

  /** The entry with this id that is on screen or queued. */
  private live(id: string): Entry | undefined {
    if (this.visibleKey !== null) {
      const visible = this.entries.get(this.visibleKey)
      if (visible?.id === id) return visible
    }
    for (const key of this.queue) {
      const queued = this.entries.get(key)
      if (queued?.id === id) return queued
    }
    return undefined
  }

  private finish(key: string, reason: ToastDismissReason): void {
    const entry = this.entries.get(key)
    if (!entry) return
    this.entries.delete(key)
    safely(entry.options.onDismiss, reason)
  }

  private resolve(entry: Entry): NativeToastOptions | null {
    return entry.kind === 'loading'
      ? resolveLoadingOptions(entry.key, entry.options, entry.defaults)
      : resolveToastOptions(entry.key, entry.options, entry.defaults)
  }

  private native(): BetterToasts | null {
    const native = this.getNative()
    if (native && !this.listening) {
      this.listening = true
      native.setEventListener(this.handleEvent)
    }
    return native
  }
}

/**
 * Merges an update into an entry. A spinner stays a spinner until the update
 * sets a `preset` or `loading: false`; a toast becomes a spinner with
 * `loading: true`.
 */
function applyUpdate(entry: Entry, patch: ToastUpdate): Entry {
  const { loading, timeout, ...changes } = patch
  const spinner =
    entry.kind === 'loading'
      ? patch.preset === undefined && loading !== false
      : loading === true

  if (spinner) {
    // A toast that becomes a spinner drops its duration, so the result after
    // the spinner gets a fresh one.
    const previous: Partial<LoadingOptions> =
      entry.kind === 'toast' ? withoutDuration(entry.options) : entry.options
    return {
      id: entry.id,
      key: entry.key,
      defaults: entry.defaults,
      kind: 'loading',
      options: {
        ...previous,
        ...changes,
        title: changes.title ?? previous.title ?? '',
        timeout: timeout ?? previous.timeout ?? 0,
      },
    }
  }

  // A spinner that ends gets the default toast duration unless one is given.
  const base: ToastOptions =
    entry.kind === 'loading' ? withoutTimeout(entry.options) : entry.options
  return {
    id: entry.id,
    key: entry.key,
    defaults: entry.defaults,
    kind: 'toast',
    options: { ...base, ...changes },
  }
}

function withoutDuration(
  options: ToastOptions
): Omit<ToastOptions, 'duration'> {
  const { duration: _duration, ...rest } = options
  return rest
}

function withoutTimeout(options: LoadingOptions): ToastOptions {
  const { timeout: _timeout, ...rest } = options
  return rest
}

const clean = (value: unknown): string =>
  typeof value === 'string' ? value.trim() : ''

/**
 * Calls a user callback. An error in it is rethrown asynchronously, so it
 * reaches the app's error handler without breaking the toast state.
 */
function safely<A extends unknown[]>(
  callback: ((...args: A) => void) | undefined,
  ...args: A
): void {
  if (typeof callback !== 'function') return
  try {
    callback(...args)
  } catch (error) {
    setTimeout(() => {
      throw error
    }, 0)
  }
}

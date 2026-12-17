import { ToastManager } from '../manager'
import { toastPromise } from '../promise'
import type {
  BetterToasts,
  NativeToastOptions,
} from '../specs/BetterToasts.nitro'

let shown: NativeToastOptions[]
let manager: ToastManager

beforeEach(() => {
  shown = []
  const native = {
    show: (options: NativeToastOptions) => shown.push(options),
    dismiss: () => {},
    dismissAll: () => {},
    setEventListener: () => {},
  }
  manager = new ToastManager(() => native as unknown as BetterToasts)
})

const last = () => shown[shown.length - 1]!

describe('toastPromise', () => {
  it('shows a spinner, then the success toast in its place', async () => {
    let resolve!: (value: number) => void
    const promise = new Promise<number>((r) => (resolve = r))
    const result = toastPromise(manager, promise, {
      loading: 'Zapisywanie…',
      success: (n) => `Zapisano ${n} pomiary`,
      error: 'Nie udało się',
    })
    expect(last()).toMatchObject({
      preset: 'loading',
      title: 'Zapisywanie…',
      duration: 30,
    })
    const key = last().id
    resolve(3)
    await expect(result).resolves.toBe(3)
    expect(last()).toMatchObject({
      id: key,
      preset: 'success',
      title: 'Zapisano 3 pomiary',
    })
  })

  it('shows the error toast and rethrows', async () => {
    const error = new Error('offline')
    await expect(
      toastPromise(manager, Promise.reject(error), {
        loading: { title: 'Zapisywanie…', message: 'Chwila' },
        success: 'Zapisano',
        error: (e) => ({
          title: 'Nie udało się',
          message: (e as Error).message,
        }),
      })
    ).rejects.toBe(error)
    expect(last()).toMatchObject({
      preset: 'error',
      title: 'Nie udało się',
      message: 'offline',
    })
  })

  it('drops the loading message from the result unless given', async () => {
    await toastPromise(manager, Promise.resolve(), {
      loading: { title: 'Zapisywanie…', message: 'Chwila' },
      success: 'Zapisano',
      error: 'Błąd',
    })
    expect(last().message).toBeUndefined()
  })

  it('accepts a function that returns the promise', async () => {
    const fn = jest.fn(async () => 'ok')
    await expect(
      toastPromise(manager, fn, { loading: 'a', success: 'b', error: 'c' })
    ).resolves.toBe('ok')
    expect(fn).toHaveBeenCalledTimes(1)
  })

  it('catches a function that throws synchronously', async () => {
    const error = new Error('sync')
    await expect(
      toastPromise(
        manager,
        () => {
          throw error
        },
        { loading: 'a', success: 'b', error: 'c' }
      )
    ).rejects.toBe(error)
    expect(last()).toMatchObject({ preset: 'error', title: 'c' })
  })

  it('shows the result as a new toast when the spinner is gone', async () => {
    let resolve!: () => void
    const promise = new Promise<void>((r) => (resolve = r))
    const result = toastPromise(
      manager,
      promise,
      { loading: 'a', success: 'Zapisano', error: 'c' },
      { id: 'save', position: 'bottom' }
    )
    manager.handleEvent({ id: last().id, type: 'dismiss', reason: 'timeout' })
    resolve()
    await result
    expect(last()).toMatchObject({
      title: 'Zapisano',
      preset: 'success',
      position: 'bottom',
    })
    expect(manager.isActive('save')).toBe(true)
  })

  describe.each([
    ['success', '', true],
    ['success', '   ', true],
    ['error', '', false],
    ['error', '  \n ', false],
  ] as const)('a %s result of %p', (_stage, text, resolves) => {
    it('ends the spinner instead of showing an empty toast', async () => {
      let dismissed: string | undefined
      const native = {
        show: (options: NativeToastOptions) => shown.push(options),
        dismiss: (id: string) => {
          dismissed = id
        },
        dismissAll: () => {},
        setEventListener: () => {},
      }
      const local = new ToastManager(() => native as unknown as BetterToasts)
      const result = toastPromise(
        local,
        resolves ? Promise.resolve() : Promise.reject(new Error('x')),
        resolves
          ? { loading: 'a', success: () => text, error: 'c' }
          : { loading: 'a', success: 'b', error: () => ({ title: text }) }
      )
      await (resolves ? result : expect(result).rejects.toThrow('x'))
      expect(dismissed).toBe(last().id)
      expect(shown).toHaveLength(1)
      expect(last().preset).toBe('loading')
    })
  })

  it('leaves a later toast that reuses the id alone on an empty result', async () => {
    let resolve!: () => void
    const promise = new Promise<void>((r) => (resolve = r))
    const dismiss = jest.fn()
    const native = {
      show: (options: NativeToastOptions) => shown.push(options),
      dismiss,
      dismissAll: () => {},
      setEventListener: () => {},
    }
    const local = new ToastManager(() => native as unknown as BetterToasts)
    const result = toastPromise(
      local,
      promise,
      { loading: 'a', success: () => '', error: 'c' },
      { id: 'save' }
    )
    local.handleEvent({ id: last().id, type: 'dismiss', reason: 'timeout' })
    local.show({ id: 'save', title: 'Nowszy toast' })
    resolve()
    await result
    expect(dismiss).not.toHaveBeenCalled()
    expect(last().title).toBe('Nowszy toast')
    expect(local.isActive('save')).toBe(true)
  })

  it('passes the timeout and position to the spinner', () => {
    void toastPromise(
      manager,
      new Promise(() => {}),
      { loading: 'a', success: 'b', error: 'c' },
      { timeout: 90, position: 'bottom' }
    )
    expect(last()).toMatchObject({ duration: 90, position: 'bottom' })
  })
})

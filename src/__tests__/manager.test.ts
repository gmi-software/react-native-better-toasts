import { ToastManager } from '../manager'
import type {
  BetterToasts,
  NativeToastDismissReason,
  NativeToastEvent,
  NativeToastOptions,
} from '../specs/BetterToasts.nitro'

/** Stands in for native code: one toast at a time, like iOS and Android. */
class FakeNative {
  shown: NativeToastOptions[] = []
  visible: string | null = null
  listener: ((event: NativeToastEvent) => void) | null = null
  show = jest.fn((options: NativeToastOptions) => {
    this.shown.push(options)
    if (this.visible && this.visible !== options.id) {
      this.emit({ id: this.visible, type: 'dismiss', reason: 'replaced' })
    }
    this.visible = options.id
  })
  dismiss = jest.fn((id: string) => {
    if (this.visible === id) this.close('programmatic')
  })
  dismissAll = jest.fn(() => {
    if (this.visible) this.close('programmatic')
  })
  setEventListener = jest.fn((listener: (event: NativeToastEvent) => void) => {
    this.listener = listener
  })
  close(reason: NativeToastDismissReason) {
    const id = this.visible!
    this.visible = null
    this.emit({ id, type: 'dismiss', reason })
  }
  emit(event: NativeToastEvent) {
    this.listener?.(event)
  }
  get last() {
    return this.shown[this.shown.length - 1]!
  }
}

let native: FakeNative
let manager: ToastManager

beforeEach(() => {
  native = new FakeNative()
  manager = new ToastManager(() => native as unknown as BetterToasts)
})

describe('ToastManager', () => {
  it('returns generated ids and registers the listener once', () => {
    const a = manager.show({ title: 'a' })
    const b = manager.show({ title: 'b' })
    expect(a).not.toBe(b)
    expect(native.setEventListener).toHaveBeenCalledTimes(1)
  })

  it('uses the id given by the app', () => {
    expect(manager.show({ id: 'saved', title: 'a' })).toBe('saved')
    expect(manager.isActive('saved')).toBe(true)
  })

  it('replaces the toast on screen and reports it as replaced', () => {
    const onDismiss = jest.fn()
    manager.show({ title: 'a', onDismiss })
    manager.show({ title: 'b' })
    expect(onDismiss).toHaveBeenCalledWith('replaced')
    expect(native.last.title).toBe('b')
  })

  it('calls onDismiss once with the native reason', () => {
    const onDismiss = jest.fn()
    const id = manager.show({ title: 'a', onDismiss })
    native.close('timeout')
    native.emit({ id: native.shown[0]!.id, type: 'dismiss', reason: 'timeout' })
    expect(onDismiss).toHaveBeenCalledTimes(1)
    expect(onDismiss).toHaveBeenCalledWith('timeout')
    expect(manager.isActive(id)).toBe(false)
  })

  it('routes press and action events', () => {
    const onPress = jest.fn()
    const onAction = jest.fn()
    manager.show({
      title: 'a',
      onPress,
      action: { label: 'Cofnij', onPress: onAction },
    })
    const key = native.last.id
    native.emit({ id: key, type: 'press' })
    native.emit({ id: key, type: 'action' })
    expect(onPress).toHaveBeenCalledTimes(1)
    expect(onAction).toHaveBeenCalledTimes(1)
  })

  it('keeps working when a callback throws', () => {
    jest.useFakeTimers()
    const onDismiss = jest.fn(() => {
      throw new Error('boom')
    })
    manager.show({ title: 'a', onDismiss })
    expect(() => native.close('tap')).not.toThrow()
    expect(() => jest.runAllTimers()).toThrow('boom')
    manager.show({ title: 'b' })
    expect(native.last.title).toBe('b')
    jest.useRealTimers()
  })

  describe('updates', () => {
    it('updates the toast on screen in place, keeping the native id', () => {
      const id = manager.show({ title: 'a', haptic: 'success' })
      const key = native.last.id
      expect(manager.update(id, { title: 'b' })).toBe(true)
      expect(native.last).toMatchObject({ id: key, title: 'b', haptic: 'none' })
    })

    it('plays a haptic on update only when asked', () => {
      const id = manager.show({ title: 'a' })
      manager.update(id, { title: 'b', haptic: 'warning' })
      expect(native.last.haptic).toBe('warning')
    })

    it('turns a spinner into a result with a fresh duration', () => {
      const id = manager.showLoading({
        title: 'Zapisywanie',
        timeout: 60,
        haptic: 'success',
      })
      expect(native.last).toMatchObject({ preset: 'loading', duration: 60 })
      manager.update(id, { title: 'Zapisano', preset: 'success' })
      expect(native.last).toMatchObject({
        preset: 'success',
        title: 'Zapisano',
        duration: 3,
        haptic: 'success',
      })
    })

    it('keeps the spinner for progress updates', () => {
      const id = manager.showLoading({ title: 'Wysyłanie', timeout: 60 })
      manager.update(id, { message: '50%' })
      expect(native.last).toMatchObject({
        preset: 'loading',
        message: '50%',
        duration: 60,
      })
      manager.update(id, { loading: false, title: 'Gotowe' })
      expect(native.last).toMatchObject({ preset: 'success', title: 'Gotowe' })
    })

    it('turns a toast into a spinner', () => {
      const id = manager.show({ title: 'a' })
      manager.update(id, { loading: true, title: 'Ponawianie', timeout: 10 })
      expect(native.last).toMatchObject({ preset: 'loading', duration: 10 })
    })

    it('showing the same id again updates instead of replacing', () => {
      const onDismiss = jest.fn()
      manager.show({ id: 'sync', title: 'a', onDismiss })
      const key = native.last.id
      manager.show({ id: 'sync', title: 'b' })
      expect(native.last).toMatchObject({ id: key, title: 'b' })
      expect(onDismiss).not.toHaveBeenCalled()
    })

    it('returns false for a toast that is gone', () => {
      const id = manager.show({ title: 'a' })
      native.close('timeout')
      expect(manager.update(id, { title: 'b' })).toBe(false)
      expect(native.show).toHaveBeenCalledTimes(1)
    })

    it('ignores an update that would empty the toast', () => {
      const id = manager.show({ title: 'a' })
      expect(manager.update(id, { title: ' ' })).toBe(false)
      expect(native.show).toHaveBeenCalledTimes(1)
    })

    it('does not confuse a re-shown id with the replaced one', () => {
      const first = jest.fn()
      const second = jest.fn()
      // Native reports the replacement later, after the app shows `a` again.
      native.show.mockImplementation((options) => {
        native.shown.push(options)
        native.visible = options.id
      })
      manager.show({ id: 'a', title: '1', onDismiss: first })
      const firstKey = native.last.id
      manager.show({ id: 'b', title: '2' })
      manager.show({ id: 'a', title: '3', onDismiss: second })
      expect(native.last.id).not.toBe(firstKey)
      native.emit({ id: firstKey, type: 'dismiss', reason: 'replaced' })
      expect(first).toHaveBeenCalledWith('replaced')
      expect(second).not.toHaveBeenCalled()
      expect(manager.isActive('a')).toBe(true)
    })
  })

  describe('review fixes', () => {
    it('never generates an id that an explicit one already uses', () => {
      manager.show({ id: 'toast-2', title: 'explicit', queue: true })
      const generated = manager.show({ title: 'generated', queue: true })
      expect(generated).not.toBe('toast-2')
      expect(native.shown).toHaveLength(1)
      native.close('timeout')
      expect(native.last.title).toBe('generated')
    })

    it('keeps onDismiss when the same id is shown again without one', () => {
      const onDismiss = jest.fn()
      manager.showLoading({ id: 'sync', title: 'a', timeout: 30, onDismiss })
      manager.show({ id: 'sync', title: 'Zapisano' })
      native.close('timeout')
      expect(onDismiss).toHaveBeenCalledTimes(1)
      expect(onDismiss).toHaveBeenCalledWith('timeout')
    })

    it('keeps the defaults a toast started with when it is updated', () => {
      manager.configure({ tint: '#ff0000' })
      const id = manager.show({ title: 'a' })
      manager.configure({ tint: '#0000ff' })
      manager.update(id, { title: 'b' })
      expect(native.last.tint).toBe(0xffff0000)
      manager.show({ title: 'c' })
      expect(native.last.tint).toBe(0xff0000ff)
    })

    it('keeps the defaults a showing started with when its id is shown again', () => {
      manager.configure({ tint: '#ff0000' })
      manager.show({ id: 'sync', title: 'a' })
      manager.configure({ tint: '#0000ff' })
      manager.show({ id: 'sync', title: 'b' })
      expect(native.last).toMatchObject({ title: 'b', tint: 0xffff0000 })
    })

    it('drops the old duration when a toast becomes a spinner and back', () => {
      const id = manager.show({ title: 'a', duration: 30 })
      manager.update(id, { loading: true, timeout: 60 })
      manager.update(id, { loading: false, title: 'Gotowe' })
      expect(native.last.duration).toBe(3)
    })
  })

  describe('queue', () => {
    it('waits for the toast on screen when queue is set', () => {
      manager.show({ title: '1' })
      manager.show({ title: '2', queue: true })
      manager.show({ title: '3', queue: true })
      expect(native.shown.map((o) => o.title)).toEqual(['1'])
      native.close('timeout')
      expect(native.last.title).toBe('2')
      native.close('tap')
      expect(native.last.title).toBe('3')
    })

    it('shows a queued toast at once when nothing is on screen', () => {
      manager.show({ title: '1', queue: true })
      expect(native.last.title).toBe('1')
    })

    it('a toast without queue still replaces, and the queue continues after it', () => {
      manager.show({ title: '1' })
      manager.show({ title: '2', queue: true })
      manager.show({ title: 'now' })
      expect(native.last.title).toBe('now')
      native.close('timeout')
      expect(native.last.title).toBe('2')
    })

    it('uses configure({ queue: true }) as the default', () => {
      manager.configure({ queue: true })
      manager.show({ title: '1' })
      manager.show({ title: '2' })
      expect(native.shown).toHaveLength(1)
    })

    it('updates a queued toast without showing it', () => {
      manager.show({ title: '1' })
      const id = manager.show({ title: '2', queue: true })
      expect(manager.update(id, { title: '2b' })).toBe(true)
      expect(native.shown).toHaveLength(1)
      native.close('timeout')
      expect(native.last.title).toBe('2b')
    })

    it('dismissToast removes a queued toast', () => {
      const onDismiss = jest.fn()
      manager.show({ title: '1' })
      const id = manager.show({ title: '2', queue: true, onDismiss })
      manager.dismiss(id)
      expect(onDismiss).toHaveBeenCalledWith('programmatic')
      native.close('timeout')
      expect(native.shown).toHaveLength(1)
    })

    it('dismissAll empties the queue and hides the toast', () => {
      const queued = jest.fn()
      manager.show({ title: '1' })
      manager.show({ title: '2', queue: true, onDismiss: queued })
      manager.dismissAll()
      expect(queued).toHaveBeenCalledWith('programmatic')
      expect(native.dismissAll).toHaveBeenCalledTimes(1)
      expect(native.visible).toBeNull()
      expect(native.shown).toHaveLength(1)
    })
  })

  it('dismissToast hides the toast on screen by its native id', () => {
    const id = manager.show({ title: 'a' })
    manager.dismiss(id)
    expect(native.dismiss).toHaveBeenCalledWith(native.shown[0]!.id)
    manager.dismiss('unknown')
    expect(native.dismiss).toHaveBeenCalledTimes(1)
  })

  it('dismissAll does not call native when nothing is shown', () => {
    manager.dismissAll()
    expect(native.dismissAll).not.toHaveBeenCalled()
  })

  it('settles toasts as unavailable without native code', async () => {
    const offline = new ToastManager(() => null)
    const first = jest.fn()
    const second = jest.fn()
    offline.show({ title: '1', onDismiss: first })
    offline.show({ title: '2', queue: true, onDismiss: second })
    await Promise.resolve()
    await Promise.resolve()
    expect(first).toHaveBeenCalledWith('unavailable')
    await new Promise<void>((resolve) => setTimeout(() => resolve(), 0))
    expect(second).toHaveBeenCalledWith('unavailable')
  })
})

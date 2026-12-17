import type { NativeToastEvent } from '../specs/BetterToasts.nitro'

let mockListener: ((event: NativeToastEvent) => void) | undefined
const mockShow = jest.fn()
const mockDismiss = jest.fn()
const mockDismissAll = jest.fn()
const mockCreateHybridObject = jest.fn(() => ({
  show: mockShow,
  dismiss: mockDismiss,
  dismissAll: mockDismissAll,
  setEventListener: (listener: (event: NativeToastEvent) => void) => {
    mockListener = listener
  },
}))

jest.mock('react-native-nitro-modules', () => ({
  NitroModules: { createHybridObject: mockCreateHybridObject },
}))

type Api = typeof import('../index')

function load(): Api {
  let api: Api | undefined
  jest.isolateModules(() => {
    api = require('../index') as Api
  })
  return api!
}

const lastShown = () => mockShow.mock.calls[mockShow.mock.calls.length - 1]![0]

beforeEach(() => {
  jest.clearAllMocks()
  mockListener = undefined
})

describe('public API', () => {
  it('does not touch native code on import', () => {
    load()
    expect(mockCreateHybridObject).not.toHaveBeenCalled()
  })

  it('creates the hybrid object once and reuses it', () => {
    const api = load()
    api.showToast({ title: 'a' })
    api.showToast({ title: 'b' })
    api.dismissAll()
    expect(mockCreateHybridObject).toHaveBeenCalledTimes(1)
    expect(mockCreateHybridObject).toHaveBeenCalledWith('BetterToasts')
  })

  it('keeps the 0.1 contract: showToast, showLoading, dismissAll', () => {
    const api = load()
    api.showToast({ title: 'Błąd', preset: 'error', haptic: 'error' })
    expect(lastShown()).toMatchObject({
      title: 'Błąd',
      preset: 'error',
      haptic: 'error',
      duration: 3,
      position: 'top',
    })
    api.showLoading({ title: 'Zapisywanie', timeout: 15 })
    expect(lastShown()).toMatchObject({
      title: 'Zapisywanie',
      preset: 'loading',
      duration: 15,
    })
    api.dismissAll()
    expect(mockDismissAll).toHaveBeenCalledTimes(1)
  })

  it('returns ids that updateToast and dismissToast accept', () => {
    const api = load()
    const id = api.showLoading({ title: 'Zapisywanie', timeout: 15 })
    expect(typeof id).toBe('string')
    expect(api.isToastActive(id)).toBe(true)
    expect(api.updateToast(id, { title: 'Zapisano', preset: 'success' })).toBe(
      true
    )
    expect(lastShown()).toMatchObject({ title: 'Zapisano', preset: 'success' })
    api.dismissToast(id)
    expect(mockDismiss).toHaveBeenCalledWith(lastShown().id)
  })

  it('delivers native events to the callbacks', () => {
    const api = load()
    const onDismiss = jest.fn()
    const onUndo = jest.fn()
    api.showToast({
      title: 'Usunięto',
      action: { label: 'Cofnij', onPress: onUndo },
      onDismiss,
    })
    const key = lastShown().id
    mockListener!({ id: key, type: 'action' })
    mockListener!({ id: key, type: 'dismiss', reason: 'action' })
    expect(onUndo).toHaveBeenCalledTimes(1)
    expect(onDismiss).toHaveBeenCalledWith('action')
  })

  it('configure sets defaults for later toasts', () => {
    const api = load()
    api.configure({ position: 'bottom', material: 'solid' })
    api.configure({ tint: '#34c759' })
    api.showToast({ title: 'a' })
    expect(lastShown()).toMatchObject({
      position: 'bottom',
      material: 'solid',
      tint: 0xff34c759,
    })
  })

  it('is a no-op with a warning when the native module is missing', async () => {
    const warn = jest.spyOn(console, 'warn').mockImplementation(() => {})
    mockCreateHybridObject.mockImplementationOnce(() => {
      throw new Error('BetterToasts is not registered')
    })
    const api = load()
    const onDismiss = jest.fn()
    expect(() => api.showToast({ title: 'x', onDismiss })).not.toThrow()
    expect(() => api.showLoading({ title: 'x', timeout: 1 })).not.toThrow()
    expect(() => api.dismissAll()).not.toThrow()
    expect(mockShow).not.toHaveBeenCalled()
    expect(warn).toHaveBeenCalledTimes(1)
    await Promise.resolve()
    expect(onDismiss).toHaveBeenCalledWith('unavailable')
    warn.mockRestore()
  })
})

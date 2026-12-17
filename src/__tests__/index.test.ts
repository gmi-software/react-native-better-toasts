const mockShow = jest.fn()
const mockShowLoading = jest.fn()
const mockDismissAll = jest.fn()
const mockCreateHybridObject = jest.fn(() => ({
  show: mockShow,
  showLoading: mockShowLoading,
  dismissAll: mockDismissAll,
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

beforeEach(() => {
  jest.clearAllMocks()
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

  it('showToast sends resolved options to native', () => {
    load().showToast({ title: 'Błąd', preset: 'error', haptic: 'error' })
    expect(mockShow).toHaveBeenCalledWith({
      title: 'Błąd',
      message: undefined,
      preset: 'error',
      haptic: 'error',
      duration: 3,
    })
  })

  it('showToast ignores empty toasts', () => {
    load().showToast({ title: '  ' })
    expect(mockShow).not.toHaveBeenCalled()
  })

  it('showLoading sends resolved options to native', () => {
    load().showLoading({ title: 'Zapisywanie', timeout: 15 })
    expect(mockShowLoading).toHaveBeenCalledWith({
      title: 'Zapisywanie',
      message: undefined,
      timeout: 15,
    })
  })

  it('dismissAll forwards to native', () => {
    load().dismissAll()
    expect(mockDismissAll).toHaveBeenCalledTimes(1)
  })

  it('is a no-op with a warning when the native module is missing', () => {
    const warn = jest.spyOn(console, 'warn').mockImplementation(() => {})
    mockCreateHybridObject.mockImplementationOnce(() => {
      throw new Error('BetterToasts is not registered')
    })
    const api = load()
    expect(() => api.showToast({ title: 'x' })).not.toThrow()
    expect(() => api.showLoading({ title: 'x', timeout: 1 })).not.toThrow()
    expect(() => api.dismissAll()).not.toThrow()
    expect(mockShow).not.toHaveBeenCalled()
    expect(warn).toHaveBeenCalledTimes(1)
    warn.mockRestore()
  })
})

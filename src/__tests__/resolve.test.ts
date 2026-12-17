import {
  DEFAULT_LOADING_TIMEOUT,
  MAX_DURATION,
  MAX_LOADING_TIMEOUT,
  MIN_DURATION,
  resolveLoadingOptions,
  resolveToastOptions,
} from '../resolve'
import type { ToastOptions } from '../types'

describe('resolveToastOptions', () => {
  it('fills in the contract defaults', () => {
    expect(resolveToastOptions({ title: 'Zapisano' })).toEqual({
      title: 'Zapisano',
      message: undefined,
      preset: 'success',
      haptic: 'none',
      duration: 3,
    })
  })

  it('uses 4 seconds by default when a message is set', () => {
    expect(
      resolveToastOptions({ title: 'Błąd', message: 'Spróbuj ponownie' })
        ?.duration
    ).toBe(4)
  })

  it('keeps explicit values', () => {
    expect(
      resolveToastOptions({
        title: 'Błąd',
        message: 'Brak połączenia',
        preset: 'error',
        haptic: 'error',
        duration: 6,
      })
    ).toEqual({
      title: 'Błąd',
      message: 'Brak połączenia',
      preset: 'error',
      haptic: 'error',
      duration: 6,
    })
  })

  it.each(['none', 'success', 'error'] as const)('accepts preset %s', (preset) => {
    expect(resolveToastOptions({ title: 'x', preset })?.preset).toBe(preset)
  })

  it.each(['none', 'success', 'error', 'warning'] as const)(
    'accepts haptic %s',
    (haptic) => {
      expect(resolveToastOptions({ title: 'x', haptic })?.haptic).toBe(haptic)
    }
  )

  it('falls back on unknown preset and haptic values', () => {
    const options = {
      title: 'x',
      preset: 'done',
      haptic: 'heavy',
    } as unknown as ToastOptions
    expect(resolveToastOptions(options)).toMatchObject({
      preset: 'success',
      haptic: 'none',
    })
  })

  it('clamps the duration', () => {
    expect(resolveToastOptions({ title: 'x', duration: 0.1 })?.duration).toBe(
      MIN_DURATION
    )
    expect(resolveToastOptions({ title: 'x', duration: 999 })?.duration).toBe(
      MAX_DURATION
    )
  })

  it.each([0, -1, Number.NaN, Number.POSITIVE_INFINITY])(
    'uses the default for invalid duration %p',
    (duration) => {
      expect(resolveToastOptions({ title: 'x', duration })?.duration).toBe(3)
    }
  )

  it('trims text and drops an empty message', () => {
    expect(
      resolveToastOptions({ title: '  Zapisano  ', message: '   ' })
    ).toMatchObject({ title: 'Zapisano', message: undefined, duration: 3 })
  })

  it('promotes the message when the title is empty', () => {
    expect(resolveToastOptions({ title: '', message: 'Tylko opis' })).toMatchObject(
      { title: 'Tylko opis', message: undefined }
    )
  })

  it('returns null when there is nothing to show', () => {
    expect(resolveToastOptions({ title: '' })).toBeNull()
    expect(resolveToastOptions({ title: '   ', message: '' })).toBeNull()
    expect(
      resolveToastOptions({ title: undefined } as unknown as ToastOptions)
    ).toBeNull()
  })

  it('passes long Polish texts through unchanged (native wraps them)', () => {
    const title =
      'Nie udało się zapisać zmian w Twoim planie żywieniowym na przyszły tydzień'
    expect(resolveToastOptions({ title })?.title).toBe(title)
  })
})

describe('resolveLoadingOptions', () => {
  it('keeps a valid timeout', () => {
    expect(resolveLoadingOptions({ title: 'Wysyłanie…', timeout: 20 })).toEqual(
      { title: 'Wysyłanie…', message: undefined, timeout: 20 }
    )
  })

  it('caps the timeout so a spinner can never hang', () => {
    expect(
      resolveLoadingOptions({ title: 'x', timeout: 100000 })?.timeout
    ).toBe(MAX_LOADING_TIMEOUT)
  })

  it.each([0, -5, Number.NaN, Number.POSITIVE_INFINITY, undefined])(
    'uses the default for invalid timeout %p',
    (timeout) => {
      expect(
        resolveLoadingOptions({ title: 'x', timeout: timeout as number })
          ?.timeout
      ).toBe(DEFAULT_LOADING_TIMEOUT)
    }
  )

  it('returns null when there is nothing to show', () => {
    expect(resolveLoadingOptions({ title: ' ', timeout: 5 })).toBeNull()
  })
})

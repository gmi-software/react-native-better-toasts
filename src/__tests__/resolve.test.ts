import {
  DEFAULT_DURATION_WITH_ACTION,
  DEFAULT_LOADING_TIMEOUT,
  MAX_DURATION,
  MAX_LOADING_TIMEOUT,
  MIN_DURATION,
  resolveLoadingOptions,
  resolveTint,
  resolveToastOptions,
} from '../resolve'
import type { ToastOptions } from '../types'

const toast = (options: ToastOptions, defaults = {}) =>
  resolveToastOptions('id', options, defaults)

describe('resolveToastOptions', () => {
  it('fills in the defaults', () => {
    expect(toast({ title: 'Zapisano' })).toEqual({
      id: 'id',
      title: 'Zapisano',
      message: undefined,
      preset: 'success',
      haptic: 'none',
      duration: 3,
      position: 'top',
      material: 'glass',
      actionLabel: undefined,
      iconName: undefined,
      tint: undefined,
    })
  })

  it('uses 4 seconds by default when a message is set', () => {
    expect(
      toast({ title: 'Błąd', message: 'Spróbuj ponownie' })?.duration
    ).toBe(4)
  })

  it('uses 6 seconds by default when an action is set', () => {
    const resolved = toast({
      title: 'Usunięto',
      message: 'Posiłek',
      action: { label: 'Cofnij', onPress: () => {} },
    })
    expect(resolved?.duration).toBe(DEFAULT_DURATION_WITH_ACTION)
    expect(resolved?.actionLabel).toBe('Cofnij')
  })

  it('keeps explicit values', () => {
    expect(
      toast({
        title: 'Błąd',
        message: 'Brak połączenia',
        preset: 'error',
        haptic: 'error',
        duration: 6,
        position: 'bottom',
        material: 'solid',
      })
    ).toMatchObject({
      title: 'Błąd',
      message: 'Brak połączenia',
      preset: 'error',
      haptic: 'error',
      duration: 6,
      position: 'bottom',
      material: 'solid',
    })
  })

  it.each(['none', 'success', 'error'] as const)(
    'accepts preset %s',
    (preset) => {
      expect(toast({ title: 'x', preset })?.preset).toBe(preset)
    }
  )

  it.each(['none', 'success', 'error', 'warning'] as const)(
    'accepts haptic %s',
    (haptic) => {
      expect(toast({ title: 'x', haptic })?.haptic).toBe(haptic)
    }
  )

  it('falls back on unknown enum values', () => {
    const options = {
      title: 'x',
      preset: 'loading',
      haptic: 'buzz',
      position: 'left',
      material: 'paper',
    } as unknown as ToastOptions
    expect(toast(options)).toMatchObject({
      preset: 'success',
      haptic: 'none',
      position: 'top',
      material: 'glass',
    })
  })

  it('applies defaults under the options', () => {
    const defaults = {
      haptic: 'success',
      position: 'bottom',
      material: 'solid',
      tint: '#ff0000',
    } as const
    expect(toast({ title: 'x' }, defaults)).toMatchObject({
      haptic: 'success',
      position: 'bottom',
      material: 'solid',
      tint: 0xffff0000,
    })
    expect(
      toast({ title: 'x', position: 'top', haptic: 'none' }, defaults)
    ).toMatchObject({
      position: 'top',
      haptic: 'none',
    })
  })

  it('trims text and ignores empty toasts', () => {
    expect(toast({ title: '  Zapisano \n', message: '  ' })).toMatchObject({
      title: 'Zapisano',
      message: undefined,
    })
    expect(toast({ title: '   ' })).toBeNull()
    expect(toast({ title: '', message: '' })).toBeNull()
    expect(toast(undefined as unknown as ToastOptions)).toBeNull()
  })

  it('promotes a lone message to the title', () => {
    expect(toast({ title: '', message: 'Tylko opis' })).toMatchObject({
      title: 'Tylko opis',
      message: undefined,
    })
  })

  it('clamps the duration', () => {
    expect(toast({ title: 'x', duration: 0.2 })?.duration).toBe(MIN_DURATION)
    expect(toast({ title: 'x', duration: 600 })?.duration).toBe(MAX_DURATION)
  })

  it.each([0, -1, NaN, Infinity, '5'])(
    'uses the default for duration %p',
    (duration) => {
      expect(
        toast({ title: 'x', duration: duration as number })?.duration
      ).toBe(3)
    }
  )

  it('drops an action without a label or handler', () => {
    expect(
      toast({ title: 'x', action: { label: ' ', onPress: () => {} } })
        ?.actionLabel
    ).toBeUndefined()
    expect(
      toast({
        title: 'x',
        action: { label: 'Cofnij' } as unknown as ToastOptions['action'],
      })?.actionLabel
    ).toBeUndefined()
  })

  it('picks the icon of the current platform', () => {
    expect(
      toast({ title: 'x', icon: { ios: 'heart.fill', android: 'ic_heart' } })
        ?.iconName
    ).toBe('heart.fill')
    expect(
      toast({ title: 'x', icon: { android: 'ic_heart' } })?.iconName
    ).toBeUndefined()
  })
})

describe('resolveTint', () => {
  it('returns an unsigned ARGB number', () => {
    expect(resolveTint('#34c759')).toBe(0xff34c759)
    expect(resolveTint(0xff0000ff as unknown as string)).toBe(0xff0000ff)
  })

  it('ignores missing and unsupported colors', () => {
    expect(resolveTint(undefined)).toBeUndefined()
    expect(resolveTint('not-a-color')).toBeUndefined()
  })
})

describe('resolveLoadingOptions', () => {
  it('sends a spinner with the timeout as its duration', () => {
    expect(
      resolveLoadingOptions('id', { title: 'Zapisywanie', timeout: 15 })
    ).toMatchObject({
      id: 'id',
      title: 'Zapisywanie',
      preset: 'loading',
      duration: 15,
      iconName: undefined,
    })
  })

  it('caps the timeout and falls back on invalid values', () => {
    expect(
      resolveLoadingOptions('id', { title: 'x', timeout: 999 })?.duration
    ).toBe(MAX_LOADING_TIMEOUT)
    expect(
      resolveLoadingOptions('id', { title: 'x', timeout: 0 })?.duration
    ).toBe(DEFAULT_LOADING_TIMEOUT)
    expect(
      resolveLoadingOptions('id', { title: 'x' } as unknown as {
        title: string
        timeout: number
      })?.duration
    ).toBe(DEFAULT_LOADING_TIMEOUT)
  })

  it('keeps an action, e.g. Cancel', () => {
    expect(
      resolveLoadingOptions('id', {
        title: 'Wysyłanie',
        timeout: 30,
        action: { label: 'Anuluj', onPress: () => {} },
      })?.actionLabel
    ).toBe('Anuluj')
  })

  it('ignores empty spinners', () => {
    expect(resolveLoadingOptions('id', { title: ' ', timeout: 5 })).toBeNull()
  })
})

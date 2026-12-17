// The library only needs Platform.OS and processColor from React Native.
jest.mock('react-native', () => ({
  Platform: { OS: 'ios' },
  processColor: (color) => {
    if (typeof color === 'number') return color
    const match = /^#([0-9a-f]{6})$/i.exec(color)
    // Android returns a signed int, like the real processColor does there.
    return match ? 0xff000000 | parseInt(match[1], 16) | 0 : null
  },
}))

# Testing with Jest

Importing the library in Jest does not touch native code. Without the native
module the three functions do nothing and, in development, log one warning the
first time they are called. Most apps mock the module instead, to keep test
output clean and to assert on calls:

```js
// jest.setup.js
jest.mock('react-native-better-toasts', () => ({
  showToast: jest.fn(),
  showLoading: jest.fn(),
  dismissAll: jest.fn(),
}));
```

```tsx
import { showToast } from 'react-native-better-toasts';

it('confirms the save', async () => {
  await saveProfile();
  expect(showToast).toHaveBeenCalledWith(
    expect.objectContaining({ title: 'Profile saved', preset: 'success' }),
  );
});
```

The mock receives the options exactly as your code passed them, before the
library fills in defaults or clamps values. Assert on what your code sends,
not on the defaults.

## Using the real JS layer

To test the defaults and limits too, mock only the native side. The library
creates its Nitro object lazily with `NitroModules.createHybridObject('BetterToasts')`:

```js
const native = { show: jest.fn(), showLoading: jest.fn(), dismissAll: jest.fn() };

jest.mock('react-native-nitro-modules', () => ({
  NitroModules: { createHybridObject: () => native },
}));
```

`native.show` then receives the resolved options: trimmed text, `preset`,
`haptic` and `duration` always set.

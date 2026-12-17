# Testing

## Jest

Importing the library in Jest does not touch native code. Without the native
module nothing is shown, `onDismiss` is called with `'unavailable'`, and in
development one warning is logged the first time. Most apps mock the module
instead, to keep test output clean and to assert on calls:

```js
// jest.setup.js
jest.mock('react-native-better-toasts', () => ({
  showToast: jest.fn(() => 'toast-id'),
  showLoading: jest.fn(() => 'toast-id'),
  updateToast: jest.fn(() => true),
  dismissToast: jest.fn(),
  dismissAll: jest.fn(),
  isToastActive: jest.fn(() => false),
  configure: jest.fn(),
  toastPromise: jest.fn((promise) =>
    typeof promise === 'function' ? promise() : promise,
  ),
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

### Using the real JS layer

To test the defaults, the queue and callbacks too, mock only the native side.
The library creates its Nitro object lazily with
`NitroModules.createHybridObject('BetterToasts')` and registers one event
listener on it:

```js
const native = {
  show: jest.fn(),
  dismiss: jest.fn(),
  dismissAll: jest.fn(),
  setEventListener: jest.fn((listener) => {
    native.emit = listener;
  }),
};

jest.mock('react-native-nitro-modules', () => ({
  NitroModules: { createHybridObject: () => native },
}));
```

`native.show` then receives the resolved options: trimmed text and every
option set. To simulate the user, send events with the `id` that `show`
received (an internal id, not the one `showToast` returned):

```js
const { id } = native.show.mock.calls.at(-1)[0];
native.emit({ id, type: 'action' });
native.emit({ id, type: 'dismiss', reason: 'action' });
```

## End-to-end tests

Toasts are native views, so end-to-end tools see them. With
[Maestro](https://maestro.mobile.dev), match the title as a substring: on iOS
the toast's accessibility label is the title and the message together.

```yaml
- tapOn:
    id: save
- assertVisible: ".*Changes saved.*"
- tapOn: Undo            # the action button has its own label
```

On Android a spinner without an action is not visible to UI tests (see
[Limitations](limitations.md)); assert on what follows it, such as the result
toast or a callback, instead.

The library's own flows are in [`example/.maestro`](../example/.maestro) and
run in CI on an iOS simulator and an Android emulator.

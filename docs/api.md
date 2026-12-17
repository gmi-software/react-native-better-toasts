# API reference

```ts
import {
  configure,
  dismissAll,
  dismissToast,
  isToastActive,
  showLoading,
  showToast,
  toastPromise,
  updateToast,
  type LoadingOptions,
  type ToastOptions,
  type ToastUpdate,
} from 'react-native-better-toasts';
```

Every function is synchronous except `toastPromise`. They can be called from
any screen, including screens inside native modals and sheets; the work is
forwarded to the main thread. The synchronous functions never throw: without
the native module, for example in Jest, nothing is shown and `onDismiss` is
called with `'unavailable'`. `toastPromise` rejects when its promise rejects.

## `showToast(options: ToastOptions): string`

Shows a toast and returns its id. A toast or spinner already on screen is
replaced in place, unless `queue` is set.

| Option      | Type                                          | Default                                                 |
| ----------- | --------------------------------------------- | ------------------------------------------------------- |
| `title`     | `string`                                      | required                                                |
| `message`   | `string`                                      | none                                                    |
| `preset`    | `'success' \| 'error' \| 'none'`              | `'success'`                                             |
| `haptic`    | `'success' \| 'error' \| 'warning' \| 'none'` | `'none'`                                                |
| `duration`  | `number`, seconds                             | `3`; `4` with a `message`; `6` with an `action`         |
| `id`        | `string`                                      | generated                                               |
| `action`    | `{ label: string; onPress: () => void }`      | none                                                    |
| `onPress`   | `() => void`                                  | none                                                    |
| `onDismiss` | `(reason: ToastDismissReason) => void`        | none                                                    |
| `position`  | `'top' \| 'bottom'`                           | `'top'`                                                 |
| `queue`     | `boolean`                                     | `false`                                                 |
| `icon`      | `{ ios?: string; android?: string }`          | the preset icon                                         |
| `tint`      | `ColorValue`                                  | green for success, red for error, the app accent for actions |
| `material`  | `'glass' \| 'solid'`                          | `'glass'`                                               |

- `preset` picks the icon: a green check, a red cross, or no icon. Without an
  icon the text is centered.
- `haptic` plays once, when the toast appears.
- `duration` is clamped to 1–30 seconds. `0`, negative numbers, `NaN` and
  `Infinity` fall back to the default.
- While VoiceOver or TalkBack is on, a toast stays at least 5 seconds, and a
  toast with an action at least 10 seconds (Android: the system's recommended
  timeout for content with controls, if longer).
- Dragging the toast pauses its timer; it restarts with at least 1.5 seconds
  left when the finger lifts.

### `id`

Showing a toast with the id of a toast that is on screen or waiting in the
queue updates that toast instead of adding a new one, like `updateToast`. Use
a fixed id for a toast that should never appear twice, such as "You are
offline".

### `action`

A text button on the trailing edge, such as "Undo". Pressing it calls
`onPress` and closes the toast with the reason `'action'`. Keep the label to
one short word or two. The button is a separate element for VoiceOver and
TalkBack, and on iOS also a custom action of the toast.

### `onPress`

Called when the user taps the toast (outside the action button). The toast
closes with the reason `'tap'`, as it does without `onPress`.

### `onDismiss`

Called exactly once, when the toast starts to leave the screen, with one of:

| Reason           | When                                                                      |
| ---------------- | ------------------------------------------------------------------------- |
| `'timeout'`      | its duration, or a loading toast's timeout, ran out                       |
| `'tap'`          | the user tapped it                                                        |
| `'swipe'`        | the user swiped it away                                                   |
| `'action'`       | the user pressed its action button                                        |
| `'replaced'`     | a toast with another id took its place                                    |
| `'programmatic'` | `dismissToast()` or `dismissAll()`, also for a toast still in the queue   |
| `'unavailable'`  | it could not be shown: no native module, no foreground window or Activity, or its window went away |

An update in place does not end a toast, so it does not call `onDismiss`.

### `position`

`'top'` attaches the toast below the status bar, `'bottom'` above the home
indicator or navigation bar, and above the keyboard while it is open. A bottom
toast slides in from below and is swiped down to close. An update in place
keeps the position the toast has.

### `queue`

By default a new toast replaces the one on screen. With `queue: true` it waits
until the toast on screen is gone, then shows. Queued toasts are shown in
order. A toast without `queue` still replaces the toast on screen right away;
the queue continues after it. `dismissAll()` empties the queue.

### `icon` and `tint`

`icon` replaces the preset icon: on iOS an
[SF Symbol](https://developer.apple.com/sf-symbols/) name, then an image in
the app's asset catalog; on Android a drawable resource name of the app, then
of `android.R.drawable`. When the icon is not found, the preset icon is shown
and a warning is logged. The icon is drawn as a template in the `tint` color.

`tint` colors the icon, the spinner and the action label. Any color string
React Native understands works (`'#e11d48'`, `'rgb(…)'`, `'tomato'`).
`PlatformColor` and `DynamicColorIOS` are not supported and are ignored.

### `material`

`'glass'` draws the toast with Liquid Glass on iOS 26 and later. With Reduce
Transparency on, on older iOS versions and on Android the toast is `'solid'`:
an opaque surface with a soft shadow.

## `showLoading(options: LoadingOptions): string`

Shows a toast with a spinner and returns its id. It stays until the first of:

- `updateToast()` with a `preset` or `loading: false`, which turns it into a
  regular toast in place,
- `dismissToast(id)` or `dismissAll()`,
- the next `showToast()` or `showLoading()` without `queue`, which replaces it,
- `timeout` seconds.

| Option    | Type              | Notes                                                                        |
| --------- | ----------------- | ---------------------------------------------------------------------------- |
| `title`   | `string`          | required                                                                     |
| `message` | `string`          | optional                                                                     |
| `timeout` | `number`, seconds | required, at most 120. `0`, negative numbers, `NaN` and `Infinity` become 30 |

`id`, `action`, `onDismiss`, `position`, `queue`, `haptic`, `tint` and
`material` work as for `showToast`. A loading toast cannot be tapped or swiped
away. Without an action it lets touches through to the screen under it, so a
spinner that outlives its task never blocks the app. With an `action` (for
example "Cancel"), on iOS only the button takes touches; on Android the whole
pill and its window margin do (see [Limitations](limitations.md)).

## `updateToast(id: string, update: ToastUpdate): boolean`

Changes a toast that is on screen or in the queue, in place: the text, icon
and button change and the toast resizes smoothly, without sliding out and in.
Returns `false`, and does nothing, when no toast with this id is active any
more, or when the update would leave it without text.

`update` takes any option of `showToast` except `id` and `queue`. Options that
are not set keep their value; set `message: undefined` or `action: undefined`
to remove them. Two more:

| Option    | Type      | Notes                                                       |
| --------- | --------- | ----------------------------------------------------------- |
| `loading` | `boolean` | `true` turns the toast into a spinner, `false` ends the spinner |
| `timeout` | `number`  | the spinner's safety timeout, seconds                       |

- A spinner stays a spinner until the update sets `preset` or `loading: false`.
  Progress updates such as `{ message: '2 of 4' }` keep the spinner.
- The timer restarts with the toast's duration. A spinner that ends gets the
  default duration for its content unless the update sets `duration`.
- A haptic plays only when the update sets `haptic`, or when it ends a spinner
  and the toast has a `haptic`.
- VoiceOver and TalkBack announce the new text.

```ts
const id = showLoading({ title: 'Uploading photos', message: '0 of 4', timeout: 60 });
updateToast(id, { message: '1 of 4' });
updateToast(id, { title: 'Photos uploaded', message: undefined, preset: 'success' });
```

## `toastPromise(promise, messages, options?): Promise<T>`

Shows a spinner while the promise is pending, then turns the same toast into a
success or an error toast. Returns the promise's value, or rethrows its error,
so it can wrap a call in place.

```ts
const meal = await toastPromise(api.saveMeal(draft), {
  loading: 'Saving…',
  success: (meal) => `${meal.name} saved`,
  error: (error) => ({ title: 'Could not save', message: String(error) }),
});
```

| Argument            | Type                                                                                     |
| ------------------- | ---------------------------------------------------------------------------------------- |
| `promise`           | `Promise<T>`, or a function that returns one (a synchronous throw counts as a rejection) |
| `messages.loading`  | a title, or `LoadingOptions` without `id` and `timeout`                                  |
| `messages.success`  | a title, `ToastOptions`, or a function of the value that returns either. Preset `'success'` |
| `messages.error`    | a title, `ToastOptions`, or a function of the error that returns either. Preset `'error'` |
| `options.id`        | id of the toast                                                                          |
| `options.timeout`   | the spinner's safety timeout, seconds. Default 30                                        |
| `options.position`  | `'top'` or `'bottom'`                                                                    |
| `options.queue`     | wait for the toast on screen before showing the spinner                                  |

The result does not keep the loading `message` unless it sets one. If the
spinner is gone by the time the promise settles (its timeout ran out, or
another toast replaced it), the result is shown as a new toast.

## `dismissToast(id: string): void`

Hides the toast with this id with the exit animation, or removes it from the
queue. Does nothing for an id that is not active.

## `dismissAll(): void`

Hides the toast on screen and empties the queue. Every toast it removes gets
`onDismiss('programmatic')`.

## `isToastActive(id: string): boolean`

Whether a toast with this id is on screen or waiting in the queue.

## `configure(defaults: ToastDefaults): void`

Sets app-wide defaults for `haptic`, `position`, `material`, `tint` and
`queue`. They apply under the options of every later toast, so a toast can
still override them. Calls merge: `configure({ position: 'bottom' })` keeps a
`tint` set earlier. Call it once at startup:

```ts
configure({ tint: '#0F52FF', position: 'bottom' });
```

## Text

- `title` and `message` are trimmed.
- If both are empty, nothing is shown.
- If only `message` is set, it is shown as the title.
- The title wraps to at most 2 lines and the message to at most 3. Longer text
  is shortened at the last word boundary that fits and ends with "…". A single
  word wider than the toast is cut by the system.

## Gestures

- **Tap** closes the toast (and calls `onPress`).
- **Swipe** towards the edge the toast is attached to closes it: up for a top
  toast, down for a bottom one. Dragging the other way stretches it a little
  and springs back.
- VoiceOver: activating the toast, or the escape gesture, closes it; the action
  is a separate button and a custom action. TalkBack: double tap closes it; the
  action is a separate button.

## Constants

The limits are exported for apps that want to show them or test against them:

| Constant                        | Value |
| ------------------------------- | ----- |
| `DEFAULT_DURATION`              | 3     |
| `DEFAULT_DURATION_WITH_MESSAGE` | 4     |
| `DEFAULT_DURATION_WITH_ACTION`  | 6     |
| `MIN_DURATION`                  | 1     |
| `MAX_DURATION`                  | 30    |
| `DEFAULT_LOADING_TIMEOUT`       | 30    |
| `MAX_LOADING_TIMEOUT`           | 120   |

## Appearance

The toast follows the app's light or dark appearance: on iOS the interface
style of the app's window (including `overrideUserInterfaceStyle`), on Android
the night mode of the current Activity. Beyond `icon`, `tint` and `material`
there are no style props: the toast is meant to look like part of the system.

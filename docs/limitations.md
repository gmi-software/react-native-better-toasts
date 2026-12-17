# Limitations

- **One toast at a time.** There is no stack. A new toast replaces the one on
  screen, or waits for it with `queue: true`.
- **No custom content.** A toast has an icon (a preset, a spinner, or an SF
  Symbol / drawable via `icon`), a title, a message and at most one action
  button. There are no custom fonts, backgrounds or React children. The toast
  is meant to look like part of the system.
- **Liquid Glass on iOS 26+ only.** Older iOS versions, Reduce Transparency
  and Android draw the solid style.
- **Platform colors.** `tint` takes color strings and numbers; `PlatformColor`
  and `DynamicColorIOS` are ignored.
- **Android: Dialogs opened later.** The toast window is added above whatever
  is open when the toast appears, including a React Native `Modal`. A `Dialog`
  that opens while the toast is on screen is drawn above it. The next toast is
  drawn above the `Dialog` again.
- **Android: needs a foreground Activity.** Without one (for example while the
  app is in the background) the toast is skipped with `onDismiss('unavailable')`
  and a warning is logged. A toast is removed when its Activity is destroyed.
- **Android: margin around the pill.** Each toast window is a little larger
  than the pill: 16 dp on the sides and on the inner edge, for the shadow, and
  the status bar (top) or the navigation bar and keyboard (bottom) on the
  outer edge. Touches in that area do not reach the app while a toast that
  takes touches is visible. A loading toast with an action takes touches on
  the whole pill, not only on its button.
- **Android: spinners without an action are not in the accessibility tree.**
  Their window lets touches through (`FLAG_NOT_TOUCHABLE`), and Android does
  not report such windows to accessibility services. TalkBack announces the
  spinner and its updates but cannot move focus to it, and UI test tools
  (Maestro, UiAutomator, Espresso across windows) cannot find it. A spinner
  with an action, and every other toast, is reachable.
- **Android: keyboard.** A bottom toast moves above the keyboard when the
  keyboard's size settles, in a short animation, instead of following it frame
  by frame.
- **Android: shadow before Android 9.** On API 24–27 the shadow is the view's
  elevation, which is faint near the edges of the screen.
- **iOS: several scenes.** On iPad with several windows, the toast appears in
  the active scene.
- **Text is fitted once per change.** Text is shortened when the toast appears
  or is updated. If the user changes the text size while it is on screen, it
  is not fitted again.
- **No web support.**

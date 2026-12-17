# Limitations

- **One toast at a time.** There is no queue and no stack: a new toast
  replaces the one on screen.
- **Top of the screen only.** There is no bottom position.
- **No custom content.** Icons are success, error, none or a spinner. There
  are no custom icons, colors, fonts, buttons or React children. The toast is
  meant to look like part of the system.
- **Android: Dialogs opened later.** The toast window is added above whatever
  is open when the toast appears, including a React Native `Modal`. A `Dialog`
  that opens while the toast is on screen is drawn above it. The next toast is
  drawn above the `Dialog` again.
- **Android: needs a foreground Activity.** Without one (for example while the
  app is in the background) the toast is skipped and a warning is logged. A
  toast is removed when its Activity is destroyed.
- **Android: margin around the pill.** The toast window is a little larger than
  the pill: 16 dp on the sides and below, for the shadow, and the status bar
  above. Touches in that margin do not reach the app while a toast is visible.
- **Android: shadow before Android 9.** On API 24–27 the shadow is the view's
  elevation, which is faint at the top of the screen.
- **iOS: several scenes.** On iPad with several windows, the toast appears in
  the active scene.
- **Text is fitted once.** Text is shortened when the toast appears. If the
  user changes the text size while it is on screen, it is not fitted again.
- **No web support.**

package com.bettertoasts

/** What to show. Independent of the Nitro generated types. */
internal data class ToastContent(
  /** A toast shown with the id of the toast on screen updates it in place. */
  val id: String,
  val title: String,
  val message: String?,
  val icon: Icon,
  /** Drawable resource name that replaces the preset icon. Not used for [Icon.SPINNER]. */
  val iconName: String?,
  /** ARGB color of the icon, the spinner and the action label. Defaults when `null`. */
  val tint: Int?,
  /** Label of the trailing action button. No button when `null`. */
  val actionLabel: String?,
  val haptic: Haptic,
  /** Milliseconds before the toast hides itself (a loading toast's safety timeout). */
  val durationMs: Long,
  val position: Position,
) {
  enum class Icon { SUCCESS, ERROR, NONE, SPINNER }
  enum class Haptic { SUCCESS, ERROR, WARNING, NONE }
  enum class Position { TOP, BOTTOM }

  /** Tap and swipe close the toast. Loading toasts ignore them. */
  val isDismissible: Boolean
    get() = icon != Icon.SPINNER

  val hasAction: Boolean
    get() = !actionLabel.isNullOrBlank()

  /** Whether the window takes touches at all (a loading toast with an action takes them on its button). */
  val isTouchable: Boolean
    get() = isDismissible || hasAction

  val accessibilityText: String
    get() = if (message.isNullOrEmpty()) title else "$title. $message"
}

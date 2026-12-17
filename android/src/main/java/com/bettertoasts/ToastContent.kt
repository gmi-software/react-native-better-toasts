package com.bettertoasts

/** What to show. Independent of the Nitro generated types. */
internal data class ToastContent(
  val title: String,
  val message: String?,
  val icon: Icon,
  val haptic: Haptic,
  /** Milliseconds before the toast hides itself. */
  val durationMs: Long,
  /** Tap and swipe up close the toast. Loading toasts ignore touches. */
  val isDismissible: Boolean,
) {
  enum class Icon { SUCCESS, ERROR, NONE, SPINNER }
  enum class Haptic { SUCCESS, ERROR, WARNING, NONE }

  val accessibilityText: String
    get() = if (message.isNullOrEmpty()) title else "$title. $message"
}

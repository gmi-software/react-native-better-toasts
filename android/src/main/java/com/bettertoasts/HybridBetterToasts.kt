package com.bettertoasts

import androidx.annotation.Keep
import com.facebook.proguard.annotations.DoNotStrip
import com.margelo.nitro.bettertoasts.HybridBetterToastsSpec
import com.margelo.nitro.bettertoasts.NativeToastEvent
import com.margelo.nitro.bettertoasts.NativeToastHaptic
import com.margelo.nitro.bettertoasts.NativeToastOptions
import com.margelo.nitro.bettertoasts.NativeToastPosition
import com.margelo.nitro.bettertoasts.NativeToastPreset

/**
 * Nitro entry point. Calls arrive on the JS thread; [ToastPresenter] hops to main.
 * `material` is ignored: Android always draws the solid Material 3 pill.
 */
@DoNotStrip
@Keep
class HybridBetterToasts : HybridBetterToastsSpec() {
  override fun show(options: NativeToastOptions) {
    val isLoading = options.preset == NativeToastPreset.LOADING
    ToastPresenter.show(
      ToastContent(
        id = options.id,
        title = options.title,
        message = options.message,
        icon = when (options.preset) {
          NativeToastPreset.SUCCESS -> ToastContent.Icon.SUCCESS
          NativeToastPreset.ERROR -> ToastContent.Icon.ERROR
          NativeToastPreset.NONE -> ToastContent.Icon.NONE
          NativeToastPreset.LOADING -> ToastContent.Icon.SPINNER
        },
        iconName = options.iconName?.trim()?.takeIf { it.isNotEmpty() && !isLoading },
        tint = options.tint?.let { ToastColorMath.argb(it) },
        actionLabel = options.actionLabel?.takeIf { it.isNotBlank() },
        haptic = when (options.haptic) {
          NativeToastHaptic.SUCCESS -> ToastContent.Haptic.SUCCESS
          NativeToastHaptic.ERROR -> ToastContent.Haptic.ERROR
          NativeToastHaptic.WARNING -> ToastContent.Haptic.WARNING
          NativeToastHaptic.NONE -> ToastContent.Haptic.NONE
        },
        durationMs = durationMs(options.duration),
        position = when (options.position) {
          NativeToastPosition.TOP -> ToastContent.Position.TOP
          NativeToastPosition.BOTTOM -> ToastContent.Position.BOTTOM
        },
      )
    )
  }

  override fun dismiss(id: String) {
    ToastPresenter.dismiss(id)
  }

  override fun dismissAll() {
    ToastPresenter.dismissAll()
  }

  override fun setEventListener(listener: (event: NativeToastEvent) -> Unit) {
    ToastPresenter.listener = listener
  }

  private fun durationMs(seconds: Double): Long =
    if (seconds.isNaN()) DEFAULT_DURATION_MS
    else (seconds * 1000).coerceIn(0.0, MAX_DURATION_MS.toDouble()).toLong()

  private companion object {
    const val DEFAULT_DURATION_MS = 4_000L
    /** A day: anything longer is "until dismissed" for a toast. */
    const val MAX_DURATION_MS = 86_400_000L
  }
}

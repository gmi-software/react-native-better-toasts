package com.bettertoasts

import androidx.annotation.Keep
import com.facebook.proguard.annotations.DoNotStrip
import com.margelo.nitro.bettertoasts.HybridBetterToastsSpec
import com.margelo.nitro.bettertoasts.NativeLoadingOptions
import com.margelo.nitro.bettertoasts.NativeToastHaptic
import com.margelo.nitro.bettertoasts.NativeToastOptions
import com.margelo.nitro.bettertoasts.NativeToastPreset

/** Nitro entry point. Calls arrive on the JS thread; [ToastPresenter] hops to main. */
@DoNotStrip
@Keep
class HybridBetterToasts : HybridBetterToastsSpec() {
  override fun show(options: NativeToastOptions) {
    ToastPresenter.show(
      ToastContent(
        title = options.title,
        message = options.message,
        icon = when (options.preset) {
          NativeToastPreset.SUCCESS -> ToastContent.Icon.SUCCESS
          NativeToastPreset.ERROR -> ToastContent.Icon.ERROR
          NativeToastPreset.NONE -> ToastContent.Icon.NONE
        },
        haptic = when (options.haptic) {
          NativeToastHaptic.SUCCESS -> ToastContent.Haptic.SUCCESS
          NativeToastHaptic.ERROR -> ToastContent.Haptic.ERROR
          NativeToastHaptic.WARNING -> ToastContent.Haptic.WARNING
          NativeToastHaptic.NONE -> ToastContent.Haptic.NONE
        },
        durationMs = (options.duration * 1000).toLong(),
        isDismissible = true,
      )
    )
  }

  override fun showLoading(options: NativeLoadingOptions) {
    ToastPresenter.show(
      ToastContent(
        title = options.title,
        message = options.message,
        icon = ToastContent.Icon.SPINNER,
        haptic = ToastContent.Haptic.NONE,
        durationMs = (options.timeout * 1000).toLong(),
        isDismissible = false,
      )
    )
  }

  override fun dismissAll() {
    ToastPresenter.dismissAll()
  }
}

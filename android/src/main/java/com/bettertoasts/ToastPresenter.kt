package com.bettertoasts

import android.app.Activity
import android.app.Application
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import com.margelo.nitro.NitroModules
import com.bettertoasts.ToastMotion.withShadow
import kotlin.math.max
import kotlin.math.min

/**
 * Shows one toast at a time in a small window attached to the current Activity.
 *
 * The window is a regular application window (like a Dialog), so it needs no
 * "draw over other apps" permission. It is added after any open Dialog
 * (e.g. a React Native Modal), so the toast is drawn above it.
 */
internal object ToastPresenter {
  private const val TAG = "BetterToasts"
  private val main = Handler(Looper.getMainLooper())
  private var host: Host? = null
  private var current: ToastView? = null
  private var hideAt = 0L
  private var pausedRemaining: Long? = null
  private var lifecycleRegistered = false
  private val hideRunnable = Runnable { dismissCurrent(swipedUp = false) }

  fun show(content: ToastContent) {
    main.post { showOnMain(content) }
  }

  fun dismissAll() {
    main.post { dismissCurrent(swipedUp = false) }
  }

  private fun showOnMain(content: ToastContent) {
    val activity = NitroModules.applicationContext?.currentActivity
    if (activity == null || activity.isFinishing || activity.isDestroyed) {
      Log.w(TAG, "No foreground Activity, toast skipped: ${content.title}")
      return
    }
    registerLifecycle(activity)
    val host = obtainHost(activity) ?: return
    val maxWidth = host.maxToastWidth()
    val toast = ToastView(activity, content, maxWidth, host.isDark())
    toast.onDismissGesture = { dismiss(toast, swipedUp = true) }
    toast.onDragStateChange = { dragging ->
      if (toast === current) if (dragging) pauseTimer() else resumeTimer()
    }

    val previous = current
    current = toast
    // Give the window an exact width. A WRAP_CONTENT window is first measured
    // at the narrow dialog width, which would wrap the text earlier than
    // ToastTextFitter assumed and let TextView cut it mid-word.
    toast.measure(
      View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
      View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
    )
    host.setContentWidth(max(toast.measuredWidth, previous?.width ?: 0))
    host.root.addView(
      toast,
      FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        Gravity.CENTER_HORIZONTAL or Gravity.TOP,
      ),
    )
    host.setTouchable(content.isDismissible)
    toast.runOnPreDraw {
      if (previous != null) swap(previous, toast) else enter(toast)
    }

    playHaptic(activity, content.haptic)
    announce(toast, content)
    var duration = content.durationMs
    if (content.isDismissible && isTouchExplorationEnabled(activity)) {
      duration = max(duration, 5_000L)
    }
    startTimer(duration)
  }

  // region Window

  private class Host(val activity: Activity) {
    val root = ToastShadowLayout(activity)
    private val windowManager = activity.windowManager
    private val params = WindowManager.LayoutParams(
      WindowManager.LayoutParams.WRAP_CONTENT,
      WindowManager.LayoutParams.WRAP_CONTENT,
      WindowManager.LayoutParams.TYPE_APPLICATION,
      // Hardware acceleration is not inherited by views added through
      // WindowManager; without it the elevation shadow is not drawn.
      WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
      PixelFormat.TRANSLUCENT,
    ).apply {
      gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
      title = "BetterToasts"
      windowAnimations = 0
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        fitInsetsTypes = 0
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
      }
    }
    var attached = false
      private set

    fun attach(): Boolean {
      val shadow = dp(16f)
      root.setPadding(shadow, topInset() + dp(8f), shadow, shadow)
      return try {
        windowManager.addView(root, params)
        attached = true
        true
      } catch (e: Exception) {
        // BadTokenException when the Activity is going away.
        Log.w(TAG, "Could not add the toast window", e)
        false
      }
    }

    fun detach() {
      if (!attached) return
      attached = false
      try {
        windowManager.removeViewImmediate(root)
      } catch (e: Exception) {
        Log.w(TAG, "Could not remove the toast window", e)
      }
    }

    fun setContentWidth(width: Int) {
      val windowWidth = width + root.paddingLeft + root.paddingRight
      if (params.width == windowWidth) return
      params.width = windowWidth
      if (attached) windowManager.updateViewLayout(root, params)
    }

    fun setTouchable(touchable: Boolean) {
      val flags = if (touchable) {
        params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
      } else {
        params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
      }
      if (flags == params.flags) return
      params.flags = flags
      if (attached) windowManager.updateViewLayout(root, params)
    }

    fun isDark(): Boolean =
      (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES

    fun maxToastWidth(): Int {
      val metrics = activity.resources.displayMetrics
      val screen = activity.window.decorView.width.takeIf { it > 0 } ?: metrics.widthPixels
      return min(screen - dp(32f), dp(500f))
    }

    /** Status bar / display cutout height, edge-to-edge safe. */
    private fun topInset(): Int {
      val insets = activity.window.decorView.rootWindowInsets ?: return 0
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
      } else {
        @Suppress("DEPRECATION")
        insets.systemWindowInsetTop
      }
    }

    private fun dp(value: Float): Int =
      TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, activity.resources.displayMetrics).toInt()
  }

  private fun obtainHost(activity: Activity): Host? {
    host?.let { existing ->
      if (existing.activity === activity && existing.attached) return existing
      existing.root.removeAllViews()
      existing.detach()
    }
    current = null
    // A fresh window each time the toast appears, so it is stacked above any
    // Dialog that opened since the last toast.
    val created = Host(activity)
    if (!created.attach()) {
      host = null
      return null
    }
    host = created
    return created
  }

  private fun detachIfIdle() {
    val host = host ?: return
    if (current == null && host.root.childCount == 0) {
      host.detach()
      this.host = null
    }
  }

  private fun registerLifecycle(activity: Activity) {
    if (lifecycleRegistered) return
    lifecycleRegistered = true
    activity.application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
      override fun onActivityDestroyed(activity: Activity) {
        val host = host ?: return
        if (host.activity !== activity) return
        main.removeCallbacks(hideRunnable)
        current = null
        host.root.removeAllViews()
        host.detach()
        this@ToastPresenter.host = null
      }
      override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
      override fun onActivityStarted(activity: Activity) = Unit
      override fun onActivityResumed(activity: Activity) = Unit
      override fun onActivityPaused(activity: Activity) = Unit
      override fun onActivityStopped(activity: Activity) = Unit
      override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    })
  }

  // endregion

  // region Animations

  private fun offscreenY(toast: View): Float = -(toast.top + toast.height + toast.height * 0.25f + 24f)

  private fun enter(toast: ToastView) {
    if (!ToastMotion.animationsEnabled) return
    toast.translationY = offscreenY(toast)
    toast.animate()
      .withShadow(toast)
      .translationY(0f)
      .setDuration(ToastMotion.ENTER_MS)
      .setInterpolator(ToastMotion.emphasizedDecelerate)
      .start()
  }

  /** A toast is already on screen: swap in place instead of sliding again. */
  private fun swap(old: ToastView, toast: ToastView) {
    old.isEnabled = false
    old.animate().cancel()
    old.animate()
      .withShadow(old)
      .alpha(0f).scaleX(0.92f).scaleY(0.92f)
      .setDuration(ToastMotion.SWAP_OUT_MS)
      .withEndAction { removeToast(old) }
      .start()
    toast.alpha = 0f
    toast.scaleX = 0.92f
    toast.scaleY = 0.92f
    toast.animate()
      .withShadow(toast)
      .alpha(1f).scaleX(1f).scaleY(1f)
      .setStartDelay(50)
      .setDuration(ToastMotion.SWAP_IN_MS)
      .setInterpolator(ToastMotion.emphasizedDecelerate)
      .start()
  }

  private fun dismiss(toast: ToastView, swipedUp: Boolean) {
    if (toast === current) {
      current = null
      stopTimer()
    }
    toast.onDismissGesture = null
    toast.onDragStateChange = null
    toast.isEnabled = false
    toast.animate().cancel()
    toast.animate()
      .withShadow(toast)
      .translationY(offscreenY(toast))
      .setDuration(if (swipedUp) ToastMotion.EXIT_MS else ToastMotion.EXIT_MS + 50)
      .setInterpolator(ToastMotion.emphasizedAccelerate)
      .withEndAction { removeToast(toast) }
      .start()
  }

  private fun dismissCurrent(swipedUp: Boolean) {
    current?.let { dismiss(it, swipedUp) }
  }

  private fun removeToast(toast: View) {
    (toast.parent as? ViewGroup)?.removeView(toast)
    detachIfIdle()
  }

  private inline fun View.runOnPreDraw(crossinline action: () -> Unit) {
    viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
      override fun onPreDraw(): Boolean {
        if (viewTreeObserver.isAlive) viewTreeObserver.removeOnPreDrawListener(this)
        action()
        return true
      }
    })
  }

  // endregion

  // region Timer

  private fun startTimer(durationMs: Long) {
    main.removeCallbacks(hideRunnable)
    pausedRemaining = null
    hideAt = SystemClock.uptimeMillis() + durationMs
    main.postAtTime(hideRunnable, hideAt)
  }

  private fun stopTimer() {
    main.removeCallbacks(hideRunnable)
    pausedRemaining = null
  }

  private fun pauseTimer() {
    main.removeCallbacks(hideRunnable)
    pausedRemaining = hideAt - SystemClock.uptimeMillis()
  }

  private fun resumeTimer() {
    val remaining = pausedRemaining ?: return
    startTimer(max(remaining, 1_500L))
  }

  // endregion

  // region Feedback

  private fun playHaptic(activity: Activity, haptic: ToastContent.Haptic) {
    val constant = when (haptic) {
      ToastContent.Haptic.NONE -> return
      ToastContent.Haptic.SUCCESS ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.VIRTUAL_KEY
      ToastContent.Haptic.ERROR ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT
        else HapticFeedbackConstants.LONG_PRESS
      ToastContent.Haptic.WARNING -> HapticFeedbackConstants.LONG_PRESS
    }
    activity.window.decorView.performHapticFeedback(constant)
  }

  private fun isTouchExplorationEnabled(activity: Activity): Boolean {
    val manager = activity.getSystemService(AccessibilityManager::class.java)
    return manager?.isEnabled == true && manager.isTouchExplorationEnabled
  }

  private fun announce(toast: View, content: ToastContent) {
    val manager = toast.context.getSystemService(AccessibilityManager::class.java)
    if (manager?.isEnabled != true) return
    // Posted so the view is attached when TalkBack reads it.
    toast.postDelayed({
      @Suppress("DEPRECATION")
      toast.announceForAccessibility(content.accessibilityText)
    }, 100)
  }

  // endregion
}

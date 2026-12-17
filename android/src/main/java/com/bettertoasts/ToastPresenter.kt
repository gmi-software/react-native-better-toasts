package com.bettertoasts

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import com.margelo.nitro.bettertoasts.NativeToastDismissReason
import com.margelo.nitro.bettertoasts.NativeToastEvent
import com.margelo.nitro.bettertoasts.NativeToastEventType
import java.util.EnumMap
import kotlin.math.max
import kotlin.math.min

/**
 * Shows one toast at a time in a small window attached to the current Activity.
 *
 * The window is a regular application window (like a Dialog), so it needs no
 * "draw over other apps" permission. It is added after any open Dialog
 * (e.g. a React Native Modal), so the toast is drawn above it. Top and bottom
 * toasts use one window each, so a toast replaced by one at the other edge
 * can leave while the new one enters.
 *
 * Everything runs on the main thread.
 */
internal object ToastPresenter {
  private const val TAG = "BetterToasts"
  private val main = Handler(Looper.getMainLooper())
  private val hosts = EnumMap<ToastContent.Position, Host>(ToastContent.Position::class.java)
  private var current: ToastView? = null
  private var hideAt = 0L
  private var pausedRemaining: Long? = null
  private var lifecycleRegistered = false
  private val hideRunnable = Runnable { dismissCurrent(NativeToastDismissReason.TIMEOUT) }

  /** Receives press, action and dismiss events. Called on the main thread. */
  @Volatile
  var listener: ((NativeToastEvent) -> Unit)? = null

  fun show(content: ToastContent) {
    main.post { showOnMain(content) }
  }

  fun dismiss(id: String) {
    main.post {
      current?.takeIf { it.content.id == id }?.let { dismiss(it, NativeToastDismissReason.PROGRAMMATIC) }
    }
  }

  fun dismissAll() {
    main.post { dismissCurrent(NativeToastDismissReason.PROGRAMMATIC) }
  }

  private fun showOnMain(content: ToastContent) {
    // JS may send an update for a toast whose dismissal is already on its
    // way to it; that update must not bring the toast back.
    if (content.id in endedIds) return
    val activity = NitroModules.applicationContext?.currentActivity
    if (activity == null || activity.isFinishing || activity.isDestroyed) {
      Log.w(TAG, "No foreground Activity, toast skipped: ${content.title}")
      emit(content.id, NativeToastEventType.DISMISS, NativeToastDismissReason.UNAVAILABLE)
      return
    }
    registerLifecycle(activity)
    val existing = current
    if (existing != null && existing.content.id == content.id) {
      val host = hostOf(existing)
      if (host != null && host.activity === activity) {
        // The position of an updated toast does not change.
        update(existing, host, content.copy(position = existing.content.position))
        return
      }
    }
    present(activity, content)
  }

  private fun present(activity: Activity, content: ToastContent) {
    val host = obtainHost(activity, content.position)
    if (host == null) {
      emit(content.id, NativeToastEventType.DISMISS, NativeToastDismissReason.UNAVAILABLE)
      // The toast on screen may have lived in a window that was just torn down.
      current?.takeIf { it.parent == null }?.let {
        current = null
        stopTimer()
        sendDismiss(it, NativeToastDismissReason.UNAVAILABLE)
      }
      return
    }
    val maxWidth = host.maxToastWidth()
    val toast = ToastView(activity, content, maxWidth, host.isDark())
    wire(toast)

    val previous = current
    current = toast
    var swapFrom: ToastView? = null
    if (previous != null) {
      // Same id in another Activity's window: it moves, so no event.
      if (previous.content.id == content.id) previous.dismissSent = true
      else sendDismiss(previous, NativeToastDismissReason.REPLACED)
      when (previous.parent) {
        null -> Unit
        host.root -> {
          previous.isExiting = true
          unwire(previous)
          swapFrom = previous
        }
        // Other edge: the old toast leaves to its edge, the new one enters from its own.
        else -> slideOut(previous, fast = false)
      }
    }

    // Give the window an exact width. A WRAP_CONTENT window is first measured
    // at the narrow dialog width, which would wrap the text earlier than
    // ToastTextFitter assumed and let TextView cut it mid-word.
    toast.measure(
      View.MeasureSpec.makeMeasureSpec(maxWidth, View.MeasureSpec.AT_MOST),
      View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
    )
    host.root.addView(
      toast,
      FrameLayout.LayoutParams(
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        host.gravity,
      ),
    )
    host.fitWidth()
    host.setTouchable(content.isTouchable)
    val from = swapFrom
    toast.runOnPreDraw {
      if (from != null) swap(from, toast) else enter(toast)
    }

    playHaptic(activity, content.haptic)
    announce(toast, content)
    startTimer(effectiveDuration(activity, content))
  }

  /** Same id as the toast on screen: new content in place, new timer. */
  private fun update(toast: ToastView, host: Host, content: ToastContent) {
    host.holdHeight()
    toast.onMorphEnd = {
      host.releaseHeight()
      host.fitWidth()
    }
    val morphing = toast.update(content, host.maxToastWidth(), host.isDark())
    host.fitWidth()
    if (!morphing) host.releaseHeight()
    host.setTouchable(content.isTouchable)
    playHaptic(host.activity, content.haptic)
    announce(toast, content)
    startTimer(effectiveDuration(host.activity, content))
  }

  private fun wire(toast: ToastView) {
    toast.onTap = {
      if (!toast.dismissSent) {
        emit(toast.content.id, NativeToastEventType.PRESS)
        dismiss(toast, NativeToastDismissReason.TAP)
      }
    }
    toast.onSwipe = {
      if (!toast.dismissSent) dismiss(toast, NativeToastDismissReason.SWIPE)
    }
    toast.onAction = {
      if (!toast.dismissSent) {
        emit(toast.content.id, NativeToastEventType.ACTION)
        dismiss(toast, NativeToastDismissReason.ACTION)
      }
    }
    toast.onDragStateChange = { dragging ->
      if (toast === current) if (dragging) pauseTimer() else resumeTimer()
    }
  }

  private fun unwire(toast: ToastView) {
    toast.onTap = null
    toast.onSwipe = null
    toast.onAction = null
    toast.onDragStateChange = null
    toast.onMorphEnd = null
  }

  // region Events

  /**
   * Ids whose `dismiss` was already sent, oldest first. JS uses a new id for
   * every showing, so a show for one of these is a late update.
   */
  private val endedIds = LinkedHashSet<String>()
  private const val ENDED_IDS_LIMIT = 64

  private fun emit(id: String, type: NativeToastEventType, reason: NativeToastDismissReason? = null) {
    if (type == NativeToastEventType.DISMISS) {
      endedIds.add(id)
      if (endedIds.size > ENDED_IDS_LIMIT) endedIds.remove(endedIds.first())
    }
    val listener = listener ?: return
    try {
      listener(NativeToastEvent(id, type, reason))
    } catch (e: Throwable) {
      Log.w(TAG, "Toast event listener failed", e)
    }
  }

  /** Exactly one dismiss event per toast, sent when its dismissal starts. */
  private fun sendDismiss(toast: ToastView, reason: NativeToastDismissReason) {
    if (toast.dismissSent) return
    toast.dismissSent = true
    emit(toast.content.id, NativeToastEventType.DISMISS, reason)
  }

  // endregion

  // region Window

  private class Host(val activity: Activity, val position: ToastContent.Position) {
    val root = ToastShadowLayout(activity)
    val gravity = Gravity.CENTER_HORIZONTAL or
      if (position == ToastContent.Position.BOTTOM) Gravity.BOTTOM else Gravity.TOP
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
      gravity = this@Host.gravity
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
    private val isBottom = position == ToastContent.Position.BOTTOM
    private var appliedBottomInset = -1
    private var insetAnimator: ValueAnimator? = null
    // The toast window is not focusable, so the IME never resizes it: the
    // keyboard and navigation bar are read from the Activity's window.
    private val decorLayoutListener = ViewTreeObserver.OnGlobalLayoutListener { followInsets() }

    fun attach(): Boolean {
      val shadow = dp(16f)
      if (isBottom) {
        appliedBottomInset = bottomInset()
        root.setPadding(shadow, shadow, shadow, bottomPadding(appliedBottomInset))
      } else {
        root.setPadding(shadow, topInset() + dp(8f), shadow, shadow)
      }
      try {
        windowManager.addView(root, params)
        attached = true
      } catch (e: Exception) {
        // BadTokenException when the Activity is going away.
        Log.w(TAG, "Could not add the toast window", e)
        return false
      }
      if (isBottom) {
        activity.window.decorView.viewTreeObserver.addOnGlobalLayoutListener(decorLayoutListener)
        root.setOnApplyWindowInsetsListener { view, insets ->
          view.post { followInsets() }
          insets
        }
      }
      return true
    }

    fun detach() {
      if (!attached) return
      attached = false
      insetAnimator?.let {
        it.removeAllListeners()
        it.cancel()
      }
      insetAnimator = null
      if (isBottom) {
        activity.window.decorView.viewTreeObserver.let {
          if (it.isAlive) it.removeOnGlobalLayoutListener(decorLayoutListener)
        }
        root.setOnApplyWindowInsetsListener(null)
      }
      try {
        windowManager.removeViewImmediate(root)
      } catch (e: Exception) {
        Log.w(TAG, "Could not remove the toast window", e)
      }
    }

    /** Window width: the widest toast in it, including a size change in progress. */
    fun fitWidth() {
      var width = 0
      for (i in 0 until root.childCount) {
        (root.getChildAt(i) as? ToastView)?.let { width = max(width, it.requiredWidth) }
      }
      if (width > 0) setContentWidth(width)
    }

    private fun setContentWidth(width: Int) {
      val windowWidth = width + root.paddingLeft + root.paddingRight
      if (params.width == windowWidth) return
      params.width = windowWidth
      if (attached) windowManager.updateViewLayout(root, params)
    }

    /** Keeps the window at least as tall as now while an updated toast morphs. */
    fun holdHeight() {
      if (root.height > 0) root.minimumHeight = max(root.minimumHeight, root.height)
    }

    fun releaseHeight() {
      if (root.minimumHeight != 0) root.minimumHeight = 0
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

    /** Keyboard, navigation bar or display cutout, whichever is higher. */
    private fun bottomInset(): Int =
      max(bottomOf(activity.window.decorView.rootWindowInsets), bottomOf(root.rootWindowInsets))

    private fun bottomOf(insets: WindowInsets?): Int {
      insets ?: return 0
      return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        insets.getInsets(
          WindowInsets.Type.ime() or WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout()
        ).bottom
      } else {
        // Includes the keyboard for an adjustResize Activity.
        @Suppress("DEPRECATION")
        insets.systemWindowInsetBottom
      }
    }

    private fun bottomPadding(inset: Int): Int = max(dp(16f), inset + dp(12f))

    /**
     * The window reaches the bottom of the screen and its bottom padding
     * keeps the pill above the keyboard / navigation bar, so a dismissed
     * toast slides off the screen (or behind the keyboard). When the inset
     * changes, the window is resized and the content is scrolled so the
     * pill glides to its new place instead of jumping.
     */
    fun followInsets() {
      if (!attached || !isBottom) return
      val inset = bottomInset()
      if (inset == appliedBottomInset) return
      appliedBottomInset = inset
      insetAnimator?.end()
      val newPadding = bottomPadding(inset)
      val delta = newPadding - root.paddingBottom
      if (delta == 0) return
      if (root.childCount == 0 || !ToastMotion.animationsEnabled) {
        setBottomPadding(newPadding)
        return
      }
      if (delta > 0) {
        // Grow the window now; draw the pill where it was and glide up.
        setBottomPadding(newPadding)
        root.scrollY = -delta
        animateScroll(-delta, 0) {}
      } else {
        // Glide down inside the current window, then shrink it.
        animateScroll(0, delta) {
          setBottomPadding(newPadding)
          root.scrollY = 0
        }
      }
    }

    private fun setBottomPadding(padding: Int) {
      root.setPadding(root.paddingLeft, root.paddingTop, root.paddingRight, padding)
    }

    private inline fun animateScroll(from: Int, to: Int, crossinline end: () -> Unit) {
      insetAnimator = ValueAnimator.ofInt(from, to).apply {
        duration = ToastMotion.INSET_MS
        interpolator = ToastMotion.standard
        addUpdateListener { root.scrollY = it.animatedValue as Int }
        addListener(object : AnimatorListenerAdapter() {
          override fun onAnimationEnd(animation: Animator) {
            if (insetAnimator === animation) insetAnimator = null
            end()
          }
        })
        start()
      }
    }

    private fun dp(value: Float): Int =
      TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, activity.resources.displayMetrics).toInt()
  }

  private fun hostOf(toast: ToastView): Host? = hosts.values.firstOrNull { it.root === toast.parent }

  private fun obtainHost(activity: Activity, position: ToastContent.Position): Host? {
    hosts[position]?.let { existing ->
      if (existing.activity === activity && existing.attached) return existing
      // Another Activity's window: drop it (the caller reports its toast).
      existing.root.removeAllViews()
      existing.detach()
      hosts.remove(position)
    }
    // A fresh window each time a toast appears at this edge, so it is
    // stacked above any Dialog that opened since the last toast.
    val created = Host(activity, position)
    if (!created.attach()) return null
    hosts[position] = created
    return created
  }

  private fun registerLifecycle(activity: Activity) {
    if (lifecycleRegistered) return
    lifecycleRegistered = true
    activity.application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
      override fun onActivityDestroyed(activity: Activity) {
        val gone = hosts.values.filter { it.activity === activity }
        for (host in gone) {
          current?.takeIf { it.parent === host.root }?.let {
            current = null
            stopTimer()
            sendDismiss(it, NativeToastDismissReason.UNAVAILABLE)
          }
          host.root.removeAllViews()
          host.detach()
          hosts.remove(host.position)
        }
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

  /** Translation that puts the toast just past its edge of the screen. */
  private fun offscreenY(toast: ToastView): Float {
    val overshoot = toast.height * 0.25f + 24f
    return if (toast.content.position == ToastContent.Position.BOTTOM) {
      val windowHeight = (toast.parent as? View)?.height ?: 0
      (windowHeight - toast.top) + overshoot
    } else {
      -(toast.top + toast.height + overshoot)
    }
  }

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

  /** A toast is already on screen at this edge: swap in place instead of sliding again. */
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

  private fun dismiss(toast: ToastView, reason: NativeToastDismissReason) {
    if (toast === current) {
      current = null
      stopTimer()
    }
    sendDismiss(toast, reason)
    slideOut(toast, fast = reason == NativeToastDismissReason.SWIPE)
  }

  private fun slideOut(toast: ToastView, fast: Boolean) {
    toast.isExiting = true
    unwire(toast)
    toast.isEnabled = false
    toast.animate().cancel()
    toast.animate()
      .withShadow(toast)
      .translationY(offscreenY(toast))
      .setDuration(if (fast) ToastMotion.EXIT_MS else ToastMotion.EXIT_MS + 50)
      .setInterpolator(ToastMotion.emphasizedAccelerate)
      .withEndAction { removeToast(toast) }
      .start()
  }

  private fun dismissCurrent(reason: NativeToastDismissReason) {
    current?.let { dismiss(it, reason) }
  }

  private fun removeToast(toast: View) {
    val root = toast.parent as? ViewGroup ?: return
    val host = hosts.values.firstOrNull { it.root === root }
    root.removeView(toast)
    if (host == null) return
    if (root.childCount == 0) {
      // The window is removed when no toast is left.
      host.detach()
      if (hosts[host.position] === host) hosts.remove(host.position)
    } else {
      host.fitWidth()
    }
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
    if (current?.isDragging == true) {
      // Resumed when the finger lifts.
      pausedRemaining = durationMs
      return
    }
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

  /**
   * The requested duration, stretched for accessibility: the user's
   * "Time to take action" setting (API 29+), and with TalkBack on at least
   * 5 s, or 10 s for a toast with an action. A loading toast's duration is a
   * safety timeout and is left alone.
   */
  private fun effectiveDuration(activity: Activity, content: ToastContent): Long {
    if (content.icon == ToastContent.Icon.SPINNER) return content.durationMs
    val manager = activity.getSystemService(AccessibilityManager::class.java) ?: return content.durationMs
    var duration = content.durationMs
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      var flags = AccessibilityManager.FLAG_CONTENT_TEXT
      if (content.icon != ToastContent.Icon.NONE || content.iconName != null) flags = flags or AccessibilityManager.FLAG_CONTENT_ICONS
      if (content.hasAction) flags = flags or AccessibilityManager.FLAG_CONTENT_CONTROLS
      val requested = duration.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
      duration = max(duration, manager.getRecommendedTimeoutMillis(requested, flags).toLong())
    }
    if (manager.isEnabled && manager.isTouchExplorationEnabled) {
      duration = max(duration, if (content.hasAction) 10_000L else 5_000L)
    }
    return duration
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

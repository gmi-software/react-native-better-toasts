package com.bettertoasts

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.text.Layout
import com.bettertoasts.ToastMotion.withShadow
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/** The pill: [icon] [title / message]. Material 3 colours and type scale. */
@SuppressLint("ViewConstructor")
internal class ToastView(
  context: Context,
  val content: ToastContent,
  maxWidthPx: Int,
  val isDark: Boolean,
) : LinearLayout(context) {
  /** Tap or swipe up. */
  var onDismissGesture: (() -> Unit)? = null
  /** `true` when a drag starts, `false` when it ends without dismissing. */
  var onDragStateChange: ((Boolean) -> Unit)? = null

  private val pillBackground = GradientDrawable()
  val maxCornerRadius = dp(28f)
  val surfaceColor: Int
  private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
  private var downRawY = 0f
  private var dragging = false
  private var velocityTracker: VelocityTracker? = null

  private object Palette {
    // Material 3 baseline, neutral surfaces so the toast fits any brand.
    const val SURFACE_LIGHT = 0xFFFFFFFF.toInt()
    const val SURFACE_DARK = 0xFF2B2B2F.toInt()
    const val ON_SURFACE_LIGHT = 0xFF1D1B20.toInt()
    const val ON_SURFACE_DARK = 0xFFE6E1E5.toInt()
    const val ON_SURFACE_VARIANT_LIGHT = 0xFF49454F.toInt()
    const val ON_SURFACE_VARIANT_DARK = 0xFFCAC4D0.toInt()
    const val OUTLINE_LIGHT = 0x14000000
    const val OUTLINE_DARK = 0x1FFFFFFF
    const val SUCCESS_LIGHT = 0xFF1E8E3E.toInt()
    const val SUCCESS_DARK = 0xFF81C995.toInt()
    const val ERROR_LIGHT = 0xFFB3261E.toInt()
    const val ERROR_DARK = 0xFFF2B8B5.toInt()
  }

  init {
    orientation = HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    minimumHeight = dp(48f).toInt()
    surfaceColor = if (isDark) Palette.SURFACE_DARK else Palette.SURFACE_LIGHT
    pillBackground.setColor(surfaceColor)
    pillBackground.setStroke(1, if (isDark) Palette.OUTLINE_DARK else Palette.OUTLINE_LIGHT)
    pillBackground.cornerRadius = maxCornerRadius
    background = pillBackground
    // API 28+: ToastShadowLayout draws the shadow. Older: elevation.
    if (!ToastShadowLayout.USE_CUSTOM_SHADOW) elevation = dp(6f)

    val icon = makeIcon()
    val start = dp(if (icon == null) 20f else 16f).toInt()
    val end = dp(20f).toInt()
    val vertical = dp(12f).toInt()
    setPadding(start, vertical, end, vertical)
    val iconSlot = icon?.let { dp(24f + 12f).toInt() } ?: 0
    val textWidth = maxWidthPx - start - end - iconSlot - 2

    if (icon != null) {
      addView(icon, LayoutParams(dp(24f).toInt(), dp(24f).toInt()).apply {
        marginEnd = dp(12f).toInt()
      })
    }

    val texts = LinearLayout(context).apply {
      orientation = VERTICAL
      gravity = if (icon == null) Gravity.CENTER_HORIZONTAL else Gravity.START
    }
    val title = makeText(
      text = content.title,
      sizeSp = 15f, maxSizeDp = 23f, medium = true,
      color = if (isDark) Palette.ON_SURFACE_DARK else Palette.ON_SURFACE_LIGHT,
      maxLines = TITLE_MAX_LINES, width = textWidth, centred = icon == null,
    )
    texts.addView(title)
    val message = content.message
    if (!message.isNullOrEmpty()) {
      texts.addView(
        makeText(
          text = message,
          sizeSp = 13f, maxSizeDp = 20f, medium = false,
          color = if (isDark) Palette.ON_SURFACE_VARIANT_DARK else Palette.ON_SURFACE_VARIANT_LIGHT,
          maxLines = MESSAGE_MAX_LINES, width = textWidth, centred = icon == null,
        ),
        LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
          topMargin = dp(2f).toInt()
        },
      )
    }
    addView(texts, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

    contentDescription = content.accessibilityText
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    if (content.isDismissible) {
      isClickable = true
      setOnClickListener { onDismissGesture?.invoke() }
    } else {
      isClickable = false
      isFocusable = false
    }
  }

  private fun makeIcon(): View? = when (content.icon) {
    ToastContent.Icon.NONE -> null
    ToastContent.Icon.SPINNER -> ProgressBar(context).apply {
      isIndeterminate = true
      indeterminateTintList = ColorStateList.valueOf(
        if (isDark) Palette.ON_SURFACE_VARIANT_DARK else Palette.ON_SURFACE_VARIANT_LIGHT
      )
      importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    ToastContent.Icon.SUCCESS, ToastContent.Icon.ERROR -> ImageView(context).apply {
      val success = content.icon == ToastContent.Icon.SUCCESS
      setImageResource(if (success) R.drawable.better_toasts_ic_success else R.drawable.better_toasts_ic_error)
      imageTintList = ColorStateList.valueOf(
        when {
          success && isDark -> Palette.SUCCESS_DARK
          success -> Palette.SUCCESS_LIGHT
          isDark -> Palette.ERROR_DARK
          else -> Palette.ERROR_LIGHT
        }
      )
      importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
  }

  private fun makeText(
    text: String,
    sizeSp: Float,
    maxSizeDp: Float,
    medium: Boolean,
    color: Int,
    maxLines: Int,
    width: Int,
    centred: Boolean,
  ): TextView = TextView(context).apply {
    // Follows the system font size, capped so huge sizes still fit the pill.
    val sizePx = min(
      TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics),
      dp(maxSizeDp),
    )
    setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
    typeface = if (medium) Typeface.create("sans-serif-medium", Typeface.NORMAL) else Typeface.DEFAULT
    setTextColor(color)
    includeFontPadding = false
    setLineSpacing(0f, 1.1f)
    this.maxLines = maxLines
    ellipsize = TextUtils.TruncateAt.END
    breakStrategy = Layout.BREAK_STRATEGY_HIGH_QUALITY
    hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE
    gravity = if (centred) Gravity.CENTER_HORIZONTAL else Gravity.START
    textAlignment = if (centred) TEXT_ALIGNMENT_CENTER else TEXT_ALIGNMENT_VIEW_START
    maxWidth = width
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    setText(ToastTextFitter.fit(text, paint, width, maxLines))
  }

  override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
    super.onSizeChanged(w, h, oldw, oldh)
    pillBackground.cornerRadius = min(h / 2f, maxCornerRadius)
  }

  // Tap closes; drag follows the finger, swipe up closes.
  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    if (!content.isDismissible) return false
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        downRawY = event.rawY
        dragging = false
        velocityTracker?.recycle()
        velocityTracker = VelocityTracker.obtain().also { it.addMovement(event) }
        return true
      }
      MotionEvent.ACTION_MOVE -> {
        velocityTracker?.addMovement(event)
        val dy = event.rawY - downRawY
        if (!dragging && abs(dy) > touchSlop) {
          dragging = true
          parent?.requestDisallowInterceptTouchEvent(true)
          onDragStateChange?.invoke(true)
        }
        if (dragging) {
          translationY = if (dy < 0) dy else dy.pow(0.7f)
          (parent as? View)?.invalidate()
        }
        return true
      }
      MotionEvent.ACTION_UP -> {
        velocityTracker?.addMovement(event)
        velocityTracker?.computeCurrentVelocity(1000)
        val velocity = velocityTracker?.yVelocity ?: 0f
        velocityTracker?.recycle()
        velocityTracker = null
        if (!dragging) {
          performClick()
        } else if (translationY < -height * 0.3f || velocity < -dp(600f)) {
          onDismissGesture?.invoke()
        } else {
          settle()
        }
        dragging = false
        return true
      }
      MotionEvent.ACTION_CANCEL -> {
        velocityTracker?.recycle()
        velocityTracker = null
        if (dragging) settle()
        dragging = false
        return true
      }
    }
    return super.onTouchEvent(event)
  }

  private fun settle() {
    animate().withShadow(this).translationY(0f).setDuration(250).setInterpolator(ToastMotion.emphasizedDecelerate).start()
    onDragStateChange?.invoke(false)
  }

  private fun dp(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

  companion object {
    const val TITLE_MAX_LINES = 2
    const val MESSAGE_MAX_LINES = 3
  }
}

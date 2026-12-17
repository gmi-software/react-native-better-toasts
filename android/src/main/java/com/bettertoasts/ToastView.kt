package com.bettertoasts

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.Layout
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.bettertoasts.ToastMotion.withShadow
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign

/**
 * The pill: [icon] [title / message] [action]. Material 3 colours and type scale.
 *
 * The pill draws its own rounded surface ([visualRect]) and holds one row of
 * content. [update] swaps the row in place: the old row fades out, the new
 * one fades in, and the surface morphs from the old size to the new one, so
 * an updated toast never slides out and back in.
 */
@SuppressLint("ViewConstructor")
internal class ToastView(
  context: Context,
  content: ToastContent,
  maxWidthPx: Int,
  isDark: Boolean,
) : FrameLayout(context) {
  var content: ToastContent = content
    private set
  var isDark: Boolean = isDark
    private set

  /** Set once the dismiss event for this toast was sent. */
  var dismissSent = false
  /** Leaving the screen; no longer moved by the keyboard. */
  var isExiting = false

  /** Tap on the pill (not on the action). */
  var onTap: (() -> Unit)? = null
  /** Swiped towards its edge. */
  var onSwipe: (() -> Unit)? = null
  var onAction: (() -> Unit)? = null
  /** `true` when a drag starts, `false` when it ends without dismissing. */
  var onDragStateChange: ((Boolean) -> Unit)? = null
  /** An in-place update finished its size change. */
  var onMorphEnd: (() -> Unit)? = null

  val maxCornerRadius = dp(28f)
  var surfaceColor: Int = 0
    private set

  /** The visible pill in local coordinates. Equals the bounds except while morphing. */
  val visualRect = RectF()
  val cornerRadius: Float
    get() = min(visualRect.height() / 2f, maxCornerRadius)

  /** Window width this toast needs, including a size change in progress. */
  val requiredWidth: Int
    get() = if (morph != null) max(measuredWidth, ceil(morphFrom.width()).toInt()) else measuredWidth

  private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
  private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = 1f
  }
  private val strokeRect = RectF()
  private var row: LinearLayout
  private var rowIcon: View? = null
  private var outgoing: View? = null
  private var outgoingAlpha = 1f
  private var morph: ValueAnimator? = null
  private val morphFrom = RectF()
  private val morphTo = RectF()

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
    // Material 3 baseline primary: the action color when the theme has none.
    const val PRIMARY_LIGHT = 0xFF6750A4.toInt()
    const val PRIMARY_DARK = 0xFFD0BCFF.toInt()
  }

  init {
    // Rows are clipped to the visible surface by dispatchDraw, not to the
    // bounds: while shrinking, the old row is still wider than the view.
    clipChildren = false
    clipToPadding = false
    setWillNotDraw(false)
    // API 28+: ToastShadowLayout draws the shadow. Older: elevation.
    if (!ToastShadowLayout.USE_CUSTOM_SHADOW) {
      elevation = dp(6f)
      outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
          val r = visualRect
          outline.setRoundRect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt(), cornerRadius)
        }
      }
    }
    applyColors()
    row = buildRow(content, maxWidthPx)
    addView(row)
    applyContentState()
  }

  // region Content

  /**
   * Shows [content] in place of the current content and measures the view at
   * its new size. Returns `true` when the surface morphs to that size over
   * [ToastMotion.MORPH_MS] ([onMorphEnd] follows), `false` when it switched
   * at once (animations off).
   */
  fun update(content: ToastContent, maxWidthPx: Int, isDark: Boolean): Boolean {
    val oldWidth = measuredWidth
    val oldHeight = measuredHeight
    val from = RectF(visualRect)
    val iconChanged = iconKey(this.content) != iconKey(content)
    morph?.let {
      it.removeAllListeners()
      it.removeAllUpdateListeners()
      it.cancel()
    }
    morph = null
    outgoing?.let { removeView(it) }
    outgoing = null

    val old = row
    this.content = content
    this.isDark = isDark
    applyColors()
    row = buildRow(content, maxWidthPx)
    addView(row)
    applyContentState()

    val animated = ToastMotion.animationsEnabled && oldWidth > 0 && oldHeight > 0
    if (animated) {
      old.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
      disableTouches(old)
      outgoing = old
      outgoingAlpha = old.alpha
    } else {
      removeView(old)
    }

    measure(
      MeasureSpec.makeMeasureSpec(maxWidthPx, MeasureSpec.AT_MOST),
      MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
    )
    val newWidth = measuredWidth
    val newHeight = measuredHeight
    if (!animated) {
      visualRect.set(0f, 0f, newWidth.toFloat(), newHeight.toFloat())
      requestLayout()
      invalidateSurface()
      return false
    }
    // The pill stays centred horizontally and attached to its edge, so the
    // old surface sits at this offset in the new layout.
    val dx = (newWidth - oldWidth) / 2f
    val dy = if (content.position == ToastContent.Position.BOTTOM) (newHeight - oldHeight).toFloat() else 0f
    morphFrom.set(from)
    morphFrom.offset(dx, dy)
    morphTo.set(0f, 0f, newWidth.toFloat(), newHeight.toFloat())

    val newIcon = if (iconChanged) rowIcon else null
    val animator = ValueAnimator.ofFloat(0f, 1f).apply {
      duration = ToastMotion.MORPH_MS
      interpolator = ToastMotion.standard
      addUpdateListener { applyMorph(it.animatedValue as Float, newIcon) }
      addListener(object : AnimatorListenerAdapter() {
        override fun onAnimationEnd(animation: Animator) {
          if (morph === animation) finishMorph()
        }
      })
    }
    morph = animator
    applyMorph(0f, newIcon)
    animator.start()
    requestLayout()
    return true
  }

  private fun applyMorph(fraction: Float, newIcon: View?) {
    lerp(morphFrom, morphTo, fraction, visualRect)
    placeRow(row)
    row.alpha = ((fraction - 0.2f) / 0.6f).coerceIn(0f, 1f)
    newIcon?.let {
      val scale = 0.6f + 0.4f * ToastMotion.emphasizedDecelerate.getInterpolation(((fraction - 0.15f) / 0.85f).coerceIn(0f, 1f))
      it.scaleX = scale
      it.scaleY = scale
    }
    outgoing?.let {
      placeRow(it)
      it.alpha = outgoingAlpha * (1f - (fraction / 0.35f).coerceIn(0f, 1f))
    }
    invalidateSurface()
  }

  private fun finishMorph() {
    morph = null
    outgoing?.let { removeView(it) }
    outgoing = null
    row.translationX = 0f
    row.translationY = 0f
    row.alpha = 1f
    rowIcon?.scaleX = 1f
    rowIcon?.scaleY = 1f
    visualRect.set(0f, 0f, width.toFloat(), height.toFloat())
    invalidateSurface()
    onMorphEnd?.invoke()
  }

  /** Keeps a row attached to the start edge and vertical centre of the morphing surface. */
  private fun placeRow(view: View) {
    val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
    view.translationX = if (rtl) visualRect.right - view.measuredWidth else visualRect.left
    view.translationY = visualRect.centerY() - view.measuredHeight / 2f
  }

  private fun lerp(from: RectF, to: RectF, t: Float, out: RectF) {
    out.set(
      from.left + (to.left - from.left) * t,
      from.top + (to.top - from.top) * t,
      from.right + (to.right - from.right) * t,
      from.bottom + (to.bottom - from.bottom) * t,
    )
  }

  private fun invalidateSurface() {
    invalidate()
    if (!ToastShadowLayout.USE_CUSTOM_SHADOW) invalidateOutline()
    (parent as? View)?.invalidate()
  }

  private fun disableTouches(view: View) {
    view.isClickable = false
    view.setOnClickListener(null)
    if (view is ViewGroup) for (i in 0 until view.childCount) disableTouches(view.getChildAt(i))
  }

  private fun iconKey(content: ToastContent) = Triple(content.icon, content.iconName, content.tint)

  private fun applyColors() {
    surfaceColor = if (isDark) Palette.SURFACE_DARK else Palette.SURFACE_LIGHT
    fillPaint.color = surfaceColor
    strokePaint.color = if (isDark) Palette.OUTLINE_DARK else Palette.OUTLINE_LIGHT
  }

  private fun applyContentState() {
    contentDescription = content.accessibilityText
    importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    if (content.isDismissible) {
      setOnClickListener { onTap?.invoke() }
      isFocusable = true
    } else {
      setOnClickListener(null)
      isClickable = false
      isFocusable = false
    }
  }

  private fun buildRow(content: ToastContent, maxWidthPx: Int): LinearLayout {
    val row = LinearLayout(context).apply {
      orientation = LinearLayout.HORIZONTAL
      gravity = Gravity.CENTER_VERTICAL
      minimumHeight = dp(48f).toInt()
    }
    val icon = makeIcon(content)
    val action = makeAction(content, maxWidthPx)
    val start = dp(if (icon == null) 20f else 16f).toInt()
    val end = dp(if (action == null) 20f else 8f).toInt()
    val vertical = dp(12f).toInt()
    row.setPadding(start, vertical, end, vertical)
    val iconSlot = icon?.let { dp(24f + 12f).toInt() } ?: 0
    val actionGap = dp(8f).toInt()
    val actionSlot = action?.let {
      it.measure(
        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        MeasureSpec.makeMeasureSpec(dp(48f).toInt(), MeasureSpec.EXACTLY),
      )
      it.measuredWidth + actionGap
    } ?: 0
    // The text column gets what the icon and the action leave.
    val textWidth = maxWidthPx - start - end - iconSlot - actionSlot - 2
    val centred = icon == null && action == null

    rowIcon = icon
    if (icon != null) {
      row.addView(icon, LinearLayout.LayoutParams(dp(24f).toInt(), dp(24f).toInt()).apply {
        marginEnd = dp(12f).toInt()
      })
    }

    val texts = LinearLayout(context).apply {
      orientation = LinearLayout.VERTICAL
      gravity = if (centred) Gravity.CENTER_HORIZONTAL else Gravity.START
    }
    // Explicit WRAP_CONTENT: a vertical LinearLayout's default is MATCH_PARENT,
    // which made the column as wide as the message and squeezed a longer title.
    texts.addView(
      makeText(
        text = content.title,
        sizeSp = 15f, maxSizeDp = 23f, medium = true,
        color = if (isDark) Palette.ON_SURFACE_DARK else Palette.ON_SURFACE_LIGHT,
        maxLines = TITLE_MAX_LINES, width = textWidth, centred = centred,
      ),
      LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT),
    )
    val message = content.message
    if (!message.isNullOrEmpty()) {
      texts.addView(
        makeText(
          text = message,
          sizeSp = 13f, maxSizeDp = 20f, medium = false,
          color = if (isDark) Palette.ON_SURFACE_VARIANT_DARK else Palette.ON_SURFACE_VARIANT_LIGHT,
          maxLines = MESSAGE_MAX_LINES, width = textWidth, centred = centred,
        ),
        LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
          topMargin = dp(2f).toInt()
        },
      )
    }
    row.addView(texts, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))

    if (action != null) {
      // A 48 dp touch target that reaches into the row's vertical padding,
      // so a one-line toast stays 48 dp tall.
      row.addView(action, LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, dp(48f).toInt()).apply {
        marginStart = actionGap
        topMargin = -vertical
        bottomMargin = -vertical
      })
    }
    return row
  }

  private fun makeIcon(content: ToastContent): View? {
    if (content.icon == ToastContent.Icon.SPINNER) {
      return ProgressBar(context).apply {
        isIndeterminate = true
        indeterminateTintList = ColorStateList.valueOf(
          content.tint ?: if (isDark) Palette.ON_SURFACE_VARIANT_DARK else Palette.ON_SURFACE_VARIANT_LIGHT
        )
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
      }
    }
    val custom = content.iconName?.let { resolveDrawable(context, it) } ?: 0
    val resource = when {
      custom != 0 -> custom
      content.icon == ToastContent.Icon.SUCCESS -> R.drawable.better_toasts_ic_success
      content.icon == ToastContent.Icon.ERROR -> R.drawable.better_toasts_ic_error
      else -> return null
    }
    val presetColor = when (content.icon) {
      ToastContent.Icon.SUCCESS -> if (isDark) Palette.SUCCESS_DARK else Palette.SUCCESS_LIGHT
      ToastContent.Icon.ERROR -> if (isDark) Palette.ERROR_DARK else Palette.ERROR_LIGHT
      else -> if (isDark) Palette.ON_SURFACE_DARK else Palette.ON_SURFACE_LIGHT
    }
    return ImageView(context).apply {
      setImageResource(resource)
      scaleType = ImageView.ScaleType.FIT_CENTER
      // Template rendering: the drawable's shape in one color.
      imageTintList = ColorStateList.valueOf(content.tint ?: presetColor)
      importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
  }

  private fun makeAction(content: ToastContent, maxWidthPx: Int): Button? {
    val label = content.actionLabel?.takeIf { it.isNotBlank() } ?: return null
    val color = content.tint ?: actionColor()
    return Button(context).apply {
      text = label
      isAllCaps = false
      isSingleLine = true
      ellipsize = TextUtils.TruncateAt.END
      maxWidth = (maxWidthPx * 0.4f).toInt()
      gravity = Gravity.CENTER
      includeFontPadding = false
      val sizePx = min(
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14f, resources.displayMetrics),
        dp(21f),
      )
      setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx)
      typeface = semibold()
      setTextColor(color)
      // Button brings a themed background, elevation and minimum sizes.
      stateListAnimator = null
      elevation = 0f
      minWidth = dp(48f).toInt()
      minimumWidth = dp(48f).toInt()
      minHeight = dp(48f).toInt()
      minimumHeight = dp(48f).toInt()
      val horizontal = dp(12f).toInt()
      setPadding(horizontal, 0, horizontal, 0)
      // Material 3 text button: a 40 dp pill ripple inside the 48 dp target.
      val mask = GradientDrawable().apply {
        cornerRadius = dp(20f)
        setColor(Color.WHITE)
      }
      background = RippleDrawable(
        ColorStateList.valueOf(Color.argb(0x29, Color.red(color), Color.green(color), Color.blue(color))),
        null,
        InsetDrawable(mask, 0, dp(4f).toInt(), 0, dp(4f).toInt()),
      )
      isFocusable = true
      importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
      setOnClickListener { onAction?.invoke() }
    }
  }

  /**
   * The app's brand color, readable on the surface: `colorPrimary` first
   * (what Expo and most apps set), then `colorAccent`.
   */
  private fun actionColor(): Int {
    val fallback = if (isDark) Palette.PRIMARY_DARK else Palette.PRIMARY_LIGHT
    val accent = themeColor(android.R.attr.colorPrimary) ?: themeColor(android.R.attr.colorAccent) ?: return fallback
    return ToastColorMath.readable(accent, surfaceColor)
  }

  private fun themeColor(attr: Int): Int? {
    val value = TypedValue()
    if (!context.theme.resolveAttribute(attr, value, true)) return null
    if (value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) return value.data
    if (value.resourceId != 0) {
      return try {
        context.getColorStateList(value.resourceId).defaultColor
      } catch (e: Exception) {
        null
      }
    }
    return null
  }

  private fun semibold(): Typeface =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Typeface.create(Typeface.DEFAULT, 600, false)
    else Typeface.create("sans-serif-medium", Typeface.NORMAL)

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

  // endregion

  // region Layout and drawing

  /** The pill is as large as its current row; a row that is fading out keeps its own size. */
  override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
    val old = outgoing
    for (i in 0 until childCount) {
      val child = getChildAt(i)
      if (child === old && child.measuredWidth > 0) {
        child.measure(
          MeasureSpec.makeMeasureSpec(child.measuredWidth, MeasureSpec.EXACTLY),
          MeasureSpec.makeMeasureSpec(child.measuredHeight, MeasureSpec.EXACTLY),
        )
      } else {
        child.measure(widthMeasureSpec, heightMeasureSpec)
      }
    }
    setMeasuredDimension(row.measuredWidth, row.measuredHeight)
  }

  override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
    for (i in 0 until childCount) {
      val child = getChildAt(i)
      child.layout(0, 0, child.measuredWidth, child.measuredHeight)
    }
    if (morph == null) {
      visualRect.set(0f, 0f, (right - left).toFloat(), (bottom - top).toFloat())
      if (!ToastShadowLayout.USE_CUSTOM_SHADOW) invalidateOutline()
    }
  }

  override fun dispatchDraw(canvas: Canvas) {
    val radius = cornerRadius
    canvas.drawRoundRect(visualRect, radius, radius, fillPaint)
    val inset = strokePaint.strokeWidth / 2f
    strokeRect.set(visualRect)
    strokeRect.inset(inset, inset)
    canvas.drawRoundRect(strokeRect, radius - inset, radius - inset, strokePaint)
    val save = canvas.save()
    canvas.clipRect(visualRect)
    super.dispatchDraw(canvas)
    canvas.restoreToCount(save)
  }

  override fun onDetachedFromWindow() {
    super.onDetachedFromWindow()
    morph?.let {
      it.removeAllListeners()
      it.removeAllUpdateListeners()
      it.cancel()
    }
    morph = null
  }

  // endregion

  // region Touch

  /** +1 when the toast leaves downwards (bottom), -1 upwards (top). */
  private val edge: Float
    get() = if (content.position == ToastContent.Position.BOTTOM) 1f else -1f

  /** A vertical drag that starts on the action button still moves the pill. */
  override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
    if (!content.isDismissible) return false
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> downRawY = event.rawY
      MotionEvent.ACTION_MOVE -> if (abs(event.rawY - downRawY) > touchSlop) return true
    }
    return false
  }

  // Tap closes; drag follows the finger, swipe towards the edge closes.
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
        val tracker = velocityTracker ?: VelocityTracker.obtain().also { velocityTracker = it }
        tracker.addMovement(event)
        val dy = event.rawY - downRawY
        if (!dragging && abs(dy) > touchSlop) {
          dragging = true
          parent?.requestDisallowInterceptTouchEvent(true)
          onDragStateChange?.invoke(true)
        }
        if (dragging) {
          // Free towards the edge, resisting away from it.
          translationY = if (dy * edge >= 0) dy else sign(dy) * abs(dy).pow(0.7f)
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
        } else if (translationY * edge > height * 0.3f || velocity * edge > dp(600f)) {
          onSwipe?.invoke()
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

  val isDragging: Boolean
    get() = dragging

  private fun settle() {
    // Clear the drag first: the presenter only resumes the timer when no
    // drag is in progress.
    dragging = false
    animate().withShadow(this).translationY(0f).setDuration(250).setInterpolator(ToastMotion.emphasizedDecelerate).start()
    onDragStateChange?.invoke(false)
  }

  // endregion

  private fun dp(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

  companion object {
    private const val TAG = "BetterToasts"
    const val TITLE_MAX_LINES = 2
    const val MESSAGE_MAX_LINES = 3
    private val warnedIcons = HashSet<String>()

    /** App drawable first, then the `android` package (e.g. `star_big_on`). 0 when missing. */
    @SuppressLint("DiscouragedApi")
    fun resolveDrawable(context: Context, name: String): Int {
      val resources = context.resources
      val id = resources.getIdentifier(name, "drawable", context.packageName).takeIf { it != 0 }
        ?: resources.getIdentifier(name, "drawable", "android")
      if (id == 0 && warnedIcons.add(name)) {
        Log.w(TAG, "Drawable \"$name\" not found, showing the preset icon instead")
      }
      return id
    }
  }
}

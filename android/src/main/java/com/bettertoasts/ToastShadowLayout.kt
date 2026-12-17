package com.bettertoasts

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.util.TypedValue
import android.widget.FrameLayout

/**
 * Root of the toast window. Draws a soft shadow behind every [ToastView].
 *
 * Elevation shadows depend on the light position and theme values and are
 * barely visible for a view at the very top of the screen, so on API 28+
 * (where shadow layers are hardware accelerated) we draw our own.
 */
@SuppressLint("ViewConstructor")
internal class ToastShadowLayout(context: Context) : FrameLayout(context) {
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val blur = dp(14f)
  private val offsetY = dp(4f)

  init {
    clipChildren = false
    clipToPadding = false
    setWillNotDraw(false)
  }

  override fun dispatchDraw(canvas: Canvas) {
    if (USE_CUSTOM_SHADOW) {
      for (i in 0 until childCount) {
        val toast = getChildAt(i) as? ToastView ?: continue
        val rect = toast.visualRect
        if (toast.visibility != VISIBLE || toast.alpha <= 0f || rect.isEmpty) continue
        val radius = toast.cornerRadius
        val shadowAlpha = if (toast.isDark) 0.5f else 0.16f
        paint.color = toast.surfaceColor
        paint.alpha = (255 * toast.alpha).toInt()
        paint.setShadowLayer(
          blur, 0f, offsetY,
          android.graphics.Color.argb((255 * shadowAlpha * toast.alpha).toInt(), 0, 0, 0),
        )
        canvas.save()
        canvas.translate(toast.left + toast.translationX, toast.top + toast.translationY)
        canvas.scale(toast.scaleX, toast.scaleY, toast.pivotX, toast.pivotY)
        // Inset by a pixel so the fill never peeks out from under the pill.
        // The visible surface differs from the bounds while an update morphs.
        canvas.drawRoundRect(rect.left + 1f, rect.top + 1f, rect.right - 1f, rect.bottom - 1f, radius, radius, paint)
        canvas.restore()
      }
    }
    super.dispatchDraw(canvas)
  }

  private fun dp(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

  companion object {
    val USE_CUSTOM_SHADOW = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
  }
}

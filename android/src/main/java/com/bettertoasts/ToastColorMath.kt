package com.bettertoasts

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Color helpers with no android.* API, unit tested on the JVM.
 * Colors are ARGB ints (`0xAARRGGBB`), like `android.graphics.Color`.
 */
internal object ToastColorMath {
  private const val UINT32_MAX = 4_294_967_295.0
  private const val WHITE = 0xFFFFFFFF.toInt()
  private const val BLACK = 0xFF000000.toInt()

  /**
   * A color sent from JS as a 32-bit ARGB number. JS may send it unsigned
   * (`0xFF007AFF`) or as a signed 32-bit integer (`processColor` on Android),
   * so both are accepted. `null` for anything that is not a 32-bit integer.
   */
  fun argb(value: Double): Int? {
    if (value.isNaN() || value.isInfinite() || value != Math.rint(value)) return null
    if (value < Int.MIN_VALUE.toDouble() || value > UINT32_MAX) return null
    return value.toLong().toInt()
  }

  /** WCAG relative luminance, alpha ignored. */
  fun luminance(color: Int): Double {
    fun channel(shift: Int): Double {
      val c = ((color shr shift) and 0xFF) / 255.0
      return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
  }

  /** WCAG contrast ratio, 1…21. */
  fun contrast(a: Int, b: Int): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
  }

  /** Opaque mix of [from] and [to]; `fraction` 0 is [from], 1 is [to]. */
  fun blend(from: Int, to: Int, fraction: Double): Int {
    fun mix(shift: Int): Int {
      val a = (from shr shift) and 0xFF
      val b = (to shr shift) and 0xFF
      return (a + (b - a) * fraction + 0.5).toInt().coerceIn(0, 255)
    }
    return BLACK or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
  }

  /**
   * [color] made opaque, or moved towards white (on dark backgrounds) or
   * black (on light ones) just enough to reach [minContrast] against
   * [background]. Keeps the hue of a brand color that is too dark for dark
   * mode instead of swapping it for an unrelated one.
   */
  fun readable(color: Int, background: Int, minContrast: Double = 4.5): Int {
    val opaque = color or BLACK
    if (contrast(opaque, background) >= minContrast) return opaque
    val target = if (luminance(background) < 0.5) WHITE else BLACK
    for (step in 1..20) {
      val candidate = blend(opaque, target, step / 20.0)
      if (contrast(candidate, background) >= minContrast) return candidate
    }
    return target
  }
}

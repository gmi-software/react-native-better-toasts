package com.bettertoasts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToastColorMathTest {
  @Test
  fun acceptsUnsignedArgb() {
    assertEquals(0xFF007AFF.toInt(), ToastColorMath.argb(0xFF007AFF.toDouble()))
    assertEquals(0xFFFFFFFF.toInt(), ToastColorMath.argb(4_294_967_295.0))
    assertEquals(0, ToastColorMath.argb(0.0))
  }

  @Test
  fun acceptsSignedArgb() {
    // processColor on Android sends ARGB as a signed 32-bit integer.
    assertEquals(0xFF007AFF.toInt(), ToastColorMath.argb(0xFF007AFF.toInt().toDouble()))
    assertEquals(Int.MIN_VALUE, ToastColorMath.argb(Int.MIN_VALUE.toDouble()))
  }

  @Test
  fun rejectsValuesThatAreNotColors() {
    assertNull(ToastColorMath.argb(1.5))
    assertNull(ToastColorMath.argb(Double.NaN))
    assertNull(ToastColorMath.argb(Double.POSITIVE_INFINITY))
    assertNull(ToastColorMath.argb(4_294_967_296.0))
    assertNull(ToastColorMath.argb(Int.MIN_VALUE.toDouble() - 1))
  }

  @Test
  fun contrastOfBlackAndWhiteIs21() {
    assertEquals(21.0, ToastColorMath.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
    assertEquals(1.0, ToastColorMath.contrast(0xFF336699.toInt(), 0xFF336699.toInt()), 0.0001)
  }

  @Test
  fun readableColorIsKept() {
    val navy = 0xFF023C69.toInt()
    assertEquals(navy, ToastColorMath.readable(navy, 0xFFFFFFFF.toInt()))
  }

  @Test
  fun darkAccentIsLightenedOnDarkSurface() {
    val navy = 0xFF023C69.toInt()
    val surface = 0xFF2B2B2F.toInt()
    val result = ToastColorMath.readable(navy, surface)
    assertTrue(ToastColorMath.contrast(result, surface) >= 4.5)
    // Still bluish, not plain white.
    val red = (result shr 16) and 0xFF
    val blue = result and 0xFF
    assertTrue("blue $blue > red $red", blue > red)
  }

  @Test
  fun lightAccentIsDarkenedOnLightSurface() {
    val yellow = 0xFFFFEB3B.toInt()
    val surface = 0xFFFFFFFF.toInt()
    val result = ToastColorMath.readable(yellow, surface)
    assertTrue(ToastColorMath.contrast(result, surface) >= 4.5)
  }

  @Test
  fun readableColorIsOpaque() {
    val translucent = 0x80023C69.toInt()
    assertEquals(0xFF, (ToastColorMath.readable(translucent, 0xFFFFFFFF.toInt()) ushr 24) and 0xFF)
  }
}

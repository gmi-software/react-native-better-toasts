package com.bettertoasts

import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/**
 * Shortens text so it fits in `maxLines` without cutting a word in half.
 * TextView's own ellipsis cuts mid-word; we drop whole words and add "…".
 * The word-boundary search lives in [ToastTextTrimming]; this file measures.
 */
internal object ToastTextFitter {
  fun fit(text: String, paint: TextPaint, width: Int, maxLines: Int): String {
    if (width <= 0 || maxLines <= 0) return text
    return ToastTextTrimming.trim(text) { fits(it, paint, width, maxLines) }
  }

  fun fits(text: String, paint: TextPaint, width: Int, maxLines: Int): Boolean =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
      .setAlignment(Layout.Alignment.ALIGN_NORMAL)
      .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
      .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
      .setIncludePad(false)
      .build()
      .lineCount <= maxLines
}

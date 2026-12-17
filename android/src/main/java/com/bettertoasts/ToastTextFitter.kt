package com.bettertoasts

import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/**
 * Shortens text so it fits in `maxLines` without cutting a word in half.
 * TextView's own ellipsis cuts mid-word; we drop whole words and add "…".
 */
internal object ToastTextFitter {
  private const val ELLIPSIS = "…"
  private const val TRIM = ",;:-–—"

  fun fit(text: String, paint: TextPaint, width: Int, maxLines: Int): String {
    if (width <= 0 || maxLines <= 0 || fits(text, paint, width, maxLines)) return text
    // Candidate cut points: the end of every word.
    val cuts = ArrayList<Int>()
    for (i in 1 until text.length) {
      if (text[i].isWhitespace() && !text[i - 1].isWhitespace()) cuts.add(i)
    }
    var low = 0
    var high = cuts.size - 1
    var best: String? = null
    while (low <= high) {
      val mid = (low + high) / 2
      val candidate = truncated(text, cuts[mid])
      if (fits(candidate, paint, width, maxLines)) {
        best = candidate
        low = mid + 1
      } else {
        high = mid - 1
      }
    }
    // A single word wider than the toast: let TextView ellipsize it.
    return best ?: text
  }

  fun truncated(text: String, cut: Int): String =
    text.substring(0, cut).trimEnd { it.isWhitespace() || TRIM.indexOf(it) >= 0 } + ELLIPSIS

  fun fits(text: String, paint: TextPaint, width: Int, maxLines: Int): Boolean =
    StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
      .setAlignment(Layout.Alignment.ALIGN_NORMAL)
      .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
      .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
      .setIncludePad(false)
      .build()
      .lineCount <= maxLines
}

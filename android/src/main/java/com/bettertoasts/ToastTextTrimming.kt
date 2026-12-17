package com.bettertoasts

/**
 * The platform-free part of text fitting: picks the longest prefix that ends
 * at a word boundary and still fits once "…" is added. Measuring is left to
 * the caller (`fits`), so this file uses no android.* API and is unit tested
 * on the JVM (`testDebugUnitTest`).
 */
internal object ToastTextTrimming {
  const val ELLIPSIS = "…"

  /** Dropped from the end of a cut prefix before the ellipsis is added. */
  const val TRAILING_PUNCTUATION = ",;:-–—"

  /**
   * Returns [text] if it fits, otherwise the longest whole-word prefix plus
   * "…" that fits. A single word that is too long comes back unchanged, so
   * the TextView's own ellipsis can handle it.
   */
  fun trim(text: String, fits: (String) -> Boolean): String {
    if (fits(text)) return text
    val cuts = wordEnds(text)
    // Binary search for the longest prefix of whole words that fits.
    // `fits` is monotonic in the number of words, which makes this valid.
    var low = 0
    var high = cuts.size - 1
    var best: String? = null
    while (low <= high) {
      val mid = (low + high) / 2
      val candidate = truncated(text, cuts[mid])
      if (fits(candidate)) {
        best = candidate
        low = mid + 1
      } else {
        high = mid - 1
      }
    }
    // A prefix made only of punctuation ("— …") says nothing; let the
    // TextView ellipsize the original instead.
    return best?.takeIf { it != ELLIPSIS } ?: text
  }

  /**
   * Candidate cut points: the index right after every word that is followed
   * by whitespace. The last word is not a candidate (that would be the whole
   * text, which does not fit).
   */
  fun wordEnds(text: String): List<Int> {
    val cuts = ArrayList<Int>()
    var previousWasSpace = true
    for (i in text.indices) {
      val isSpace = text[i].isWhitespace()
      if (isSpace && !previousWasSpace) cuts.add(i)
      previousWasSpace = isSpace
    }
    return cuts
  }

  /** The prefix up to [cut], without trailing whitespace and punctuation, plus "…". */
  fun truncated(text: String, cut: Int): String =
    text.substring(0, cut).trimEnd { it.isWhitespace() || TRAILING_PUNCTUATION.indexOf(it) >= 0 } + ELLIPSIS
}

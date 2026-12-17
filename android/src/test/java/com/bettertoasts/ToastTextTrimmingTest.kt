package com.bettertoasts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToastTextTrimmingTest {
  /** Stands in for StaticLayout: text fits when it has at most [max] characters. */
  private fun maxLength(max: Int): (String) -> Boolean = { it.length <= max }

  @Test
  fun shortTextIsUntouched() {
    assertEquals("Saved", ToastTextTrimming.trim("Saved", maxLength(20)))
  }

  @Test
  fun textThatFitsExactlyIsUntouched() {
    val text = "Twenty characters ok"
    assertEquals(20, text.length)
    assertEquals(text, ToastTextTrimming.trim(text, maxLength(20)))
  }

  @Test
  fun cutsAtWordBoundary() {
    val result = ToastTextTrimming.trim("The quick brown fox jumps over the lazy dog", maxLength(20))
    assertEquals("The quick brown fox…", result)
  }

  @Test
  fun takesTheLongestPrefixThatFits() {
    val text = "one two three four five six seven eight nine ten"
    for (max in 5..text.length - 1) {
      val result = ToastTextTrimming.trim(text, maxLength(max))
      assertTrue("fits at $max: $result", result.length <= max)
      // One more word would not fit.
      val words = result.removeSuffix("…").split(' ').size
      val longer = text.split(' ').take(words + 1).joinToString(" ") + "…"
      assertTrue("longest at $max: $result", longer.length > max)
    }
  }

  @Test
  fun keepsPolishDiacritics() {
    val result = ToastTextTrimming.trim("Zażółć gęślą jaźń i źdźbło trawy", maxLength(13))
    assertEquals("Zażółć gęślą…", result)
  }

  @Test
  fun cutsPolishSentenceAfterWholeWord() {
    val text = "Nie udało się zapisać zmian. Sprawdź połączenie z internetem i spróbuj ponownie."
    val result = ToastTextTrimming.trim(text, maxLength(40))
    assertEquals("Nie udało się zapisać zmian. Sprawdź…", result)
  }

  @Test
  fun trimsTrailingPunctuationBeforeEllipsis() {
    assertEquals("Saved, synced…", ToastTextTrimming.trim("Saved, synced; done: ok next", maxLength(15)))
    assertEquals("Alpha…", ToastTextTrimming.trim("Alpha — beta gamma", maxLength(8)))
    assertEquals("Upload…", ToastTextTrimming.trim("Upload: 3 files left", maxLength(8)))
  }

  @Test
  fun singleWordTooLongIsReturnedUnchanged() {
    val word = "Konstantynopolitańczykowianeczka"
    assertEquals(word, ToastTextTrimming.trim(word, maxLength(10)))
  }

  @Test
  fun firstWordTooLongIsReturnedUnchanged() {
    val text = "Konstantynopolitańczykowianeczka wróciła"
    assertEquals(text, ToastTextTrimming.trim(text, maxLength(10)))
  }

  @Test
  fun punctuationOnlyPrefixIsNotUsed() {
    // "—…" would say nothing; the TextView ellipsizes the original instead.
    val text = "— Konstantynopolitańczykowianeczka"
    assertEquals(text, ToastTextTrimming.trim(text, maxLength(5)))
  }

  @Test
  fun emptyStringStaysEmpty() {
    assertEquals("", ToastTextTrimming.trim("", maxLength(0)))
    assertEquals("", ToastTextTrimming.trim("") { false })
  }

  @Test
  fun collapsesWhitespaceAndNewlinesAtTheCut() {
    val result = ToastTextTrimming.trim("First line  \n  second line continues", maxLength(12))
    assertEquals("First line…", result)
  }

  @Test
  fun wordEndsSkipsLeadingAndRepeatedWhitespace() {
    assertEquals(listOf(4, 8), ToastTextTrimming.wordEnds("  ab  cd  "))
    assertEquals(emptyList<Int>(), ToastTextTrimming.wordEnds("single"))
  }

  @Test
  fun measuresLogarithmicallyManyCandidates() {
    var calls = 0
    val text = (1..200).joinToString(" ") { "word$it" }
    ToastTextTrimming.trim(text) {
      calls++
      it.length <= 300
    }
    assertTrue("calls: $calls", calls <= 10)
  }
}

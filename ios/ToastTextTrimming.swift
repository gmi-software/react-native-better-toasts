import Foundation

/// The platform-free part of text fitting: picks the longest prefix that ends
/// at a word boundary and still fits once "…" is added. Measuring is left to
/// the caller (`fits`), so this file only needs Foundation and can be unit
/// tested with `swift test --package-path ios`.
enum ToastTextTrimming {
  static let ellipsis = "\u{2026}"
  /// Dropped from the end of a cut prefix before the ellipsis is added.
  static let trailingPunctuation = ",;:-\u{2013}\u{2014}"

  /// Returns `text` if it fits, otherwise the longest whole-word prefix plus
  /// "…" that fits. A single word that is too long comes back unchanged, so
  /// the label's own tail truncation can handle it.
  static func trim(_ text: String, fits: (String) -> Bool) -> String {
    guard !fits(text) else { return text }
    let cuts = wordEnds(in: text)
    // Binary search for the longest prefix of whole words that fits.
    // `fits` is monotonic in the number of words, which makes this valid.
    var low = 0
    var high = cuts.count - 1
    var best: String?
    while low <= high {
      let mid = (low + high) / 2
      let candidate = truncated(text, at: cuts[mid])
      if fits(candidate) {
        best = candidate
        low = mid + 1
      } else {
        high = mid - 1
      }
    }
    return best ?? text
  }

  /// Candidate cut points: the index right after every word that is followed
  /// by whitespace. The last word is not a candidate (that would be the whole
  /// text, which does not fit).
  static func wordEnds(in text: String) -> [String.Index] {
    var cuts: [String.Index] = []
    var index = text.startIndex
    var previousWasSpace = true
    while index < text.endIndex {
      let isSpace = text[index].isWhitespace
      if isSpace && !previousWasSpace { cuts.append(index) }
      previousWasSpace = isSpace
      index = text.index(after: index)
    }
    return cuts
  }

  /// The prefix up to `cut`, without trailing whitespace and punctuation, plus "…".
  static func truncated(_ text: String, at cut: String.Index) -> String {
    var prefix = String(text[..<cut])
    while let last = prefix.last, trailingPunctuation.contains(last) || last.isWhitespace {
      prefix.removeLast()
    }
    return prefix + ellipsis
  }
}

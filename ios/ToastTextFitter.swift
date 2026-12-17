import UIKit

/// Shortens text so it fits in `maxLines` without cutting a word in half.
/// UILabel's own truncation cuts mid-word; we drop whole words and add "…".
enum ToastTextFitter {
  static let ellipsis = "\u{2026}"

  static func fit(_ text: String, font: UIFont, width: CGFloat, maxLines: Int) -> String {
    guard width > 0, maxLines > 0, !fits(text, font: font, width: width, maxLines: maxLines) else {
      return text
    }
    // Candidate cut points: the end of every word.
    var cuts: [String.Index] = []
    var index = text.startIndex
    var previousWasSpace = true
    while index < text.endIndex {
      let isSpace = text[index].isWhitespace
      if isSpace && !previousWasSpace { cuts.append(index) }
      previousWasSpace = isSpace
      index = text.index(after: index)
    }
    // Binary search for the longest prefix of whole words that fits.
    var low = 0
    var high = cuts.count - 1
    var best: String?
    while low <= high {
      let mid = (low + high) / 2
      let candidate = truncated(text, at: cuts[mid])
      if fits(candidate, font: font, width: width, maxLines: maxLines) {
        best = candidate
        low = mid + 1
      } else {
        high = mid - 1
      }
    }
    // A single word longer than the available space: let UILabel truncate it.
    return best ?? text
  }

  static func truncated(_ text: String, at cut: String.Index) -> String {
    var prefix = String(text[..<cut])
    while let last = prefix.last, ",;:-\u{2013}\u{2014}".contains(last) || last.isWhitespace {
      prefix.removeLast()
    }
    return prefix + ellipsis
  }

  static func fits(_ text: String, font: UIFont, width: CGFloat, maxLines: Int) -> Bool {
    let rect = (text as NSString).boundingRect(
      with: CGSize(width: width, height: .greatestFiniteMagnitude),
      options: [.usesLineFragmentOrigin, .usesFontLeading],
      attributes: [.font: font],
      context: nil
    )
    let lines = Int((rect.height / font.lineHeight).rounded())
    return lines <= maxLines
  }
}

import UIKit

/// Shortens text so it fits in `maxLines` without cutting a word in half.
/// UILabel's own truncation cuts mid-word; we drop whole words and add "…".
/// The word-boundary search lives in `ToastTextTrimming`; this type only
/// measures with UIKit.
enum ToastTextFitter {
  static func fit(_ text: String, font: UIFont, width: CGFloat, maxLines: Int) -> String {
    guard width > 0, maxLines > 0 else { return text }
    return ToastTextTrimming.trim(text) { fits($0, font: font, width: width, maxLines: maxLines) }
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

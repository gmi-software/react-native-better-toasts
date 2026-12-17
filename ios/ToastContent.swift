import Foundation

/// What to show. Independent of the Nitro generated types.
struct ToastContent {
  enum Icon { case success, error, none, spinner }
  enum Haptic { case success, error, warning, none }

  let title: String
  let message: String?
  let icon: Icon
  let haptic: Haptic
  /// Seconds before the toast hides itself.
  let duration: TimeInterval
  /// Tap and swipe up close the toast. Loading toasts ignore touches.
  let isDismissible: Bool

  var accessibilityText: String {
    guard let message, !message.isEmpty else { return title }
    return "\(title). \(message)"
  }
}

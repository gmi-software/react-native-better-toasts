import Foundation

/// What to show. Independent of the Nitro generated types.
struct ToastContent {
  enum Icon: Equatable { case success, error, none, spinner }
  enum Haptic { case success, error, warning, none }
  enum Position { case top, bottom }
  enum Material { case glass, solid }

  /// Showing content with the id of the toast on screen updates that toast.
  let id: String
  let title: String
  let message: String?
  let icon: Icon
  /// SF Symbol or asset catalog image that replaces the preset icon.
  /// Ignored for the spinner.
  let iconName: String?
  let haptic: Haptic
  /// Seconds before the toast hides itself.
  let duration: TimeInterval
  /// Edge the toast is attached to. An update keeps the original edge.
  let position: Position
  /// Liquid Glass on iOS 26+ unless Reduce Transparency is on; solid otherwise.
  let material: Material
  /// Title of the trailing action button. No button when `nil` or empty.
  let actionLabel: String?
  /// Color of the icon, the spinner and the action label.
  let tint: ToastARGB?

  /// Tap and swipe close the toast. Loading toasts ignore touches, except on
  /// their action button.
  var isDismissible: Bool { icon != .spinner }

  var hasAction: Bool { !(actionLabel ?? "").isEmpty }

  var accessibilityText: String {
    guard let message, !message.isEmpty else { return title }
    return "\(title). \(message)"
  }
}

/// Something that happened to a toast, reported to JS.
struct ToastEvent {
  enum Kind { case press, action, dismiss }
  enum Reason { case timeout, tap, swipe, action, replaced, programmatic, unavailable }

  let id: String
  let kind: Kind
  /// Set for `dismiss` only.
  let reason: Reason?

  static func dismiss(_ id: String, _ reason: Reason) -> ToastEvent {
    ToastEvent(id: id, kind: .dismiss, reason: reason)
  }
}

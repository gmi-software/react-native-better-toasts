import Foundation

/// A color passed from JS as a 32-bit ARGB number (`0xAARRGGBB`). JS may send
/// it unsigned (`0xFF007AFF`) or as a signed 32-bit integer (Android's
/// `processColor`), so both forms are accepted. Foundation only, so it can be
/// unit tested without UIKit.
struct ToastARGB: Equatable {
  /// Components in 0...1.
  let alpha: Double
  let red: Double
  let green: Double
  let blue: Double

  /// `nil` for values that are not a 32-bit integer.
  init?(_ value: Double) {
    guard value.isFinite, value == value.rounded(),
          value >= Double(Int32.min), value <= Double(UInt32.max) else { return nil }
    let bits = UInt32(truncatingIfNeeded: Int64(value))
    alpha = Double((bits >> 24) & 0xFF) / 255
    red = Double((bits >> 16) & 0xFF) / 255
    green = Double((bits >> 8) & 0xFF) / 255
    blue = Double(bits & 0xFF) / 255
  }
}

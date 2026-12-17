import XCTest
@testable import BetterToastsPure

final class ToastTextTrimmingTests: XCTestCase {
  /// A stand-in for text measurement: fits when it has at most `limit` characters.
  private func maxCharacters(_ limit: Int) -> (String) -> Bool {
    { $0.count <= limit }
  }

  func testShortTextIsUntouched() {
    XCTAssertEqual(ToastTextTrimming.trim("Saved", fits: maxCharacters(20)), "Saved")
  }

  func testTextOfExactlyTheLimitIsUntouched() {
    XCTAssertEqual(ToastTextTrimming.trim("Saved to cloud", fits: maxCharacters(14)), "Saved to cloud")
  }

  func testCutsAtTheLastWordBoundaryThatFits() {
    let text = "The quick brown fox jumps over the lazy dog"
    XCTAssertEqual(ToastTextTrimming.trim(text, fits: maxCharacters(16)), "The quick brown…")
    XCTAssertEqual(ToastTextTrimming.trim(text, fits: maxCharacters(19)), "The quick brown…")
    XCTAssertEqual(ToastTextTrimming.trim(text, fits: maxCharacters(20)), "The quick brown fox…")
  }

  func testNeverCutsInsideAWord() {
    let text = "Synchronisation completed successfully"
    let result = ToastTextTrimming.trim(text, fits: maxCharacters(30))
    XCTAssertEqual(result, "Synchronisation completed…")
  }

  func testPolishDiacritics() {
    let text = "Zażółć gęślą jaźń, proszę"
    XCTAssertEqual(ToastTextTrimming.trim(text, fits: maxCharacters(13)), "Zażółć gęślą…")
  }

  func testDecomposedDiacriticsAreNotSplit() {
    // "ó" and "ś" as base letter + combining mark: still one Character each.
    let text = "Zażółć gęślą jaźń".decomposedStringWithCanonicalMapping
    let result = ToastTextTrimming.trim(text, fits: maxCharacters(13))
    XCTAssertEqual(result.precomposedStringWithCanonicalMapping, "Zażółć gęślą…")
  }

  func testTrailingCommaIsRemovedBeforeTheEllipsis() {
    let text = "Saved, then synced to the cloud"
    XCTAssertEqual(ToastTextTrimming.trim(text, fits: maxCharacters(8)), "Saved…")
  }

  func testTrailingDashesAndColonsAreRemoved() {
    XCTAssertEqual(ToastTextTrimming.trim("Upload – finished successfully", fits: maxCharacters(10)), "Upload…")
    XCTAssertEqual(ToastTextTrimming.trim("Error: the server did not answer", fits: maxCharacters(9)), "Error…")
  }

  func testOtherPunctuationIsKept() {
    XCTAssertEqual(ToastTextTrimming.trim("Done. Everything was uploaded", fits: maxCharacters(8)), "Done.…")
  }

  func testSingleWordTooLongIsReturnedUnchanged() {
    let word = "Supercalifragilisticexpialidocious"
    XCTAssertEqual(ToastTextTrimming.trim(word, fits: maxCharacters(10)), word)
  }

  func testFirstWordTooLongReturnsTextUnchanged() {
    let text = "Supercalifragilisticexpialidocious indeed"
    XCTAssertEqual(ToastTextTrimming.trim(text, fits: maxCharacters(10)), text)
  }

  func testEmptyString() {
    XCTAssertEqual(ToastTextTrimming.trim("", fits: maxCharacters(10)), "")
    XCTAssertEqual(ToastTextTrimming.trim("", fits: { _ in false }), "")
  }

  func testRunsOfWhitespaceAndNewlines() {
    // Whitespace inside the kept prefix stays as written; whitespace before
    // the ellipsis is dropped.
    let text = "Saved   to\nthe   cloud"
    XCTAssertEqual(ToastTextTrimming.trim(text, fits: maxCharacters(10)), "Saved…")
    XCTAssertEqual(ToastTextTrimming.trim(text, fits: maxCharacters(11)), "Saved   to…")
  }

  func testMeasuresOnlyLogarithmicallyManyCandidates() {
    let text = Array(repeating: "word", count: 1_000).joined(separator: " ")
    var calls = 0
    _ = ToastTextTrimming.trim(text) { candidate in
      calls += 1
      return candidate.count <= 100
    }
    XCTAssertLessThanOrEqual(calls, 12)
  }
}

final class ToastARGBTests: XCTestCase {
  func testUnsignedValue() {
    let color = ToastARGB(Double(0xFF00_7AFF))
    XCTAssertEqual(color, ToastARGB(alpha: 1, red: 0, green: 122 / 255, blue: 1))
  }

  func testSignedValueFromProcessColor() {
    // 0xFF007AFF as a signed 32-bit integer.
    XCTAssertEqual(ToastARGB(-16_745_729), ToastARGB(Double(0xFF00_7AFF)))
  }

  func testTransparentAlpha() {
    XCTAssertEqual(ToastARGB(Double(0x80FF_0000))?.alpha ?? -1, 128 / 255, accuracy: 0.0001)
    XCTAssertEqual(ToastARGB(0)?.alpha, 0)
  }

  func testInvalidValues() {
    XCTAssertNil(ToastARGB(.nan))
    XCTAssertNil(ToastARGB(.infinity))
    XCTAssertNil(ToastARGB(1.5))
    XCTAssertNil(ToastARGB(Double(UInt32.max) + 1))
    XCTAssertNil(ToastARGB(Double(Int32.min) - 1))
  }
}

private extension ToastARGB {
  init(alpha: Double, red: Double, green: Double, blue: Double) {
    let bits = (UInt32((alpha * 255).rounded()) << 24) | (UInt32((red * 255).rounded()) << 16)
      | (UInt32((green * 255).rounded()) << 8) | UInt32((blue * 255).rounded())
    self.init(Double(bits))!
  }
}

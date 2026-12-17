// swift-tools-version:5.9
// Unit tests for the platform-free helpers of the iOS implementation.
// Run with `swift test --package-path ios`. Not part of the CocoaPods build
// (the podspec excludes this file and `Tests/`).
import PackageDescription

let package = Package(
  name: "BetterToastsPure",
  platforms: [.macOS(.v12), .iOS(.v15)],
  targets: [
    .target(
      name: "BetterToastsPure",
      path: ".",
      exclude: ["Tests"],
      sources: ["ToastTextTrimming.swift", "ToastARGB.swift"]
    ),
    .testTarget(
      name: "BetterToastsPureTests",
      dependencies: ["BetterToastsPure"],
      path: "Tests/BetterToastsPureTests"
    ),
  ]
)

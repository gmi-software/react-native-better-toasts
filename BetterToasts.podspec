require "json"

package = JSON.parse(File.read(File.join(__dir__, "package.json")))

Pod::Spec.new do |s|
  s.name         = "BetterToasts"
  s.version      = package["version"]
  s.summary      = package["description"]
  s.homepage     = "https://github.com/gmi-software/react-native-better-toasts"
  s.license      = package["license"]
  s.authors      = package["author"]

  s.platforms    = { :ios => min_ios_version_supported }
  s.swift_version = "5.9"
  s.source       = { :git => "https://github.com/gmi-software/react-native-better-toasts.git", :tag => "#{s.version}" }

  s.source_files = [
    # Implementation (Swift)
    "ios/**/*.{swift}",
    # Autolinking/Registration (Objective-C++)
    "ios/**/*.{m,mm}",
    # Implementation (C++ objects)
    "cpp/**/*.{hpp,cpp}",
  ]
  # The Swift package and its tests only exist for `swift test --package-path ios`.
  s.exclude_files = [
    "ios/Package.swift",
    "ios/Tests/**/*",
    "ios/.build/**/*",
  ]

  load 'nitrogen/generated/ios/BetterToasts+autolinking.rb'
  add_nitrogen_files(s)

  s.dependency 'React-jsi'
  s.dependency 'React-callinvoker'
  install_modules_dependencies(s)
end

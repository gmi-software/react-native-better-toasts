import Foundation
import NitroModules

/// Nitro entry point. JS calls arrive on the JS thread; all UI work hops to main.
class HybridBetterToasts: HybridBetterToastsSpec {
  func show(options: NativeToastOptions) throws {
    let content = ToastContent(
      title: options.title,
      message: options.message,
      icon: ToastContent.Icon(options.preset),
      haptic: ToastContent.Haptic(options.haptic),
      duration: options.duration,
      isDismissible: true
    )
    DispatchQueue.main.async {
      MainActor.assumeIsolated { ToastPresenter.shared.show(content) }
    }
  }

  func showLoading(options: NativeLoadingOptions) throws {
    let content = ToastContent(
      title: options.title,
      message: options.message,
      icon: .spinner,
      haptic: .none,
      duration: options.timeout,
      isDismissible: false
    )
    DispatchQueue.main.async {
      MainActor.assumeIsolated { ToastPresenter.shared.show(content) }
    }
  }

  func dismissAll() throws {
    DispatchQueue.main.async {
      MainActor.assumeIsolated { ToastPresenter.shared.dismissAll() }
    }
  }
}

extension ToastContent.Icon {
  init(_ preset: NativeToastPreset) {
    switch preset {
    case .success: self = .success
    case .error: self = .error
    case .none: self = .none
    @unknown default: self = .none
    }
  }
}

extension ToastContent.Haptic {
  init(_ haptic: NativeToastHaptic) {
    switch haptic {
    case .success: self = .success
    case .error: self = .error
    case .warning: self = .warning
    case .none: self = .none
    @unknown default: self = .none
    }
  }
}

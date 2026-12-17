import Foundation
import NitroModules

/// Nitro entry point. JS calls arrive on the JS thread; all UI work hops to main.
class HybridBetterToasts: HybridBetterToastsSpec {
  func show(options: NativeToastOptions) throws {
    let content = ToastContent(options)
    onMain { ToastPresenter.shared.show(content) }
  }

  func dismiss(id: String) throws {
    onMain { ToastPresenter.shared.dismiss(id: id) }
  }

  func dismissAll() throws {
    onMain { ToastPresenter.shared.dismissAll() }
  }

  /// The presenter keeps only the latest listener. Nitro wraps the JS
  /// function so it can be called from the main thread.
  func setEventListener(listener: @escaping (_ event: NativeToastEvent) -> Void) throws {
    onMain {
      ToastPresenter.shared.onEvent = { event in listener(NativeToastEvent(event)) }
    }
  }

  private func onMain(_ work: @escaping @MainActor () -> Void) {
    DispatchQueue.main.async {
      MainActor.assumeIsolated { work() }
    }
  }
}

extension ToastContent {
  init(_ options: NativeToastOptions) {
    self.init(
      id: options.id,
      title: options.title,
      message: options.message,
      icon: Icon(options.preset),
      iconName: options.iconName,
      haptic: Haptic(options.haptic),
      duration: options.duration,
      position: options.position == .bottom ? .bottom : .top,
      material: options.material == .glass ? .glass : .solid,
      actionLabel: options.actionLabel,
      tint: options.tint.flatMap(ToastARGB.init)
    )
  }
}

extension ToastContent.Icon {
  init(_ preset: NativeToastPreset) {
    switch preset {
    case .success: self = .success
    case .error: self = .error
    case .loading: self = .spinner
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

extension NativeToastEvent {
  init(_ event: ToastEvent) {
    let type: NativeToastEventType
    switch event.kind {
    case .press: type = .press
    case .action: type = .action
    case .dismiss: type = .dismiss
    }
    self.init(id: event.id, type: type, reason: event.reason.map(NativeToastDismissReason.init))
  }
}

extension NativeToastDismissReason {
  init(_ reason: ToastEvent.Reason) {
    switch reason {
    case .timeout: self = .timeout
    case .tap: self = .tap
    case .swipe: self = .swipe
    case .action: self = .action
    case .replaced: self = .replaced
    case .programmatic: self = .programmatic
    case .unavailable: self = .unavailable
    }
  }
}

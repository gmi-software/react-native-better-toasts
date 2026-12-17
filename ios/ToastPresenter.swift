import UIKit

/// Shows one toast at a time. A new toast replaces the one on screen.
/// Main thread only.
@MainActor
final class ToastPresenter {
  static let shared = ToastPresenter()

  private var window: ToastWindow?
  private var current: ToastView?
  private var hideTimer: Timer?
  private var hideDeadline: Date?
  /// Time left on the timer while the user drags the toast.
  private var pausedRemaining: TimeInterval?

  private enum Metrics {
    static let sideMargin: CGFloat = 16
    static let topMargin: CGFloat = 8
    static let maxWidth: CGFloat = 500
  }

  func show(_ content: ToastContent) {
    guard let scene = Self.foregroundScene() else { return }
    let window = prepareWindow(in: scene)
    window.reveal()
    let host = window.host.view!
    host.layoutIfNeeded()

    let insets = host.safeAreaInsets
    let available = host.bounds.width - insets.left - insets.right - Metrics.sideMargin * 2
    let maxWidth = min(max(available, 200), Metrics.maxWidth)
    let toast = ToastView(content: content, maxWidth: maxWidth, traits: host.traitCollection)
    toast.onDismissGesture = { [weak self, weak toast] in
      guard let self, let toast else { return }
      self.dismiss(toast, swipedUp: true)
    }
    toast.onDragStateChange = { [weak self, weak toast] dragging in
      guard let self, let toast, toast === self.current else { return }
      dragging ? self.pauseTimer() : self.resumeTimer()
    }

    host.addSubview(toast)
    NSLayoutConstraint.activate([
      toast.topAnchor.constraint(equalTo: host.safeAreaLayoutGuide.topAnchor, constant: Metrics.topMargin),
      toast.centerXAnchor.constraint(equalTo: host.safeAreaLayoutGuide.centerXAnchor),
      toast.leadingAnchor.constraint(greaterThanOrEqualTo: host.safeAreaLayoutGuide.leadingAnchor, constant: Metrics.sideMargin),
    ])
    host.layoutIfNeeded()

    let previous = current
    current = toast

    if let previous {
      replace(previous, with: toast)
    } else {
      present(toast)
    }

    playHaptic(content.haptic)
    announce(content)
    var duration = content.duration
    if content.isDismissible && UIAccessibility.isVoiceOverRunning {
      duration = max(duration, 5)
    }
    startTimer(duration)
  }

  func dismissAll() {
    guard let current else { return }
    dismiss(current, swipedUp: false)
  }

  // MARK: - Window

  private func prepareWindow(in scene: UIWindowScene) -> ToastWindow {
    if let window, window.windowScene === scene { return window }
    window?.isHidden = true
    let window = ToastWindow(windowScene: scene)
    window.frame = scene.coordinateSpace.bounds
    window.host.loadViewIfNeeded()
    self.window = window
    return window
  }

  private func hideWindowIfIdle() {
    guard current == nil, let window, window.host.view.subviews.isEmpty else { return }
    window.isHidden = true
  }

  static func foregroundScene() -> UIWindowScene? {
    let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
    return scenes.first { $0.activationState == .foregroundActive }
      ?? scenes.first { $0.activationState == .foregroundInactive }
  }

  // MARK: - Animations

  private var reduceMotion: Bool { UIAccessibility.isReduceMotionEnabled }

  /// Moves the toast fully above the top edge. Uses center/bounds, which,
  /// unlike `frame`, ignore the current transform (e.g. a drag in progress).
  private func offscreenTransform(for toast: UIView) -> CGAffineTransform {
    CGAffineTransform(translationX: 0, y: -(toast.center.y + toast.bounds.height / 2 + 24))
  }

  private func present(_ toast: ToastView) {
    if reduceMotion {
      toast.alpha = 0
      UIView.animate(withDuration: 0.2, delay: 0, options: [.allowUserInteraction]) {
        toast.alpha = 1
      }
      return
    }
    toast.transform = offscreenTransform(for: toast)
    UIView.animate(
      withDuration: 0.55, delay: 0, usingSpringWithDamping: 0.78, initialSpringVelocity: 0,
      options: [.allowUserInteraction]
    ) {
      toast.transform = .identity
    } completion: { _ in
      toast.playIconEffect()
    }
  }

  /// The pill is already on screen: swap it in place instead of sliding again.
  private func replace(_ old: ToastView, with toast: ToastView) {
    old.isUserInteractionEnabled = false
    toast.alpha = 0
    if !reduceMotion { toast.transform = CGAffineTransform(scaleX: 0.92, y: 0.92) }
    UIView.animate(withDuration: 0.18, delay: 0, options: [.beginFromCurrentState]) {
      old.alpha = 0
      if !self.reduceMotion { old.transform = old.transform.scaledBy(x: 0.92, y: 0.92) }
    } completion: { _ in
      old.removeFromSuperview()
    }
    UIView.animate(
      withDuration: 0.4, delay: 0.05, usingSpringWithDamping: 0.8, initialSpringVelocity: 0,
      options: [.allowUserInteraction]
    ) {
      toast.alpha = 1
      toast.transform = .identity
    } completion: { _ in
      toast.playIconEffect()
    }
  }

  private func dismiss(_ toast: ToastView, swipedUp: Bool) {
    if toast === current {
      current = nil
      stopTimer()
    }
    toast.isUserInteractionEnabled = false
    toast.onDismissGesture = nil
    toast.onDragStateChange = nil
    let animations: () -> Void
    if reduceMotion {
      animations = { toast.alpha = 0 }
    } else {
      animations = { toast.transform = self.offscreenTransform(for: toast) }
    }
    UIView.animate(
      withDuration: swipedUp ? 0.25 : 0.3, delay: 0,
      options: [.beginFromCurrentState, .curveEaseIn],
      animations: animations
    ) { _ in
      toast.removeFromSuperview()
      self.hideWindowIfIdle()
    }
  }

  // MARK: - Timer

  private func startTimer(_ seconds: TimeInterval) {
    stopTimer()
    hideDeadline = Date().addingTimeInterval(seconds)
    let timer = Timer(timeInterval: seconds, repeats: false) { [weak self] _ in
      MainActor.assumeIsolated { self?.dismissAll() }
    }
    RunLoop.main.add(timer, forMode: .common)
    hideTimer = timer
  }

  private func stopTimer() {
    hideTimer?.invalidate()
    hideTimer = nil
    hideDeadline = nil
    pausedRemaining = nil
  }

  private func pauseTimer() {
    guard let deadline = hideDeadline else { return }
    let remaining = deadline.timeIntervalSinceNow
    stopTimer()
    pausedRemaining = remaining
  }

  private func resumeTimer() {
    guard let remaining = pausedRemaining else { return }
    startTimer(max(remaining, 1.5))
  }

  // MARK: - Feedback

  private func playHaptic(_ haptic: ToastContent.Haptic) {
    let type: UINotificationFeedbackGenerator.FeedbackType
    switch haptic {
    case .success: type = .success
    case .error: type = .error
    case .warning: type = .warning
    case .none: return
    }
    UINotificationFeedbackGenerator().notificationOccurred(type)
  }

  private func announce(_ content: ToastContent) {
    guard UIAccessibility.isVoiceOverRunning else { return }
    let text = NSAttributedString(
      string: content.accessibilityText,
      attributes: [.accessibilitySpeechQueueAnnouncement: true]
    )
    // Give VoiceOver a moment so the announcement is not cut off by the
    // screen change that usually triggers the toast.
    DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) {
      UIAccessibility.post(notification: .announcement, argument: text)
    }
  }
}

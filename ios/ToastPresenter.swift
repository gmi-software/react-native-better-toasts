import UIKit

/// Shows one toast at a time. Showing the id that is on screen updates that
/// toast in place; another id replaces it. Reports what happens to each toast
/// through `onEvent`: exactly one `dismiss` per shown id, sent when the
/// dismissal starts. Main thread only.
@MainActor
final class ToastPresenter {
  static let shared = ToastPresenter()

  /// Receives presses, actions and dismissals. May be unset.
  var onEvent: ((ToastEvent) -> Void)?

  private var window: ToastWindow?
  private var current: ToastView?
  private var hideTimer: Timer?
  private var hideDeadline: Date?
  /// Time left on the timer while the user drags the toast.
  private var pausedRemaining: TimeInterval?
  /// Ids whose `dismiss` was already sent, newest last. JS may still send an
  /// update for one of them before that event reaches it; such an update
  /// must not bring the toast back. JS uses a new id for every showing.
  private var endedIds: [String] = []
  private static let endedIdsLimit = 64

  private enum Metrics {
    static let sideMargin: CGFloat = 16
    static let topMargin: CGFloat = 8
    static let bottomMargin: CGFloat = 8
    static let keyboardSpacing: CGFloat = 8
    static let maxWidth: CGFloat = 500
    /// Minimum time on screen while VoiceOver is on.
    static let voiceOverDuration: TimeInterval = 5
    static let voiceOverActionDuration: TimeInterval = 10
  }

  private init() {
    NotificationCenter.default.addObserver(
      forName: UIScene.didDisconnectNotification, object: nil, queue: .main
    ) { [weak self] note in
      let scene = note.object as? UIScene
      MainActor.assumeIsolated { self?.sceneDidDisconnect(scene) }
    }
  }

  func show(_ content: ToastContent) {
    guard !endedIds.contains(content.id) else { return }
    // Same id on screen: update in place, even if the app has meanwhile
    // gone to the background (its window is still there).
    if let current, current.content.id == content.id, let window,
       current.window === window, window.windowScene != nil {
      update(current, with: content, in: window)
      return
    }
    guard let scene = Self.foregroundScene() else {
      emit(.dismiss(content.id, .unavailable))
      return
    }
    let window = prepareWindow(in: scene)
    window.reveal()
    let host = window.host.view!
    host.layoutIfNeeded()

    let toast = ToastView(
      content: content, maxWidth: maxWidth(in: host),
      accent: accentColor(in: scene), traits: host.traitCollection
    )
    toast.onTap = { [weak self, weak toast] in
      guard let self, let toast, toast === self.current else { return }
      self.emit(ToastEvent(id: toast.content.id, kind: .press, reason: nil))
      self.dismiss(toast, reason: .tap)
    }
    toast.onSwipe = { [weak self, weak toast] in
      guard let self, let toast, toast === self.current else { return }
      self.dismiss(toast, reason: .swipe)
    }
    toast.onAction = { [weak self, weak toast] in
      guard let self, let toast, toast === self.current else { return }
      self.emit(ToastEvent(id: toast.content.id, kind: .action, reason: nil))
      self.dismiss(toast, reason: .action)
    }
    toast.onDragStateChange = { [weak self, weak toast] dragging in
      guard let self, let toast, toast === self.current else { return }
      dragging ? self.pauseTimer() : self.resumeTimer()
    }

    host.addSubview(toast)
    attach(toast, to: window.host)
    host.layoutIfNeeded()

    let previous = current
    current = toast

    if let previous {
      // The same id shown in another window (another scene) keeps its id
      // alive, so it gets no dismiss event.
      if previous.content.id != content.id { emit(.dismiss(previous.content.id, .replaced)) }
      if previous.position == toast.position && previous.window === toast.window {
        replace(previous, with: toast)
      } else {
        // Different edges: the old one leaves to its edge, the new one
        // enters from its own.
        retire(previous)
        animateOut(previous, fast: false)
        present(toast)
      }
    } else {
      present(toast)
    }

    playHaptic(content.haptic)
    announce(content)
    startTimer(displayDuration(for: content))
  }

  /// Hides the toast with this id if it is on screen.
  func dismiss(id: String) {
    guard let current, current.content.id == id else { return }
    dismiss(current, reason: .programmatic)
  }

  func dismissAll() {
    guard let current else { return }
    dismiss(current, reason: .programmatic)
  }

  // MARK: - Update in place

  private func update(_ toast: ToastView, with content: ToastContent, in window: ToastWindow) {
    let host = window.host.view!
    let accent = window.windowScene.map(accentColor(in:)) ?? .systemBlue
    toast.update(with: content, maxWidth: maxWidth(in: host), accent: accent, traits: host.traitCollection)
    playHaptic(content.haptic)
    announce(content)
    startTimer(displayDuration(for: content))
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

  /// The scene of the toast window went away: the toast can no longer be seen.
  private func sceneDidDisconnect(_ scene: UIScene?) {
    guard let window, window.windowScene == nil || window.windowScene === scene else { return }
    if let current {
      self.current = nil
      stopTimer()
      retire(current)
      emit(.dismiss(current.content.id, .unavailable))
      current.removeFromSuperview()
    }
    window.isHidden = true
    self.window = nil
  }

  static func foregroundScene() -> UIWindowScene? {
    let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
    return scenes.first { $0.activationState == .foregroundActive }
      ?? scenes.first { $0.activationState == .foregroundInactive }
  }

  private func maxWidth(in host: UIView) -> CGFloat {
    let insets = host.safeAreaInsets
    let available = host.bounds.width - insets.left - insets.right - Metrics.sideMargin * 2
    return min(max(available, 200), Metrics.maxWidth)
  }

  /// The app's accent color: its window's tint (system blue unless the app
  /// changed it). Dynamic, so it reads well in light and dark.
  private func accentColor(in scene: UIWindowScene) -> UIColor {
    ToastWindow.appWindow(in: scene)?.tintColor ?? .systemBlue
  }

  /// Top: below the safe area. Bottom: above the safe area and above the
  /// keyboard while it is open.
  private func attach(_ toast: ToastView, to controller: ToastHostViewController) {
    let host = controller.view!
    let safe = host.safeAreaLayoutGuide
    var constraints = [
      toast.centerXAnchor.constraint(equalTo: safe.centerXAnchor),
      toast.leadingAnchor.constraint(greaterThanOrEqualTo: safe.leadingAnchor, constant: Metrics.sideMargin),
    ]
    switch toast.position {
    case .top:
      constraints.append(toast.topAnchor.constraint(equalTo: safe.topAnchor, constant: Metrics.topMargin))
    case .bottom:
      // As low as allowed: above the safe area, the keyboard frame from
      // notifications and the system keyboard layout guide (which covers a
      // keyboard that was already open before the first toast).
      let resting = toast.bottomAnchor.constraint(equalTo: safe.bottomAnchor, constant: -Metrics.bottomMargin)
      resting.priority = .defaultLow
      constraints += [
        resting,
        toast.bottomAnchor.constraint(lessThanOrEqualTo: safe.bottomAnchor, constant: -Metrics.bottomMargin),
        toast.bottomAnchor.constraint(lessThanOrEqualTo: controller.keyboardFrameGuide.topAnchor, constant: -Metrics.keyboardSpacing),
        toast.bottomAnchor.constraint(lessThanOrEqualTo: host.keyboardLayoutGuide.topAnchor, constant: -Metrics.keyboardSpacing),
      ]
      // Never pushed above the top edge; a very tall keyboard wins.
      let belowTop = toast.topAnchor.constraint(greaterThanOrEqualTo: safe.topAnchor, constant: Metrics.topMargin)
      belowTop.priority = .defaultHigh
      constraints.append(belowTop)
    }
    NSLayoutConstraint.activate(constraints)
  }

  // MARK: - Animations

  private var reduceMotion: Bool { UIAccessibility.isReduceMotionEnabled }

  /// Moves the toast fully past its edge. Uses center/bounds, which, unlike
  /// `frame`, ignore the current transform (e.g. a drag in progress).
  private func offscreenTransform(for toast: ToastView) -> CGAffineTransform {
    let top = toast.center.y - toast.bounds.height / 2
    switch toast.position {
    case .top:
      return CGAffineTransform(translationX: 0, y: -(top + toast.bounds.height + 24))
    case .bottom:
      let height = toast.superview?.bounds.height ?? toast.window?.bounds.height ?? 2000
      return CGAffineTransform(translationX: 0, y: height - top + 24)
    }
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
    retire(old)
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

  /// Hides the toast and reports why. The event is sent as the toast starts
  /// to leave.
  private func dismiss(_ toast: ToastView, reason: ToastEvent.Reason) {
    if toast === current {
      current = nil
      stopTimer()
    }
    retire(toast)
    emit(.dismiss(toast.content.id, reason))
    animateOut(toast, fast: reason == .swipe)
  }

  /// The toast no longer reacts to the user or reports anything.
  private func retire(_ toast: ToastView) {
    toast.isUserInteractionEnabled = false
    toast.onTap = nil
    toast.onSwipe = nil
    toast.onAction = nil
    toast.onDragStateChange = nil
  }

  private func animateOut(_ toast: ToastView, fast: Bool) {
    let animations: () -> Void
    if reduceMotion {
      animations = { toast.alpha = 0 }
    } else {
      animations = { toast.transform = self.offscreenTransform(for: toast) }
    }
    UIView.animate(
      withDuration: fast ? 0.25 : 0.3, delay: 0,
      options: [.beginFromCurrentState, .curveEaseIn],
      animations: animations
    ) { _ in
      toast.removeFromSuperview()
      self.hideWindowIfIdle()
    }
  }

  // MARK: - Timer

  private func displayDuration(for content: ToastContent) -> TimeInterval {
    var duration = content.duration
    if UIAccessibility.isVoiceOverRunning {
      if content.hasAction {
        duration = max(duration, Metrics.voiceOverActionDuration)
      } else if content.isDismissible {
        duration = max(duration, Metrics.voiceOverDuration)
      }
    }
    return duration
  }

  private func startTimer(_ seconds: TimeInterval) {
    stopTimer()
    hideDeadline = Date().addingTimeInterval(seconds)
    let timer = Timer(timeInterval: seconds, repeats: false) { [weak self] _ in
      MainActor.assumeIsolated {
        guard let self, let current = self.current else { return }
        self.dismiss(current, reason: .timeout)
      }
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

  private func emit(_ event: ToastEvent) {
    if event.kind == .dismiss {
      endedIds.append(event.id)
      if endedIds.count > Self.endedIdsLimit { endedIds.removeFirst() }
    }
    onEvent?(event)
  }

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

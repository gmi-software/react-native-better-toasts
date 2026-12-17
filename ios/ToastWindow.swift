import UIKit

/// A window above everything else in the app (including native modals and
/// sheets). It never becomes key and lets touches outside the toast through.
final class ToastWindow: UIWindow {
  let host = ToastHostViewController()

  override init(windowScene: UIWindowScene) {
    super.init(windowScene: windowScene)
    windowLevel = .alert + 1
    backgroundColor = .clear
    rootViewController = host
    accessibilityViewIsModal = false
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

  override func hitTest(_ point: CGPoint, with event: UIEvent?) -> UIView? {
    let view = super.hitTest(point, with: event)
    return view === self || view === host.view ? nil : view
  }

  /// Show without stealing key status from the app window.
  func reveal() {
    if let appWindow = ToastWindow.appWindow(in: windowScene) {
      overrideUserInterfaceStyle = appWindow.overrideUserInterfaceStyle
    }
    isHidden = false
  }

  static func appWindow(in scene: UIWindowScene?) -> UIWindow? {
    guard let scene else { return nil }
    let windows = scene.windows.filter { !($0 is ToastWindow) }
    return windows.first(where: \.isKeyWindow) ?? windows.first
  }
}

/// Root controller of the toast window. Forwards status bar and orientation
/// questions to the app, so showing a toast never changes either. Also tracks
/// the keyboard, so bottom toasts stay above it.
final class ToastHostViewController: UIViewController {
  /// The part of the view covered by the keyboard (zero height when it is
  /// hidden), from keyboard frame notifications. The toast window never
  /// becomes key, so this does not rely on `keyboardLayoutGuide` alone;
  /// bottom toasts are constrained above both.
  let keyboardFrameGuide = UILayoutGuide()
  private var keyboardHeight: NSLayoutConstraint?

  override init(nibName: String?, bundle: Bundle?) {
    super.init(nibName: nibName, bundle: bundle)
    let center = NotificationCenter.default
    center.addObserver(self, selector: #selector(keyboardWillChange(_:)), name: UIResponder.keyboardWillChangeFrameNotification, object: nil)
    center.addObserver(self, selector: #selector(keyboardWillChange(_:)), name: UIResponder.keyboardWillHideNotification, object: nil)
  }

  convenience init() { self.init(nibName: nil, bundle: nil) }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

  override func loadView() {
    let view = UIView()
    view.backgroundColor = .clear
    self.view = view
    view.addLayoutGuide(keyboardFrameGuide)
    let height = keyboardFrameGuide.heightAnchor.constraint(equalToConstant: 0)
    NSLayoutConstraint.activate([
      keyboardFrameGuide.leadingAnchor.constraint(equalTo: view.leadingAnchor),
      keyboardFrameGuide.trailingAnchor.constraint(equalTo: view.trailingAnchor),
      keyboardFrameGuide.bottomAnchor.constraint(equalTo: view.bottomAnchor),
      height,
    ])
    keyboardHeight = height
  }

  /// Follows the keyboard with its own animation curve and duration.
  @objc private func keyboardWillChange(_ note: Notification) {
    guard let view = viewIfLoaded, let keyboardHeight else { return }
    var overlap: CGFloat = 0
    if note.name != UIResponder.keyboardWillHideNotification,
       let end = note.userInfo?[UIResponder.keyboardFrameEndUserInfoKey] as? CGRect,
       let screen = view.window?.windowScene?.screen {
      // Keyboard frames are in screen coordinates.
      let frame = view.convert(end, from: screen.coordinateSpace)
      if frame.width > 0, frame.height > 0, frame.intersects(view.bounds) {
        overlap = max(view.bounds.maxY - frame.minY, 0)
      }
    }
    guard keyboardHeight.constant != overlap else { return }
    keyboardHeight.constant = overlap
    guard view.window?.isHidden == false else { return }
    let duration = note.userInfo?[UIResponder.keyboardAnimationDurationUserInfoKey] as? Double ?? 0.25
    let curve = note.userInfo?[UIResponder.keyboardAnimationCurveUserInfoKey] as? UInt ?? 7
    UIView.animate(
      withDuration: duration, delay: 0,
      options: [UIView.AnimationOptions(rawValue: curve << 16), .beginFromCurrentState, .allowUserInteraction]
    ) {
      view.layoutIfNeeded()
    }
  }

  private var appController: UIViewController? {
    var controller = ToastWindow.appWindow(in: view.window?.windowScene)?.rootViewController
    while let presented = controller?.presentedViewController, !presented.isBeingDismissed {
      controller = presented
    }
    return controller
  }

  private var statusBarController: UIViewController? {
    var controller = appController
    while let child = controller?.childForStatusBarStyle { controller = child }
    return controller
  }

  override var preferredStatusBarStyle: UIStatusBarStyle {
    statusBarController?.preferredStatusBarStyle ?? .default
  }

  override var prefersStatusBarHidden: Bool {
    var controller = appController
    while let child = controller?.childForStatusBarHidden { controller = child }
    return controller?.prefersStatusBarHidden ?? false
  }

  override var supportedInterfaceOrientations: UIInterfaceOrientationMask {
    appController?.supportedInterfaceOrientations ?? .all
  }

  override var shouldAutorotate: Bool { true }
}

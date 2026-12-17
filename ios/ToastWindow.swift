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
/// questions to the app, so showing a toast never changes either.
final class ToastHostViewController: UIViewController {
  override func loadView() {
    let view = UIView()
    view.backgroundColor = .clear
    self.view = view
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

import UIKit
import os

/// The pill. Layout: [icon] [title / message] [action], attached to the top
/// or bottom edge. `update(with:…)` swaps the content in place.
///
/// View tree:
///   ToastView (shadow)
///   └ surface: solid rounded view, or Liquid Glass `UIVisualEffectView`
///     └ contentHost (in the glass view's `contentView`)
///       └ body: row of icon and texts, plus the action button
final class ToastView: UIView, UIGestureRecognizerDelegate {
  static let titleMaxLines = 2
  static let messageMaxLines = 3

  private(set) var content: ToastContent
  /// Edge the toast is attached to. Fixed for the toast's lifetime: an update
  /// does not move it.
  let position: ToastContent.Position

  /// Tap on the pill, or VoiceOver activate.
  var onTap: (() -> Void)?
  /// Swipe towards the edge, or the VoiceOver escape gesture.
  var onSwipe: (() -> Void)?
  /// The action button, or its VoiceOver custom action.
  var onAction: (() -> Void)?
  /// Called with `true` when a drag starts and `false` when it ends.
  var onDragStateChange: ((Bool) -> Void)?

  private var surface = UIView()
  private var usesGlass = false
  private let contentHost = UIView()
  private var body: UIView?
  private var bodyConstraints: [NSLayoutConstraint] = []
  private var iconView: UIView?
  private var actionButton: UIButton?
  private var maxWidth: CGFloat
  private var accent: UIColor
  private var widthLimit: NSLayoutConstraint!
  /// While the pill resizes, the shadow follows the layer's content instead
  /// of a fixed path, which would jump to the final size at once.
  private var isResizing = false
  private lazy var pillElement = ToastPillElement(accessibilityContainer: self)

  private static let logger = Logger(subsystem: "react-native-better-toasts", category: "toast")
  private static var reportedMissingIcons = Set<String>()

  private enum Metrics {
    static let verticalPadding: CGFloat = 13
    static let horizontalPadding: CGFloat = 20
    static let iconLeadingPadding: CGFloat = 16
    static let iconSpacing: CGFloat = 10
    static let minHeight: CGFloat = 48
    static let maxCornerRadius: CGFloat = 26
    /// The action button spans the pill's height minus this inset, so its
    /// touch target is at least 44 pt (the pill is at least 48 pt).
    static let actionVerticalInset: CGFloat = 2
    static let actionTrailingPadding: CGFloat = 4
    static let actionMinTouch: CGFloat = 44
    /// Share of the pill the action may take before its label truncates.
    static let actionMaxWidthRatio: CGFloat = 0.4
  }

  /// - Parameter accent: color of the action label (and of a custom icon on
  ///   a `none` toast) when the content has no tint.
  init(content: ToastContent, maxWidth: CGFloat, accent: UIColor, traits: UITraitCollection) {
    self.content = content
    self.position = content.position
    self.maxWidth = maxWidth
    self.accent = accent
    super.init(frame: .zero)
    translatesAutoresizingMaskIntoConstraints = false

    layer.shadowColor = UIColor.black.cgColor
    layer.shadowOffset = CGSize(width: 0, height: 4)
    layer.shadowRadius = 16

    contentHost.translatesAutoresizingMaskIntoConstraints = false
    applyMaterial(traits: traits)
    widthLimit = widthAnchor.constraint(lessThanOrEqualToConstant: maxWidth)
    NSLayoutConstraint.activate([
      widthLimit,
      heightAnchor.constraint(greaterThanOrEqualToConstant: Metrics.minHeight),
    ])
    installBody(makeBody(traits: traits))
    configureAccessibility()

    // Gestures are always attached; whether they may begin depends on the
    // current content, so an update from loading to success makes the pill
    // touchable without rebuilding it.
    let tap = UITapGestureRecognizer(target: self, action: #selector(handleTap))
    tap.delegate = self
    addGestureRecognizer(tap)
    let pan = UIPanGestureRecognizer(target: self, action: #selector(handlePan(_:)))
    pan.delegate = self
    addGestureRecognizer(pan)

    NotificationCenter.default.addObserver(
      self, selector: #selector(reduceTransparencyChanged),
      name: UIAccessibility.reduceTransparencyStatusDidChangeNotification, object: nil
    )
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

  // MARK: - Update in place

  /// Replaces the content without sliding the pill out and in: the pill
  /// animates to its new size while the old content fades out and the new
  /// content fades in (fades only with Reduce Motion).
  func update(with content: ToastContent, maxWidth: CGFloat, accent: UIColor, traits: UITraitCollection) {
    let reduceMotion = UIAccessibility.isReduceMotionEnabled
    self.content = content
    self.maxWidth = maxWidth
    self.accent = accent
    widthLimit.constant = maxWidth

    // Detach the old body from Auto Layout so it keeps its frame (centred in
    // the resizing pill) while it fades out.
    let old = body
    NSLayoutConstraint.deactivate(bodyConstraints)
    if let old {
      old.translatesAutoresizingMaskIntoConstraints = true
      old.autoresizingMask = [.flexibleLeftMargin, .flexibleRightMargin, .flexibleTopMargin, .flexibleBottomMargin]
    }
    applyMaterial(traits: traits)
    let new = makeBody(traits: traits)
    installBody(new)
    configureAccessibility()
    new.alpha = 0
    // Lay the new body out at the current size first, so it does not grow
    // from a zero frame.
    contentHost.layoutIfNeeded()

    let finish = { (_: Bool) in
      old?.removeFromSuperview()
      self.isResizing = false
      self.setNeedsLayout()
    }
    if reduceMotion {
      superview?.layoutIfNeeded()
      UIView.animate(withDuration: 0.2, delay: 0, options: [.allowUserInteraction, .beginFromCurrentState]) {
        old?.alpha = 0
        new.alpha = 1
      } completion: { finished in
        finish(finished)
      }
      return
    }
    isResizing = true
    layer.shadowPath = nil
    UIView.animate(withDuration: 0.15, delay: 0, options: [.curveEaseOut, .beginFromCurrentState]) {
      old?.alpha = 0
    }
    UIView.animate(
      withDuration: 0.45, delay: 0, usingSpringWithDamping: 0.82, initialSpringVelocity: 0,
      options: [.allowUserInteraction, .beginFromCurrentState]
    ) {
      self.superview?.layoutIfNeeded()
    } completion: { finished in
      finish(finished)
      self.playIconEffect()
    }
    UIView.animate(withDuration: 0.25, delay: 0.08, options: [.curveEaseOut, .allowUserInteraction]) {
      new.alpha = 1
    }
  }

  // MARK: - Material

  /// Liquid Glass needs the iOS 26 SDK and runtime, and is replaced by the
  /// solid look while Reduce Transparency is on.
  private static var glassAvailable: Bool {
    #if compiler(>=6.2)
    if #available(iOS 26.0, *) { return !UIAccessibility.isReduceTransparencyEnabled }
    #endif
    return false
  }

  private static func makeGlassSurface() -> UIVisualEffectView? {
    #if compiler(>=6.2)
    if #available(iOS 26.0, *) {
      let view = UIVisualEffectView(effect: UIGlassEffect(style: .regular))
      view.cornerConfiguration = .capsule(maximumRadius: Metrics.maxCornerRadius)
      return view
    }
    #endif
    return nil
  }

  /// Puts `contentHost` on a solid or glass surface, matching the content.
  /// Does nothing when the right surface is already in place.
  private func applyMaterial(traits: UITraitCollection) {
    let wantsGlass = content.material == .glass && Self.glassAvailable
    if surface.superview != nil && wantsGlass == usesGlass { return }

    let oldSurface = surface
    contentHost.removeFromSuperview()
    let newSurface: UIView
    let parent: UIView
    if wantsGlass, let glass = Self.makeGlassSurface() {
      newSurface = glass
      parent = glass.contentView
      usesGlass = true
    } else {
      newSurface = Self.makeSolidSurface(traits: traits)
      parent = newSurface
      usesGlass = false
    }
    newSurface.translatesAutoresizingMaskIntoConstraints = false
    insertSubview(newSurface, at: 0)
    parent.addSubview(contentHost)
    NSLayoutConstraint.activate([
      newSurface.topAnchor.constraint(equalTo: topAnchor),
      newSurface.bottomAnchor.constraint(equalTo: bottomAnchor),
      newSurface.leadingAnchor.constraint(equalTo: leadingAnchor),
      newSurface.trailingAnchor.constraint(equalTo: trailingAnchor),
      contentHost.topAnchor.constraint(equalTo: parent.topAnchor),
      contentHost.bottomAnchor.constraint(equalTo: parent.bottomAnchor),
      contentHost.leadingAnchor.constraint(equalTo: parent.leadingAnchor),
      contentHost.trailingAnchor.constraint(equalTo: parent.trailingAnchor),
    ])
    if oldSurface !== newSurface { oldSurface.removeFromSuperview() }
    surface = newSurface
    applyShadowOpacity()
    setNeedsLayout()
  }

  private static func makeSolidSurface(traits: UITraitCollection) -> UIView {
    let view = UIView()
    view.backgroundColor = UIColor { traits in
      traits.userInterfaceStyle == .dark
        ? UIColor(red: 0.17, green: 0.17, blue: 0.18, alpha: 1)
        : .white
    }
    view.layer.cornerCurve = .continuous
    view.layer.borderWidth = 1 / max(traits.displayScale, 1)
    return view
  }

  @objc private func reduceTransparencyChanged() {
    applyMaterial(traits: traitCollection)
  }

  // MARK: - Layout

  private func installBody(_ newBody: UIView) {
    contentHost.addSubview(newBody)
    bodyConstraints = [
      newBody.topAnchor.constraint(equalTo: contentHost.topAnchor),
      newBody.bottomAnchor.constraint(equalTo: contentHost.bottomAnchor),
      newBody.leadingAnchor.constraint(equalTo: contentHost.leadingAnchor),
      newBody.trailingAnchor.constraint(equalTo: contentHost.trailingAnchor),
    ]
    NSLayoutConstraint.activate(bodyConstraints)
    body = newBody
  }

  /// Builds the icon, texts and action for the current content. The texts are
  /// fitted to the width left after the icon and the button.
  private func makeBody(traits: UITraitCollection) -> UIView {
    let body = UIView()
    body.translatesAutoresizingMaskIntoConstraints = false

    let icon = makeIconView(traits: traits)
    let button = makeActionButton(traits: traits)
    iconView = icon
    actionButton = button

    let iconWidth = icon.map { $0.intrinsicContentSize.width + Metrics.iconSpacing } ?? 0
    let buttonMaxWidth = floor(maxWidth * Metrics.actionMaxWidthRatio)
    let buttonWidth = button.map {
      max(min($0.intrinsicContentSize.width, buttonMaxWidth), Metrics.actionMinTouch) + Metrics.actionTrailingPadding
    } ?? 0
    let leading = icon == nil ? Metrics.horizontalPadding : Metrics.iconLeadingPadding
    let trailing = button == nil ? Metrics.horizontalPadding : Metrics.iconSpacing
    let textWidth = floor(maxWidth - leading - trailing - iconWidth - buttonWidth) - 2

    let titleLabel = UILabel()
    let messageLabel = UILabel()
    let titleFont = Self.titleFont(traits: traits)
    let messageFont = Self.font(.footnote, size: 13, weight: .regular, max: 20, traits: traits)
    configure(titleLabel, font: titleFont, color: .label, lines: Self.titleMaxLines)
    configure(messageLabel, font: messageFont, color: .secondaryLabel, lines: Self.messageMaxLines)
    titleLabel.text = ToastTextFitter.fit(content.title, font: titleFont, width: textWidth, maxLines: Self.titleMaxLines)
    titleLabel.preferredMaxLayoutWidth = textWidth
    if let message = content.message, !message.isEmpty {
      messageLabel.text = ToastTextFitter.fit(message, font: messageFont, width: textWidth, maxLines: Self.messageMaxLines)
      messageLabel.preferredMaxLayoutWidth = textWidth
    } else {
      messageLabel.isHidden = true
    }
    // Text is centred only when it is alone in the pill.
    let centred = icon == nil && button == nil
    titleLabel.textAlignment = centred ? .center : .natural
    messageLabel.textAlignment = centred ? .center : .natural

    let texts = UIStackView(arrangedSubviews: [titleLabel, messageLabel])
    texts.axis = .vertical
    texts.alignment = centred ? .center : .leading
    texts.spacing = 2

    let row = UIStackView(arrangedSubviews: [icon, texts].compactMap { $0 })
    row.axis = .horizontal
    row.alignment = .center
    row.spacing = Metrics.iconSpacing
    row.translatesAutoresizingMaskIntoConstraints = false
    body.addSubview(row)

    var constraints = [
      row.leadingAnchor.constraint(equalTo: body.leadingAnchor, constant: leading),
      row.topAnchor.constraint(greaterThanOrEqualTo: body.topAnchor, constant: Metrics.verticalPadding),
      row.bottomAnchor.constraint(lessThanOrEqualTo: body.bottomAnchor, constant: -Metrics.verticalPadding),
      row.centerYAnchor.constraint(equalTo: body.centerYAnchor),
    ]
    if let button {
      // Outside the row, so it can be taller than the text for its touch
      // target without making the pill taller.
      body.addSubview(button)
      constraints += [
        row.trailingAnchor.constraint(equalTo: button.leadingAnchor, constant: -trailing),
        button.trailingAnchor.constraint(equalTo: body.trailingAnchor, constant: -Metrics.actionTrailingPadding),
        button.topAnchor.constraint(equalTo: body.topAnchor, constant: Metrics.actionVerticalInset),
        button.bottomAnchor.constraint(equalTo: body.bottomAnchor, constant: -Metrics.actionVerticalInset),
        button.widthAnchor.constraint(greaterThanOrEqualToConstant: Metrics.actionMinTouch),
        button.widthAnchor.constraint(lessThanOrEqualToConstant: buttonMaxWidth),
      ]
    } else {
      constraints.append(row.trailingAnchor.constraint(equalTo: body.trailingAnchor, constant: -trailing))
    }
    NSLayoutConstraint.activate(constraints)
    let hug = row.topAnchor.constraint(equalTo: body.topAnchor, constant: Metrics.verticalPadding)
    hug.priority = .defaultHigh
    hug.isActive = true
    return body
  }

  private func configure(_ label: UILabel, font: UIFont, color: UIColor, lines: Int) {
    label.font = font
    label.textColor = color
    label.numberOfLines = lines
    // Our text is pre-fitted on word boundaries; tail truncation is only a
    // fallback for a single word that is wider than the toast.
    label.lineBreakMode = .byTruncatingTail
    label.adjustsFontForContentSizeCategory = true
    label.setContentCompressionResistancePriority(.required, for: .vertical)
    label.isAccessibilityElement = false
  }

  private var tint: UIColor? {
    content.tint.map { UIColor(red: $0.red, green: $0.green, blue: $0.blue, alpha: $0.alpha) }
  }

  private func makeIconView(traits: UITraitCollection) -> UIView? {
    let size = min(UIFontMetrics(forTextStyle: .subheadline).scaledValue(for: 22, compatibleWith: traits), 30)
    if content.icon == .spinner {
      let spinner = UIActivityIndicatorView(style: .medium)
      spinner.color = tint ?? .secondaryLabel
      spinner.startAnimating()
      spinner.setContentHuggingPriority(.required, for: .horizontal)
      spinner.setContentCompressionResistancePriority(.required, for: .horizontal)
      return spinner
    }

    let image: UIImage?
    let defaultColor: UIColor
    switch content.icon {
    case .success:
      defaultColor = .systemGreen
    case .error:
      defaultColor = .systemRed
    case .none, .spinner:
      defaultColor = accent
    }
    if let name = content.iconName, !name.isEmpty, let custom = Self.customIcon(named: name, size: size) {
      image = custom
    } else {
      let config = UIImage.SymbolConfiguration(pointSize: size, weight: .semibold)
      switch content.icon {
      case .success: image = UIImage(systemName: "checkmark.circle.fill", withConfiguration: config)
      case .error: image = UIImage(systemName: "xmark.circle.fill", withConfiguration: config)
      case .none, .spinner: image = nil
      }
    }
    guard let image else { return nil }
    let view = UIImageView(image: image)
    view.tintColor = tint ?? defaultColor
    view.contentMode = .center
    view.setContentHuggingPriority(.required, for: .horizontal)
    view.setContentCompressionResistancePriority(.required, for: .horizontal)
    return view
  }

  /// An SF Symbol, else an image from the app's asset catalog (scaled to the
  /// icon size and template-rendered so the tint applies). Logs once per
  /// missing name and returns `nil`, which falls back to the preset icon.
  private static func customIcon(named name: String, size: CGFloat) -> UIImage? {
    let config = UIImage.SymbolConfiguration(pointSize: size, weight: .semibold)
    if let symbol = UIImage(systemName: name, withConfiguration: config) { return symbol }
    if let asset = UIImage(named: name), asset.size.width > 0, asset.size.height > 0 {
      let scale = min(size / asset.size.width, size / asset.size.height)
      let fitted = CGSize(width: (asset.size.width * scale).rounded(), height: (asset.size.height * scale).rounded())
      let resized = UIGraphicsImageRenderer(size: fitted).image { _ in
        asset.draw(in: CGRect(origin: .zero, size: fitted))
      }
      return resized.withRenderingMode(.alwaysTemplate)
    }
    if reportedMissingIcons.insert(name).inserted {
      logger.warning("Icon \"\(name, privacy: .public)\" is neither an SF Symbol nor an asset catalog image; using the preset icon.")
    }
    return nil
  }

  private func makeActionButton(traits: UITraitCollection) -> UIButton? {
    guard content.hasAction, let label = content.actionLabel else { return nil }
    let font = Self.titleFont(traits: traits)
    var config = UIButton.Configuration.plain()
    config.title = label
    config.baseForegroundColor = tint ?? accent
    config.contentInsets = NSDirectionalEdgeInsets(top: 0, leading: 10, bottom: 0, trailing: 12)
    // A truncating mode keeps the title on one line.
    config.titleLineBreakMode = .byTruncatingTail
    config.titleTextAttributesTransformer = UIConfigurationTextAttributesTransformer { attributes in
      var attributes = attributes
      attributes.font = font
      return attributes
    }
    let button = UIButton(configuration: config)
    button.translatesAutoresizingMaskIntoConstraints = false
    button.titleLabel?.numberOfLines = 1
    button.setContentHuggingPriority(.required, for: .horizontal)
    button.setContentCompressionResistancePriority(.defaultHigh, for: .horizontal)
    button.accessibilityLabel = label
    button.addTarget(self, action: #selector(handleAction), for: .primaryActionTriggered)
    return button
  }

  static func font(_ style: UIFont.TextStyle, size: CGFloat, weight: UIFont.Weight, max: CGFloat, traits: UITraitCollection) -> UIFont {
    UIFontMetrics(forTextStyle: style).scaledFont(
      for: .systemFont(ofSize: size, weight: weight),
      maximumPointSize: max,
      compatibleWith: traits
    )
  }

  /// Title and action label share this font.
  private static func titleFont(traits: UITraitCollection) -> UIFont {
    font(.subheadline, size: 15, weight: .semibold, max: 23, traits: traits)
  }

  override func layoutSubviews() {
    super.layoutSubviews()
    let radius = min(bounds.height / 2, Metrics.maxCornerRadius)
    // The glass view shapes itself with its corner configuration.
    if !usesGlass { surface.layer.cornerRadius = radius }
    layer.shadowPath = isResizing ? nil : UIBezierPath(roundedRect: bounds, cornerRadius: radius).cgPath
  }

  override func traitCollectionDidChange(_ previous: UITraitCollection?) {
    super.traitCollectionDidChange(previous)
    applyShadowOpacity()
  }

  private func applyShadowOpacity() {
    let dark = traitCollection.userInterfaceStyle == .dark
    // Liquid Glass brings its own edge and depth; the heavy custom shadow
    // would make it look like a solid card.
    layer.shadowOpacity = usesGlass ? 0 : (dark ? 0.45 : 0.14)
    if !usesGlass {
      surface.layer.borderColor = (dark ? UIColor(white: 1, alpha: 0.10) : UIColor(white: 0, alpha: 0.06)).cgColor
    }
  }

  /// Plays the icon animation once the toast is on screen.
  func playIconEffect() {
    guard !UIAccessibility.isReduceMotionEnabled, content.icon != .spinner,
          let imageView = iconView as? UIImageView else { return }
    if #available(iOS 17.0, *) {
      imageView.addSymbolEffect(.bounce, options: .nonRepeating)
    }
  }

  // MARK: - Touches

  /// A loading toast lets touches through to the app, except on its action
  /// button (e.g. "Cancel").
  override func hitTest(_ point: CGPoint, with event: UIEvent?) -> UIView? {
    let hit = super.hitTest(point, with: event)
    if content.isDismissible { return hit }
    if let hit, let button = actionButton, hit.isDescendant(of: button) { return hit }
    return nil
  }

  override func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
    content.isDismissible && super.gestureRecognizerShouldBegin(recognizer)
  }

  func gestureRecognizer(_ recognizer: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
    // A tap on the action button is the button's, not a tap on the pill.
    if recognizer is UITapGestureRecognizer, let button = actionButton, let view = touch.view {
      return !view.isDescendant(of: button)
    }
    return true
  }

  // MARK: - Accessibility

  /// Without an action the pill is one element. With an action it is a
  /// container of the pill text and the button, so VoiceOver can reach the
  /// button; the pill text also offers the action as a custom action.
  private func configureAccessibility() {
    let traits: UIAccessibilityTraits = content.icon == .spinner ? [.staticText, .updatesFrequently] : .staticText
    if let button = actionButton, let label = content.actionLabel {
      isAccessibilityElement = false
      accessibilityLabel = nil
      pillElement.accessibilityLabel = content.accessibilityText
      pillElement.accessibilityTraits = traits
      pillElement.onActivate = { [weak self] in self?.accessibilityActivate() ?? false }
      pillElement.onEscape = { [weak self] in self?.accessibilityPerformEscape() ?? false }
      pillElement.frameProvider = { [weak self] in
        guard let self else { return .zero }
        return UIAccessibility.convertToScreenCoordinates(self.pillTextFrame(), in: self)
      }
      pillElement.accessibilityCustomActions = [
        UIAccessibilityCustomAction(name: label) { [weak self] _ in
          self?.onAction?()
          return true
        },
      ]
      accessibilityElements = [pillElement, button]
    } else {
      accessibilityElements = nil
      isAccessibilityElement = true
      accessibilityLabel = content.accessibilityText
      accessibilityTraits = traits
    }
  }

  /// The pill without the button, so touch exploration (and UI tests) find
  /// the button. Computed on demand: the button is laid out after the pill.
  private func pillTextFrame() -> CGRect {
    guard let button = actionButton, button.window != nil else { return bounds }
    let buttonFrame = button.convert(button.bounds, to: self)
    var frame = bounds
    if buttonFrame.midX > bounds.midX {
      frame.size.width = max(buttonFrame.minX - frame.minX, 0)
    } else {
      frame.size.width = max(frame.maxX - buttonFrame.maxX, 0)
      frame.origin.x = buttonFrame.maxX
    }
    return frame
  }

  override func accessibilityActivate() -> Bool {
    guard content.isDismissible else { return false }
    onTap?()
    return true
  }

  override func accessibilityPerformEscape() -> Bool {
    guard content.isDismissible else { return false }
    onSwipe?()
    return true
  }

  // MARK: - Gestures

  @objc private func handleTap() {
    onTap?()
  }

  @objc private func handleAction() {
    onAction?()
  }

  @objc private func handlePan(_ pan: UIPanGestureRecognizer) {
    let dy = pan.translation(in: superview).y
    // Positive when moving towards the edge the toast is attached to.
    let towardsEdge = position == .top ? -dy : dy
    switch pan.state {
    case .began:
      onDragStateChange?(true)
    case .changed:
      // Follow the finger towards the edge, resist the other way.
      let offset = towardsEdge >= 0 ? towardsEdge : -pow(-towardsEdge, 0.7)
      transform = CGAffineTransform(translationX: 0, y: position == .top ? -offset : offset)
    case .ended, .cancelled, .failed:
      let velocity = pan.velocity(in: superview).y * (position == .top ? -1 : 1)
      let swiped = towardsEdge > bounds.height * 0.3 || velocity > 400
      if pan.state == .ended && swiped && content.isDismissible {
        onSwipe?()
      } else {
        UIView.animate(withDuration: 0.4, delay: 0, usingSpringWithDamping: 0.75, initialSpringVelocity: 0, options: [.allowUserInteraction, .beginFromCurrentState]) {
          self.transform = .identity
        }
        onDragStateChange?(false)
      }
    default:
      break
    }
  }
}

/// The pill's text as a VoiceOver element when the pill also has an action
/// button. Activate and escape are forwarded to the pill.
private final class ToastPillElement: UIAccessibilityElement {
  var onActivate: (() -> Bool)?
  var onEscape: (() -> Bool)?
  /// Screen frame, computed when asked, so it follows layout and animations.
  var frameProvider: (() -> CGRect)?

  override var accessibilityFrame: CGRect {
    get { frameProvider?() ?? super.accessibilityFrame }
    set { super.accessibilityFrame = newValue }
  }

  override func accessibilityActivate() -> Bool {
    onActivate?() ?? false
  }

  override func accessibilityPerformEscape() -> Bool {
    onEscape?() ?? false
  }
}

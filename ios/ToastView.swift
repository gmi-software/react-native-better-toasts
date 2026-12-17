import UIKit

/// The pill. Layout: [icon] [title / message], centred at the top.
final class ToastView: UIView {
  static let titleMaxLines = 2
  static let messageMaxLines = 3

  let content: ToastContent
  /// Called when the user taps or swipes the toast away.
  var onDismissGesture: (() -> Void)?
  /// Called with `true` when a drag starts and `false` when it ends.
  var onDragStateChange: ((Bool) -> Void)?

  private let background = UIView()
  private let titleLabel = UILabel()
  private let messageLabel = UILabel()
  private var iconView: UIView?

  private enum Metrics {
    static let verticalPadding: CGFloat = 13
    static let horizontalPadding: CGFloat = 20
    static let iconLeadingPadding: CGFloat = 16
    static let iconSpacing: CGFloat = 10
    static let minHeight: CGFloat = 48
    static let maxCornerRadius: CGFloat = 26
  }

  init(content: ToastContent, maxWidth: CGFloat, traits: UITraitCollection) {
    self.content = content
    super.init(frame: .zero)
    translatesAutoresizingMaskIntoConstraints = false
    build(maxWidth: maxWidth, traits: traits)
    configureAccessibility()
    if content.isDismissible {
      addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(handleTap)))
      addGestureRecognizer(UIPanGestureRecognizer(target: self, action: #selector(handlePan(_:))))
    } else {
      // A loading toast must not block the screen under it.
      isUserInteractionEnabled = false
    }
  }

  @available(*, unavailable)
  required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

  // MARK: - Layout

  private func build(maxWidth: CGFloat, traits: UITraitCollection) {
    background.translatesAutoresizingMaskIntoConstraints = false
    background.backgroundColor = UIColor { traits in
      traits.userInterfaceStyle == .dark
        ? UIColor(red: 0.17, green: 0.17, blue: 0.18, alpha: 1)
        : .white
    }
    background.layer.cornerCurve = .continuous
    background.layer.borderWidth = 1 / max(traits.displayScale, 1)
    addSubview(background)

    layer.shadowColor = UIColor.black.cgColor
    layer.shadowOffset = CGSize(width: 0, height: 4)
    layer.shadowRadius = 16
    applyShadowOpacity()

    let icon = makeIconView(traits: traits)
    iconView = icon
    let iconWidth = icon.map { $0.intrinsicContentSize.width + Metrics.iconSpacing } ?? 0
    let leading = icon == nil ? Metrics.horizontalPadding : Metrics.iconLeadingPadding
    let textWidth = floor(maxWidth - leading - Metrics.horizontalPadding - iconWidth) - 2

    let titleFont = Self.font(.subheadline, size: 15, weight: .semibold, max: 23, traits: traits)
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
    let centred = icon == nil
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
    background.addSubview(row)

    NSLayoutConstraint.activate([
      background.topAnchor.constraint(equalTo: topAnchor),
      background.bottomAnchor.constraint(equalTo: bottomAnchor),
      background.leadingAnchor.constraint(equalTo: leadingAnchor),
      background.trailingAnchor.constraint(equalTo: trailingAnchor),
      widthAnchor.constraint(lessThanOrEqualToConstant: maxWidth),
      heightAnchor.constraint(greaterThanOrEqualToConstant: Metrics.minHeight),
      row.leadingAnchor.constraint(equalTo: background.leadingAnchor, constant: leading),
      row.trailingAnchor.constraint(equalTo: background.trailingAnchor, constant: -Metrics.horizontalPadding),
      row.topAnchor.constraint(greaterThanOrEqualTo: background.topAnchor, constant: Metrics.verticalPadding),
      row.bottomAnchor.constraint(lessThanOrEqualTo: background.bottomAnchor, constant: -Metrics.verticalPadding),
      row.centerYAnchor.constraint(equalTo: background.centerYAnchor),
    ])
    let hug = row.topAnchor.constraint(equalTo: background.topAnchor, constant: Metrics.verticalPadding)
    hug.priority = .defaultHigh
    hug.isActive = true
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

  private func makeIconView(traits: UITraitCollection) -> UIView? {
    let size = min(UIFontMetrics(forTextStyle: .subheadline).scaledValue(for: 22, compatibleWith: traits), 30)
    switch content.icon {
    case .none:
      return nil
    case .spinner:
      let spinner = UIActivityIndicatorView(style: .medium)
      spinner.color = .secondaryLabel
      spinner.startAnimating()
      spinner.setContentHuggingPriority(.required, for: .horizontal)
      spinner.setContentCompressionResistancePriority(.required, for: .horizontal)
      return spinner
    case .success, .error:
      let isSuccess = content.icon == .success
      let config = UIImage.SymbolConfiguration(pointSize: size, weight: .semibold)
      let image = UIImage(systemName: isSuccess ? "checkmark.circle.fill" : "xmark.circle.fill", withConfiguration: config)
      let view = UIImageView(image: image)
      view.tintColor = isSuccess ? .systemGreen : .systemRed
      view.contentMode = .center
      view.setContentHuggingPriority(.required, for: .horizontal)
      view.setContentCompressionResistancePriority(.required, for: .horizontal)
      return view
    }
  }

  static func font(_ style: UIFont.TextStyle, size: CGFloat, weight: UIFont.Weight, max: CGFloat, traits: UITraitCollection) -> UIFont {
    UIFontMetrics(forTextStyle: style).scaledFont(
      for: .systemFont(ofSize: size, weight: weight),
      maximumPointSize: max,
      compatibleWith: traits
    )
  }

  override func layoutSubviews() {
    super.layoutSubviews()
    let radius = min(bounds.height / 2, Metrics.maxCornerRadius)
    background.layer.cornerRadius = radius
    layer.shadowPath = UIBezierPath(roundedRect: bounds, cornerRadius: radius).cgPath
  }

  override func traitCollectionDidChange(_ previous: UITraitCollection?) {
    super.traitCollectionDidChange(previous)
    applyShadowOpacity()
  }

  private func applyShadowOpacity() {
    let dark = traitCollection.userInterfaceStyle == .dark
    layer.shadowOpacity = dark ? 0.45 : 0.14
    background.layer.borderColor = (dark ? UIColor(white: 1, alpha: 0.10) : UIColor(white: 0, alpha: 0.06)).cgColor
  }

  /// Plays the icon animation once the toast is on screen.
  func playIconEffect() {
    guard !UIAccessibility.isReduceMotionEnabled, content.icon == .success || content.icon == .error else { return }
    if #available(iOS 17.0, *) {
      (iconView as? UIImageView)?.addSymbolEffect(.bounce, options: .nonRepeating)
    }
  }

  // MARK: - Accessibility

  private func configureAccessibility() {
    isAccessibilityElement = true
    accessibilityLabel = content.accessibilityText
    accessibilityTraits = content.icon == .spinner ? [.staticText, .updatesFrequently] : .staticText
  }

  override func accessibilityActivate() -> Bool {
    guard content.isDismissible else { return false }
    onDismissGesture?()
    return true
  }

  override func accessibilityPerformEscape() -> Bool {
    guard content.isDismissible else { return false }
    onDismissGesture?()
    return true
  }

  // MARK: - Gestures

  @objc private func handleTap() {
    onDismissGesture?()
  }

  @objc private func handlePan(_ pan: UIPanGestureRecognizer) {
    let dy = pan.translation(in: superview).y
    switch pan.state {
    case .began:
      onDragStateChange?(true)
    case .changed:
      // Follow the finger upwards, resist downwards.
      let offset = dy < 0 ? dy : pow(dy, 0.7)
      transform = CGAffineTransform(translationX: 0, y: offset)
    case .ended, .cancelled, .failed:
      let velocity = pan.velocity(in: superview).y
      if pan.state == .ended && (dy < -bounds.height * 0.3 || velocity < -400) {
        onDismissGesture?()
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

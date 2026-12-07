#if canImport(UIKit) // The app itself only builds for iOS; on Linux only PintinoCore and its tests build.
import PintinoCore
import UIKit

/// "Starry Night": a deep-blue look for calm drawing, with glowing colors and a sky of stars.
enum Sky {
    static let bg: UInt32 = 0xFF14_1A3A
    static let surface: UInt32 = 0xFF23_2B5E
    static let surface2: UInt32 = 0xFF2E_3876
    static let ink: UInt32 = 0xFFF2_F4FF
    static let muted: UInt32 = 0xFFA3_ACDB
    static let accent: UInt32 = 0xFF7C_F0FF
    static let selected: UInt32 = 0xFF33_407F

    static func heavy(_ size: CGFloat) -> UIFont { .systemFont(ofSize: size, weight: .heavy) }
    static func bold(_ size: CGFloat) -> UIFont { .systemFont(ofSize: size, weight: .bold) }
}

/// The night sky: two soft glows and stars scattered at random but never in clumps.
/// A fixed seed gives every screen of the same size the same sky.
final class StarrySkyView: UIView {
    private struct Star {
        let path: CGPath
        let color: UInt32
        let glow: CGFloat
    }

    private var stars: [Star] = []
    private var builtFor = CGSize.zero

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = UIColor(argb: Sky.bg)
        contentMode = .redraw
    }

    required init?(coder: NSCoder) { fatalError() }

    private static let tints: [UInt32] = [0xFFFF_FFFF, 0xFFFF_FFFF, 0xFFFF_F4C2, 0xFFD7_E3FF, 0xFFFF_E0F1]

    /// A four-pointed twinkle in a 24×24 box.
    private static let twinkle: CGPath = {
        let p = CGMutablePath()
        p.move(to: CGPoint(x: 12, y: 0))
        p.addCurve(to: CGPoint(x: 24, y: 12), control1: CGPoint(x: 13, y: 8), control2: CGPoint(x: 16, y: 11))
        p.addCurve(to: CGPoint(x: 12, y: 24), control1: CGPoint(x: 16, y: 13), control2: CGPoint(x: 13, y: 16))
        p.addCurve(to: CGPoint(x: 0, y: 12), control1: CGPoint(x: 11, y: 16), control2: CGPoint(x: 8, y: 13))
        p.addCurve(to: CGPoint(x: 12, y: 0), control1: CGPoint(x: 8, y: 11), control2: CGPoint(x: 11, y: 8))
        p.closeSubpath()
        return p
    }()

    /// A classic five-pointed star in a 24×24 box.
    private static let star: CGPath = {
        let points: [CGFloat] = [12, 1.5, 14.8, 8.7, 22.5, 9.1, 16.5, 14, 18.5, 21.5, 12, 17.3, 5.5, 21.5, 7.5, 14, 1.5, 9.1, 9.2, 8.7]
        let p = CGMutablePath()
        p.addLines(between: stride(from: 0, to: points.count, by: 2).map { CGPoint(x: points[$0], y: points[$0 + 1]) })
        p.closeSubpath()
        return p
    }()

    private func buildStars() {
        let w = bounds.width, h = bounds.height
        builtFor = bounds.size
        var random = SeededRandom(seed: 7)
        func rnd() -> CGFloat { CGFloat(random.nextDouble()) }
        let count = min(max(Int((w * h / 6500).rounded()), 35), 150)
        let gap = sqrt(w * h / CGFloat(count)) * 0.6
        var points: [CGPoint] = []
        var tries = 0
        while points.count < count && tries < count * 60 {
            tries += 1
            let p = CGPoint(x: rnd() * w, y: rnd() * h)
            let need = gap * (0.35 + rnd() * 0.75)
            if points.allSatisfy({ hypot($0.x - p.x, $0.y - p.y) > need }) { points.append(p) }
        }
        stars = points.map { p in
            let size = 5 + pow(rnd(), 2.8) * 20 // mostly small, a few big ones
            let color = StarrySkyView.tints[random.nextInt(StarrySkyView.tints.count)]
            let alpha = 0.5 + rnd() * 0.5
            let sparkle = size > 13 || rnd() < 0.55
            let t = CGAffineTransform(translationX: p.x, y: p.y)
                .rotated(by: (rnd() * 50 - 25) * .pi / 180)
                .scaledBy(x: size / 24, y: size / 24)
                .translatedBy(x: -12, y: -12)
            let path = (sparkle ? StarrySkyView.twinkle : StarrySkyView.star).transformed(t)
            return Star(path: path, color: withAlpha(color, alpha), glow: size > 11 ? size / 4 : 0)
        }
    }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        if builtFor != bounds.size { buildStars() }
        ctx.setFillColor(UIColor(argb: Sky.bg).cgColor)
        ctx.fill(bounds)
        glow(ctx, CGPoint(x: bounds.width * 0.85, y: 0), 0xFF2B_2F7A, solid: 220, radius: 420)
        glow(ctx, CGPoint(x: 0, y: bounds.height), 0xFF22_285E, solid: 160, radius: 380)
        for star in stars {
            ctx.saveGState()
            if star.glow > 0 { ctx.setShadow(offset: .zero, blur: star.glow, color: UIColor(argb: star.color).cgColor) }
            ctx.setFillColor(UIColor(argb: star.color).cgColor)
            ctx.addPath(star.path)
            ctx.fillPath()
            ctx.restoreGState()
        }
    }

    private func glow(_ ctx: CGContext, _ center: CGPoint, _ color: UInt32, solid: CGFloat, radius: CGFloat) {
        let colors = [UIColor(argb: color).cgColor, UIColor(argb: color).cgColor, UIColor(argb: color & 0xFF_FFFF).cgColor] as CFArray
        guard let gradient = CGGradient(colorsSpace: CGColorSpace(name: CGColorSpace.sRGB), colors: colors, locations: [0, solid / radius, 1]) else { return }
        ctx.drawRadialGradient(gradient, startCenter: center, startRadius: 0, endCenter: center, endRadius: radius, options: [])
    }
}

/// The base of every screen: the starry sky behind everything.
class SkyViewController: UIViewController {
    override func loadView() {
        view = StarrySkyView()
    }

    override var prefersStatusBarHidden: Bool { false }
    override var preferredStatusBarStyle: UIStatusBarStyle { .lightContent }
}

/// A square button holding one view (an icon, a dot, a preview) at `contentRatio` of its size.
/// When `on`, it glows with a light ring.
final class GlowButton: UIControl {
    let content: UIView
    private let contentRatio: CGFloat
    private let fill: UInt32
    private let cornerRadius: CGFloat?
    private let shape = CAShapeLayer()
    private let ring = CAShapeLayer()
    private let inset: CGFloat = 3

    var on = false { didSet { update() } }

    init(content: UIView, contentRatio: CGFloat, fill: UInt32 = 0, cornerRadius: CGFloat? = nil) {
        self.content = content
        self.contentRatio = contentRatio
        self.fill = fill
        self.cornerRadius = cornerRadius
        super.init(frame: .zero)
        layer.addSublayer(shape)
        layer.addSublayer(ring)
        ring.fillColor = nil
        ring.strokeColor = UIColor(argb: Sky.accent).cgColor
        ring.lineWidth = inset
        shape.shadowColor = UIColor(argb: Sky.accent).cgColor
        shape.shadowOffset = .zero
        shape.shadowRadius = 7
        content.isUserInteractionEnabled = false
        addSubview(content)
        update()
    }

    required init?(coder: NSCoder) { fatalError() }

    override func layoutSubviews() {
        super.layoutSubviews()
        let size = min(bounds.width, bounds.height) * contentRatio
        content.frame = CGRect(x: (bounds.width - size) / 2, y: (bounds.height - size) / 2, width: size, height: size)
        let rect = bounds.insetBy(dx: inset, dy: inset)
        let radius = cornerRadius ?? rect.width / 2
        shape.path = CGPath(roundedRect: rect, cornerWidth: min(radius, rect.width / 2), cornerHeight: min(radius, rect.height / 2), transform: nil)
        shape.shadowPath = shape.path
        let outer = rect.insetBy(dx: -inset / 2, dy: -inset / 2)
        let outerRadius = min(radius + inset / 2, outer.width / 2)
        ring.path = CGPath(roundedRect: outer, cornerWidth: outerRadius, cornerHeight: outerRadius, transform: nil)
    }

    private func update() {
        shape.fillColor = on ? UIColor(argb: Sky.selected).cgColor : (fill >> 24 > 0 ? UIColor(argb: fill).cgColor : nil)
        shape.shadowOpacity = on ? 0.55 : 0
        ring.isHidden = !on
    }

    override var isHighlighted: Bool {
        didSet { content.alpha = isHighlighted ? 0.6 : 1 }
    }

    func onTap(_ action: @escaping () -> Void) {
        addAction(UIAction { _ in action() }, for: .touchUpInside)
    }
}

/// Round, glowing color swatches; the chosen one gets a white ring and grows a little.
/// With `columns` = 0 they form one row (the palette above the board), otherwise a grid filling
/// the width. With `onMore`, a last swatch with a rainbow edge opens more colors; once a `custom`
/// color has been chosen there, that swatch shows it. With `numbered`, every swatch carries its number.
final class PaletteView: UIView {
    private let colors: [UInt32]
    private let columns: Int
    private let numbered: Bool
    private let onMore: (() -> Void)?
    private let onPick: (UInt32) -> Void
    private let padding: CGFloat = 10
    private let rowCell: CGFloat = 50
    private let ring: CGFloat = 3
    private var lastWidth: CGFloat = 0

    /// The highlighted color, or nil when none is (e.g. while a wallpaper is chosen).
    var selected: UInt32? { didSet { setNeedsDisplay() } }
    var custom: UInt32? { didSet { setNeedsDisplay() } }

    init(colors: [UInt32], columns: Int = 0, numbered: Bool = false, onMore: (() -> Void)? = nil, onPick: @escaping (UInt32) -> Void) {
        self.colors = colors
        self.columns = columns
        self.numbered = numbered
        self.onMore = onMore
        self.onPick = onPick
        super.init(frame: .zero)
        backgroundColor = .clear
        isOpaque = false
        contentMode = .redraw
        addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(tapped(_:))))
        accessibilityLabel = tr("more_colors")
    }

    required init?(coder: NSCoder) { fatalError() }

    private var count: Int { colors.count + (onMore != nil ? 1 : 0) }

    private var cell: CGFloat {
        columns == 0 ? rowCell : max(1, (bounds.width - 2 * padding) / CGFloat(columns))
    }

    override var intrinsicContentSize: CGSize {
        if columns == 0 { return CGSize(width: CGFloat(count) * rowCell + 2 * padding, height: UIView.noIntrinsicMetric) }
        let rows = (count + columns - 1) / columns
        let c = bounds.width > 0 ? cell : 30
        return CGSize(width: UIView.noIntrinsicMetric, height: CGFloat(rows) * c + 2 * padding)
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        if columns > 0 && bounds.width != lastWidth {
            lastWidth = bounds.width
            invalidateIntrinsicContentSize()
        }
    }

    /// Where the first swatch of the row begins; it is centered when there is more room than it needs.
    private var start: CGFloat { max(padding, (bounds.width - CGFloat(count) * cell) / 2) }

    private func center(_ i: Int) -> CGPoint {
        if columns == 0 { return CGPoint(x: start + cell * (CGFloat(i) + 0.5), y: bounds.height / 2) }
        return CGPoint(x: padding + cell * (CGFloat(i % columns) + 0.5), y: padding + cell * (CGFloat(i / columns) + 0.5))
    }

    private func index(at p: CGPoint) -> Int? {
        if columns == 0 {
            let offset = p.x - start
            guard offset >= 0 else { return nil }
            let i = Int(offset / cell)
            return i < count ? i : nil
        }
        guard p.x >= padding, p.y >= padding else { return nil }
        let col = Int((p.x - padding) / cell), row = Int((p.y - padding) / cell)
        guard col < columns else { return nil }
        let i = row * columns + col
        return i < count ? i : nil
    }

    @objc private func tapped(_ gesture: UITapGestureRecognizer) {
        guard let i = index(at: gesture.location(in: self)) else { return }
        if i < colors.count { onPick(colors[i]) } else { onMore?() }
    }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        let radius = cell * 0.4
        for i in 0..<count {
            let c = center(i)
            if i < colors.count {
                swatch(ctx, c, radius, colors[i], colors[i] == selected)
                if numbered {
                    let textColor = luminance(colors[i]) > 0.45 ? UIColor(argb: 0xFF26_3056) : .white
                    drawCenteredText(String(i + 1), at: c, font: Sky.heavy(radius * 1.1), color: textColor)
                }
            } else {
                moreSwatch(ctx, c, radius)
            }
        }
    }

    private func disc(_ ctx: CGContext, _ c: CGPoint, _ r: CGFloat, _ color: UInt32) {
        ctx.setFillColor(UIColor(argb: color).cgColor)
        ctx.fillEllipse(in: CGRect(x: c.x - r, y: c.y - r, width: 2 * r, height: 2 * r))
    }

    private func edge(_ ctx: CGContext, _ c: CGPoint, _ r: CGFloat) {
        ctx.setStrokeColor(UIColor(argb: 0x26FF_FFFF).cgColor)
        ctx.setLineWidth(1)
        ctx.strokeEllipse(in: CGRect(x: c.x - r, y: c.y - r, width: 2 * r, height: 2 * r))
    }

    private func swatch(_ ctx: CGContext, _ c: CGPoint, _ radius: CGFloat, _ color: UInt32, _ chosen: Bool) {
        ctx.saveGState()
        if chosen {
            let r = radius * 1.12
            ctx.setShadow(offset: .zero, blur: 10, color: UIColor(argb: glowColor(color, 0.9)).cgColor)
            disc(ctx, c, r + 2 * ring, 0xFFFF_FFFF)
            ctx.setShadow(offset: .zero, blur: 0, color: nil)
            disc(ctx, c, r + ring, Sky.bg)
            disc(ctx, c, r, color)
            edge(ctx, c, r)
        } else {
            ctx.setShadow(offset: .zero, blur: 10, color: UIColor(argb: glowColor(color, 0.7)).cgColor)
            disc(ctx, c, radius, color)
            ctx.setShadow(offset: .zero, blur: 0, color: nil)
            edge(ctx, c, radius)
        }
        ctx.restoreGState()
    }

    /// A rainbow disc with a plus, or the custom color in a rainbow ring.
    private func moreSwatch(_ ctx: CGContext, _ c: CGPoint, _ radius: CGFloat) {
        let chosen = custom != nil && custom == selected
        let r = chosen ? radius * 1.12 : radius
        ctx.saveGState()
        if chosen, let color = custom {
            ctx.setShadow(offset: .zero, blur: 10, color: UIColor(argb: glowColor(color, 0.9)).cgColor)
            disc(ctx, c, r + 2 * ring, 0xFFFF_FFFF)
            ctx.setShadow(offset: .zero, blur: 0, color: nil)
            disc(ctx, c, r + ring, Sky.bg)
        }
        // A sweep of the rainbow, drawn as thin wedges.
        let wedges = 48
        for k in 0..<wedges {
            let a0 = CGFloat(k) / CGFloat(wedges) * 2 * .pi, a1 = CGFloat(k + 1) / CGFloat(wedges) * 2 * .pi + 0.02
            let p = CGMutablePath()
            p.move(to: c)
            p.addArc(center: c, radius: r, startAngle: a0, endAngle: a1, clockwise: false)
            p.closeSubpath()
            ctx.setFillColor(UIColor(argb: rainbow(CGFloat(k) / CGFloat(wedges))).cgColor)
            ctx.addPath(p)
            ctx.fillPath()
        }
        if let color = custom {
            disc(ctx, c, r * 0.68, Sky.bg)
            disc(ctx, c, r * 0.6, color)
        } else {
            disc(ctx, c, r * 0.5, 0xFFFF_FFFF)
            ctx.setStrokeColor(UIColor(argb: Sky.surface).cgColor)
            ctx.setLineWidth(r * 0.14)
            ctx.setLineCap(.round)
            let arm = r * 0.26
            ctx.strokeLineSegments(between: [CGPoint(x: c.x - arm, y: c.y), CGPoint(x: c.x + arm, y: c.y),
                                             CGPoint(x: c.x, y: c.y - arm), CGPoint(x: c.x, y: c.y + arm)])
        }
        ctx.restoreGState()
    }

    /// Black would not glow on the night sky, so dark colors get a soft light glow instead.
    private func glowColor(_ color: UInt32, _ alpha: CGFloat) -> UInt32 {
        withAlpha(luminance(color) < 0.02 ? Sky.muted : color, alpha * 0.8)
    }
}

/// Holds a board (the paint view or a game) as a white board with a glowing frame. A picture gets a
/// square board; the empty canvas fills the space and keeps its shape when the device is rotated.
/// `aspect` gives the board's width / height, or 0 to fill the space.
final class Stage: UIView {
    let board: UIView
    private let aspect: () -> CGFloat
    private let frameLayer = CALayer()
    private let ring: CGFloat = 6
    private let radius: CGFloat = 20
    private let glow: CGFloat = 20

    init(board: UIView, aspect: @escaping () -> CGFloat = { 1 }) {
        self.board = board
        self.aspect = aspect
        super.init(frame: .zero)
        frameLayer.backgroundColor = UIColor(argb: Sky.surface2).cgColor
        frameLayer.cornerRadius = radius + ring
        frameLayer.shadowColor = UIColor(argb: Sky.accent).cgColor
        frameLayer.shadowOpacity = 0.3
        frameLayer.shadowRadius = 12
        frameLayer.shadowOffset = .zero
        layer.addSublayer(frameLayer)
        board.layer.cornerRadius = radius
        board.layer.masksToBounds = true
        addSubview(board)
    }

    required init?(coder: NSCoder) { fatalError() }

    override func layoutSubviews() {
        super.layoutSubviews()
        let availableW = max(1, bounds.width - 2 * glow), availableH = max(1, bounds.height - 2 * glow)
        let ratio = aspect()
        var w = availableW, h = availableH
        if ratio > 0 {
            if availableW / ratio <= availableH { h = (availableW / ratio).rounded() } else { w = (availableH * ratio).rounded() }
        }
        board.frame = CGRect(x: ((bounds.width - w) / 2).rounded(), y: ((bounds.height - h) / 2).rounded(), width: w, height: h)
        CATransaction.begin()
        CATransaction.setDisableActions(true)
        frameLayer.frame = board.frame.insetBy(dx: -ring, dy: -ring)
        frameLayer.shadowPath = CGPath(roundedRect: frameLayer.bounds, cornerWidth: radius + ring, cornerHeight: radius + ring, transform: nil)
        CATransaction.commit()
    }
}

/// An image view showing one of the app's vector drawables, redrawn sharply at its size.
final class DrawableView: UIView {
    var name: String { didSet { setNeedsDisplay() } }
    var tint: UInt32? { didSet { setNeedsDisplay() } }

    init(_ name: String, tint: UInt32? = nil) {
        self.name = name
        self.tint = tint
        super.init(frame: .zero)
        backgroundColor = .clear
        isOpaque = false
        contentMode = .redraw
        isUserInteractionEnabled = false
    }

    required init?(coder: NSCoder) { fatalError() }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        let s = min(bounds.width, bounds.height)
        Drawables.draw(name, in: CGRect(x: (bounds.width - s) / 2, y: (bounds.height - s) / 2, width: s, height: s), context: ctx, tint: tint)
    }
}

extension UIView {
    func pin(size: CGFloat) {
        translatesAutoresizingMaskIntoConstraints = false
        widthAnchor.constraint(equalToConstant: size).isActive = true
        heightAnchor.constraint(equalToConstant: size).isActive = true
    }
}

/// A round button with an icon, as used in the bars at the top of the screens.
func roundButton(_ icon: String, _ description: String, mirrored: Bool = false, size: CGFloat = 52, action: @escaping () -> Void) -> UIControl {
    let button = GlowButton(content: DrawableView(icon, tint: Sky.ink), contentRatio: 0.7, fill: Sky.surface)
    button.accessibilityLabel = description
    button.isAccessibilityElement = true
    button.accessibilityTraits = .button
    if mirrored { button.content.transform = CGAffineTransform(scaleX: -1, y: 1) }
    button.onTap(action)
    button.pin(size: size)
    return button
}

func label(_ text: String, font: UIFont, color: UInt32, lines: Int = 1) -> UILabel {
    let l = UILabel()
    l.text = text
    l.font = font
    l.textColor = UIColor(argb: color)
    l.numberOfLines = lines
    l.adjustsFontSizeToFitWidth = lines == 1
    l.minimumScaleFactor = 0.6
    return l
}

/// A round back button and the screen title; `extra` views (e.g. arrows) go to the right.
func headerBar(_ title: String, extra: [UIView] = [], onBack: @escaping () -> Void) -> UIView {
    let bar = UIStackView()
    bar.axis = .horizontal
    bar.alignment = .center
    bar.spacing = 8
    bar.addArrangedSubview(roundButton("ic_back", tr("action_back"), action: onBack))
    let titleLabel = label(title, font: Sky.heavy(27), color: Sky.ink)
    titleLabel.lineBreakMode = .byTruncatingTail
    let titleWrap = UIView()
    titleWrap.addSubview(titleLabel)
    titleLabel.translatesAutoresizingMaskIntoConstraints = false
    NSLayoutConstraint.activate([
        titleLabel.leadingAnchor.constraint(equalTo: titleWrap.leadingAnchor, constant: 4),
        titleLabel.trailingAnchor.constraint(equalTo: titleWrap.trailingAnchor),
        titleLabel.centerYAnchor.constraint(equalTo: titleWrap.centerYAnchor),
        titleWrap.heightAnchor.constraint(equalToConstant: 52),
    ])
    titleWrap.setContentHuggingPriority(.defaultLow, for: .horizontal)
    bar.addArrangedSubview(titleWrap)
    for view in extra { bar.addArrangedSubview(view) }
    return bar
}

/// A small floating card with a title; tapping beside it closes it.
final class MenuViewController: UIViewController {
    private let titleText: String
    private let maxWidth: CGFloat
    private let makeContent: (MenuViewController) -> UIView

    init(title: String, maxWidth: CGFloat, content: @escaping (MenuViewController) -> UIView) {
        titleText = title
        self.maxWidth = maxWidth
        makeContent = content
        super.init(nibName: nil, bundle: nil)
        modalPresentationStyle = .overFullScreen
        modalTransitionStyle = .crossDissolve
    }

    required init?(coder: NSCoder) { fatalError() }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor.black.withAlphaComponent(0.5)
        let dismissTap = UITapGestureRecognizer(target: self, action: #selector(close))
        dismissTap.cancelsTouchesInView = false
        let backdrop = UIView()
        backdrop.addGestureRecognizer(dismissTap)
        view.addSubview(backdrop)
        backdrop.translatesAutoresizingMaskIntoConstraints = false

        let card = UIStackView()
        card.axis = .vertical
        card.spacing = 10
        card.backgroundColor = UIColor(argb: Sky.surface)
        card.layer.cornerRadius = 28
        card.isLayoutMarginsRelativeArrangement = true
        card.directionalLayoutMargins = NSDirectionalEdgeInsets(top: 14, leading: 14, bottom: 16, trailing: 14)
        let title = label(titleText, font: Sky.heavy(20), color: Sky.ink)
        title.textAlignment = .center
        card.addArrangedSubview(title)
        card.addArrangedSubview(makeContent(self))
        view.addSubview(card)
        card.translatesAutoresizingMaskIntoConstraints = false
        let width = card.widthAnchor.constraint(equalToConstant: maxWidth)
        width.priority = .defaultHigh
        NSLayoutConstraint.activate([
            backdrop.topAnchor.constraint(equalTo: view.topAnchor),
            backdrop.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            backdrop.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            backdrop.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            card.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            card.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            card.widthAnchor.constraint(lessThanOrEqualTo: view.safeAreaLayoutGuide.widthAnchor, constant: -24),
            width,
        ])
    }

    @objc func close() {
        dismiss(animated: true)
    }
}

/// A grid of equal cells, `columns` wide, for the wallpaper and stamp menus.
func choiceGrid<T>(_ items: [T], columns: Int, cell: (T) -> UIView) -> UIView {
    let grid = UIStackView()
    grid.axis = .vertical
    grid.spacing = 6
    for start in stride(from: 0, to: items.count, by: columns) {
        let row = UIStackView()
        row.axis = .horizontal
        row.distribution = .fillEqually
        row.spacing = 6
        for i in start..<start + columns {
            let view = i < items.count ? cell(items[i]) : UIView()
            view.translatesAutoresizingMaskIntoConstraints = false
            view.heightAnchor.constraint(equalTo: view.widthAnchor).isActive = true
            row.addArrangedSubview(view)
        }
        grid.addArrangedSubview(row)
    }
    return grid
}

/// A short message at the bottom of the screen, like an Android toast.
func showToast(_ text: String, in view: UIView) {
    let toast = label(text, font: Sky.bold(16), color: Sky.ink, lines: 0)
    toast.textAlignment = .center
    toast.backgroundColor = UIColor(argb: Sky.surface2)
    toast.layer.cornerRadius = 18
    toast.layer.masksToBounds = true
    view.addSubview(toast)
    toast.translatesAutoresizingMaskIntoConstraints = false
    NSLayoutConstraint.activate([
        toast.centerXAnchor.constraint(equalTo: view.centerXAnchor),
        toast.bottomAnchor.constraint(equalTo: view.safeAreaLayoutGuide.bottomAnchor, constant: -40),
        toast.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
        toast.widthAnchor.constraint(lessThanOrEqualTo: view.widthAnchor, constant: -48),
        toast.widthAnchor.constraint(greaterThanOrEqualToConstant: 200),
    ])
    toast.alpha = 0
    UIView.animate(withDuration: 0.2) { toast.alpha = 1 } completion: { _ in
        UIView.animate(withDuration: 0.3, delay: 1.8) { toast.alpha = 0 } completion: { _ in toast.removeFromSuperview() }
    }
}
#endif

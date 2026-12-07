#if canImport(UIKit) // The app itself only builds for iOS; on Linux only PintinoCore and its tests build.
import Photos
import PintinoCore
import UIKit

/// The painting screen, used for coloring a picture, for the empty canvas and for mirror painting,
/// for color by number and for coloring a finished connect-the-dots picture.
final class PaintViewController: SkyViewController {
    enum Mode {
        case free
        case mirror
        case picture(String)
        case dots(Int)
        case numbers(Int)
    }

    private let mode: Mode
    private let paintView = PaintView()
    private var titleLabel: UILabel!
    private var toolButtons: [(Tool, GlowButton)] = []
    private var palette: PaletteView!
    private var wallpaperButton: GlowButton!
    private let wallpaperPreview = WallpaperPreview()
    private let stampPreview = StampPreview()
    /// Until a stamp was picked, the stamp tool opens the stamps to choose from.
    private var stampPicked = false
    private var sizeButtons: [GlowButton] = []
    private var sizeIcons: [SizeIcon] = []
    private var mirrorButtons: [(Int, GlowButton)] = []
    /// The inside pen for pictures; on the empty canvas the plain pen, as the child draws its own lines.
    private var defaultPen = Tool.insidePen
    /// After a color-by-number picture is finished: a moment to admire it, then the pictures to color next.
    private var whatNext: DispatchWorkItem?

    private var isMirror: Bool { if case .mirror = mode { return true } else { return false } }

    private var numbers: NumberPicture? {
        if case .numbers(let i) = mode { return numberPictures[i] } else { return nil }
    }

    /// The basic colors above the board.
    private static let colors: [UInt32] = [
        0xFFE5_3935, // red
        0xFFFB_8C00, // orange
        0xFFFD_D835, // yellow
        0xFF8B_C34A, // light green
        0xFF2E_7D32, // dark green
        0xFF4F_C3F7, // light blue
        0xFF1E_4DB7, // dark blue
        0xFF8E_24AA, // purple
        0xFF00_0000, // black
        0xFFFF_FFFF, // white
    ]

    /// More colors: ten color families from light to dark, skin and brown tones, and greys.
    private static let moreColors: [UInt32] = [
        // red, pink, purple, indigo, blue, cyan, green, lime, yellow, orange
        0xFFFFCDD2, 0xFFF8BBD0, 0xFFE1BEE7, 0xFFC5CAE9, 0xFFBBDEFB, 0xFFB2EBF2, 0xFFC8E6C9, 0xFFF0F4C3, 0xFFFFF9C4, 0xFFFFE0B2,
        0xFFE57373, 0xFFF06292, 0xFFBA68C8, 0xFF7986CB, 0xFF64B5F6, 0xFF4DD0E1, 0xFF81C784, 0xFFDCE775, 0xFFFFF176, 0xFFFFB74D,
        0xFFF44336, 0xFFE91E63, 0xFF9C27B0, 0xFF3F51B5, 0xFF2196F3, 0xFF00BCD4, 0xFF4CAF50, 0xFFCDDC39, 0xFFFFEB3B, 0xFFFF9800,
        0xFFD32F2F, 0xFFC2185B, 0xFF7B1FA2, 0xFF303F9F, 0xFF1976D2, 0xFF0097A7, 0xFF388E3C, 0xFFAFB42B, 0xFFFBC02D, 0xFFF57C00,
        0xFFB71C1C, 0xFF880E4F, 0xFF4A148C, 0xFF1A237E, 0xFF0D47A1, 0xFF006064, 0xFF1B5E20, 0xFF827717, 0xFFF57F17, 0xFFE65100,
        // skin tones and browns
        0xFFFFE5D0, 0xFFFAD0B0, 0xFFF1B98C, 0xFFDDA06E, 0xFFC08250, 0xFFA0663A, 0xFF7E4A2A, 0xFF5D3420, 0xFF795548, 0xFF4E342E,
        // greys from white to black
        0xFFFFFFFF, 0xFFF5F5F5, 0xFFE0E0E0, 0xFFBDBDBD, 0xFF9E9E9E, 0xFF757575, 0xFF616161, 0xFF424242, 0xFF212121, 0xFF000000,
    ]

    init(mode: Mode) {
        self.mode = mode
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError() }

    override func viewDidLoad() {
        super.viewDidLoad()
        let title: String
        var picture: String?
        switch mode {
        case .free: title = tr("free_paint")
        case .mirror: title = tr("mirror_paint")
        case .picture(let name):
            title = tr("color_pictures")
            picture = name
        case .dots(let i):
            title = tr("connect_dots")
            picture = dotPuzzles[i].details
            paintView.extraOutline = dotPuzzles[i].path
        case .numbers(let i):
            title = tr("color_by_number")
            picture = numberPictures[i].picture
            paintView.numberAreas = numberPictures[i].areas
        }
        paintView.pictureName = picture

        // Top to bottom: actions, colors with wallpapers, the board, sizes, and the floating tool dock.
        let column = UIStackView()
        column.axis = .vertical
        column.alignment = .fill
        column.spacing = 0
        column.addArrangedSubview(createTopBar(title))
        column.addArrangedSubview(createPaints())
        let board = paintView
        let stage = Stage(board: board) { [weak board] in board?.canvasAspect ?? 1 }
        paintView.onCanvasCreated = { [weak stage] in stage?.setNeedsLayout() }
        column.addArrangedSubview(stage)
        stage.setContentHuggingPriority(.defaultLow, for: .vertical)
        stage.setContentCompressionResistancePriority(.defaultLow, for: .vertical)
        // Color by number has only its numbered colors and the fill bucket, so there are no sizes or tools to show.
        if numbers == nil {
            let sizes = createSizes()
            column.addArrangedSubview(sizes)
            column.setCustomSpacing(4, after: stage)
            column.setCustomSpacing(12, after: sizes)
            let dockRow = UIStackView(arrangedSubviews: [UIView(), createToolDock(), UIView()])
            dockRow.axis = .horizontal
            dockRow.distribution = .equalCentering
            column.addArrangedSubview(dockRow)
        }

        view.addSubview(column)
        column.translatesAutoresizingMaskIntoConstraints = false
        let safe = view.safeAreaLayoutGuide
        let fullWidth = column.widthAnchor.constraint(equalTo: safe.widthAnchor, constant: -32)
        fullWidth.priority = .defaultHigh
        NSLayoutConstraint.activate([
            column.topAnchor.constraint(equalTo: safe.topAnchor, constant: 6),
            column.bottomAnchor.constraint(equalTo: safe.bottomAnchor, constant: -12),
            column.centerXAnchor.constraint(equalTo: safe.centerXAnchor),
            column.widthAnchor.constraint(lessThanOrEqualToConstant: 820),
            fullWidth,
        ])

        paintView.onWrongColor = { UIImpactFeedbackGenerator(style: .light).impactOccurred() }
        paintView.onAllNumbersDone = { [weak self] in
            UINotificationFeedbackGenerator().notificationOccurred(.success)
            self?.numbersDone()
        }

        defaultPen = picture != nil ? .insidePen : .pen
        selectTool(numbers != nil ? .fill : defaultPen)
        selectSize(1)
        if isMirror { selectMirror(2) }
        selectColor(numbers?.colors.first ?? (picture != nil ? PaintViewController.colors[0] : 0xFF00_0000))
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        // The title only shows where there is room for it next to the buttons.
        titleLabel.alpha = view.bounds.width >= 520 ? 1 : 0
    }

    private func createTopBar(_ title: String) -> UIView {
        let bar = UIStackView()
        bar.axis = .horizontal
        bar.alignment = .center
        bar.spacing = 2
        func button(_ icon: String, _ description: String, _ action: @escaping () -> Void) {
            let b = GlowButton(content: DrawableView(icon), contentRatio: 0.76)
            b.accessibilityLabel = description
            b.onTap(action)
            b.pin(size: 50)
            bar.addArrangedSubview(b)
        }
        button("ic_home", tr("action_home")) { [weak self] in
            self?.navigationController?.popToRootViewController(animated: true)
        }
        titleLabel = label(title, font: Sky.heavy(21), color: Sky.ink)
        titleLabel.lineBreakMode = .byTruncatingTail
        titleLabel.setContentHuggingPriority(.defaultLow, for: .horizontal)
        titleLabel.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
        let titleWrap = UIStackView(arrangedSubviews: [titleLabel])
        titleWrap.isLayoutMarginsRelativeArrangement = true
        titleWrap.directionalLayoutMargins = NSDirectionalEdgeInsets(top: 0, leading: 8, bottom: 0, trailing: 8)
        bar.addArrangedSubview(titleWrap)
        button("ic_undo", tr("action_undo")) { [weak self] in self?.paintView.undo() }
        button("ic_clear", tr("action_clear")) { [weak self] in self?.paintView.clear() }
        button("ic_save", tr("action_save")) { [weak self] in self?.save() }
        return bar
    }

    /// The basic colors with a swatch for more colors, and right next to them the wallpaper button.
    /// Where the screen is too narrow, the colors scroll sideways and the wallpaper button stays visible.
    private func createPaints() -> UIView {
        if let numbers {
            palette = PaletteView(colors: numbers.colors, numbered: true) { [weak self] in self?.selectColor($0) }
        } else {
            palette = PaletteView(colors: PaintViewController.colors, onMore: { [weak self] in self?.showMoreColors() }) { [weak self] in
                self?.selectColor($0)
            }
        }
        let scroller = UIScrollView()
        scroller.showsHorizontalScrollIndicator = false
        scroller.alwaysBounceHorizontal = false
        scroller.addSubview(palette)
        palette.translatesAutoresizingMaskIntoConstraints = false
        let fill = palette.widthAnchor.constraint(greaterThanOrEqualTo: scroller.frameLayoutGuide.widthAnchor)
        NSLayoutConstraint.activate([
            palette.leadingAnchor.constraint(equalTo: scroller.contentLayoutGuide.leadingAnchor),
            palette.trailingAnchor.constraint(equalTo: scroller.contentLayoutGuide.trailingAnchor),
            palette.topAnchor.constraint(equalTo: scroller.contentLayoutGuide.topAnchor),
            palette.bottomAnchor.constraint(equalTo: scroller.contentLayoutGuide.bottomAnchor),
            palette.heightAnchor.constraint(equalTo: scroller.frameLayoutGuide.heightAnchor),
            fill,
        ])
        // As wide as the colors need and no wider than the screen: the colors give way.
        let natural = scroller.widthAnchor.constraint(equalTo: palette.widthAnchor)
        natural.priority = .defaultHigh
        natural.isActive = true

        let row = UIStackView(arrangedSubviews: [scroller])
        row.axis = .horizontal
        row.alignment = .center
        row.spacing = 0
        row.translatesAutoresizingMaskIntoConstraints = false
        row.heightAnchor.constraint(equalToConstant: 72).isActive = true
        scroller.heightAnchor.constraint(equalToConstant: 72).isActive = true

        wallpaperButton = GlowButton(content: wallpaperPreview, contentRatio: 0.74, cornerRadius: 16)
        wallpaperButton.accessibilityLabel = tr("wallpapers")
        wallpaperButton.onTap { [weak self] in self?.showWallpapers() }
        wallpaperButton.pin(size: 58)
        if numbers == nil { row.addArrangedSubview(wallpaperButton) }

        let wrap = UIStackView(arrangedSubviews: [row])
        wrap.axis = .vertical
        wrap.alignment = .center
        row.widthAnchor.constraint(lessThanOrEqualTo: wrap.widthAnchor).isActive = true
        return wrap
    }

    /// Thin, medium and thick, or small, medium and large stamps while stamping.
    private func createSizes() -> UIView {
        let row = UIStackView()
        row.axis = .horizontal
        row.spacing = 12
        for level in 0...2 {
            let icon = SizeIcon(level: level)
            let button = GlowButton(content: icon, contentRatio: 0.8, fill: Sky.surface)
            button.onTap { [weak self] in self?.selectSize(level) }
            button.pin(size: 50)
            sizeIcons.append(icon)
            sizeButtons.append(button)
            row.addArrangedSubview(button)
        }
        let wrap = UIStackView(arrangedSubviews: [UIView(), row, UIView()])
        wrap.axis = .horizontal
        wrap.distribution = .equalCentering
        return wrap
    }

    /// The drawing tools in a floating pill at the bottom.
    private func createToolDock() -> UIView {
        let dock = UIStackView()
        dock.axis = .horizontal
        dock.alignment = .center
        dock.spacing = 4
        dock.isLayoutMarginsRelativeArrangement = true
        dock.directionalLayoutMargins = NSDirectionalEdgeInsets(top: 6, leading: 10, bottom: 6, trailing: 10)
        dock.backgroundColor = UIColor(argb: Sky.surface)
        dock.layer.cornerRadius = 34
        dock.layer.shadowColor = UIColor.black.cgColor
        dock.layer.shadowOpacity = 0.35
        dock.layer.shadowRadius = 10
        dock.layer.shadowOffset = CGSize(width: 0, height: 4)

        func tool(_ tool: Tool, _ content: UIView, _ description: String, _ action: (() -> Void)? = nil) {
            let button = GlowButton(content: content, contentRatio: 0.72)
            button.accessibilityLabel = description
            button.onTap { [weak self] in
                if let action { action() } else { self?.selectTool(tool) }
            }
            button.pin(size: 56)
            toolButtons.append((tool, button))
            dock.addArrangedSubview(button)
        }
        tool(.insidePen, DrawableView("ic_pen_inside"), tr("tool_inside_pen"))
        tool(.pen, DrawableView("ic_pen"), tr("tool_pen"))
        tool(.fill, DrawableView("ic_fill"), tr("tool_fill"))
        // The stamp tool shows the current stamp; tapping it again opens the other stamps.
        tool(.stamp, stampPreview, tr("stamps")) { [weak self] in
            guard let self else { return }
            if self.stampPicked && self.paintView.tool != .stamp { self.selectTool(.stamp) } else { self.showStamps() }
        }
        tool(.eraser, DrawableView("ic_eraser"), tr("tool_eraser"))
        guard isMirror else { return dock }

        let divider = UIView()
        divider.backgroundColor = UIColor(argb: withAlpha(Sky.muted, 0.35))
        divider.translatesAutoresizingMaskIntoConstraints = false
        divider.widthAnchor.constraint(equalToConstant: 2).isActive = true
        divider.heightAnchor.constraint(equalToConstant: 32).isActive = true
        dock.addArrangedSubview(divider)
        // Mirror painting: left and right, or into all four corners.
        for mirrorMode in [2, 4] {
            let icon = MirrorIcon()
            icon.mode = mirrorMode
            let button = GlowButton(content: icon, contentRatio: 0.72)
            button.accessibilityLabel = tr(mirrorMode == 2 ? "mirror_two" : "mirror_four")
            button.onTap { [weak self] in self?.selectMirror(mirrorMode) }
            button.pin(size: 56)
            mirrorButtons.append((mirrorMode, button))
            dock.addArrangedSubview(button)
        }
        return dock
    }

    private func selectMirror(_ mode: Int) {
        paintView.mirror = mode
        for (m, button) in mirrorButtons { button.on = m == mode }
    }

    private func selectTool(_ tool: Tool) {
        paintView.tool = tool
        for (t, button) in toolButtons { button.on = t == tool }
        for icon in sizeIcons { icon.stamp = tool == .stamp ? paintView.stamp : nil }
        let names = tool == .stamp ? ["size_small", "size_medium", "size_large"] : ["size_thin", "size_medium", "size_thick"]
        for (i, button) in sizeButtons.enumerated() {
            button.accessibilityLabel = tr(names[i])
            // The fill bucket has no size.
            button.alpha = tool == .fill ? 0.35 : 1
        }
    }

    private func selectSize(_ level: Int) {
        paintView.sizeLevel = level
        for (i, button) in sizeButtons.enumerated() { button.on = i == level }
    }

    private func selectColor(_ color: UInt32) {
        paintView.color = color
        paintView.wallpaper = nil
        palette.selected = color
        wallpaperButton.on = false
        stampPreview.paint(color, nil)
        // The eraser has no color, so picking one means the user wants to paint again.
        if paintView.tool == .eraser { selectTool(defaultPen) }
    }

    private func selectWallpaper(_ wallpaper: Wallpaper) {
        paintView.wallpaper = wallpaper
        palette.selected = nil
        wallpaperPreview.wallpaper = wallpaper
        wallpaperButton.on = true
        stampPreview.paint(paintView.color, wallpaper)
        if paintView.tool == .eraser { selectTool(defaultPen) }
    }

    private func selectStamp(_ stamp: Stamp) {
        paintView.stamp = stamp
        stampPreview.stamp = stamp
        stampPicked = true
        selectTool(.stamp)
    }

    private func showMoreColors() {
        let menu = MenuViewController(title: tr("more_colors"), maxWidth: 560) { [weak self] menu in
            let grid = PaletteView(colors: PaintViewController.moreColors, columns: 10) { [weak self, weak menu] color in
                guard let self else { return }
                if !PaintViewController.colors.contains(color) { self.palette.custom = color }
                self.selectColor(color)
                menu?.close()
            }
            if let self, self.paintView.wallpaper == nil { grid.selected = self.paintView.color }
            return grid
        }
        present(menu, animated: true)
    }

    private func showWallpapers() {
        let menu = MenuViewController(title: tr("wallpapers"), maxWidth: 420) { [weak self] menu in
            choiceGrid(Wallpaper.allCases, columns: 3) { wallpaper in
                let preview = WallpaperPreview()
                preview.wallpaper = wallpaper
                let button = GlowButton(content: preview, contentRatio: 0.82, cornerRadius: 20)
                button.on = self?.paintView.wallpaper == wallpaper
                button.accessibilityLabel = wallpaper.title
                button.onTap { [weak self, weak menu] in
                    self?.selectWallpaper(wallpaper)
                    menu?.close()
                }
                return button
            }
        }
        present(menu, animated: true)
    }

    private func showStamps() {
        let menu = MenuViewController(title: tr("stamps"), maxWidth: 440) { [weak self] menu in
            choiceGrid(Stamp.allCases, columns: 4) { stamp in
                let preview = StampPreview()
                preview.stamp = stamp
                if let self { preview.paint(self.paintView.color, self.paintView.wallpaper) }
                let button = GlowButton(content: preview, contentRatio: 0.82, cornerRadius: 20)
                button.on = self?.paintView.tool == .stamp && self?.paintView.stamp == stamp
                button.accessibilityLabel = stamp.title
                button.onTap { [weak self, weak menu] in
                    self?.selectStamp(stamp)
                    menu?.close()
                }
                return button
            }
        }
        present(menu, animated: true)
    }

    /// The last numbered area is filled: the picture is kept in the photo library, and after the
    /// sparkles the next pictures are offered.
    private func numbersDone() {
        guard case .numbers(let index) = mode else { return }
        NumberProgress.markNumbersDone(index)
        save()
        whatNext?.cancel()
        let item = DispatchWorkItem { [weak self] in self?.showWhatNext(after: index) }
        whatNext = item
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.6, execute: item)
    }

    /// Big cards with other pictures to color; tapping beside them or "keep painting" stays on this one.
    private func showWhatNext(after index: Int) {
        guard view.window != nil, presentedViewController == nil else { return }
        let done = NumberProgress.numbersDone()
        let menu = MenuViewController(title: tr("what_next"), maxWidth: 560) { [weak self] menu in
            let grid = choiceGrid(NumberProgress.nextNumberPictures(after: index, done: done), columns: 3) { next in
                let card = PictureButton(thumbnail: .numbers(numberPictures[next]), finished: done.contains(next))
                card.accessibilityLabel = tr("color_by_number")
                card.addAction(UIAction { [weak self, weak menu] _ in
                    menu?.dismiss(animated: true) { self?.openNumbers(next) }
                }, for: .touchUpInside)
                return card
            }
            let keep = PillButton(icon: "ic_fill", title: tr("keep_painting"))
            keep.addAction(UIAction { [weak menu] _ in menu?.close() }, for: .touchUpInside)
            let keepRow = UIStackView(arrangedSubviews: [UIView(), keep, UIView()])
            keepRow.axis = .horizontal
            keepRow.distribution = .equalCentering
            let column = UIStackView(arrangedSubviews: [grid, keepRow])
            column.axis = .vertical
            column.spacing = 14
            return column
        }
        present(menu, animated: true)
    }

    /// Replaces this screen with another color-by-number picture, as connect the dots does.
    private func openNumbers(_ index: Int) {
        guard let navigation = navigationController, navigation.topViewController === self else { return }
        let fade = CATransition()
        fade.type = .fade
        fade.duration = 0.3
        navigation.view.layer.add(fade, forKey: nil)
        let paint: UIViewController = PaintViewController(mode: .numbers(index))
        navigation.setViewControllers(Array(navigation.viewControllers.dropLast()) + [paint], animated: false)
    }

    /// Stores the picture as PNG in the photo library.
    private func save() {
        guard let image = paintView.export(), let data = image.pngData() else { return }
        PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
            guard status == .authorized || status == .limited else {
                DispatchQueue.main.async { [weak self] in self?.saved(false) }
                return
            }
            PHPhotoLibrary.shared().performChanges({
                PHAssetCreationRequest.forAsset().addResource(with: .photo, data: data, options: nil)
            }, completionHandler: { success, _ in
                DispatchQueue.main.async { [weak self] in self?.saved(success) }
            })
        }
    }

    private func saved(_ success: Bool) {
        showToast(tr(success ? "saved" : "save_failed"), in: view)
    }
}

/// A picture on a white rounded square, with a star when it was already colored to the end.
final class PictureButton: UIControl {
    init(thumbnail: Thumbnail, finished: Bool) {
        super.init(frame: .zero)
        backgroundColor = .white
        layer.cornerRadius = 20
        layer.shadowColor = UIColor.black.cgColor
        layer.shadowOpacity = 0.25
        layer.shadowRadius = 4
        layer.shadowOffset = CGSize(width: 0, height: 2)
        let image = ThumbnailView(thumbnail)
        addSubview(image)
        image.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            image.topAnchor.constraint(equalTo: topAnchor, constant: 2),
            image.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -2),
            image.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 2),
            image.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -2),
        ])
        if finished { FinishedStar.add(to: self, size: 28) }
        isAccessibilityElement = true
        accessibilityTraits = .button
    }

    required init?(coder: NSCoder) { fatalError() }

    override var isHighlighted: Bool {
        didSet { alpha = isHighlighted ? 0.75 : 1 }
    }
}

/// An icon and a short text on a pill.
final class PillButton: UIControl {
    init(icon: String, title: String) {
        super.init(frame: .zero)
        backgroundColor = UIColor(argb: Sky.surface2)
        let image = DrawableView(icon)
        image.pin(size: 34)
        let stack = UIStackView(arrangedSubviews: [image, label(title, font: Sky.bold(17), color: Sky.ink)])
        stack.axis = .horizontal
        stack.alignment = .center
        stack.spacing = 8
        stack.isUserInteractionEnabled = false
        addSubview(stack)
        stack.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            heightAnchor.constraint(equalToConstant: 52),
            stack.centerYAnchor.constraint(equalTo: centerYAnchor),
            stack.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 14),
            stack.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -20),
        ])
        isAccessibilityElement = true
        accessibilityTraits = .button
        accessibilityLabel = title
    }

    required init?(coder: NSCoder) { fatalError() }

    override func layoutSubviews() {
        super.layoutSubviews()
        layer.cornerRadius = bounds.height / 2
    }

    override var isHighlighted: Bool {
        didSet { alpha = isHighlighted ? 0.75 : 1 }
    }
}

/// A golden star in the corner of a picture that was already colored to the end.
final class FinishedStar: UIView {
    private let renderer = StrokeRenderer()

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .clear
        isOpaque = false
        contentMode = .redraw
        isUserInteractionEnabled = false
        renderer.ink = .color(0xFFFF_C107)
    }

    required init?(coder: NSCoder) { fatalError() }

    /// Puts a star into the top right corner of `view`.
    static func add(to view: UIView, size: CGFloat) {
        let star = FinishedStar()
        view.addSubview(star)
        star.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            star.topAnchor.constraint(equalTo: view.topAnchor, constant: 4),
            star.trailingAnchor.constraint(equalTo: view.trailingAnchor, constant: -4),
            star.widthAnchor.constraint(equalToConstant: size),
            star.heightAnchor.constraint(equalToConstant: size),
        ])
    }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        let s = min(bounds.width, bounds.height)
        renderer.stamp(ctx, Stamp.star.shape, at: CGPoint(x: bounds.midX, y: bounds.midY), radius: s * 0.48)
    }
}

/// A rounded square showing a piece of a wallpaper.
final class WallpaperPreview: UIView {
    var wallpaper = Wallpaper.rainbow { didSet { pattern = nil; setNeedsDisplay() } }
    private var pattern: UIColor?
    private var patternWidth: CGFloat = 0

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .clear
        isOpaque = false
        contentMode = .redraw
        isUserInteractionEnabled = false
    }

    required init?(coder: NSCoder) { fatalError() }

    override func draw(_ rect: CGRect) {
        guard bounds.width > 0 else { return }
        if pattern == nil || patternWidth != bounds.width {
            pattern = wallpaper.patternColor(bounds.width * 0.9)
            patternWidth = bounds.width
        }
        pattern?.setFill()
        UIBezierPath(roundedRect: bounds, cornerRadius: bounds.width * 0.24).fill()
    }
}

/// A stamp on a little piece of paper, in the color or wallpaper it will be stamped with.
final class StampPreview: UIView {
    var stamp = Stamp.star { didSet { setNeedsDisplay() } }
    private var color: UInt32 = 0xFF00_0000
    private var wallpaper: Wallpaper?
    private var pattern: UIColor?
    private let renderer = StrokeRenderer()

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .clear
        isOpaque = false
        contentMode = .redraw
        isUserInteractionEnabled = false
    }

    required init?(coder: NSCoder) { fatalError() }

    func paint(_ color: UInt32, _ wallpaper: Wallpaper?) {
        self.color = color
        if wallpaper != self.wallpaper { pattern = nil }
        self.wallpaper = wallpaper
        setNeedsDisplay()
    }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext(), bounds.width > 0 else { return }
        let w = bounds.width
        UIColor.white.setFill()
        UIBezierPath(roundedRect: bounds, cornerRadius: w * 0.24).fill()
        if let wallpaper {
            if pattern == nil { pattern = wallpaper.patternColor(w * 0.6) }
            renderer.ink = .pattern(pattern!)
        } else {
            // White would vanish on the white card, so it is shown as light grey.
            renderer.ink = .color(color == 0xFFFF_FFFF ? 0xFFCF_D8DC : color)
        }
        renderer.stamp(ctx, stamp.shape, at: CGPoint(x: w / 2, y: bounds.height / 2), radius: w * 0.36)
    }
}

/// A dot in the size of a pen, or the current stamp in the size it will be stamped.
final class SizeIcon: UIView {
    var stamp: Stamp? { didSet { setNeedsDisplay() } }
    private let level: Int
    private let renderer = StrokeRenderer()
    private static let dots: [CGFloat] = [0.2, 0.38, 0.6]
    private static let stamps: [CGFloat] = [0.42, 0.66, 0.95]

    init(level: Int) {
        self.level = level
        super.init(frame: .zero)
        backgroundColor = .clear
        isOpaque = false
        contentMode = .redraw
        isUserInteractionEnabled = false
        renderer.ink = .color(Sky.ink)
    }

    required init?(coder: NSCoder) { fatalError() }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        let size = min(bounds.width, bounds.height)
        let center = CGPoint(x: bounds.midX, y: bounds.midY)
        if let stamp {
            renderer.stamp(ctx, stamp.shape, at: center, radius: size * SizeIcon.stamps[level] / 2)
        } else {
            let r = size * SizeIcon.dots[level] / 2
            ctx.setFillColor(UIColor(argb: Sky.ink).cgColor)
            ctx.fillEllipse(in: CGRect(x: center.x - r, y: center.y - r, width: 2 * r, height: 2 * r))
        }
    }
}

/// A mirror painting choice: two fish facing each other across a dashed line, or four around a
/// dashed cross when every stroke is mirrored into all four corners.
final class MirrorIcon: UIView {
    var mode = 0 { didSet { setNeedsDisplay() } }
    private let renderer = StrokeRenderer()
    private static let colors: [UInt32] = [0xFFFF_6FB5, 0xFFFF_6FB5, 0xFF7C_F0FF, 0xFF7C_F0FF]

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .clear
        isOpaque = false
        contentMode = .redraw
        isUserInteractionEnabled = false
    }

    required init?(coder: NSCoder) { fatalError() }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        let s = min(bounds.width, bounds.height)
        guard s > 0 else { return }
        let cx = bounds.midX, cy = bounds.midY
        ctx.saveGState()
        ctx.setStrokeColor(UIColor(argb: Sky.ink).cgColor)
        ctx.setLineWidth(s * 0.06)
        ctx.setLineCap(.round)
        ctx.setLineDash(phase: 0, lengths: [s * 0.09, s * 0.09])
        ctx.strokeLineSegments(between: [CGPoint(x: cx, y: cy - s * 0.46), CGPoint(x: cx, y: cy + s * 0.46)])
        let four = mode == 4
        if four { ctx.strokeLineSegments(between: [CGPoint(x: cx - s * 0.46, y: cy), CGPoint(x: cx + s * 0.46, y: cy)]) }
        ctx.restoreGState()

        let r = s * (four ? 0.15 : 0.2)
        let dx = s * 0.25
        let dy = four ? s * 0.24 : 0
        for c in 0..<(four ? 4 : 2) {
            let flipX = c & 1 != 0, flipY = c & 2 != 0
            renderer.ink = .color(MirrorIcon.colors[c])
            let p = CGPoint(x: cx + (flipX ? dx : -dx), y: cy + (flipY ? dy : (four ? -dy : 0)))
            renderer.stamp(ctx, Stamp.fish.shape, at: p, radius: r, flipX: flipX, flipY: flipY)
        }
    }
}
#endif

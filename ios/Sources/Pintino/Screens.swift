#if canImport(UIKit) // The app itself only builds for iOS; on Linux only PintinoCore and its tests build.
import PintinoCore
import SwiftUI
import UIKit

@main
struct PintinoApp: App {
    var body: some Scene {
        WindowGroup {
            RootView()
                .ignoresSafeArea()
                .preferredColorScheme(.dark)
        }
    }
}

/// The screens are UIKit view controllers in a navigation stack without a navigation bar;
/// every screen has its own round back button, like the Android app.
struct RootView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UINavigationController {
        let navigation = UINavigationController(rootViewController: MainViewController())
        navigation.setNavigationBarHidden(true, animated: false)
        // Swiping from the edge would go back while a child paints near the edge of the board.
        navigation.interactivePopGestureRecognizer?.isEnabled = false
        navigation.view.backgroundColor = UIColor(argb: Sky.bg)
        return navigation
    }

    func updateUIViewController(_ controller: UINavigationController, context: Context) {}
}

/// Puts a vertical stack, at most `maxWidth` wide, into a screen, scrolling if it is taller.
private func addColumn(_ column: UIStackView, to view: UIView, maxWidth: CGFloat, scrolling: Bool, padding: CGFloat) {
    let safe = view.safeAreaLayoutGuide
    let fullWidth = column.widthAnchor.constraint(equalTo: safe.widthAnchor, constant: -2 * padding)
    fullWidth.priority = .defaultHigh
    column.translatesAutoresizingMaskIntoConstraints = false
    if scrolling {
        let scroll = UIScrollView()
        scroll.alwaysBounceVertical = true
        view.addSubview(scroll)
        scroll.translatesAutoresizingMaskIntoConstraints = false
        scroll.addSubview(column)
        NSLayoutConstraint.activate([
            scroll.topAnchor.constraint(equalTo: view.topAnchor),
            scroll.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            scroll.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            scroll.trailingAnchor.constraint(equalTo: view.trailingAnchor),
            column.topAnchor.constraint(equalTo: scroll.contentLayoutGuide.topAnchor),
            column.bottomAnchor.constraint(equalTo: scroll.contentLayoutGuide.bottomAnchor),
            column.centerXAnchor.constraint(equalTo: scroll.frameLayoutGuide.centerXAnchor),
        ])
    } else {
        view.addSubview(column)
        NSLayoutConstraint.activate([
            column.topAnchor.constraint(equalTo: safe.topAnchor),
            column.bottomAnchor.constraint(equalTo: safe.bottomAnchor),
            column.centerXAnchor.constraint(equalTo: safe.centerXAnchor),
        ])
    }
    NSLayoutConstraint.activate([column.widthAnchor.constraint(lessThanOrEqualToConstant: maxWidth), fullWidth])
}

/// Start screen: color a picture, paint on an empty canvas, mirror painting, color by number,
/// connect the dots or trace.
final class MainViewController: SkyViewController {
    override func viewDidLoad() {
        super.viewDidLoad()
        let column = UIStackView()
        column.axis = .vertical
        column.alignment = .fill
        column.spacing = 14
        column.isLayoutMarginsRelativeArrangement = true
        column.directionalLayoutMargins = NSDirectionalEdgeInsets(top: 24, leading: 0, bottom: 24, trailing: 0)

        let logo = DrawableView("ic_palette")
        logo.pin(size: 112)
        let logoRow = UIStackView(arrangedSubviews: [logo])
        logoRow.axis = .vertical
        logoRow.alignment = .center
        column.addArrangedSubview(logoRow)
        let name = label(tr("app_name"), font: Sky.heavy(50), color: Sky.ink)
        name.textAlignment = .center
        column.addArrangedSubview(name)
        let tagline = label(tr("tagline"), font: Sky.bold(18), color: Sky.muted, lines: 0)
        tagline.textAlignment = .center
        column.addArrangedSubview(tagline)
        column.setCustomSpacing(22, after: tagline)

        let nav = { [weak self] (controller: UIViewController) in self?.navigationController?.pushViewController(controller, animated: true) }
        column.addArrangedSubview(BigButton(icon: "ic_picture", title: tr("color_pictures"), from: 0xFFFF_6FB5, to: 0xFFC5_5BFF) {
            nav(PictureSelectViewController(mode: .color, category: nil))
        })
        column.addArrangedSubview(BigButton(icon: "ic_marker", title: tr("free_paint"), from: 0xFF6C_7CFF, to: 0xFF3F_A9FF) {
            nav(PaintViewController(mode: .free))
        })
        column.addArrangedSubview(BigButton(icon: "ic_mirror", title: tr("mirror_paint"), from: 0xFF7E_D957, to: 0xFF2F_B28A) {
            nav(PaintViewController(mode: .mirror))
        })
        column.addArrangedSubview(BigButton(icon: "ic_numbers", title: tr("color_by_number"), from: 0xFFFF_9A5A, to: 0xFFFF_5F7E) {
            nav(PictureSelectViewController(mode: .numbers, category: nil))
        })
        column.addArrangedSubview(BigButton(icon: "ic_dots", title: tr("connect_dots"), from: 0xFF2F_C4A0, to: 0xFF2F_9BD6) {
            nav(PictureSelectViewController(mode: .dots, category: nil))
        })
        column.addArrangedSubview(BigButton(icon: "ic_trace", title: tr("trace"), from: 0xFF9C_6BFF, to: 0xFF5B_5BE6) {
            nav(PictureSelectViewController(mode: .trace, category: nil))
        })
        addColumn(column, to: view, maxWidth: 440, scrolling: true, padding: 16)
    }
}

/// A big gradient button of the start screen with an icon and a label.
final class BigButton: UIControl {
    private let gradient = CAGradientLayer()

    init(icon: String, title: String, from: UInt32, to: UInt32, action: @escaping () -> Void) {
        super.init(frame: .zero)
        gradient.colors = [UIColor(argb: from).cgColor, UIColor(argb: to).cgColor]
        gradient.startPoint = CGPoint(x: 0, y: 0)
        gradient.endPoint = CGPoint(x: 1, y: 1)
        gradient.cornerRadius = 28
        layer.insertSublayer(gradient, at: 0)
        layer.shadowColor = UIColor.black.cgColor
        layer.shadowOpacity = 0.35
        layer.shadowRadius = 10
        layer.shadowOffset = CGSize(width: 0, height: 5)

        let iconView = DrawableView(icon)
        iconView.pin(size: 46)
        let text = label(title, font: Sky.bold(24), color: 0xFFFF_FFFF)
        let row = UIStackView(arrangedSubviews: [iconView, text])
        row.axis = .horizontal
        row.alignment = .center
        row.spacing = 16
        row.isUserInteractionEnabled = false
        addSubview(row)
        row.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            row.centerXAnchor.constraint(equalTo: centerXAnchor),
            row.centerYAnchor.constraint(equalTo: centerYAnchor),
            row.leadingAnchor.constraint(greaterThanOrEqualTo: leadingAnchor, constant: 16),
            row.trailingAnchor.constraint(lessThanOrEqualTo: trailingAnchor, constant: -16),
            heightAnchor.constraint(greaterThanOrEqualToConstant: 76),
            heightAnchor.constraint(greaterThanOrEqualTo: row.heightAnchor, constant: 24),
        ])
        accessibilityLabel = title
        isAccessibilityElement = true
        accessibilityTraits = .button
        addAction(UIAction { _ in action() }, for: .touchUpInside)
    }

    required init?(coder: NSCoder) { fatalError() }

    override func layoutSubviews() {
        super.layoutSubviews()
        gradient.frame = bounds
        layer.shadowPath = CGPath(roundedRect: bounds, cornerWidth: 28, cornerHeight: 28, transform: nil)
    }

    override var isHighlighted: Bool {
        didSet { alpha = isHighlighted ? 0.8 : 1 }
    }
}

/// Choosing what to color, connect or trace. Coloring pictures and glyphs to trace come in two
/// steps: first a grid of categories, then the items of the chosen category from simple to harder.
/// Connect the dots and color by number show their pictures right away.
final class PictureSelectViewController: SkyViewController {
    enum Mode { case color, dots, numbers, trace }

    private let mode: Mode
    private let category: Int?
    private let grid = UIStackView()
    private var columns = 0

    init(mode: Mode, category: Int?) {
        self.mode = mode
        self.category = category
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError() }

    private struct Item {
        let thumbnail: Thumbnail
        let label: String?
        var finished = false
        let open: () -> UIViewController
    }

    private var title_: String {
        switch mode {
        case .dots: return tr("connect_dots")
        case .numbers: return tr("color_by_number")
        case .trace: return category.map { tr(glyphSets[$0].title) } ?? tr("trace")
        case .color: return category.map { tr(categories[$0].title) } ?? tr("choose_category")
        }
    }

    private var items: [Item] {
        switch mode {
        case .dots:
            return dotPuzzles.indices.map { i in Item(thumbnail: .dots(dotPuzzles[i]), label: nil) { DotsViewController(index: i) } }
        case .numbers:
            let done = NumberProgress.numbersDone()
            return numberPictures.indices.map { i in
                Item(thumbnail: .numbers(numberPictures[i]), label: nil, finished: done.contains(i)) { PaintViewController(mode: .numbers(i)) }
            }
        case .trace:
            if let c = category {
                return glyphSets[c].glyphs.indices.map { i in
                    Item(thumbnail: .glyph(glyphSets[c].glyphs[i]), label: nil) { TraceViewController(set: c, glyph: i) }
                }
            }
            return glyphSets.indices.map { i in
                Item(thumbnail: .glyph(glyphSets[i].cover), label: tr(glyphSets[i].title)) {
                    PictureSelectViewController(mode: .trace, category: i)
                }
            }
        case .color:
            if let c = category {
                return categories[c].pictures.map { name in
                    Item(thumbnail: .picture(name), label: nil) { PaintViewController(mode: .picture(name)) }
                }
            }
            return categories.indices.map { i in
                Item(thumbnail: .picture(categories[i].cover), label: tr(categories[i].title)) {
                    PictureSelectViewController(mode: .color, category: i)
                }
            }
        }
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        let column = UIStackView()
        column.axis = .vertical
        column.spacing = 8
        column.isLayoutMarginsRelativeArrangement = true
        column.directionalLayoutMargins = NSDirectionalEdgeInsets(top: 14, leading: 0, bottom: 12, trailing: 0)
        column.addArrangedSubview(headerBar(title_) { [weak self] in self?.navigationController?.popViewController(animated: true) })
        grid.axis = .vertical
        grid.spacing = 16
        column.addArrangedSubview(grid)
        addColumn(column, to: view, maxWidth: 736, scrolling: true, padding: 16)
    }

    /// The color-by-number pictures shown with a star; when it changes, the grid is built anew.
    private var shownDone: Set<Int>?

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        if mode == .numbers, columns > 0, shownDone != NumberProgress.numbersDone() { buildGrid() }
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        // Wider screens (tablets, landscape) get more columns.
        let width = min(view.safeAreaLayoutGuide.layoutFrame.width, 720) - 16
        let wanted = min(max(Int(width / 156), 2), 5)
        if wanted != columns {
            columns = wanted
            buildGrid()
        }
    }

    private func buildGrid() {
        grid.arrangedSubviews.forEach { $0.removeFromSuperview() }
        if mode == .numbers { shownDone = NumberProgress.numbersDone() }
        let all = items
        for start in stride(from: 0, to: all.count, by: columns) {
            let row = UIStackView()
            row.axis = .horizontal
            row.distribution = .fillEqually
            row.alignment = .top
            row.spacing = 16
            for i in start..<start + columns {
                if i < all.count {
                    let item = all[i]
                    row.addArrangedSubview(Card(thumbnail: item.thumbnail, label: item.label, finished: item.finished) { [weak self] in
                        self?.navigationController?.pushViewController(item.open(), animated: true)
                    })
                } else {
                    row.addArrangedSubview(UIView())
                }
            }
            grid.addArrangedSubview(row)
        }
    }
}

/// A card with the picture on a white rounded square, optionally with a label below and a star for a finished picture.
private final class Card: UIControl {
    init(thumbnail: Thumbnail, label text: String?, finished: Bool = false, action: @escaping () -> Void) {
        super.init(frame: .zero)
        backgroundColor = UIColor(argb: Sky.surface)
        layer.cornerRadius = 22
        layer.shadowColor = UIColor.black.cgColor
        layer.shadowOpacity = 0.25
        layer.shadowRadius = 4
        layer.shadowOffset = CGSize(width: 0, height: 2)

        let image = ThumbnailView(thumbnail)
        image.translatesAutoresizingMaskIntoConstraints = false
        image.heightAnchor.constraint(equalTo: image.widthAnchor).isActive = true
        let stack = UIStackView(arrangedSubviews: [image])
        stack.axis = .vertical
        stack.spacing = 8
        stack.isUserInteractionEnabled = false
        if let text {
            // Room for two lines on every card, so all cards are the same size.
            let l = label(text, font: Sky.bold(17), color: Sky.ink, lines: 2)
            l.textAlignment = .center
            l.adjustsFontSizeToFitWidth = true
            l.translatesAutoresizingMaskIntoConstraints = false
            l.heightAnchor.constraint(equalToConstant: 44).isActive = true
            stack.addArrangedSubview(l)
        }
        addSubview(stack)
        stack.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            stack.topAnchor.constraint(equalTo: topAnchor, constant: 10),
            stack.bottomAnchor.constraint(equalTo: bottomAnchor, constant: -10),
            stack.leadingAnchor.constraint(equalTo: leadingAnchor, constant: 10),
            stack.trailingAnchor.constraint(equalTo: trailingAnchor, constant: -10),
        ])
        if finished { FinishedStar.add(to: image, size: 30) }
        isAccessibilityElement = true
        accessibilityTraits = .button
        accessibilityLabel = text ?? (finished ? tr("finished") : nil)
        addAction(UIAction { _ in action() }, for: .touchUpInside)
    }

    required init?(coder: NSCoder) { fatalError() }

    override var isHighlighted: Bool {
        didSet { alpha = isHighlighted ? 0.75 : 1 }
    }
}

/// Puts a header and a square board below it on the starry sky.
private func showBoard(_ controller: UIViewController, header: UIView, board: UIView) {
    let column = UIStackView(arrangedSubviews: [header, Stage(board: board)])
    column.axis = .vertical
    column.spacing = 6
    column.isLayoutMarginsRelativeArrangement = true
    column.directionalLayoutMargins = NSDirectionalEdgeInsets(top: 14, leading: 8, bottom: 16, trailing: 8)
    addColumn(column, to: controller.view, maxWidth: 820, scrolling: false, padding: 8)
}

/// Connect the dots. When the last dot is reached, the finished picture opens on the paint
/// screen, so the child can color it right away.
final class DotsViewController: SkyViewController {
    private let index: Int

    init(index: Int) {
        self.index = index
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError() }

    override func viewDidLoad() {
        super.viewDidLoad()
        let board = DotsView(puzzle: dotPuzzles[index]) { [weak self] in self?.openPainting() }
        let header = headerBar(tr("connect_dots")) { [weak self] in self?.navigationController?.popViewController(animated: true) }
        showBoard(self, header: header, board: board)
    }

    private func openPainting() {
        guard let navigation = navigationController, navigation.topViewController === self else { return }
        let fade = CATransition()
        fade.type = .fade
        fade.duration = 0.3
        navigation.view.layer.add(fade, forKey: nil)
        let paint: UIViewController = PaintViewController(mode: .dots(index))
        navigation.setViewControllers(Array(navigation.viewControllers.dropLast()) + [paint], animated: false)
    }
}

/// Tracing letters, numbers and shapes, one after the other. When one is done, the next one comes
/// by itself; the arrows go back and forth, and the clear button starts over.
final class TraceViewController: SkyViewController {
    private let set: GlyphSet
    private var index: Int
    private var board: TraceView!

    init(set: Int, glyph: Int) {
        self.set = glyphSets[set]
        index = glyph
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError() }

    override func viewDidLoad() {
        super.viewDidLoad()
        board = TraceView { [weak self] in
            guard let self else { return }
            self.show(self.index + 1)
        }
        let restart = roundButton("ic_clear", tr("action_clear")) { [weak self] in
            guard let self else { return }
            self.show(self.index)
        }
        let previous = roundButton("ic_back", tr("action_previous")) { [weak self] in
            guard let self else { return }
            self.show(self.index - 1)
        }
        let next = roundButton("ic_back", tr("action_next"), mirrored: true) { [weak self] in
            guard let self else { return }
            self.show(self.index + 1)
        }
        let header = headerBar(tr(set.title), extra: [restart, previous, next]) { [weak self] in
            self?.navigationController?.popViewController(animated: true)
        }
        showBoard(self, header: header, board: board)
        show(index)
    }

    /// Shows the glyph at `i`; past the end it starts over at the first one.
    private func show(_ i: Int) {
        let count = set.glyphs.count
        index = ((i % count) + count) % count
        board.show(set.glyphs[index], colorIndex: index)
    }
}
#endif

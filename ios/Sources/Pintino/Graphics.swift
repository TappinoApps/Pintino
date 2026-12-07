#if canImport(UIKit) // The app itself only builds for iOS; on Linux only PintinoCore and its tests build.
import PintinoCore
import UIKit

// Drawing helpers shared by all screens: colors as ARGB numbers (like on Android), paths from
// the core's path commands, the vector drawables, pixel bitmaps and a frame ticker for animations.

extension UIColor {
    convenience init(argb: UInt32) {
        self.init(
            red: CGFloat((argb >> 16) & 0xFF) / 255,
            green: CGFloat((argb >> 8) & 0xFF) / 255,
            blue: CGFloat(argb & 0xFF) / 255,
            alpha: CGFloat(argb >> 24) / 255
        )
    }
}

func withAlpha(_ color: UInt32, _ alpha: CGFloat) -> UInt32 {
    (color & 0xFF_FFFF) | (UInt32((alpha * 255).rounded()) << 24)
}

/// Relative luminance of an ARGB color, as Android's `Color.luminance`.
func luminance(_ color: UInt32) -> CGFloat {
    func channel(_ v: UInt32) -> CGFloat {
        let c = CGFloat(v & 0xFF) / 255
        return c <= 0.04045 ? c / 12.92 : pow((c + 0.055) / 1.055, 2.4)
    }
    return 0.2126 * channel(color >> 16) + 0.7152 * channel(color >> 8) + 0.0722 * channel(color)
}

/// A bright color from the rainbow; the fraction wraps around.
func rainbow(_ fraction: CGFloat) -> UInt32 {
    let hue = ((fraction.truncatingRemainder(dividingBy: 1)) + 1).truncatingRemainder(dividingBy: 1)
    var r: CGFloat = 0, g: CGFloat = 0, b: CGFloat = 0, a: CGFloat = 0
    UIColor(hue: hue, saturation: 0.85, brightness: 0.95, alpha: 1).getRed(&r, green: &g, blue: &b, alpha: &a)
    return 0xFF00_0000 | UInt32(r * 255) << 16 | UInt32(g * 255) << 8 | UInt32(b * 255)
}

extension CGPoint {
    init(_ p: DrawPoint) { self.init(x: p.x, y: p.y) }
}

extension CGPath {
    static func from(_ commands: [PathCommand]) -> CGPath {
        let path = CGMutablePath()
        for command in commands {
            switch command {
            case .move(let p): path.move(to: CGPoint(p))
            case .line(let p): path.addLine(to: CGPoint(p))
            case .quad(let c, let p): path.addQuadCurve(to: CGPoint(p), control: CGPoint(c))
            case .cubic(let c1, let c2, let p): path.addCurve(to: CGPoint(p), control1: CGPoint(c1), control2: CGPoint(c2))
            case .close: path.closeSubpath()
            }
        }
        return path
    }

    static func polyline(_ points: [DrawPoint]) -> CGPath {
        let path = CGMutablePath()
        guard let first = points.first else { return path }
        path.move(to: CGPoint(first))
        for p in points.dropFirst() { path.addLine(to: CGPoint(p)) }
        return path
    }

    func transformed(_ t: CGAffineTransform) -> CGPath {
        var t = t
        return copy(using: &t) ?? self
    }
}

/// The app's vector drawables (the Android `res/drawable` files), loaded once each.
enum Drawables {
    private struct Prepared {
        let size: CGSize
        let paths: [(path: CGPath, source: VectorPath)]
    }

    private static var cache: [String: Prepared] = [:]

    private static func load(_ name: String) -> Prepared? {
        if let p = cache[name] { return p }
        guard let url = Bundle.module.url(forResource: name, withExtension: "xml", subdirectory: "drawable"),
              let data = try? Data(contentsOf: url),
              let image = VectorImage.parse(data)
        else { return nil }
        let prepared = Prepared(
            size: CGSize(width: image.viewportWidth, height: image.viewportHeight),
            paths: image.paths.map { (CGPath.from($0.commands), $0) }
        )
        cache[name] = prepared
        return prepared
    }

    /// Draws the drawable scaled into `rect`. With `tint`, every color is replaced by it, like an Android image tint.
    static func draw(_ name: String, in rect: CGRect, context: CGContext, tint: UInt32? = nil) {
        guard let image = load(name), image.size.width > 0 else { return }
        context.saveGState()
        context.translateBy(x: rect.minX, y: rect.minY)
        context.scaleBy(x: rect.width / image.size.width, y: rect.height / image.size.height)
        for (path, source) in image.paths {
            if let fill = source.fill {
                context.addPath(path)
                context.setFillColor(UIColor(argb: tint ?? fill).cgColor)
                context.fillPath(using: source.evenOdd ? .evenOdd : .winding)
            }
            if let stroke = source.stroke, source.strokeWidth > 0 {
                context.addPath(path)
                context.setStrokeColor(UIColor(argb: tint ?? stroke).cgColor)
                context.setLineWidth(source.strokeWidth)
                context.setLineCap(source.roundCap ? .round : .butt)
                context.setLineJoin(source.roundJoin ? .round : .miter)
                context.strokePath()
            }
        }
        context.restoreGState()
    }

    /// The drawable as an image of the given size in points, for image views and buttons.
    static func image(_ name: String, size: CGSize, tint: UInt32? = nil) -> UIImage {
        UIGraphicsImageRenderer(size: size).image { ctx in
            draw(name, in: CGRect(origin: .zero, size: size), context: ctx.cgContext, tint: tint)
        }
    }
}

/// Draws a `CGImage` upright into `rect`, whether the context has UIKit's top-left origin or not.
func drawUpright(_ image: CGImage?, in rect: CGRect, context: CGContext) {
    guard let image else { return }
    context.saveGState()
    context.translateBy(x: 0, y: rect.minY + rect.maxY)
    context.scaleBy(x: 1, y: -1)
    context.draw(image, in: rect)
    context.restoreGState()
}

/// A pixel buffer with a drawing context, both with the origin at the top left, like an Android
/// `Bitmap` with its `Canvas`. Pixel p = y * width + x holds 0xAARRGGBB (premultiplied).
final class Bitmap {
    let width: Int
    let height: Int
    let context: CGContext
    let pixels: UnsafeMutablePointer<UInt32>

    init(width: Int, height: Int) {
        self.width = width
        self.height = height
        context = CGContext(
            data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width * 4,
            space: CGColorSpace(name: CGColorSpace.sRGB)!,
            bitmapInfo: CGImageAlphaInfo.premultipliedFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue
        )!
        pixels = context.data!.bindMemory(to: UInt32.self, capacity: width * height)
        context.translateBy(x: 0, y: CGFloat(height))
        context.scaleBy(x: 1, y: -1)
        erase(0)
    }

    var count: Int { width * height }
    var bounds: CGRect { CGRect(x: 0, y: 0, width: width, height: height) }

    /// Fills every pixel; `argb` must be opaque or fully transparent.
    func erase(_ argb: UInt32) {
        pixels.update(repeating: argb, count: count)
    }

    var image: CGImage? { context.makeImage() }

    func copy() -> Bitmap {
        let b = Bitmap(width: width, height: height)
        b.pixels.update(from: pixels, count: count)
        return b
    }

    func copyPixels(from other: Bitmap) {
        pixels.update(from: other.pixels, count: count)
    }

    /// Draws another bitmap of the same size on top, with the given blend mode.
    func draw(_ other: Bitmap, blend: CGBlendMode = .normal) {
        context.saveGState()
        context.setBlendMode(blend)
        drawUpright(other.image, in: bounds, context: context)
        context.restoreGState()
    }
}

/// Calls `tick` on every screen refresh while it returns true; restarted with `start()`.
final class FrameTicker {
    private var link: CADisplayLink?
    private let tick: () -> Bool

    init(tick: @escaping () -> Bool) {
        self.tick = tick
    }

    func start() {
        guard link == nil else { return }
        let link = CADisplayLink(target: Proxy(self), selector: #selector(Proxy.step))
        link.add(to: .main, forMode: .common)
        self.link = link
    }

    func stop() {
        link?.invalidate()
        link = nil
    }

    fileprivate func step() {
        if !tick() { stop() }
    }

    /// The display link keeps its target alive; the proxy keeps the ticker weakly.
    private final class Proxy: NSObject {
        weak var ticker: FrameTicker?
        init(_ ticker: FrameTicker) { self.ticker = ticker }
        @objc func step(_ link: CADisplayLink) {
            if let ticker { ticker.step() } else { link.invalidate() }
        }
    }

    deinit { link?.invalidate() }
}

/// Draws text centered on a point.
func drawCenteredText(_ text: String, at center: CGPoint, font: UIFont, color: UIColor) {
    let attributes: [NSAttributedString.Key: Any] = [.font: font, .foregroundColor: color]
    let size = (text as NSString).size(withAttributes: attributes)
    // Centered on the cap height rather than the line box, so digits sit in the middle of a circle.
    let baseline = center.y + font.capHeight / 2
    let origin = CGPoint(x: center.x - size.width / 2, y: baseline - font.ascender)
    (text as NSString).draw(at: origin, withAttributes: attributes)
}

/// Milliseconds since some fixed point, like Android's `SystemClock.uptimeMillis`.
func uptimeMillis() -> Double { CACurrentMediaTime() * 1000 }
#endif

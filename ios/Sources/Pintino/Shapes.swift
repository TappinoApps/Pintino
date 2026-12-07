#if canImport(UIKit) // The app itself only builds for iOS; on Linux only PintinoCore and its tests build.
import PintinoCore
import UIKit

// Stamps, wallpapers, the stroke renderer and the sparkles: what the paint view paints with.

/// The stamp motifs; each `shape` fits into a circle of radius 1 around the origin.
enum Stamp: Int, CaseIterable {
    case circle, heart, star, flower, butterfly, paw, smiley, fish

    var title: String {
        tr(["stamp_circle", "stamp_heart", "stamp_star", "stamp_flower", "stamp_butterfly", "stamp_paw", "stamp_smiley", "stamp_fish"][rawValue])
    }

    var shape: CGPath { Stamp.shapes[rawValue] }

    private static let shapes: [CGPath] = Stamp.allCases.map(createShape)

    private static func createShape(_ stamp: Stamp) -> CGPath {
        switch stamp {
        case .circle:
            return circle(0, 0, 0.95)

        case .heart:
            let p = CGMutablePath()
            p.move(to: CGPoint(x: 0, y: 0.92))
            p.addCurve(to: CGPoint(x: 0, y: -0.5), control1: CGPoint(x: -1.3, y: 0.02), control2: CGPoint(x: -1.05, y: -1.12))
            p.addCurve(to: CGPoint(x: 0, y: 0.92), control1: CGPoint(x: 1.05, y: -1.12), control2: CGPoint(x: 1.3, y: 0.02))
            p.closeSubpath()
            return p.transformed(CGAffineTransform(translationX: 0, y: 0.08))

        case .star:
            return starPath()

        case .flower:
            // Five round petals and a heart, kept apart by a thin ring.
            var flower = circle(0, 0, 0.42)
            for i in 0..<5 {
                let angle = Double.pi * (2.0 * Double(i) / 5 - 0.5)
                flower = flower.union(circle(0.6 * cos(angle), 0.6 * sin(angle), 0.38))
            }
            let ring = circle(0, 0, 0.36).subtracting(circle(0, 0, 0.27))
            return flower.subtracting(ring)

        case .butterfly:
            // Four wings with a little gap around the body, so the body shows.
            var wings: CGPath = CGMutablePath()
            for side in [-1.0, 1.0] {
                wings = wings.union(oval(side * 0.5, -0.3, 0.48, 0.4, side * -25))
                wings = wings.union(oval(side * 0.38, 0.4, 0.34, 0.3, side * 25))
            }
            let body = CGPath(roundedRect: CGRect(x: -0.11, y: -0.55, width: 0.22, height: 1.35), cornerWidth: 0.11, cornerHeight: 0.11, transform: nil)
            let gap = CGPath(roundedRect: CGRect(x: -0.19, y: -0.63, width: 0.38, height: 1.51), cornerWidth: 0.19, cornerHeight: 0.19, transform: nil)
            wings = wings.subtracting(gap).union(body)
            for side in [-1.0, 1.0] {
                let antenna = CGMutablePath()
                antenna.move(to: CGPoint(x: side * 0.04, y: -0.5))
                antenna.addQuadCurve(to: CGPoint(x: side * 0.32, y: -0.88), control: CGPoint(x: side * 0.1, y: -0.8))
                wings = wings.union(stroked(antenna, 0.07)).union(circle(side * 0.32, -0.88, 0.08))
            }
            return wings

        case .paw:
            return oval(0, 0.38, 0.5, 0.42, 0)
                .union(oval(-0.66, -0.12, 0.2, 0.26, -25))
                .union(oval(-0.25, -0.58, 0.21, 0.28, -8))
                .union(oval(0.25, -0.58, 0.21, 0.28, 8))
                .union(oval(0.66, -0.12, 0.2, 0.26, 25))

        case .smiley:
            // A face with eyes and a smile cut out.
            let smile = CGMutablePath()
            smile.move(to: CGPoint(x: -0.5, y: 0.18))
            smile.addQuadCurve(to: CGPoint(x: 0.5, y: 0.18), control: CGPoint(x: 0, y: 0.75))
            return circle(0, 0, 0.95)
                .subtracting(oval(-0.33, -0.25, 0.12, 0.18, 0))
                .subtracting(oval(0.33, -0.25, 0.12, 0.18, 0))
                .subtracting(stroked(smile, 0.15))

        case .fish:
            let tail = CGMutablePath()
            tail.move(to: CGPoint(x: 0.35, y: 0))
            tail.addLine(to: CGPoint(x: 0.98, y: -0.5))
            tail.addQuadCurve(to: CGPoint(x: 0.98, y: 0.5), control: CGPoint(x: 0.85, y: 0))
            tail.closeSubpath()
            let gill = CGMutablePath()
            gill.move(to: CGPoint(x: -0.22, y: -0.3))
            gill.addQuadCurve(to: CGPoint(x: -0.22, y: 0.3), control: CGPoint(x: -0.08, y: 0))
            return oval(-0.18, 0, 0.7, 0.5, 0)
                .union(tail)
                .subtracting(circle(-0.5, -0.1, 0.1))
                .subtracting(stroked(gill, 0.08))
        }
    }

    /// The five-pointed star of the star stamp, also used by the wallpapers.
    static func starPath() -> CGPath {
        let p = CGMutablePath()
        for i in 0..<10 {
            let radius = i % 2 == 0 ? 1.0 : 0.48
            let angle = Double.pi * (Double(i) / 5 - 0.5)
            let point = CGPoint(x: radius * cos(angle), y: radius * sin(angle) + 0.1)
            if i == 0 { p.move(to: point) } else { p.addLine(to: point) }
        }
        p.closeSubpath()
        return p
    }
}

func circle(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat) -> CGPath {
    CGPath(ellipseIn: CGRect(x: x - r, y: y - r, width: 2 * r, height: 2 * r), transform: nil)
}

private func oval(_ x: CGFloat, _ y: CGFloat, _ rx: CGFloat, _ ry: CGFloat, _ degrees: CGFloat) -> CGPath {
    let t = CGAffineTransform(translationX: x, y: y).rotated(by: degrees * .pi / 180)
    return CGPath(ellipseIn: CGRect(x: -rx, y: -ry, width: 2 * rx, height: 2 * ry), transform: nil).transformed(t)
}

/// The outline of a round-capped line of the given width, as a shape.
private func stroked(_ line: CGPath, _ width: CGFloat) -> CGPath {
    line.copy(strokingWithWidth: width, lineCap: .round, lineJoin: .round, miterLimit: 10)
}

/// Four-pointed sparkle with radius 1, used for the twinkling while painting.
let sparklePath: CGPath = {
    let p = CGMutablePath()
    p.move(to: CGPoint(x: 0, y: -1))
    p.addQuadCurve(to: CGPoint(x: 1, y: 0), control: .zero)
    p.addQuadCurve(to: CGPoint(x: 0, y: 1), control: .zero)
    p.addQuadCurve(to: CGPoint(x: -1, y: 0), control: .zero)
    p.addQuadCurve(to: CGPoint(x: 0, y: -1), control: .zero)
    p.closeSubpath()
    return p
}()

/// What a stroke or stamp is painted with.
enum Ink {
    case color(UInt32)
    /// A wallpaper laid out over the whole canvas (`rect`), so it stays fixed to the canvas.
    case canvasImage(CGImage, CGRect)
    /// A repeating pattern, for the little previews.
    case pattern(UIColor)
}

/// Draws one stroke piece by piece, so the caller can extend it with every touch, and places stamps.
final class StrokeRenderer {
    var ink: Ink = .color(0xFF00_0000)
    var width: CGFloat = 10

    private var last = CGPoint.zero
    private var mid = CGPoint.zero

    func begin(_ p: CGPoint) {
        last = p
        mid = p
    }

    func lineTo(_ context: CGContext, _ p: CGPoint) {
        // Curve through the midpoints for a smooth line instead of visible corners.
        let m = CGPoint(x: (p.x + last.x) / 2, y: (p.y + last.y) / 2)
        let piece = CGMutablePath()
        piece.move(to: mid)
        piece.addQuadCurve(to: m, control: last)
        strokePiece(piece, context)
        mid = m
        last = p
    }

    func end(_ context: CGContext) {
        let piece = CGMutablePath()
        piece.move(to: mid)
        // The tiny offset makes a plain tap leave a dot.
        piece.addLine(to: CGPoint(x: last.x + 0.1, y: last.y))
        strokePiece(piece, context)
    }

    /// Draws `shape` (radius 1) centered at the point with the given radius, mirrored if asked.
    func stamp(_ context: CGContext, _ shape: CGPath, at p: CGPoint, radius: CGFloat, flipX: Bool = false, flipY: Bool = false) {
        let t = CGAffineTransform(translationX: p.x, y: p.y).scaledBy(x: flipX ? -radius : radius, y: flipY ? -radius : radius)
        // The path is moved rather than the context, so a wallpaper stays fixed to the canvas.
        fill(shape.transformed(t), context)
    }

    func fill(_ path: CGPath, _ context: CGContext) {
        context.saveGState()
        context.addPath(path)
        switch ink {
        case .color(let c):
            context.setFillColor(UIColor(argb: c).cgColor)
            context.fillPath()
        case .pattern(let color):
            context.setFillColor(color.cgColor)
            context.fillPath()
        case .canvasImage(let image, let rect):
            context.clip()
            drawUpright(image, in: rect, context: context)
        }
        context.restoreGState()
    }

    private func strokePiece(_ path: CGPath, _ context: CGContext) {
        fill(path.copy(strokingWithWidth: width, lineCap: .round, lineJoin: .round, miterLimit: 10), context)
    }
}

/// Twinkling rainbow stars that drift away and fade: the little reward for painting and finishing.
final class Sparkles {
    private struct Sparkle {
        let x, y, vx, vy, size: CGFloat
        let color: UInt32
        let born: Double
    }

    private var sparkles: [Sparkle] = []
    private static let maxCount = 80
    private static let maxBurst = 160
    private static let life = 700.0

    /// Adds a star of about `unit` size; `speed` is in canvas units per second.
    func add(_ x: CGFloat, _ y: CGFloat, speed: CGFloat, unit: CGFloat, max: Int = Sparkles.maxCount) {
        guard sparkles.count < max else { return }
        sparkles.append(Sparkle(
            x: x, y: y,
            vx: (CGFloat.random(in: 0..<1) - 0.5) * 2 * speed,
            vy: (CGFloat.random(in: 0..<1) - 0.8) * 2 * speed,
            size: unit * (0.8 + CGFloat.random(in: 0..<1) * 1.2),
            color: rainbow(CGFloat.random(in: 0..<1)),
            born: uptimeMillis()
        ))
    }

    /// A big burst of stars, e.g. when a picture or letter is finished.
    func burst(_ x: CGFloat, _ y: CGFloat, speed: CGFloat, unit: CGFloat, count: Int = 40) {
        for _ in 0..<count { add(x, y, speed: speed, unit: unit * 3, max: Sparkles.maxBurst) }
    }

    /// Draws the living stars; returns true while some are still alive, so the caller keeps animating.
    @discardableResult
    func draw(_ context: CGContext) -> Bool {
        if sparkles.isEmpty { return false }
        let now = uptimeMillis()
        sparkles.removeAll { now - $0.born >= Sparkles.life }
        for s in sparkles {
            let t = CGFloat(now - s.born) / 1000
            let age = CGFloat(now - s.born) / CGFloat(Sparkles.life)
            context.saveGState()
            context.translateBy(x: s.x + s.vx * t, y: s.y + s.vy * t)
            context.rotate(by: age * .pi / 2)
            let scale = s.size * (1 - age * 0.5)
            context.scaleBy(x: scale, y: scale)
            context.addPath(sparklePath)
            context.setFillColor(UIColor(argb: withAlpha(s.color, 1 - age)).cgColor)
            context.fillPath()
            context.restoreGState()
        }
        return !sparkles.isEmpty
    }

    var isEmpty: Bool { sparkles.isEmpty }
}

/// A wallpaper paints a pattern instead of a plain color. The pattern is fixed to the canvas like a
/// real wallpaper: wherever it is painted, the same spot shows the same piece of the pattern.
/// Each pattern is one seamless square tile, designed in a 100×100 box.
enum Wallpaper: Int, CaseIterable {
    case rainbow, glitter, grass, gift, hearts, water, nightSky, leopard, bricks

    var title: String {
        tr(["wallpaper_rainbow", "wallpaper_glitter", "wallpaper_grass", "wallpaper_gift", "wallpaper_hearts",
            "wallpaper_water", "wallpaper_night_sky", "wallpaper_leopard", "wallpaper_bricks"][rawValue])
    }

    /// The tile in size×size pixels.
    func tile(_ size: Int) -> Bitmap {
        let bitmap = Bitmap(width: size, height: size)
        bitmap.context.saveGState()
        bitmap.context.scaleBy(x: CGFloat(size) / 100, y: CGFloat(size) / 100)
        var painter = TilePainter(bitmap.context)
        painter.paint(self)
        bitmap.context.restoreGState()
        return bitmap
    }

    /// A repeating pattern color of the tile at `size` points, for previews.
    func patternColor(_ size: CGFloat) -> UIColor {
        let scale = UIScreen.main.scale
        let px = max(8, Int(size * scale))
        guard let image = tile(px).image else { return .white }
        return UIColor(patternImage: UIImage(cgImage: image, scale: scale, orientation: .up))
    }
}

private struct TilePainter {
    let c: CGContext
    var random = SeededRandom(seed: 11)

    init(_ context: CGContext) { c = context }

    mutating func paint(_ wallpaper: Wallpaper) {
        switch wallpaper {
        case .rainbow: rainbowStripes()
        case .glitter: glitter()
        case .grass: grass()
        case .gift: gift()
        case .hearts: hearts()
        case .water: water()
        case .nightSky: nightSky()
        case .leopard: leopard()
        case .bricks: bricks()
        }
    }

    private func background(_ color: UInt32) {
        c.setFillColor(UIColor(argb: color).cgColor)
        c.fill(CGRect(x: -1, y: -1, width: 102, height: 102))
    }

    private func setColor(_ color: UInt32) {
        c.setFillColor(UIColor(argb: color).cgColor)
        c.setStrokeColor(UIColor(argb: color).cgColor)
    }

    private mutating func rnd() -> CGFloat { CGFloat(random.nextDouble()) }

    /// Diagonal stripes in the seven rainbow colors, repeating every 100 units along x + y.
    private func rainbowStripes() {
        let bands: [UInt32] = [0xFFE5_3935, 0xFFFB_8C00, 0xFFFD_D835, 0xFF43_A047, 0xFF1E_88E5, 0xFF39_49AB, 0xFF8E_24AA]
        for k in 0..<2 {
            for (i, color) in bands.enumerated() {
                let a = (CGFloat(k) + CGFloat(i) / 7) * 100, b = (CGFloat(k) + CGFloat(i + 1) / 7) * 100 + 0.5
                let p = CGMutablePath()
                p.addLines(between: [
                    CGPoint(x: a + 100, y: -100), CGPoint(x: b + 100, y: -100),
                    CGPoint(x: b - 200, y: 200), CGPoint(x: a - 200, y: 200),
                ])
                p.closeSubpath()
                setColor(color)
                c.addPath(p)
                c.fillPath()
            }
        }
    }

    private mutating func glitter() {
        background(0xFFAB_47BC)
        let colors: [UInt32] = [0xFFFF_E082, 0xFFFF_FFFF, 0xFFF8_BBD0, 0xFF80_DEEA, 0xFFFF_D54F]
        for _ in 0..<140 {
            let color = colors[random.nextInt(colors.count)]
            let alpha = CGFloat(150 + random.nextInt(106)) / 255
            let x = rnd() * 100, y = rnd() * 100, r = 0.6 + rnd() * 1.4
            setColor(withAlpha(color, alpha))
            wrapped(x, y, r) { cx, cy in c.fillEllipse(in: CGRect(x: cx - r, y: cy - r, width: 2 * r, height: 2 * r)) }
        }
        for i in 0..<14 {
            setColor(i % 2 == 0 ? 0xFFFF_FFFF : 0xFFFF_E082)
            let x = rnd() * 100, y = rnd() * 100, r = 2.5 + rnd() * 2.5
            wrapped(x, y, r) { cx, cy in shape(sparklePath, cx, cy, r, 0) }
        }
    }

    private mutating func grass() {
        background(0xFF66_BB6A)
        let colors: [UInt32] = [0xFF2E_7D32, 0xFF38_8E3C, 0xFF81_C784, 0xFF9C_CC65, 0xFF43_A047]
        for _ in 0..<220 {
            setColor(colors[random.nextInt(colors.count)])
            let x = rnd() * 100, y = rnd() * 100
            let height = 7 + rnd() * 9
            let lean = (rnd() - 0.5) * 8
            let half = 0.9 + rnd() * 0.8
            wrapped(x, y, height + 4) { bx, by in
                let blade = CGMutablePath()
                blade.move(to: CGPoint(x: bx - half, y: by))
                blade.addQuadCurve(to: CGPoint(x: bx + lean, y: by - height), control: CGPoint(x: bx - half * 0.3 + lean * 0.4, y: by - height * 0.6))
                blade.addQuadCurve(to: CGPoint(x: bx + half, y: by), control: CGPoint(x: bx + half * 0.3 + lean * 0.4, y: by - height * 0.6))
                blade.closeSubpath()
                c.addPath(blade)
                c.fillPath()
            }
        }
    }

    /// Red paper with golden stars and white dots.
    private func gift() {
        background(0xFFD3_2F2F)
        setColor(0xFFFF_D54F)
        for (x, y) in [(25.0, 25.0), (75, 75)] { wrapped(x, y, 12) { cx, cy in shape(Stamp.starPath(), cx, cy, 11, 0) } }
        setColor(0xFFFF_FFFF)
        for (x, y) in [(75.0, 25.0), (25, 75)] { wrapped(x, y, 6) { cx, cy in dot(cx, cy, 5) } }
        setColor(0xFFFF_ECB3)
        for (x, y) in [(0.0, 50.0), (50, 0), (50, 50), (0, 0)] { wrapped(x, y, 3) { cx, cy in dot(cx, cy, 2) } }
    }

    private func hearts() {
        background(0xFFF8_BBD0)
        setColor(0xFFE5_3935)
        for (x, y) in [(25.0, 25.0), (75, 75)] { wrapped(x, y, 12) { cx, cy in shape(Stamp.heart.shape, cx, cy, 11, -10) } }
        setColor(0xFFFF_FFFF)
        for (x, y) in [(75.0, 25.0), (25, 75)] { wrapped(x, y, 10) { cx, cy in shape(Stamp.heart.shape, cx, cy, 8, 12) } }
    }

    /// Light and dark waves on blue.
    private func water() {
        background(0xFF29_B6F6)
        c.setLineWidth(3.5)
        c.setLineCap(.round)
        for row in 0..<4 {
            let y = 12.5 + CGFloat(row) * 25
            let shift: CGFloat = row % 2 == 0 ? 0 : 12.5
            let wave = CGMutablePath()
            var x: CGFloat = -10
            wave.move(to: CGPoint(x: x, y: y + 4 * sin((x + shift) / 50 * 2 * .pi)))
            while x < 110 {
                x += 1
                wave.addLine(to: CGPoint(x: x, y: y + 4 * sin((x + shift) / 50 * 2 * .pi)))
            }
            setColor(row % 2 == 0 ? 0xCCFF_FFFF : 0xFF02_88D1)
            c.addPath(wave)
            c.strokePath()
        }
    }

    private mutating func nightSky() {
        background(0xFF1A_237E)
        for _ in 0..<40 {
            let alpha = CGFloat(120 + random.nextInt(136)) / 255
            let x = rnd() * 100, y = rnd() * 100, r = 0.5 + rnd() * 0.8
            setColor(withAlpha(0xFFFF_FFFF, alpha))
            wrapped(x, y, r) { cx, cy in dot(cx, cy, r) }
        }
        setColor(0xFFFF_EB3B)
        let spots: [(CGFloat, CGFloat)] = [(20, 18), (68, 10), (45, 47), (88, 55), (14, 72), (62, 85)]
        for (i, (x, y)) in spots.enumerated() {
            let r: CGFloat = i % 2 == 0 ? 7 : 5
            wrapped(x, y, r) { cx, cy in shape(Stamp.starPath(), cx, cy, r, CGFloat(i) * 13) }
        }
        setColor(0xFFFF_F59D)
        wrapped(88, 22, 9) { cx, cy in
            c.addPath(circle(cx, cy, 8).subtracting(circle(cx + 4, cy - 3, 7)))
            c.fillPath()
        }
    }

    /// Yellow fur with rosettes: a brown center in a broken dark ring.
    private mutating func leopard() {
        background(0xFFF2_C05C)
        for i in 0..<3 {
            for j in 0..<3 {
                let x = (CGFloat(i) + 0.5) * 33.3 + (rnd() - 0.5) * 12 + (j % 2 == 1 ? 8 : 0)
                let y = (CGFloat(j) + 0.5) * 33.3 + (rnd() - 0.5) * 10
                let rx = 7 + rnd() * 3, ry = 6 + rnd() * 2.5
                let turn = rnd() * 360
                wrapped(x, y, rx + 3) { cx, cy in
                    setColor(0xFFC9_863A)
                    c.fillEllipse(in: CGRect(x: cx - rx * 0.8, y: cy - ry * 0.8, width: rx * 1.6, height: ry * 1.6))
                    setColor(0xFF4E_342E)
                    c.setLineWidth(3.2)
                    c.setLineCap(.round)
                    for k in 0..<3 {
                        let points = arcPoints(center: DrawPoint(cx, cy), rx: rx, ry: ry, start: Double(turn) + Double(k) * 120, sweep: 85)
                        c.addPath(CGPath.polyline(points))
                        c.strokePath()
                    }
                }
            }
        }
    }

    private mutating func bricks() {
        background(0xFFE8_DCCB)
        let colors: [UInt32] = [0xFFC0_582E, 0xFFB3_4E28, 0xFFCD_6A3C, 0xFFA8_4A26]
        let gap: CGFloat = 1.4
        for row in 0..<8 {
            let top = CGFloat(row) * 12.5
            let shift: CGFloat = row % 2 == 0 ? 0 : 12.5
            for col in -1..<4 {
                let left = CGFloat(col) * 25 + shift
                setColor(colors[random.nextInt(colors.count)])
                let rect = CGRect(x: left + gap / 2, y: top + gap / 2, width: 25 - gap, height: 12.5 - gap)
                c.addPath(CGPath(roundedRect: rect, cornerWidth: 1.2, cornerHeight: 1.2, transform: nil))
                c.fillPath()
            }
        }
    }

    private func dot(_ x: CGFloat, _ y: CGFloat, _ r: CGFloat) {
        c.fillEllipse(in: CGRect(x: x - r, y: y - r, width: 2 * r, height: 2 * r))
    }

    /// Draws something near the tile edge again on the opposite side, so the tile stays seamless.
    private func wrapped(_ x: CGFloat, _ y: CGFloat, _ reach: CGFloat, _ draw: (CGFloat, CGFloat) -> Void) {
        for dx: CGFloat in [-100, 0, 100] {
            for dy: CGFloat in [-100, 0, 100] {
                let cx = x + dx, cy = y + dy
                if cx + reach >= 0 && cx - reach <= 100 && cy + reach >= 0 && cy - reach <= 100 { draw(cx, cy) }
            }
        }
    }

    private func shape(_ path: CGPath, _ x: CGFloat, _ y: CGFloat, _ size: CGFloat, _ angle: CGFloat) {
        let t = CGAffineTransform(translationX: x, y: y).rotated(by: angle * .pi / 180).scaledBy(x: size, y: size)
        c.addPath(path.transformed(t))
        c.fillPath()
    }
}
#endif

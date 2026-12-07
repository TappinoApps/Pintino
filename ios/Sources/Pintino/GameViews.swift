#if canImport(UIKit) // The app itself only builds for iOS; on Linux only PintinoCore and its tests build.
import PintinoCore
import UIKit

/// Shared look of the game boards: soft ink on white paper, a pink "touch me" and a green "start here".
private enum Board {
    static let ink: UInt32 = 0xFF26_3056
    static let dot: UInt32 = 0xFF5C_6699
    static let next: UInt32 = 0xFFFF_4FA3
    static let start: UInt32 = 0xFF2E_BD6B
    static let guide: UInt32 = 0xFFE6_E9F7
    static let guideDash: UInt32 = 0xFFA2_ACD6

    /// Bright colors for traced strokes, one per glyph.
    static let traceColors: [UInt32] = [0xFFFF_4FA3, 0xFF3F_8CFF, 0xFF2E_BD6B, 0xFFFF_9800, 0xFF9C_4DFF, 0xFFE5_3935]

    /// A slow pulse between 0 and 1.
    static func pulse() -> CGFloat { CGFloat(sin(uptimeMillis() / 260) * 0.5 + 0.5) }
}

private func fillCircle(_ ctx: CGContext, _ p: CGPoint, _ r: CGFloat, _ color: UInt32) {
    ctx.setFillColor(UIColor(argb: color).cgColor)
    ctx.fillEllipse(in: CGRect(x: p.x - r, y: p.y - r, width: 2 * r, height: 2 * r))
}

/// A white board that scales a square design box to fit, centered.
class BoardView: UIView {
    /// The size of the design box that fits into the shorter side.
    var boxSize: CGFloat { 200 }
    /// The size of what is drawn, centered in the view.
    var contentSize: CGFloat { 200 }
    var scale: CGFloat = 1
    var offset = CGPoint.zero
    var animating = false
    lazy var ticker = FrameTicker { [weak self] in
        guard let self else { return false }
        self.setNeedsDisplay()
        return self.animating
    }

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .white
        isMultipleTouchEnabled = false
        contentMode = .redraw
    }

    required init?(coder: NSCoder) { fatalError() }

    override func layoutSubviews() {
        super.layoutSubviews()
        scale = min(bounds.width, bounds.height) / boxSize
        offset = CGPoint(x: (bounds.width - contentSize * scale) / 2, y: (bounds.height - contentSize * scale) / 2)
        setNeedsDisplay()
    }

    func toBox(_ p: CGPoint) -> CGPoint { CGPoint(x: (p.x - offset.x) / scale, y: (p.y - offset.y) / scale) }

    override func didMoveToWindow() {
        super.didMoveToWindow()
        if window == nil { ticker.stop() } else { setNeedsDisplay() }
    }
}

/// Connect the dots: the child draws from dot to dot; when the finger reaches the next dot, a line
/// snaps into place and the following dot lights up. Tapping the next dot works too.
final class DotsView: BoardView {
    private let puzzle: DotPuzzle
    private let onDone: () -> Void
    private let order: [Int]
    private let labels: [DrawPoint]
    private var reached = 0
    private var doneAt = 0.0
    private var touching = false
    private var finger = CGPoint.zero
    private let sparkles = Sparkles()

    /// How close the finger must come to a dot, in the 200×200 box.
    private static let hitRadius: CGFloat = 11

    init(puzzle: DotPuzzle, onDone: @escaping () -> Void) {
        self.puzzle = puzzle
        self.onDone = onDone
        order = Array(0..<puzzle.count) + (puzzle.closed ? [0] : [])
        labels = puzzle.labelPositions(distance: 9)
        super.init(frame: .zero)
    }

    required init?(coder: NSCoder) { fatalError() }

    private var done: Bool { reached >= order.count }

    private func point(_ i: Int) -> CGPoint { CGPoint(puzzle.points[i]) }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        ctx.saveGState()
        ctx.translateBy(x: offset.x, y: offset.y)
        ctx.scaleBy(x: scale, y: scale)
        Drawables.draw(puzzle.details, in: CGRect(x: 0, y: 0, width: 200, height: 200), context: ctx)

        ctx.setLineCap(.round)
        ctx.setLineJoin(.round)
        if reached > 1 {
            ctx.addPath(CGPath.polyline(order.prefix(reached).map { puzzle.points[$0] }))
            ctx.setStrokeColor(UIColor.black.cgColor)
            ctx.setLineWidth(3)
            ctx.strokePath()
        }
        let fade = done ? min(max(1 - CGFloat(uptimeMillis() - doneAt) / 500, 0), 1) : 1
        if !done && touching && reached > 0 {
            ctx.saveGState()
            ctx.setStrokeColor(UIColor(argb: withAlpha(Board.next, 0.7)).cgColor)
            ctx.setLineWidth(2.5)
            ctx.setLineDash(phase: 0, lengths: [5, 5])
            ctx.strokeLineSegments(between: [point(order[reached - 1]), finger])
            ctx.restoreGState()
        }
        if fade > 0 { drawDots(ctx, fade) }
        let sparkling = sparkles.draw(ctx)
        ctx.restoreGState()
        animating = sparkling || !done || fade > 0
        if animating { ticker.start() }
    }

    private func drawDots(_ ctx: CGContext, _ fade: CGFloat) {
        let next = done ? -1 : order[reached]
        let pulse = Board.pulse()
        for i in 0..<puzzle.count {
            let p = point(i)
            let textColor: UInt32
            let fontSize: CGFloat
            if i == next {
                fillCircle(ctx, p, 7 + pulse * 3, withAlpha(Board.next, 0.25 * fade))
                fillCircle(ctx, p, 3.6, withAlpha(Board.next, fade))
                textColor = Board.next
                fontSize = 11
            } else {
                let connected = (order.firstIndex(of: i) ?? 0) < reached
                fillCircle(ctx, p, 2.6, withAlpha(connected ? 0xFF00_0000 : Board.dot, fade))
                textColor = connected ? withAlpha(Board.dot, 0.45) : Board.ink
                fontSize = 9
            }
            let alpha = CGFloat(textColor >> 24) / 255 * fade
            drawCenteredText(String(i + 1), at: CGPoint(labels[i]), font: Sky.bold(fontSize), color: UIColor(argb: withAlpha(textColor, alpha)))
        }
    }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) { follow(touches, event) }
    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent?) { follow(touches, event) }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        touching = false
        setNeedsDisplay()
    }

    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) {
        touching = false
        setNeedsDisplay()
    }

    private func follow(_ touches: Set<UITouch>, _ event: UIEvent?) {
        guard !done, let touch = touches.first else { return }
        touching = true
        for t in event?.coalescedTouches(for: touch) ?? [touch] { reach(toBox(t.location(in: self))) }
        setNeedsDisplay()
    }

    private func reach(_ p: CGPoint) {
        finger = p
        while !done {
            let i = order[reached]
            if hypot(p.x - point(i).x, p.y - point(i).y) > DotsView.hitRadius { return }
            reached += 1
            for _ in 0..<6 { sparkles.add(point(i).x, point(i).y, speed: 30, unit: 2) }
            if done { finish() }
        }
    }

    private func finish() {
        doneAt = uptimeMillis()
        touching = false
        sparkles.burst(100, 100, speed: 260, unit: 1.3, count: 90)
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.4) { [weak self] in
            guard let self, self.window != nil else { return }
            self.onDone()
        }
    }
}

/// Tracing a letter, number or shape. A green dot shows where to start and an arrow which way to
/// go; following the dotted line paints it in color. Lifting the finger keeps what is done, so the
/// child can go on from the green dot. Straying too far stops the color until the finger comes back.
final class TraceView: BoardView {
    private struct Stroke {
        let line: Polyline
        /// Points every `step` along the line, which the finger has to pass.
        let points: [DrawPoint]
        var count: Int { points.count }
    }

    private let onDone: () -> Void
    private var strokes: [Stroke] = []
    private var current = 0
    private var progress = 0
    private var tracing = false
    private var color = Board.traceColors[0]
    private var finished = false
    private var generation = 0
    private let sparkles = Sparkles()
    private var last = CGPoint.zero

    /// Distance between the checked points along a stroke, in the 100×100 box.
    private static let step = 1.0
    private static let lookAhead = 12
    private static let tolerance: CGFloat = 9
    private static let startRadius: CGFloat = 12
    private static let lostRadius: CGFloat = 18

    // The glyph box gets a little room around it, so the wide track never touches the edge.
    override var boxSize: CGFloat { 112 }
    override var contentSize: CGFloat { 100 }

    init(onDone: @escaping () -> Void) {
        self.onDone = onDone
        super.init(frame: .zero)
    }

    required init?(coder: NSCoder) { fatalError() }

    func show(_ glyph: Glyph, colorIndex: Int) {
        strokes = glyph.strokes.map { line in
            let n = max(2, Int(line.length / TraceView.step) + 1)
            let points = (0..<n).map { k in line.position(at: line.length * Double(k) / Double(n - 1)).point }
            return Stroke(line: line, points: points)
        }
        generation += 1
        color = Board.traceColors[colorIndex % Board.traceColors.count]
        current = 0
        progress = 0
        tracing = false
        finished = false
        setNeedsDisplay()
    }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        ctx.saveGState()
        ctx.translateBy(x: offset.x, y: offset.y)
        ctx.scaleBy(x: scale, y: scale)
        GuidePainter().draw(ctx, strokes.map(\.line))

        ctx.setLineCap(.round)
        ctx.setLineJoin(.round)
        ctx.setLineWidth(10)
        ctx.setStrokeColor(UIColor(argb: color).cgColor)
        for s in strokes.prefix(current) {
            ctx.addPath(CGPath.polyline(s.line.points))
            ctx.strokePath()
        }
        let stroke = current < strokes.count ? strokes[current] : nil
        if let stroke, progress > 0 {
            ctx.addPath(CGPath.polyline(stroke.line.prefix(upTo: distance(stroke, progress))))
            ctx.strokePath()
        }
        if let stroke { drawMarker(ctx, stroke) }
        let sparkling = sparkles.draw(ctx)
        ctx.restoreGState()
        animating = sparkling || stroke != nil
        if animating { ticker.start() }
    }

    private func distance(_ stroke: Stroke, _ index: Int) -> Double {
        stroke.line.length * Double(index) / Double(stroke.count - 1)
    }

    /// The green dot where to go on, the stroke number when there are several, and an arrow ahead.
    private func drawMarker(_ ctx: CGContext, _ stroke: Stroke) {
        let p = CGPoint(stroke.points[progress])
        let at = distance(stroke, progress)
        let ahead = min(stroke.line.length, at + 15)
        if ahead - at > 8 {
            let (pos, tan) = stroke.line.position(at: ahead)
            let size = 3.4
            let arrow = CGMutablePath()
            arrow.move(to: CGPoint(x: pos.x - tan.x * size - tan.y * size, y: pos.y - tan.y * size + tan.x * size))
            arrow.addLine(to: CGPoint(pos))
            arrow.addLine(to: CGPoint(x: pos.x - tan.x * size + tan.y * size, y: pos.y - tan.y * size - tan.x * size))
            ctx.saveGState()
            ctx.setStrokeColor(UIColor(argb: withAlpha(Board.start, tracing ? 0.43 : 1)).cgColor)
            ctx.setLineWidth(2.6)
            ctx.addPath(arrow)
            ctx.strokePath()
            ctx.restoreGState()
        }
        let pulse = tracing ? 0 : Board.pulse()
        fillCircle(ctx, p, 7.5 + pulse * 2.5, withAlpha(Board.start, 0.25))
        fillCircle(ctx, p, 5, Board.start)
        if strokes.count > 1 && progress == 0 {
            drawCenteredText(String(current + 1), at: p, font: Sky.heavy(6.5), color: .white)
        }
    }

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
        guard !finished, let touch = touches.first else { return }
        let p = toBox(touch.location(in: self))
        tracing = distanceToProgress(p) < TraceView.startRadius
        last = p
        setNeedsDisplay()
    }

    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent?) {
        guard !finished, let touch = touches.first else { return }
        for t in event?.coalescedTouches(for: touch) ?? [touch] { move(to: toBox(t.location(in: self))) }
        setNeedsDisplay()
    }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        tracing = false
        setNeedsDisplay()
    }

    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) {
        tracing = false
        setNeedsDisplay()
    }

    private func distanceToProgress(_ p: CGPoint) -> CGFloat {
        guard current < strokes.count else { return .greatestFiniteMagnitude }
        let q = CGPoint(strokes[current].points[progress])
        return hypot(p.x - q.x, p.y - q.y)
    }

    /// Follows the finger in small steps, so a quick swipe does not skip the line.
    private func move(to p: CGPoint) {
        let steps = max(1, Int(hypot(p.x - last.x, p.y - last.y) / TraceView.step))
        for k in 1...steps {
            let q = CGPoint(x: last.x + (p.x - last.x) * CGFloat(k) / CGFloat(steps), y: last.y + (p.y - last.y) * CGFloat(k) / CGFloat(steps))
            if !tracing {
                // Coming back to the green dot without lifting the finger picks the line up again.
                if distanceToProgress(q) < TraceView.startRadius { tracing = true } else { continue }
            }
            advance(q)
            if finished { break }
        }
        last = p
    }

    private func advance(_ p: CGPoint) {
        guard current < strokes.count else { return }
        let stroke = strokes[current]
        // Look a little way ahead along the line for the farthest point near the finger; looking
        // only a little ahead keeps the end of a closed shape from counting at its start.
        let lastIndex = min(stroke.count - 1, progress + TraceView.lookAhead)
        if lastIndex > progress {
            for k in stride(from: lastIndex, through: progress + 1, by: -1) {
                let q = CGPoint(stroke.points[k])
                if hypot(p.x - q.x, p.y - q.y) < TraceView.tolerance {
                    progress = k
                    break
                }
            }
        }
        if distanceToProgress(p) > TraceView.lostRadius { tracing = false }

        if progress >= stroke.count - 1 {
            for _ in 0..<10 { sparkles.add(p.x, p.y, speed: 40, unit: 1.4) }
            current += 1
            progress = 0
            tracing = false
            if current >= strokes.count {
                finished = true
                sparkles.burst(50, 50, speed: 130, unit: 0.65, count: 100)
                let shown = generation
                DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) { [weak self] in
                    guard let self, self.generation == shown, self.window != nil else { return }
                    self.onDone()
                }
            }
        }
    }
}

/// Draws the dotted guide of a glyph: a wide soft track with a dashed line in the middle.
private struct GuidePainter {
    var track = Board.guide
    var dash = Board.guideDash
    var dashWidth: CGFloat = 1.6

    func draw(_ ctx: CGContext, _ strokes: [Polyline]) {
        ctx.saveGState()
        ctx.setLineCap(.round)
        ctx.setLineJoin(.round)
        ctx.setLineWidth(13)
        ctx.setStrokeColor(UIColor(argb: track).cgColor)
        for s in strokes {
            ctx.addPath(CGPath.polyline(s.points))
            ctx.strokePath()
        }
        ctx.setLineWidth(dashWidth)
        ctx.setStrokeColor(UIColor(argb: dash).cgColor)
        ctx.setLineDash(phase: 0, lengths: [0.1, 4])
        for s in strokes {
            ctx.addPath(CGPath.polyline(s.points))
            ctx.strokePath()
        }
        ctx.restoreGState()
    }
}

/// Thumbnails for the selection screens, drawn into a square.
enum Thumbnail {
    /// A coloring picture.
    case picture(String)
    /// A connect-the-dots picture: its details and dots, without numbers.
    case dots(DotPuzzle)
    /// A color-by-number picture with a dot in the color of every area.
    case numbers(NumberPicture)
    /// A glyph to trace.
    case glyph(Glyph)

    func draw(_ ctx: CGContext, in rect: CGRect) {
        let s = min(rect.width, rect.height)
        switch self {
        case .picture(let name):
            Drawables.draw(name, in: rect, context: ctx)
        case .dots(let puzzle):
            Drawables.draw(puzzle.details, in: rect, context: ctx)
            for p in puzzle.points {
                fillCircle(ctx, CGPoint(x: rect.minX + CGFloat(p.x) * s / 200, y: rect.minY + CGFloat(p.y) * s / 200), 4 * s / 200, Board.dot)
            }
        case .numbers(let picture):
            Drawables.draw(picture.picture, in: rect, context: ctx)
            for area in picture.areas {
                fillCircle(ctx, CGPoint(x: rect.minX + CGFloat(area.x) * s / 200, y: rect.minY + CGFloat(area.y) * s / 200), 7 * s / 200, area.color)
            }
        case .glyph(let glyph):
            ctx.saveGState()
            ctx.translateBy(x: rect.minX, y: rect.minY)
            ctx.scaleBy(x: s / 100, y: s / 100)
            GuidePainter(track: 0xFFD5_DAF0, dash: 0xFF8C_97C9, dashWidth: 2.2).draw(ctx, glyph.strokes)
            ctx.restoreGState()
        }
    }
}

final class ThumbnailView: UIView {
    let thumbnail: Thumbnail

    init(_ thumbnail: Thumbnail) {
        self.thumbnail = thumbnail
        super.init(frame: .zero)
        backgroundColor = .white
        contentMode = .redraw
        isUserInteractionEnabled = false
        layer.cornerRadius = 16
        layer.masksToBounds = true
    }

    required init?(coder: NSCoder) { fatalError() }

    override func draw(_ rect: CGRect) {
        guard let ctx = UIGraphicsGetCurrentContext() else { return }
        thumbnail.draw(ctx, in: bounds.insetBy(dx: 8, dy: 8))
    }
}
#endif

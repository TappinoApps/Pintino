#if canImport(UIKit) // The app itself only builds for iOS; on Linux only PintinoCore and its tests build.
import PintinoCore
import UIKit

enum Tool { case insidePen, pen, fill, eraser, stamp }

/// The drawing surface.
///
/// Everything the user paints goes into `bitmap`. When coloring a picture, its black outline lives
/// in a separate `outline` bitmap that is always drawn on top, so pens and the fill bucket can never
/// destroy the lines.
///
/// Next to the pixels, `ids` remembers for every pixel what was painted there: a color or a
/// wallpaper. The fill bucket and the inside pen find areas by these ids rather than by the pixel
/// colors, so an area painted with a many-colored wallpaper counts as one area.
///
/// A stroke is first drawn into `strokeLayer` and copied into `bitmap` when the finger lifts. For
/// the inside pen, `mask` limits it to one area.
///
/// In a picture, stamps are stickers: they go into `stickers`, which is drawn above the outline.
/// Pens and the fill bucket paint beneath them, and only the eraser takes them off again.
final class PaintView: UIView {
    /// The drawable of the picture to color, or nil for an empty canvas. Set before first layout.
    var pictureName: String?
    var tool = Tool.pen
    var color: UInt32 = 0xFF00_0000
    /// Paints this wallpaper instead of `color` when set.
    var wallpaper: Wallpaper?
    var stamp = Stamp.star
    /// 0, 1 or 2: thin, medium or thick pen, and small, medium or large stamps.
    var sizeLevel = 1
    /// Mirror painting: 0 is off, 2 mirrors every stroke left to right, 4 also top to bottom.
    var mirror = 0 { didSet { setNeedsDisplay() } }
    /// Extra outline lines in the 200×200 units of the pictures, e.g. a finished connect-the-dots line.
    var extraOutline: [PathCommand]?
    /// Color by number: filling a numbered area only works with its color. Set before first layout.
    var numberAreas: [NumberArea] = []
    var onWrongColor: (() -> Void)?
    var onAllNumbersDone: (() -> Void)?
    /// Called when the canvas exists and its shape is known, so the stage can fit the board to it.
    var onCanvasCreated: (() -> Void)?

    static let penSizes: [CGFloat] = [1.3, 3, 6]
    static let stampSizes: [CGFloat] = [8, 14, 22]
    private static let pictureSize = 1200
    private static let maxCanvasSize: CGFloat = 1600
    private static let maxUndo = 6
    private static let shakeTime = 500.0

    private var bitmap: Bitmap?
    private var ids: [UInt32] = []
    private var outline: Bitmap?
    private var stickers: Bitmap?
    private var stampOnTop = false
    private var strokeLayer: Bitmap?
    private var mask: Bitmap?
    private var wall: [Bool]?
    private var maskRegion: Region?
    private var maskFromOutlineOnly = false
    private var masked = false

    private struct Snapshot {
        let pixels: Bitmap
        let ids: [UInt32]
        let stickersChanged: Bool
        let stickers: Bitmap?
    }

    private var undoStack: [Snapshot] = []
    private var tiles: [Wallpaper: Bitmap] = [:]
    private var canvasImages: [Wallpaper: CGImage] = [:]

    private var toView = CGAffineTransform.identity
    private var renderers = (0..<4).map { _ in StrokeRenderer() }
    private let sparkles = Sparkles()
    private var sparkleDistance: CGFloat = 0

    private struct Target {
        let area: NumberArea
        let pixel: Int
        let x: CGFloat
        let y: CGFloat
        let radius: CGFloat
    }

    private var targets: [Target] = []
    private var numbersDone = false
    private var shakeTarget: Int?
    private var shakeStart = 0.0

    private var activeTouch: UITouch?
    private var last = CGPoint.zero
    private var animating = false
    private lazy var ticker = FrameTicker { [weak self] in
        guard let self else { return false }
        self.setNeedsDisplay()
        return self.animating
    }

    override init(frame: CGRect) {
        super.init(frame: frame)
        backgroundColor = .white
        isOpaque = true
        isMultipleTouchEnabled = false
        contentMode = .redraw
    }

    required init?(coder: NSCoder) { fatalError() }

    /// One hundredth of the shorter canvas side; sizes are given in this unit.
    private var unit: CGFloat {
        guard let b = bitmap else { return 1 }
        return CGFloat(min(b.width, b.height)) / 100
    }

    /// Width / height of the drawing, or 0 while an empty canvas has not been created yet.
    var canvasAspect: CGFloat {
        if let b = bitmap { return CGFloat(b.width) / CGFloat(b.height) }
        return pictureName != nil ? 1 : 0
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        guard bounds.width > 0, bounds.height > 0 else { return }
        if bitmap == nil {
            createBitmap(viewSize: bounds.size)
            onCanvasCreated?()
        }
        updateMatrix()
        setNeedsDisplay()
    }

    private func createBitmap(viewSize: CGSize) {
        let width: Int, height: Int
        if pictureName != nil {
            width = PaintView.pictureSize
            height = PaintView.pictureSize
        } else {
            let pxW = viewSize.width * contentScaleFactor, pxH = viewSize.height * contentScaleFactor
            let scale = min(1, PaintView.maxCanvasSize / max(pxW, pxH))
            width = max(1, Int(pxW * scale))
            height = max(1, Int(pxH * scale))
        }
        let b = Bitmap(width: width, height: height)
        b.erase(0xFFFF_FFFF)
        bitmap = b
        ids = [UInt32](repeating: Pixels.whiteID, count: width * height)
        strokeLayer = Bitmap(width: width, height: height)
        mask = Bitmap(width: width, height: height)

        guard let picture = pictureName else { return }
        let o = Bitmap(width: width, height: height)
        Drawables.draw(picture, in: o.bounds, context: o.context)
        if let extra = extraOutline {
            // Drawn like the lines of the pictures: 3 units wide in their 200×200 box.
            let c = o.context
            c.saveGState()
            c.scaleBy(x: CGFloat(width) / 200, y: CGFloat(width) / 200)
            c.addPath(CGPath.from(extra))
            c.setStrokeColor(UIColor.black.cgColor)
            c.setLineWidth(3)
            c.setLineCap(.round)
            c.setLineJoin(.round)
            c.strokePath()
            c.restoreGState()
        }
        wall = (0..<b.count).map { o.pixels[$0] >> 24 >= 128 }
        outline = o
        targets = numberAreas.compactMap(placeTarget)
    }

    /// Finds the area around a number's point and puts its label where the area is widest.
    private func placeTarget(_ area: NumberArea) -> Target? {
        guard let b = bitmap, let walls = wall else { return nil }
        let w = b.width
        let scale = CGFloat(w) / 200
        let x = min(max(Int((CGFloat(area.x) * scale).rounded()), 0), w - 1)
        let y = min(max(Int((CGFloat(area.y) * scale).rounded()), 0), b.height - 1)
        guard let start = nearestOpenPixel(x, y) else { return nil }
        let region = Pixels.floodRegion(width: w, height: b.height, start: start, walls: walls, ids: nil)
        guard let spot = Pixels.widestPoint(of: region, width: w, walls: walls) else { return nil }
        // Narrow areas still get a label big enough to read; it may then touch the lines a little.
        let radius = min(max(CGFloat(spot.distance) * 0.85, unit * 2.6), unit * 4.5)
        return Target(area: area, pixel: start, x: CGFloat(spot.x), y: CGFloat(spot.y), radius: radius)
    }

    /// Fits the bitmap centered into the view, so rotating the device keeps the drawing.
    private func updateMatrix() {
        guard let b = bitmap else { return }
        let scale = min(bounds.width / CGFloat(b.width), bounds.height / CGFloat(b.height))
        toView = CGAffineTransform(translationX: (bounds.width - CGFloat(b.width) * scale) / 2, y: (bounds.height - CGFloat(b.height) * scale) / 2)
            .scaledBy(x: scale, y: scale)
    }

    // MARK: Drawing on screen

    override func draw(_ rect: CGRect) {
        guard let b = bitmap, let ctx = UIGraphicsGetCurrentContext() else { return }
        ctx.saveGState()
        ctx.concatenate(toView)
        ctx.clip(to: b.bounds)
        ctx.interpolationQuality = .medium
        drawUpright(b.image, in: b.bounds, context: ctx)
        let stroking = activeTouch != nil
        if stroking && !stampOnTop, let layer = strokeLayer { drawUpright(layer.image, in: b.bounds, context: ctx) }
        if let o = outline { drawUpright(o.image, in: b.bounds, context: ctx) }
        drawStickers(ctx, stroking: stroking, bounds: b.bounds)
        drawMirrorGuides(ctx, b)
        var animate = drawNumbers(ctx)
        if sparkles.draw(ctx) { animate = true }
        ctx.restoreGState()
        animating = animate
        if animate { ticker.start() }
    }

    /// The stickers above the outline, with the stamps just being placed, or without what the eraser is taking off.
    private func drawStickers(_ ctx: CGContext, stroking: Bool, bounds: CGRect) {
        guard let layer = strokeLayer else { return }
        if let s = stickers {
            if stroking && tool == .eraser {
                ctx.beginTransparencyLayer(auxiliaryInfo: nil)
                drawUpright(s.image, in: bounds, context: ctx)
                ctx.setBlendMode(.destinationOut)
                drawUpright(layer.image, in: bounds, context: ctx)
                ctx.endTransparencyLayer()
                ctx.setBlendMode(.normal)
            } else {
                drawUpright(s.image, in: bounds, context: ctx)
            }
        }
        if stroking && stampOnTop { drawUpright(layer.image, in: bounds, context: ctx) }
    }

    /// Dashed lines along the mirror axes, only on screen, never in the saved picture.
    private func drawMirrorGuides(_ ctx: CGContext, _ b: Bitmap) {
        guard mirror != 0 else { return }
        ctx.saveGState()
        ctx.setStrokeColor(UIColor(argb: withAlpha(0xFF6C_7CFF, 0.55)).cgColor)
        ctx.setLineWidth(unit * 0.6)
        ctx.setLineCap(.round)
        ctx.setLineDash(phase: 0, lengths: [unit * 2, unit * 2])
        let w = CGFloat(b.width), h = CGFloat(b.height)
        ctx.strokeLineSegments(between: [CGPoint(x: w / 2, y: 0), CGPoint(x: w / 2, y: h)])
        if mirror == 4 { ctx.strokeLineSegments(between: [CGPoint(x: 0, y: h / 2), CGPoint(x: w, y: h / 2)]) }
        ctx.restoreGState()
    }

    /// The number labels of the areas that do not have their color yet; a wrongly tapped one wiggles.
    private func drawNumbers(_ ctx: CGContext) -> Bool {
        let now = uptimeMillis()
        var animate = false
        for (index, t) in targets.enumerated() {
            if ids[t.pixel] == Pixels.colorID(t.area.color) { continue }
            var dx: CGFloat = 0
            if index == shakeTarget && now - shakeStart < PaintView.shakeTime {
                let age = CGFloat((now - shakeStart) / PaintView.shakeTime)
                dx = sin(age * 6 * .pi) * (1 - age) * t.radius * 0.5
                animate = true
            }
            let cx = t.x + dx
            ctx.setFillColor(UIColor(argb: t.area.color).cgColor)
            ctx.fillEllipse(in: CGRect(x: cx - t.radius, y: t.y - t.radius, width: 2 * t.radius, height: 2 * t.radius))
            let inner = t.radius * 0.74
            ctx.setFillColor(UIColor.white.cgColor)
            ctx.fillEllipse(in: CGRect(x: cx - inner, y: t.y - inner, width: 2 * inner, height: 2 * inner))
            drawCenteredText(String(t.area.number), at: CGPoint(x: cx, y: t.y),
                             font: .systemFont(ofSize: t.radius * 1.1, weight: .heavy), color: UIColor(argb: 0xFF26_3056))
        }
        return animate
    }

    // MARK: Touches

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent?) {
        // Only the first finger draws; a second finger or a resting palm is ignored.
        guard bitmap != nil, activeTouch == nil, let touch = touches.first else { return }
        let p = toBitmap(touch.location(in: self))
        if tool == .fill {
            fill(Int(p.x), Int(p.y))
        } else {
            startStroke(p)
            activeTouch = touch
            setNeedsDisplay()
        }
    }

    override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent?) {
        guard let touch = activeTouch, touches.contains(touch) else { return }
        for t in event?.coalescedTouches(for: touch) ?? [touch] {
            extendStroke(toBitmap(t.location(in: self)))
        }
        applyMask()
        setNeedsDisplay()
    }

    override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent?) {
        guard let touch = activeTouch, touches.contains(touch) else { return }
        finishStroke()
    }

    override func touchesCancelled(_ touches: Set<UITouch>, with event: UIEvent?) {
        guard let touch = activeTouch, touches.contains(touch) else { return }
        activeTouch = nil
        setNeedsDisplay()
    }

    private func toBitmap(_ p: CGPoint) -> CGPoint { p.applying(toView.inverted()) }

    // MARK: Strokes and stamps

    /// How many copies every stroke is painted in: 1, or 2 or 4 with mirror painting.
    private var copies: Int { max(1, mirror) }

    private func flipX(_ copy: Int) -> Bool { copy & 1 != 0 }
    private func flipY(_ copy: Int) -> Bool { copy & 2 != 0 }

    /// The point as painted by the given mirrored copy.
    private func copyPoint(_ p: CGPoint, _ copy: Int) -> CGPoint {
        guard let b = bitmap else { return p }
        return CGPoint(x: flipX(copy) ? CGFloat(b.width) - p.x : p.x, y: flipY(copy) ? CGFloat(b.height) - p.y : p.y)
    }

    /// What the current tool paints, as stored in `ids`.
    private func paintID() -> UInt32 {
        if tool == .eraser { return Pixels.whiteID }
        if let w = wallpaper { return UInt32(w.rawValue + 1) }
        return Pixels.colorID(color)
    }

    private func configureRenderers() {
        guard let b = bitmap else { return }
        let eraser = tool == .eraser
        for renderer in renderers {
            if eraser {
                renderer.ink = .color(0xFFFF_FFFF)
            } else if let w = wallpaper, let image = canvasImage(w) {
                renderer.ink = .canvasImage(image, b.bounds)
            } else {
                renderer.ink = .color(color)
            }
            renderer.width = PaintView.penSizes[sizeLevel] * unit * (eraser ? 2 : 1)
        }
    }

    private func startStroke(_ p: CGPoint) {
        configureRenderers()
        strokeLayer?.erase(0)
        last = p
        sparkleDistance = 0
        stampOnTop = tool == .stamp && outline != nil
        if tool == .stamp {
            // Stamps are like stickers: they are not cut off at the lines of the picture.
            masked = false
            placeStamp(p)
        } else {
            masked = tool == .insidePen && prepareInsideMask(p)
            for c in 0..<copies { renderers[c].begin(copyPoint(p, c)) }
        }
    }

    private func extendStroke(_ p: CGPoint) {
        if tool == .stamp {
            // Dragging leaves a trail of stamps with a little room between them.
            if hypot(p.x - last.x, p.y - last.y) >= stampRadius() * 2.3 { placeStamp(p) }
            return
        }
        guard let layer = strokeLayer else { return }
        for c in 0..<copies { renderers[c].lineTo(layer.context, copyPoint(p, c)) }
        if wallpaper != nil && tool != .eraser {
            sparkleDistance += hypot(p.x - last.x, p.y - last.y)
            while sparkleDistance > unit * 3 {
                sparkleDistance -= unit * 3
                for c in 0..<copies {
                    let q = copyPoint(p, c)
                    sparkles.add(q.x, q.y, speed: unit * 8, unit: unit)
                }
            }
        }
        last = p
    }

    private func stampRadius() -> CGFloat { PaintView.stampSizes[sizeLevel] * unit / 2 }

    /// Places a whole stamp; near the edge it moves inwards, so it is never cut off.
    private func placeStamp(_ p: CGPoint) {
        guard let b = bitmap, let layer = strokeLayer else { return }
        let radius = stampRadius()
        let center = CGPoint(
            x: min(max(p.x, radius), max(radius, CGFloat(b.width) - radius)),
            y: min(max(p.y, radius), max(radius, CGFloat(b.height) - radius))
        )
        for c in 0..<copies {
            let q = copyPoint(center, c)
            // A mirrored stamp is mirrored too, so a fish swims towards its twin.
            renderers[c].stamp(layer.context, stamp.shape, at: q, radius: radius, flipX: flipX(c), flipY: flipY(c))
            for _ in 0..<5 { sparkles.add(q.x, q.y, speed: radius * 3, unit: unit) }
        }
        last = p
    }

    private func finishStroke() {
        if tool != .stamp, let layer = strokeLayer {
            for c in 0..<copies { renderers[c].end(layer.context) }
        }
        pushUndo(withStickers: stampOnTop || (tool == .eraser && stickers != nil))
        commitStrokeLayer()
        activeTouch = nil
        setNeedsDisplay()
    }

    /// Keeps the inside pen's stroke within its area.
    private func applyMask() {
        if masked, let m = mask { strokeLayer?.draw(m, blend: .destinationIn) }
    }

    /// Copies the stroke layer into the drawing, limited to the mask if one is active, and records its ids.
    private func commitStrokeLayer() {
        guard let layer = strokeLayer, let b = bitmap else { return }
        if stampOnTop {
            if stickers == nil { stickers = Bitmap(width: layer.width, height: layer.height) }
            stickers?.draw(layer)
            return
        }
        if tool == .eraser { stickers?.draw(layer, blend: .destinationOut) }
        applyMask()
        b.draw(layer)
        let id = paintID()
        let px = layer.pixels
        for p in 0..<layer.count where px[p] >> 24 >= 128 { ids[p] = id }
    }

    /// Loads the area under the finger into `mask`, so the inside pen cannot paint over the lines.
    /// In a picture the area is bounded by the outline; on the empty canvas by what was painted.
    /// With mirror painting the mask holds the areas under every mirrored copy.
    private func prepareInsideMask(_ p: CGPoint) -> Bool {
        guard let b = bitmap else { return false }
        let w = b.width, h = b.height
        var regions: [Region] = []
        for c in 0..<copies {
            let q = copyPoint(p, c)
            let cx = min(max(Int(q.x), 0), w - 1)
            let cy = min(max(Int(q.y), 0), h - 1)
            if let walls = wall {
                // A finger landing right on a line most likely meant the area next to it.
                guard let start = nearestOpenPixel(cx, cy) else { continue }
                if copies == 1, maskFromOutlineOnly, let cached = maskRegion, cached.contains(start) { return true }
                if !regions.contains(where: { $0.contains(start) }) {
                    regions.append(Pixels.floodRegion(width: w, height: h, start: start, walls: walls, ids: nil))
                }
            } else {
                let start = cy * w + cx
                if !regions.contains(where: { $0.contains(start) }) { regions.append(flood(start, byPaint: true)) }
            }
        }
        if regions.isEmpty { return false }
        loadMask(regions, cacheable: copies == 1 && wall != nil)
        return true
    }

    private func nearestOpenPixel(_ x: Int, _ y: Int) -> Int? {
        guard let walls = wall, let b = bitmap else { return nil }
        return Pixels.nearestOpenPixel(width: b.width, height: b.height, x: x, y: y, walls: walls, maxRadius: Int(unit * 2.5))
    }

    private func flood(_ start: Int, byPaint: Bool) -> Region {
        let b = bitmap!
        if !byPaint { return Pixels.floodRegion(width: b.width, height: b.height, start: start, walls: wall, ids: nil) }
        return ids.withUnsafeBufferPointer {
            Pixels.floodRegion(width: b.width, height: b.height, start: start, walls: wall, ids: $0.baseAddress)
        }
    }

    /// Puts the regions into `mask`; a cacheable one can be reused by the next stroke in the same area.
    private func loadMask(_ regions: [Region], cacheable: Bool) {
        guard let m = mask else { return }
        m.erase(0)
        for region in regions {
            for y in region.minY..<region.maxY {
                for x in region.minX..<region.maxX {
                    let p = y * m.width + x
                    if region.contains(p) { m.pixels[p] = 0xFF00_0000 }
                }
            }
        }
        maskRegion = regions.count == 1 ? regions[0] : nil
        maskFromOutlineOnly = cacheable
    }

    // MARK: Fill bucket

    /// Fills the area around the given bitmap pixel with the current color or wallpaper, and with
    /// mirror painting the areas under the mirrored copies too. A numbered area only takes its own color.
    private func fill(_ x: Int, _ y: Int) {
        guard let b = bitmap else { return }
        let w = b.width, h = b.height
        guard x >= 0, y >= 0, x < w, y < h else { return }
        let id = paintID()

        var regions: [Region] = []
        for c in 0..<copies {
            let q = copyPoint(CGPoint(x: x, y: y), c)
            let px = min(max(Int(q.x), 0), w - 1), py = min(max(Int(q.y), 0), h - 1)
            let start = py * w + px
            if wall?[start] == true || ids[start] == id || regions.contains(where: { $0.contains(start) }) { continue }
            let region = flood(start, byPaint: true)
            if let wrong = targets.firstIndex(where: { region.contains($0.pixel) && Pixels.colorID($0.area.color) != id }) {
                shakeTarget = wrong
                shakeStart = uptimeMillis()
                onWrongColor?()
                setNeedsDisplay()
                return
            }
            regions.append(region)
        }
        if regions.isEmpty { return }

        pushUndo()
        let pixels = b.pixels
        let tile = wallpaper.map(tileFor)
        for region in regions {
            for py in region.minY..<region.maxY {
                for px in region.minX..<region.maxX {
                    let p = py * w + px
                    guard region.contains(p) else { continue }
                    if let t = tile {
                        // Every pixel takes its piece of the wallpaper, so the pattern lines up everywhere.
                        pixels[p] = t.pixels[(py % t.height) * t.width + px % t.width]
                    } else {
                        pixels[p] = Pixels.colorID(color)
                    }
                    ids[p] = id
                }
            }
        }
        if wallpaper != nil {
            for c in 0..<copies {
                let q = copyPoint(CGPoint(x: x, y: y), c)
                for _ in 0..<24 { sparkles.add(q.x, q.y, speed: unit * 30, unit: unit) }
            }
        }
        checkNumbersDone()
        setNeedsDisplay()
    }

    private func checkNumbersDone() {
        guard !numbersDone, !targets.isEmpty, let b = bitmap else { return }
        if targets.contains(where: { ids[$0.pixel] != Pixels.colorID($0.area.color) }) { return }
        numbersDone = true
        sparkles.burst(CGFloat(b.width) / 2, CGFloat(b.height) / 2, speed: unit * 60, unit: unit, count: 120)
        onAllNumbersDone?()
    }

    /// The wallpaper tile is about a third of the canvas, so the pattern is easy to see.
    private func tileFor(_ wallpaper: Wallpaper) -> Bitmap {
        if let t = tiles[wallpaper] { return t }
        let t = wallpaper.tile(max(16, Int((unit * 30).rounded())))
        tiles[wallpaper] = t
        return t
    }

    /// The wallpaper laid over the whole canvas, pixel for pixel as the fill bucket lays it.
    private func canvasImage(_ wallpaper: Wallpaper) -> CGImage? {
        if let image = canvasImages[wallpaper] { return image }
        guard let b = bitmap else { return nil }
        let tile = tileFor(wallpaper)
        let full = Bitmap(width: b.width, height: b.height)
        for y in 0..<b.height {
            let row = (y % tile.height) * tile.width
            for x in 0..<b.width { full.pixels[y * b.width + x] = tile.pixels[row + x % tile.width] }
        }
        let image = full.image
        canvasImages[wallpaper] = image
        return image
    }

    // MARK: Undo, clear, export

    private func pushUndo(withStickers: Bool = false) {
        guard let b = bitmap else { return }
        undoStack.append(Snapshot(pixels: b.copy(), ids: ids, stickersChanged: withStickers, stickers: withStickers ? stickers?.copy() : nil))
        if undoStack.count > PaintView.maxUndo { undoStack.removeFirst() }
    }

    func undo() {
        guard let previous = undoStack.popLast(), let b = bitmap else { return }
        b.copyPixels(from: previous.pixels)
        if previous.stickersChanged {
            stickers?.erase(0)
            if let s = previous.stickers { stickers?.copyPixels(from: s) }
        }
        ids = previous.ids
        numbersDone = false
        setNeedsDisplay()
    }

    func clear() {
        pushUndo(withStickers: stickers != nil)
        stickers?.erase(0)
        bitmap?.erase(0xFFFF_FFFF)
        ids = [UInt32](repeating: Pixels.whiteID, count: ids.count)
        numbersDone = false
        setNeedsDisplay()
    }

    /// The finished picture including the outline and the stickers, or nil before the first layout.
    func export() -> UIImage? {
        guard let b = bitmap else { return nil }
        let result = b.copy()
        if let o = outline { result.draw(o) }
        if let s = stickers { result.draw(s) }
        return result.image.map { UIImage(cgImage: $0) }
    }
}
#endif

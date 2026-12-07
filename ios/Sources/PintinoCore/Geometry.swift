import Foundation

/// A point in drawing units.
public struct DrawPoint: Equatable, Sendable {
    public var x: Double
    public var y: Double

    public init(_ x: Double, _ y: Double) {
        self.x = x
        self.y = y
    }

    public static func + (a: DrawPoint, b: DrawPoint) -> DrawPoint { DrawPoint(a.x + b.x, a.y + b.y) }
    public static func - (a: DrawPoint, b: DrawPoint) -> DrawPoint { DrawPoint(a.x - b.x, a.y - b.y) }
    public static func * (a: DrawPoint, s: Double) -> DrawPoint { DrawPoint(a.x * s, a.y * s) }

    public func distance(to other: DrawPoint) -> Double { hypot(x - other.x, y - other.y) }
}

/// One step of a path, independent of any graphics framework; the app turns these into a `CGPath`.
public enum PathCommand: Equatable, Sendable {
    case move(DrawPoint)
    case line(DrawPoint)
    case quad(DrawPoint, DrawPoint)
    case cubic(DrawPoint, DrawPoint, DrawPoint)
    case close
}

/// A 2D affine transform `x' = a*x + c*y + tx`, `y' = b*x + d*y + ty`, like `CGAffineTransform`.
public struct Transform: Equatable, Sendable {
    public var a = 1.0, b = 0.0, c = 0.0, d = 1.0, tx = 0.0, ty = 0.0

    public init() {}

    public init(a: Double, b: Double, c: Double, d: Double, tx: Double, ty: Double) {
        self.a = a; self.b = b; self.c = c; self.d = d; self.tx = tx; self.ty = ty
    }

    public static let identity = Transform()

    public static func translate(_ x: Double, _ y: Double) -> Transform { Transform(a: 1, b: 0, c: 0, d: 1, tx: x, ty: y) }
    public static func scale(_ x: Double, _ y: Double) -> Transform { Transform(a: x, b: 0, c: 0, d: y, tx: 0, ty: 0) }

    /// Rotation by degrees, clockwise on a screen whose y axis points down (as on Android).
    public static func rotate(_ degrees: Double) -> Transform {
        let r = degrees * .pi / 180
        return Transform(a: cos(r), b: sin(r), c: -sin(r), d: cos(r), tx: 0, ty: 0)
    }

    /// First `self`, then `other`.
    public func then(_ o: Transform) -> Transform {
        Transform(
            a: a * o.a + b * o.c, b: a * o.b + b * o.d,
            c: c * o.a + d * o.c, d: c * o.b + d * o.d,
            tx: tx * o.a + ty * o.c + o.tx, ty: tx * o.b + ty * o.d + o.ty
        )
    }

    public func apply(_ p: DrawPoint) -> DrawPoint { DrawPoint(a * p.x + c * p.y + tx, b * p.x + d * p.y + ty) }
}

public extension Array where Element == PathCommand {
    func transformed(_ t: Transform) -> [PathCommand] {
        map { command in
            switch command {
            case .move(let p): return .move(t.apply(p))
            case .line(let p): return .line(t.apply(p))
            case .quad(let c, let p): return .quad(t.apply(c), t.apply(p))
            case .cubic(let c1, let c2, let p): return .cubic(t.apply(c1), t.apply(c2), t.apply(p))
            case .close: return .close
            }
        }
    }
}

/// Points along an elliptic arc; angles in degrees, clockwise from the right on a y-down screen.
public func arcPoints(center: DrawPoint, rx: Double, ry: Double, start: Double, sweep: Double, maxStepDegrees: Double = 3) -> [DrawPoint] {
    let steps = max(1, Int((abs(sweep) / maxStepDegrees).rounded(.up)))
    return (0...steps).map { i in
        let a = (start + sweep * Double(i) / Double(steps)) * .pi / 180
        return DrawPoint(center.x + rx * cos(a), center.y + ry * sin(a))
    }
}

/// Is the point inside the polygon (even-odd rule)?
public func polygonContains(_ polygon: [DrawPoint], _ p: DrawPoint) -> Bool {
    var inside = false
    var j = polygon.count - 1
    for i in 0..<polygon.count {
        let a = polygon[i], b = polygon[j]
        if (a.y > p.y) != (b.y > p.y), p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x {
            inside.toggle()
        }
        j = i
    }
    return inside
}

/// A polyline with its length, measured along the way, to find points and pieces by distance.
public struct Polyline: Sendable {
    public let points: [DrawPoint]
    /// Distance from the start to every point.
    public let distances: [Double]

    public init(_ points: [DrawPoint]) {
        self.points = points
        var d = [0.0]
        for i in 1..<max(1, points.count) { d.append(d[i - 1] + points[i].distance(to: points[i - 1])) }
        distances = d
    }

    public var length: Double { distances.last ?? 0 }

    /// The point at the given distance from the start, and the direction of the line there.
    public func position(at distance: Double) -> (point: DrawPoint, tangent: DrawPoint) {
        guard points.count > 1 else { return (points.first ?? DrawPoint(0, 0), DrawPoint(1, 0)) }
        let d = min(max(distance, 0), length)
        var i = 1
        while i < points.count - 1 && distances[i] < d { i += 1 }
        let a = points[i - 1], b = points[i]
        let segment = distances[i] - distances[i - 1]
        let t = segment > 0 ? (d - distances[i - 1]) / segment : 0
        let len = max(a.distance(to: b), 1e-9)
        return (a + (b - a) * t, DrawPoint((b.x - a.x) / len, (b.y - a.y) / len))
    }

    /// The first part of the line, up to the given distance.
    public func prefix(upTo distance: Double) -> [DrawPoint] {
        guard let first = points.first else { return [] }
        var result = [first]
        for i in 1..<points.count {
            if distances[i] <= distance {
                result.append(points[i])
            } else {
                result.append(position(at: distance).point)
                break
            }
        }
        return result
    }
}

import Foundation
#if canImport(FoundationXML)
import FoundationXML
#endif

/// Parses SVG / Android path data (`M10,10 L20,20 a3,3 0 0,1 3,-3 Z`) into path commands.
/// Arcs become cubic curves, relative and shorthand commands absolute ones.
public enum PathData {
    public static func parse(_ text: String) -> [PathCommand] {
        var scanner = Tokens(Array(text.utf8))
        var out: [PathCommand] = []
        var current = DrawPoint(0, 0)
        var start = DrawPoint(0, 0)
        var lastControl: DrawPoint? = nil // for S and T
        var lastWasCubic = false
        var lastWasQuad = false
        var command: UInt8 = 0

        while true {
            if let c = scanner.command() {
                command = c
            } else if command == 0 || !scanner.hasNumber() {
                if scanner.atEnd { break }
                scanner.skip()
                continue
            }
            let rel = command >= 97 // lowercase
            let base = rel ? current : DrawPoint(0, 0)
            func pt() -> DrawPoint? {
                guard let x = scanner.number(), let y = scanner.number() else { return nil }
                return DrawPoint(base.x + x, base.y + y)
            }
            var cubic = false
            var quad = false
            switch command | 0x20 {
            case UInt8(ascii: "m"):
                guard let p = pt() else { command = 0; continue }
                out.append(.move(p))
                current = p
                start = p
                // Further pairs after a move are lines.
                command = rel ? UInt8(ascii: "l") : UInt8(ascii: "L")
            case UInt8(ascii: "l"):
                guard let p = pt() else { command = 0; continue }
                out.append(.line(p))
                current = p
            case UInt8(ascii: "h"):
                guard let x = scanner.number() else { command = 0; continue }
                current = DrawPoint(rel ? current.x + x : x, current.y)
                out.append(.line(current))
            case UInt8(ascii: "v"):
                guard let y = scanner.number() else { command = 0; continue }
                current = DrawPoint(current.x, rel ? current.y + y : y)
                out.append(.line(current))
            case UInt8(ascii: "c"):
                guard let c1 = pt(), let c2 = pt(), let p = pt() else { command = 0; continue }
                out.append(.cubic(c1, c2, p))
                lastControl = c2
                current = p
                cubic = true
            case UInt8(ascii: "s"):
                guard let c2 = pt(), let p = pt() else { command = 0; continue }
                let c1 = lastWasCubic ? current * 2 - (lastControl ?? current) : current
                out.append(.cubic(c1, c2, p))
                lastControl = c2
                current = p
                cubic = true
            case UInt8(ascii: "q"):
                guard let c = pt(), let p = pt() else { command = 0; continue }
                out.append(.quad(c, p))
                lastControl = c
                current = p
                quad = true
            case UInt8(ascii: "t"):
                guard let p = pt() else { command = 0; continue }
                let c = lastWasQuad ? current * 2 - (lastControl ?? current) : current
                out.append(.quad(c, p))
                lastControl = c
                current = p
                quad = true
            case UInt8(ascii: "a"):
                guard let rx = scanner.number(), let ry = scanner.number(), let angle = scanner.number(),
                      let large = scanner.flag(), let sweep = scanner.flag(), let p = pt()
                else { command = 0; continue }
                out += arc(from: current, to: p, rx: rx, ry: ry, angle: angle, large: large, sweep: sweep)
                current = p
            case UInt8(ascii: "z"):
                out.append(.close)
                current = start
                command = 0
            default:
                command = 0
            }
            lastWasCubic = cubic
            lastWasQuad = quad
        }
        return out
    }

    /// An SVG endpoint arc as cubic curves.
    static func arc(from p0: DrawPoint, to p1: DrawPoint, rx rxIn: Double, ry ryIn: Double, angle: Double, large: Bool, sweep: Bool) -> [PathCommand] {
        var rx = abs(rxIn), ry = abs(ryIn)
        if rx == 0 || ry == 0 || p0 == p1 { return [.line(p1)] }
        let phi = angle * .pi / 180
        let cosPhi = cos(phi), sinPhi = sin(phi)
        let dx = (p0.x - p1.x) / 2, dy = (p0.y - p1.y) / 2
        let x1 = cosPhi * dx + sinPhi * dy
        let y1 = -sinPhi * dx + cosPhi * dy
        let lambda = (x1 * x1) / (rx * rx) + (y1 * y1) / (ry * ry)
        if lambda > 1 {
            rx *= sqrt(lambda)
            ry *= sqrt(lambda)
        }
        let num = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1
        let den = rx * rx * y1 * y1 + ry * ry * x1 * x1
        var coef = sqrt(max(0, num / den))
        if large == sweep { coef = -coef }
        let cx1 = coef * rx * y1 / ry
        let cy1 = -coef * ry * x1 / rx
        let cx = cosPhi * cx1 - sinPhi * cy1 + (p0.x + p1.x) / 2
        let cy = sinPhi * cx1 + cosPhi * cy1 + (p0.y + p1.y) / 2

        func angleOf(_ ux: Double, _ uy: Double) -> Double { atan2(uy, ux) }
        let theta1 = angleOf((x1 - cx1) / rx, (y1 - cy1) / ry)
        var delta = angleOf((-x1 - cx1) / rx, (-y1 - cy1) / ry) - theta1
        if sweep && delta < 0 { delta += 2 * .pi }
        if !sweep && delta > 0 { delta -= 2 * .pi }

        let segments = max(1, Int((abs(delta) / (.pi / 2)).rounded(.up)))
        let step = delta / Double(segments)
        let k = 4.0 / 3.0 * tan(step / 4)
        func point(_ t: Double) -> DrawPoint {
            let x = rx * cos(t), y = ry * sin(t)
            return DrawPoint(cosPhi * x - sinPhi * y + cx, sinPhi * x + cosPhi * y + cy)
        }
        func derivative(_ t: Double) -> DrawPoint {
            let x = -rx * sin(t), y = ry * cos(t)
            return DrawPoint(cosPhi * x - sinPhi * y, sinPhi * x + cosPhi * y)
        }
        var out: [PathCommand] = []
        var t = theta1
        for i in 0..<segments {
            let t2 = t + step
            let a = point(t), b = i == segments - 1 ? p1 : point(t2)
            out.append(.cubic(a + derivative(t) * k, b - derivative(t2) * k, b))
            t = t2
        }
        return out
    }

    private struct Tokens {
        let bytes: [UInt8]
        var i = 0

        init(_ bytes: [UInt8]) { self.bytes = bytes }

        var atEnd: Bool { i >= bytes.count }

        mutating func skip() { i += 1 }

        mutating func skipSeparators() {
            while i < bytes.count, bytes[i] == 32 || bytes[i] == 44 || bytes[i] == 10 || bytes[i] == 13 || bytes[i] == 9 { i += 1 }
        }

        mutating func command() -> UInt8? {
            skipSeparators()
            guard i < bytes.count else { return nil }
            let c = bytes[i]
            if (c >= 65 && c <= 90 && c != 69) || (c >= 97 && c <= 122 && c != 101) {
                i += 1
                return c
            }
            return nil
        }

        mutating func hasNumber() -> Bool {
            skipSeparators()
            guard i < bytes.count else { return false }
            let c = bytes[i]
            return (c >= 48 && c <= 57) || c == 45 || c == 43 || c == 46
        }

        /// An arc flag: a single 0 or 1, which may be written without a separator.
        mutating func flag() -> Bool? {
            skipSeparators()
            guard i < bytes.count, bytes[i] == 48 || bytes[i] == 49 else { return nil }
            defer { i += 1 }
            return bytes[i] == 49
        }

        mutating func number() -> Double? {
            guard hasNumber() else { return nil }
            let begin = i
            if bytes[i] == 45 || bytes[i] == 43 { i += 1 }
            var seenDot = false
            while i < bytes.count {
                let c = bytes[i]
                if c >= 48 && c <= 57 {
                    i += 1
                } else if c == 46 && !seenDot {
                    seenDot = true
                    i += 1
                } else if (c == 101 || c == 69) && i + 1 < bytes.count {
                    i += 1
                    if bytes[i] == 45 || bytes[i] == 43 { i += 1 }
                } else {
                    break
                }
            }
            return Double(String(decoding: bytes[begin..<i], as: UTF8.self))
        }
    }
}

/// One path of a vector drawable, already moved into the viewport by its groups.
public struct VectorPath: Sendable {
    public var commands: [PathCommand]
    /// ARGB colors, nil when the path is not filled or stroked.
    public var fill: UInt32?
    public var stroke: UInt32?
    public var strokeWidth: Double
    public var roundCap: Bool
    public var roundJoin: Bool
    public var evenOdd: Bool
}

/// An Android vector drawable: what the pictures and icons of the app are made of.
public struct VectorImage: Sendable {
    public var viewportWidth: Double
    public var viewportHeight: Double
    public var paths: [VectorPath]

    public static func parse(_ data: Data) -> VectorImage? {
        let delegate = VectorParser()
        let parser = XMLParser(data: data)
        parser.delegate = delegate
        guard parser.parse(), delegate.width > 0 else { return nil }
        return VectorImage(viewportWidth: delegate.width, viewportHeight: delegate.height, paths: delegate.paths)
    }
}

/// `#RGB`, `#RRGGBB` or `#AARRGGBB` as ARGB.
public func parseColor(_ text: String) -> UInt32? {
    var hex = text.trimmingCharacters(in: .whitespaces)
    guard hex.hasPrefix("#") else { return nil }
    hex.removeFirst()
    if hex.count == 3 { hex = hex.map { "\($0)\($0)" }.joined() }
    guard var value = UInt32(hex, radix: 16) else { return nil }
    if hex.count == 6 { value |= 0xFF00_0000 }
    return value
}

private final class VectorParser: NSObject, XMLParserDelegate {
    var width = 0.0
    var height = 0.0
    var paths: [VectorPath] = []
    private var groups: [Transform] = [.identity]

    func parser(_ parser: XMLParser, didStartElement name: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String] = [:]) {
        func attr(_ key: String) -> String? { attributes["android:" + key] ?? attributes[key] }
        func num(_ key: String, _ fallback: Double) -> Double { attr(key).flatMap(Double.init) ?? fallback }
        switch name {
        case "vector":
            width = num("viewportWidth", 0)
            height = num("viewportHeight", 0)
        case "group":
            // Android: scale around the pivot, rotate around it, then translate.
            let px = num("pivotX", 0), py = num("pivotY", 0)
            let local = Transform.translate(-px, -py)
                .then(.scale(num("scaleX", 1), num("scaleY", 1)))
                .then(.rotate(num("rotation", 0)))
                .then(.translate(px + num("translateX", 0), py + num("translateY", 0)))
            groups.append(local.then(groups.last ?? .identity))
        case "path":
            guard let data = attr("pathData") else { return }
            let transform = groups.last ?? .identity
            var fill = attr("fillColor").flatMap(parseColor)
            var stroke = attr("strokeColor").flatMap(parseColor)
            if let alpha = attr("fillAlpha").flatMap(Double.init), let f = fill { fill = withAlpha(f, alpha) }
            if let alpha = attr("strokeAlpha").flatMap(Double.init), let s = stroke { stroke = withAlpha(s, alpha) }
            let scale = sqrt(abs(transform.a * transform.d - transform.b * transform.c))
            paths.append(VectorPath(
                commands: PathData.parse(data).transformed(transform),
                fill: fill.flatMap { $0 >> 24 == 0 ? nil : $0 },
                stroke: stroke.flatMap { $0 >> 24 == 0 ? nil : $0 },
                strokeWidth: num("strokeWidth", 0) * scale,
                roundCap: attr("strokeLineCap") == "round",
                roundJoin: attr("strokeLineJoin") == "round",
                evenOdd: attr("fillType") == "evenOdd"
            ))
        default:
            break
        }
    }

    func parser(_ parser: XMLParser, didEndElement name: String, namespaceURI: String?, qualifiedName: String?) {
        if name == "group" { groups.removeLast() }
    }

    private func withAlpha(_ color: UInt32, _ alpha: Double) -> UInt32 {
        let a = UInt32((Double(color >> 24) * alpha).rounded())
        return (color & 0xFF_FFFF) | (a << 24)
    }
}

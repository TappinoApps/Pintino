import Foundation

/// A connected area of pixels, as found by `floodRegion`, with its bounds (right and bottom exclusive).
public struct Region {
    let state: [UInt8]
    public let minX: Int
    public let minY: Int
    public let maxX: Int
    public let maxY: Int

    public func contains(_ p: Int) -> Bool { state[p] == Region.inside }

    static let unvisited: UInt8 = 0
    static let inside: UInt8 = 1
    static let outside: UInt8 = 2
}

/// Pixel work of the drawing surface that needs no graphics framework: finding areas for the
/// fill bucket and the inside pen, and placing the labels of color by number.
public enum Pixels {
    /// Paint id of untouched or erased paper. Wallpapers use small ids that no opaque color has.
    public static let whiteID: UInt32 = 0xFFFF_FFFF

    public static func colorID(_ color: UInt32) -> UInt32 { color | 0xFF00_0000 }

    /// The connected area around `start`: pixels off the `walls` and, if `ids` are given, with the
    /// same paint id as the start. Wall pixels bordering the area belong to it too, so painting
    /// it leaves no white fringe at the soft edge of the lines.
    public static func floodRegion(width w: Int, height h: Int, start: Int, walls: [Bool]?, ids: UnsafePointer<UInt32>?) -> Region {
        let count = w * h
        var state = [UInt8](repeating: Region.unvisited, count: count)
        var stack = [Int32](repeating: 0, count: count)
        let target = ids?[start] ?? 0
        var minX = w, minY = h, maxX = -1, maxY = -1

        state.withUnsafeMutableBufferPointer { state in
            stack.withUnsafeMutableBufferPointer { stack in
                var size = 0
                @inline(__always) func include(_ p: Int) {
                    state[p] = Region.inside
                    let px = p % w, py = p / w
                    if px < minX { minX = px }
                    if px > maxX { maxX = px }
                    if py < minY { minY = py }
                    if py > maxY { maxY = py }
                }
                @inline(__always) func visit(_ p: Int) {
                    if state[p] != Region.unvisited { return }
                    if let walls, walls[p] {
                        include(p)
                        return
                    }
                    if let ids, ids[p] != target {
                        state[p] = Region.outside
                        return
                    }
                    include(p)
                    stack[size] = Int32(p)
                    size += 1
                }
                visit(start)
                while size > 0 {
                    size -= 1
                    let p = Int(stack[size])
                    let px = p % w
                    if px > 0 { visit(p - 1) }
                    if px < w - 1 { visit(p + 1) }
                    if p >= w { visit(p - w) }
                    if p < count - w { visit(p + w) }
                }
            }
        }
        return Region(state: state, minX: minX, minY: minY, maxX: maxX + 1, maxY: maxY + 1)
    }

    /// The pixel nearest to x, y that is not on a wall, searching in growing squares up to `maxRadius`.
    public static func nearestOpenPixel(width w: Int, height h: Int, x: Int, y: Int, walls: [Bool], maxRadius: Int) -> Int? {
        for r in 0...max(0, maxRadius) {
            for dy in -r...r {
                for dx in -r...r where max(abs(dx), abs(dy)) == r {
                    let px = x + dx, py = y + dy
                    if px < 0 || py < 0 || px >= w || py >= h { continue }
                    let p = py * w + px
                    if !walls[p] { return p }
                }
            }
        }
        return nil
    }

    /// Where an area is widest: the pixel farthest from any line or edge (by a two-pass chamfer over
    /// the area's bounds), and that distance in pixels.
    public static func widestPoint(of region: Region, width w: Int, walls: [Bool]) -> (x: Int, y: Int, distance: Double)? {
        let rw = region.maxX - region.minX, rh = region.maxY - region.minY
        guard rw > 0, rh > 0 else { return nil }
        let far = Int.max / 2
        var dist = [Int](repeating: 0, count: rw * rh)
        for py in 0..<rh {
            for px in 0..<rw {
                let p = (region.minY + py) * w + region.minX + px
                dist[py * rw + px] = region.contains(p) && !walls[p] ? far : 0
            }
        }
        func at(_ px: Int, _ py: Int) -> Int { px < 0 || py < 0 || px >= rw || py >= rh ? 0 : dist[py * rw + px] }
        for py in 0..<rh {
            for px in 0..<rw {
                let i = py * rw + px
                if dist[i] == 0 { continue }
                dist[i] = min(dist[i], at(px - 1, py) + 3, at(px, py - 1) + 3, at(px - 1, py - 1) + 4, at(px + 1, py - 1) + 4)
            }
        }
        var best = -1, bestDist = 0
        for py in stride(from: rh - 1, through: 0, by: -1) {
            for px in stride(from: rw - 1, through: 0, by: -1) {
                let i = py * rw + px
                if dist[i] == 0 { continue }
                dist[i] = min(dist[i], at(px + 1, py) + 3, at(px, py + 1) + 3, at(px + 1, py + 1) + 4, at(px - 1, py + 1) + 4)
                if dist[i] > bestDist {
                    bestDist = dist[i]
                    best = i
                }
            }
        }
        guard best >= 0 else { return nil }
        return (region.minX + best % rw, region.minY + best / rw, Double(bestDist) / 3)
    }
}

/// A small seeded random generator, so the night sky and the wallpapers look the same every time.
public struct SeededRandom {
    private var state: UInt64

    public init(seed: UInt64) { state = seed &* 0x9E37_79B9_7F4A_7C15 | 1 }

    public mutating func next() -> UInt64 {
        state ^= state << 13
        state ^= state >> 7
        state ^= state << 17
        return state
    }

    /// In 0 ..< 1.
    public mutating func nextDouble() -> Double { Double(next() >> 11) / Double(1 << 53) }

    public mutating func nextInt(_ bound: Int) -> Int { Int(next() % UInt64(bound)) }
}

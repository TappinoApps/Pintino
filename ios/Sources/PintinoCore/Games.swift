import Foundation

// The pictures and shapes of the three little games: color by number, connect the dots
// and tracing letters, numbers and shapes. Coordinates of pictures are in the 200×200 box
// of the picture drawables; glyphs to trace are in a 100×100 box.

/// A numbered area of a color-by-number picture: any point inside it, its number and color (ARGB).
public struct NumberArea: Sendable {
    public let x: Double
    public let y: Double
    public let number: Int
    public let color: UInt32
}

/// A coloring picture with numbered areas; `colors` are the paints, numbered from 1.
public struct NumberPicture: Sendable {
    public let picture: String
    public let colors: [UInt32]
    public let areas: [NumberArea]

    init(_ picture: String, _ colors: [UInt32], _ areas: [(Double, Double, Int)]) {
        self.picture = picture
        self.colors = colors
        self.areas = areas.map { NumberArea(x: $0.0, y: $0.1, number: $0.2, color: colors[$0.2 - 1]) }
    }
}

private enum Paints {
    static let red: UInt32 = 0xFFE5_3935
    static let orange: UInt32 = 0xFFFB_8C00
    static let yellow: UInt32 = 0xFFFD_D835
    static let lightGreen: UInt32 = 0xFF8B_C34A
    static let darkGreen: UInt32 = 0xFF2E_7D32
    static let lightBlue: UInt32 = 0xFF4F_C3F7
    static let darkBlue: UInt32 = 0xFF1E_4DB7
    static let brown: UInt32 = 0xFF8D_6E63
    static let beige: UInt32 = 0xFFF3_DDB8
    static let grey: UInt32 = 0xFFB0_BEC5
    static let black: UInt32 = 0xFF21_2121
}

/// Color-by-number pictures, from simple to harder.
public let numberPictures: [NumberPicture] = {
    typealias P = Paints
    return [
        NumberPicture("pic_apple", [P.red, P.darkGreen, P.lightBlue], [(100, 120, 1), (125, 39, 2), (15, 185, 3)]),
        NumberPicture("pic_sun", [P.yellow, P.orange, P.lightBlue], [
            (100, 70, 1),
            (124.4, 41, 2), (159, 75.6, 2), (159, 124.4, 2), (124.4, 159, 2),
            (75.6, 159, 2), (41, 124.4, 2), (41, 75.6, 2), (75.6, 41, 2),
            (100, 192, 3),
        ]),
        NumberPicture("pic_mushroom", [P.red, P.beige, P.lightGreen, P.lightBlue],
                      [(85, 105, 1), (100, 150, 2), (100, 190, 3), (100, 20, 4)]),
        NumberPicture("pic_fish", [P.orange, P.yellow, P.lightBlue], [
            (75, 112, 1), (110, 100, 2), (132, 100, 1), (170, 100, 1),
            (95, 59, 2), (100, 20, 3), (100, 192, 2),
        ]),
        NumberPicture("pic_house", [P.red, P.yellow, P.brown, P.lightGreen, P.lightBlue], [
            (100, 80, 1), (132.5, 62, 1), (75, 152, 2), (100, 150, 3),
            (100, 185, 4), (100, 20, 5), (165, 32, 2),
        ]),
        NumberPicture("pic_boat", [P.red, P.yellow, P.orange, P.darkBlue, P.lightBlue], [
            (100, 130, 1), (81, 89, 2), (122, 84, 3), (32, 36, 2),
            (100, 180, 4), (180, 80, 5),
        ]),
        NumberPicture("pic_ladybug", [P.red, P.black, P.lightGreen], [
            (85, 120, 1), (115, 120, 1),
            (72, 98, 2), (128, 98, 2), (66, 135, 2), (134, 135, 2),
            (82, 158, 2), (118, 158, 2), (100, 36, 2),
            (100, 192, 3),
        ]),
        NumberPicture("pic_rocket", [P.red, P.grey, P.lightBlue, P.orange, P.yellow, P.darkBlue], [
            (100, 120, 2), (100, 75, 3), (58, 132, 1), (142, 132, 1),
            (100, 177, 4), (100, 152, 5), (20, 100, 6),
        ]),
    ]
}()

/// A connect-the-dots picture: the dots in the order they are connected, and a drawable with
/// the `details` (eyes, windows, …) that are there from the start.
public struct DotPuzzle: Sendable {
    public let details: String
    public let points: [DrawPoint]
    public let closed: Bool

    init(_ details: String, _ coordinates: [Double], closed: Bool = true) {
        self.details = details
        points = stride(from: 0, to: coordinates.count - 1, by: 2).map { DrawPoint(coordinates[$0], coordinates[$0 + 1]) }
        self.closed = closed
    }

    public var count: Int { points.count }

    /// The finished line through all dots, in the 200×200 box.
    public var path: [PathCommand] {
        var commands: [PathCommand] = [.move(points[0])]
        commands += points.dropFirst().map { .line($0) }
        if closed { commands.append(.close) }
        return commands
    }

    /// Where the numbers go: just outside the line, away from both neighbors.
    public func labelPositions(distance: Double) -> [DrawPoint] {
        let n = count
        return (0..<n).map { i in
            let p = points[i]
            let prev = points[i > 0 ? i - 1 : (closed ? n - 1 : i)]
            let next = points[i < n - 1 ? i + 1 : (closed ? 0 : i)]
            var nx = 0.0, ny = 0.0
            for (a, b) in [(prev, p), (p, next)] {
                let len = a.distance(to: b)
                if len > 0 {
                    nx += (b.y - a.y) / len
                    ny += -(b.x - a.x) / len
                }
            }
            var len = hypot(nx, ny)
            if len < 0.3 {
                // A sharp tip: the number goes beyond the tip.
                nx = p.x - prev.x + p.x - next.x
                ny = p.y - prev.y + p.y - next.y
                len = max(hypot(nx, ny), 0.001)
            }
            nx /= len
            ny /= len
            // The number belongs outside the shape.
            if closed && polygonContains(points, DrawPoint(p.x + nx * 4, p.y + ny * 4)) {
                nx = -nx
                ny = -ny
            }
            return DrawPoint(p.x + nx * distance, p.y + ny * distance)
        }
    }
}

/// Connect-the-dots pictures, from few dots to many.
public let dotPuzzles: [DotPuzzle] = [
    DotPuzzle("dots_house", [50, 170, 50, 95, 100, 45, 150, 95, 150, 170]),
    DotPuzzle("dots_boat", [55, 165, 38, 140, 95, 140, 95, 30, 128, 85, 160, 140, 145, 165]),
    DotPuzzle("dots_star", [
        100, 26, 120, 80.5, 178, 82.7, 132.3, 118.5, 148.2, 174.3,
        100, 142, 51.8, 174.3, 67.7, 118.5, 22, 82.7, 80, 80.5,
    ]),
    DotPuzzle("dots_cat", [
        85, 52, 115, 52, 148, 25, 150, 72, 162, 105, 150, 140, 125, 160,
        100, 165, 75, 160, 50, 140, 38, 105, 50, 72, 52, 25,
    ]),
    DotPuzzle("dots_heart", [
        100, 65, 112, 48, 135, 38, 160, 45, 172, 70, 165, 102, 140, 135,
        100, 170, 60, 135, 35, 102, 28, 70, 40, 45, 65, 38, 88, 48,
    ]),
    DotPuzzle("dots_fish", [
        28, 100, 40, 78, 65, 63, 95, 60, 122, 68, 142, 88, 175, 62,
        168, 100, 175, 138, 142, 112, 122, 132, 95, 140, 65, 137, 40, 122,
    ]),
    DotPuzzle("dots_butterfly", [
        100, 70, 120, 40, 160, 30, 175, 55, 160, 95, 130, 105, 160, 120,
        165, 150, 140, 170, 115, 150, 100, 125, 85, 150, 60, 170, 35, 150,
        40, 120, 70, 105, 40, 95, 25, 55, 40, 30, 80, 40,
    ]),
    DotPuzzle("dots_dino", [
        150, 38, 168, 40, 176, 52, 162, 60, 150, 62, 146, 90, 148, 120,
        150, 160, 134, 160, 132, 135, 95, 138, 93, 160, 77, 160, 75, 132,
        55, 124, 14, 116, 50, 104, 78, 90, 108, 85, 130, 78, 135, 48,
    ]),
]

/// A letter, number or shape to trace: its strokes in the order and direction they are drawn,
/// written as `M x y`, `L x y`, `Q cx cy x y` and `E cx cy rx ry startAngle sweepAngle`
/// (an elliptic arc, angles in degrees clockwise from the right), strokes separated by `|`.
/// Every stroke becomes a fine polyline, so it can be drawn, measured and followed.
public struct Glyph: Sendable {
    public let name: String
    public let strokes: [Polyline]

    public init(_ name: String, _ spec: String) {
        self.name = name
        strokes = spec.split(separator: "|").map { Glyph.parseStroke(String($0)) }
    }

    private static func parseStroke(_ text: String) -> Polyline {
        var tokens: [String] = []
        var currentToken = ""
        for ch in text {
            if ch.isLetter {
                if !currentToken.isEmpty { tokens.append(currentToken) }
                tokens.append(String(ch))
                currentToken = ""
            } else if ch == " " || ch == "," {
                if !currentToken.isEmpty { tokens.append(currentToken) }
                currentToken = ""
            } else {
                currentToken.append(ch)
            }
        }
        if !currentToken.isEmpty { tokens.append(currentToken) }

        var i = 0
        func num() -> Double {
            defer { i += 1 }
            return i < tokens.count ? Double(tokens[i]) ?? 0 : 0
        }
        var points: [DrawPoint] = []
        while i < tokens.count {
            let command = tokens[i]
            i += 1
            switch command {
            case "M", "L":
                points.append(DrawPoint(num(), num()))
            case "Q":
                let c = DrawPoint(num(), num())
                let end = DrawPoint(num(), num())
                let start = points.last ?? c
                for k in 1...24 {
                    let t = Double(k) / 24
                    let a = start * ((1 - t) * (1 - t)) + c * (2 * (1 - t) * t) + end * (t * t)
                    points.append(a)
                }
            case "E":
                let center = DrawPoint(num(), num())
                let rx = num(), ry = num(), start = num(), sweep = num()
                // Like Android's arcTo: a straight line leads from the current point to the arc.
                points += arcPoints(center: center, rx: rx, ry: ry, start: start, sweep: sweep, maxStepDegrees: 2)
            default:
                break
            }
        }
        // Drop repeated points, which have no direction.
        var clean: [DrawPoint] = []
        for p in points where clean.last.map({ $0.distance(to: p) > 1e-6 }) ?? true { clean.append(p) }
        return Polyline(clean)
    }
}

/// A group of glyphs to trace, e.g. the letters.
public struct GlyphSet: Sendable {
    public let title: String // string key
    public let glyphs: [Glyph]
    public let coverIndex: Int

    public var cover: Glyph { glyphs[coverIndex] }
}

private func starSpec() -> String {
    let points = (0...10).map { i -> String in
        let a = (-90.0 + 36 * Double(i % 10)) * .pi / 180
        let r = i % 2 == 0 ? 38.0 : 15.5
        return String(format: "%.1f %.1f", 50 + r * cos(a), 54 + r * sin(a))
    }
    return "M " + points.joined(separator: " L ")
}

private func spiralSpec() -> String {
    let points = (0...120).map { i -> String in
        let t = Double(i) / 120
        let a = t * 2.75 * 2 * .pi
        let r = 3 + t * 33
        return String(format: "%.1f %.1f", 50 + r * cos(a), 52 + r * sin(a))
    }
    return "M " + points.joined(separator: " L ")
}

public let glyphSets: [GlyphSet] = [
    GlyphSet(title: "trace_letters", glyphs: [
        Glyph("A", "M50 15 L22 85 | M50 15 L78 85 | M33 57 L67 57"),
        Glyph("B", "M28 15 L28 85 | M28 15 L52 15 E52 32.5 20 17.5 -90 180 L28 50 | M28 50 L56 50 E56 67.5 22 17.5 -90 180 L28 85"),
        Glyph("C", "E50 50 30 35 -40 -280"),
        Glyph("D", "M28 15 L28 85 | M28 15 L45 15 E45 50 30 35 -90 180 L28 85"),
        Glyph("E", "M28 15 L28 85 | M28 15 L72 15 | M28 50 L64 50 | M28 85 L72 85"),
        Glyph("F", "M28 15 L28 85 | M28 15 L72 15 | M28 50 L64 50"),
        Glyph("G", "E50 50 30 35 -40 -320 L56 50"),
        Glyph("H", "M25 15 L25 85 | M75 15 L75 85 | M25 50 L75 50"),
        Glyph("I", "M50 15 L50 85 | M35 15 L65 15 | M35 85 L65 85"),
        Glyph("J", "M65 15 L65 65 E47 65 18 20 0 180"),
        Glyph("K", "M28 15 L28 85 | M72 15 L28 57 | M42 44 L74 85"),
        Glyph("L", "M30 15 L30 85 L72 85"),
        Glyph("M", "M22 85 L22 15 L50 60 L78 15 L78 85"),
        Glyph("N", "M25 85 L25 15 L75 85 L75 15"),
        Glyph("O", "E50 50 30 35 -90 -360"),
        Glyph("P", "M28 15 L28 85 | M28 15 L52 15 E52 33 22 18 -90 180 L28 51"),
        Glyph("Q", "E50 50 30 35 -90 -360 | M58 66 L80 88"),
        Glyph("R", "M28 15 L28 85 | M28 15 L52 15 E52 33 22 18 -90 180 L28 51 | M48 51 L74 85"),
        Glyph("S", "E50 32.5 22 17.5 -20 -250 E50 67.5 24 17.5 -90 250"),
        Glyph("T", "M20 15 L80 15 | M50 15 L50 85"),
        Glyph("U", "M25 15 L25 60 E50 60 25 25 180 -180 L75 15"),
        Glyph("V", "M22 15 L50 85 L78 15"),
        Glyph("W", "M15 15 L32 85 L50 35 L68 85 L85 15"),
        Glyph("X", "M25 15 L75 85 | M75 15 L25 85"),
        Glyph("Y", "M22 15 L50 50 L50 85 | M78 15 L50 50"),
        Glyph("Z", "M25 15 L75 15 L25 85 L75 85"),
    ], coverIndex: 0),
    GlyphSet(title: "trace_numbers", glyphs: [
        Glyph("0", "E50 50 26 35 -90 -360"),
        Glyph("1", "M35 30 L55 15 L55 85"),
        Glyph("2", "E50 35 23 20 200 180 L25 85 L75 85"),
        Glyph("3", "E48 32.5 22 17.5 200 250 E48 67.5 24 17.5 -90 250"),
        Glyph("4", "M55 15 L22 62 L80 62 | M62 15 L62 85"),
        Glyph("5", "M72 15 L34 15 L30.3 45.7 E48 62 25 23 -135 260"),
        Glyph("6", "M68 18 Q32 30 28 64 E50 64 22 21 180 360"),
        Glyph("7", "M25 15 L75 15 L42 85"),
        Glyph("8", "E50 32 19 17 -90 -360 | E50 67 23 18 -90 360"),
        Glyph("9", "E50 36 22 21 0 -360 L72 85"),
    ], coverIndex: 0),
    GlyphSet(title: "trace_shapes", glyphs: [
        Glyph("line", "M15 50 L85 50"),
        Glyph("zigzag", "M10 65 L25 35 L40 65 L55 35 L70 65 L85 35"),
        Glyph("wave", "M12.5 50 Q25 20 37.5 50 Q50 80 62.5 50 Q75 20 87.5 50"),
        Glyph("circle", "E50 50 33 33 -90 360"),
        Glyph("square", "M20 20 L80 20 L80 80 L20 80 L20 20"),
        Glyph("triangle", "M50 15 L85 80 L15 80 L50 15"),
        Glyph("heart", "M50 85 L18.3 44.5 E33 36 17 17 150 210 E67 36 17 17 180 210 L50 85"),
        Glyph("star", starSpec()),
        Glyph("spiral", spiralSpec()),
    ], coverIndex: 7),
]

/// A group of coloring pictures, ordered from simple to harder.
public struct Category: Sendable {
    public let title: String // string key
    public let cover: String
    public let pictures: [String]
}

/// The coloring pictures offered on the selection screen.
public let categories: [Category] = [
    Category(title: "category_animals", cover: "pic_turtle", pictures: [
        "pic_snail", "pic_cat", "pic_fish", "pic_ladybug", "pic_butterfly", "pic_bird", "pic_rabbit",
        "pic_pig", "pic_dog", "pic_turtle", "pic_elephant", "pic_owl", "pic_horse",
    ]),
    Category(title: "category_vehicles", cover: "pic_car", pictures: [
        "pic_boat", "pic_rocket", "pic_car", "pic_policecar", "pic_sportscar", "pic_airplane",
        "pic_tractor", "pic_racecar", "pic_train", "pic_firetruck", "pic_excavator", "pic_crane",
    ]),
    Category(title: "category_nature", cover: "pic_flower", pictures: [
        "pic_apple", "pic_cloud_rain", "pic_strawberry", "pic_sun", "pic_mushroom", "pic_rainbow", "pic_cactus",
        "pic_flower", "pic_tulips", "pic_sunflower", "pic_tree", "pic_palm_island", "pic_mountains", "pic_forest",
    ]),
    Category(title: "category_houses", cover: "pic_castle", pictures: [
        "pic_tent", "pic_house", "pic_lighthouse", "pic_robot", "pic_castle",
    ]),
    Category(title: "category_mandala", cover: "pic_mandala_4", pictures: [
        "pic_mandala_1", "pic_mandala_2", "pic_mandala_3", "pic_mandala_4", "pic_mandala_5", "pic_mandala_6",
    ]),
    Category(title: "category_christmas", cover: "pic_xmas_tree", pictures: [
        "pic_xmas_bauble", "pic_xmas_star", "pic_xmas_gift", "pic_xmas_gingerbread", "pic_xmas_candle",
        "pic_xmas_snowman", "pic_xmas_santa", "pic_xmas_tree", "pic_xmas_reindeer",
    ]),
    Category(title: "category_dinosaurs", cover: "pic_dino_trex", pictures: [
        "pic_dino_egg", "pic_dino_trex", "pic_dino_stegosaurus", "pic_dino_pterodactyl",
        "pic_dino_brachiosaurus", "pic_dino_triceratops", "pic_dino_scene",
    ]),
    Category(title: "category_people", cover: "pic_person_girl", pictures: [
        "pic_person_baby", "pic_person_girl", "pic_person_boy", "pic_person_woman", "pic_person_man",
        "pic_person_grandma", "pic_person_grandpa", "pic_person_doctor", "pic_person_racer", "pic_person_astronaut",
    ]),
]

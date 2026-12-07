import Foundation
import XCTest
@testable import PintinoCore

final class CoreTests: XCTestCase {
    func testNextNumberPicturesOffersUnfinishedFirst() {
        XCTAssertEqual(NumberProgress.nextNumberPictures(after: 2, done: [], total: 8), [3, 4, 5])
        XCTAssertEqual(NumberProgress.nextNumberPictures(after: 6, done: [7, 0], total: 8), [1, 2, 3])
        XCTAssertEqual(NumberProgress.nextNumberPictures(after: 0, done: [0, 2, 3, 4, 5, 6], total: 8), [1, 7, 2])
    }

    func testProgressRemembersFinishedPictures() {
        let defaults = UserDefaults(suiteName: "progress-test")!
        defaults.removePersistentDomain(forName: "progress-test")
        NumberProgress.markNumbersDone(3, defaults)
        NumberProgress.markNumbersDone(1, defaults)
        NumberProgress.markNumbersDone(3, defaults)
        XCTAssertEqual(NumberProgress.numbersDone(defaults), [1, 3])
        defaults.removePersistentDomain(forName: "progress-test")
    }

    private var drawables: URL {
        URL(fileURLWithPath: #filePath).deletingLastPathComponent()
            .appendingPathComponent("../../Sources/Pintino/Resources/drawable").standardized
    }

    func testPathDataWithRelativeCommandsAndArcs() {
        let commands = PathData.parse("M18,11 V8 a3,3 0 0,1 3,-3 H27 l1-2Z")
        XCTAssertEqual(commands.first, .move(DrawPoint(18, 11)))
        XCTAssertEqual(commands[1], .line(DrawPoint(18, 8)))
        guard case .cubic(_, _, let end) = commands[2] else { return XCTFail("arc should become a curve") }
        XCTAssertEqual(end, DrawPoint(21, 5))
        XCTAssertTrue(commands.contains(.line(DrawPoint(27, 5))))
        XCTAssertTrue(commands.contains(.line(DrawPoint(28, 3))))
        XCTAssertEqual(commands.last, .close)
    }

    func testEveryDrawableParses() throws {
        let files = try FileManager.default.contentsOfDirectory(at: drawables, includingPropertiesForKeys: nil)
        XCTAssertGreaterThan(files.count, 90)
        for file in files {
            let image = VectorImage.parse(try Data(contentsOf: file))
            XCTAssertNotNil(image, file.lastPathComponent)
            XCTAssertFalse(image?.paths.isEmpty ?? true, file.lastPathComponent)
        }
    }

    func testEveryReferencedDrawableExists() {
        var names = categories.flatMap { $0.pictures + [$0.cover] }
        names += numberPictures.map(\.picture) + dotPuzzles.map(\.details)
        for name in names {
            XCTAssertTrue(FileManager.default.fileExists(atPath: drawables.appendingPathComponent(name + ".xml").path), name)
        }
    }

    func testFloodFillStopsAtWalls() {
        // A 5×3 grid with a wall in the middle column.
        let w = 5, h = 3
        let walls = (0..<w * h).map { $0 % w == 2 }
        let region = Pixels.floodRegion(width: w, height: h, start: 0, walls: walls, ids: nil)
        XCTAssertTrue(region.contains(1))
        XCTAssertTrue(region.contains(2), "the bordering wall belongs to the area")
        XCTAssertFalse(region.contains(3))
        XCTAssertEqual(region.maxX, 3)
        let spot = Pixels.widestPoint(of: region, width: w, walls: walls)
        XCTAssertNotNil(spot)
    }

    func testGlyphsAndLabels() {
        for set in glyphSets {
            for glyph in set.glyphs {
                for stroke in glyph.strokes { XCTAssertGreaterThan(stroke.length, 10, glyph.name) }
            }
        }
        let house = dotPuzzles[0]
        let labels = house.labelPositions(distance: 9)
        XCTAssertEqual(labels.count, house.count)
        // The roof top's number goes above the roof.
        XCTAssertLessThan(labels[2].y, house.points[2].y)
    }

    func testTranslations() {
        XCTAssertEqual(translations["de"]?["stamps"], "Stempel")
        XCTAssertEqual(translations["en"]?["app_name"], "Pintino")
    }
}

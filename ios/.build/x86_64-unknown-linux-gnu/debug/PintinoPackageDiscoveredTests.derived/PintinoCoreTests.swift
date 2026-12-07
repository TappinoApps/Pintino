import XCTest
@testable import PintinoCoreTests

fileprivate extension CoreTests {
    @available(*, deprecated, message: "Not actually deprecated. Marked as deprecated to allow inclusion of deprecated tests (which test deprecated functionality) without warnings")
    static nonisolated(unsafe) let __allTests__CoreTests = [
        ("testEveryDrawableParses", testEveryDrawableParses),
        ("testEveryReferencedDrawableExists", testEveryReferencedDrawableExists),
        ("testFloodFillStopsAtWalls", testFloodFillStopsAtWalls),
        ("testGlyphsAndLabels", testGlyphsAndLabels),
        ("testPathDataWithRelativeCommandsAndArcs", testPathDataWithRelativeCommandsAndArcs),
        ("testTranslations", testTranslations)
    ]
}
@available(*, deprecated, message: "Not actually deprecated. Marked as deprecated to allow inclusion of deprecated tests (which test deprecated functionality) without warnings")
func __PintinoCoreTests__allTests() -> [XCTestCaseEntry] {
    return [
        testCase(CoreTests.__allTests__CoreTests)
    ]
}
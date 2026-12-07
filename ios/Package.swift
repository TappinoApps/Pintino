// swift-tools-version: 6.0

import PackageDescription

let package = Package(
    name: "Pintino",
    platforms: [
        .iOS(.v17),
        .macOS(.v14),
    ],
    products: [
        // An xtool project contains exactly one library product: the app.
        .library(name: "Pintino", targets: ["Pintino"]),
    ],
    targets: [
        // The app: screens, drawing and touch handling with UIKit.
        .target(
            name: "Pintino",
            dependencies: ["PintinoCore"],
            resources: [.copy("Resources/drawable")]
        ),
        // Everything that needs no UIKit (path data, vector drawables, flood fill, game data, texts),
        // so it also builds and is tested on Linux.
        .target(name: "PintinoCore"),
        .testTarget(name: "PintinoCoreTests", dependencies: ["PintinoCore"]),
    ],
    swiftLanguageModes: [.v5]
)

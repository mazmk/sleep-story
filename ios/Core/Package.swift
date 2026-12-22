// swift-tools-version: 5.9
import PackageDescription

// No UIKit, SwiftUI or CoreMotion here: the engine is plain Swift and is also tested on Linux.
let package = Package(
    name: "WellbeingCore",
    platforms: [.iOS(.v15), .macOS(.v12)],
    products: [.library(name: "WellbeingCore", targets: ["WellbeingCore"])],
    targets: [
        .target(name: "WellbeingCore"),
        .testTarget(name: "WellbeingCoreTests", dependencies: ["WellbeingCore"]),
    ]
)

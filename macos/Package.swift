// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "SubTrackMac",
    defaultLocalization: "ru",
    platforms: [
        .macOS(.v14),
    ],
    products: [
        .library(name: "SubTrackCore", targets: ["SubTrackCore"]),
        .executable(name: "SubTrack", targets: ["SubTrackApp"]),
    ],
    targets: [
        .target(
            name: "SubTrackCore",
            path: "Sources/SubTrackCore"
        ),
        .executableTarget(
            name: "SubTrackApp",
            dependencies: ["SubTrackCore"],
            path: "Sources/SubTrackApp"
        ),
        .testTarget(
            name: "SubTrackCoreTests",
            dependencies: ["SubTrackCore"],
            path: "Tests/SubTrackCoreTests"
        ),
    ]
)

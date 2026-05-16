// swift-tools-version: 6.0
import PackageDescription

let package = Package(
    name: "CortexKernel",
    platforms: [.iOS(.v17)],
    products: [
        .library(
            name: "CortexKernel",
            targets: ["CortexKernel"]
        ),
    ],
    dependencies: [
        // cortexkernel-core binary xcframeworks — resolve via local path during
        // development. Switch to a tagged remote URL before publishing to SPM index.
        //
        // Prerequisites: xcframeworks must be built first.
        //   cd <repo-root>/cortexkernel-core && make ios
        //
        // Uncomment when the xcframework build output is available:
        // .package(path: "../../../../cortexkernel-core/platforms/ios"),
    ],
    targets: [
        .target(
            name: "CortexKernel",
            dependencies: [
                // "CortexKernelCoreKit",    // uncomment after enabling the dependency above
                // "CortexKernelMemoryKit",
            ],
            path: "Sources/CortexKernel",
            swiftSettings: [
                .swiftLanguageMode(.v6),
            ]
        ),
        .testTarget(
            name: "CortexKernelTests",
            dependencies: ["CortexKernel"],
            path: "Tests/CortexKernelTests"
        ),
    ]
)

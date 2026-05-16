// swift-tools-version: 6.0
import PackageDescription

// cortexkernel-core exposes its xcframeworks via a local SPM package whose
// products are named with a "Kit" suffix to avoid shadowing the xcframework
// Swift modules (CortexKernelCore, CortexKernelMemory, …).
//
// Prerequisites — build the xcframeworks before resolving this package:
//   cd <repo-root>/cortexkernel-core && make ios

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
        .package(path: "../../../../cortexkernel-core/platforms/ios"),
    ],
    targets: [
        .target(
            name: "CortexKernel",
            dependencies: [
                .product(name: "CortexKernelCoreKit", package: "CortexKernel"),
                .product(name: "CortexKernelMemoryKit", package: "CortexKernel"),
                .product(name: "CortexKernelAiLiteRtLmKit", package: "CortexKernel"),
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

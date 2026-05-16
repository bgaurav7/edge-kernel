// swift-tools-version: 6.0
import PackageDescription

// Prerequisites — build xcframeworks before resolving:
//   cd <repo-root>/cortexkernel-core && make ios

let package = Package(
    name: "CortexKernel",
    platforms: [.iOS(.v17)],
    products: [
        .library(name: "CortexKernel", targets: ["CortexKernel"]),
    ],
    dependencies: [
        .package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelCore"),
        .package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelMemory"),
        .package(path: "../../../../cortexkernel-core/platforms/ios/CortexKernelAiLiteRtLm"),
    ],
    targets: [
        .target(
            name: "CortexKernel",
            dependencies: [
                .product(name: "CortexKernelCoreKit", package: "CortexKernelCore"),
                .product(name: "CortexKernelMemoryKit", package: "CortexKernelMemory"),
                .product(name: "CortexKernelAiLiteRtLmKit", package: "CortexKernelAiLiteRtLm"),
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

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
    ],
    targets: [
        .target(
            name: "CortexKernel",
            dependencies: [
                .product(name: "CortexKernelCoreKit", package: "CortexKernelCore"),
            ],
            path: "Sources/CortexKernel",
            swiftSettings: [
                .swiftLanguageMode(.v6),
            ]
        ),
        .testTarget(
            name: "CortexKernelTests",
            dependencies: [
                "CortexKernel",
                .product(name: "CortexKernelCoreKit", package: "CortexKernelCore"),
            ],
            path: "Tests/CortexKernelTests"
        ),
    ]
)

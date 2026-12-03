// swift-tools-version: 6.0
import PackageDescription

// Prerequisites — build xcframeworks before resolving:
//   cd <repo-root>/edge-kernel-core && make ios

let package = Package(
    name: "EdgeKernel",
    platforms: [.iOS(.v17)],
    products: [
        .library(name: "EdgeKernel", targets: ["EdgeKernel"]),
    ],
    dependencies: [
        .package(path: "../../../../edge-kernel-core/platforms/ios/EdgeKernelCore"),
    ],
    targets: [
        .target(
            name: "EdgeKernel",
            dependencies: [
                .product(name: "EdgeKernelCoreKit", package: "EdgeKernelCore"),
            ],
            path: "Sources/EdgeKernel",
            swiftSettings: [
                .swiftLanguageMode(.v6),
            ]
        ),
        .testTarget(
            name: "EdgeKernelTests",
            dependencies: [
                "EdgeKernel",
                .product(name: "EdgeKernelCoreKit", package: "EdgeKernelCore"),
            ],
            path: "Tests/EdgeKernelTests"
        ),
    ]
)

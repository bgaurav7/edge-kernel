// swift-tools-version: 6.0
import PackageDescription

// Prerequisites — build xcframeworks before resolving:
//   cd <repo-root>/litekernel-core && make ios

let package = Package(
    name: "LiteKernel",
    platforms: [.iOS(.v17)],
    products: [
        .library(name: "LiteKernel", targets: ["LiteKernel"]),
    ],
    dependencies: [
        .package(path: "../../../../litekernel-core/platforms/ios/LiteKernelCore"),
    ],
    targets: [
        .target(
            name: "LiteKernel",
            dependencies: [
                .product(name: "LiteKernelCoreKit", package: "LiteKernelCore"),
            ],
            path: "Sources/LiteKernel",
            swiftSettings: [
                .swiftLanguageMode(.v6),
            ]
        ),
        .testTarget(
            name: "LiteKernelTests",
            dependencies: [
                "LiteKernel",
                .product(name: "LiteKernelCoreKit", package: "LiteKernelCore"),
            ],
            path: "Tests/LiteKernelTests"
        ),
    ]
)

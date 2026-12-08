// swift-tools-version: 6.0
import Foundation
import PackageDescription

// Core comes from its GitHub release, as it does for users. To build against a local core
// checkout instead: EDGEKERNEL_CORE_PATH=/path/to/edge-kernel-core (run `make platform i` there).
let localCore = ProcessInfo.processInfo.environment["EDGEKERNEL_CORE_PATH"] ?? ""

let coreDependency: Package.Dependency = localCore.isEmpty
    ? .package(url: "https://github.com/bgaurav7/edge-kernel-core", exact: "0.1.0")
    : .package(path: "\(localCore)/platforms/ios/EdgeKernelCore")

let coreKit = Target.Dependency.product(
    name: "EdgeKernelCoreKit",
    package: localCore.isEmpty ? "edge-kernel-core" : "EdgeKernelCore"
)

let package = Package(
    // Not "EdgeKernel": core's release package has that name, and SwiftPM rejects the clash.
    name: "EdgeKernelSDK",
    // Core 0.1.0 ships a library that needs iOS 26.2.
    platforms: [.iOS("26.2")],
    products: [
        .library(name: "EdgeKernel", targets: ["EdgeKernel"]),
    ],
    dependencies: [coreDependency],
    targets: [
        .target(
            name: "EdgeKernel",
            dependencies: [coreKit],
            path: "Sources/EdgeKernel",
            swiftSettings: [
                .swiftLanguageMode(.v6),
            ]
        ),
        .testTarget(
            name: "EdgeKernelTests",
            dependencies: ["EdgeKernel", coreKit],
            path: "Tests/EdgeKernelTests"
        ),
    ]
)

// swift-tools-version: 6.0
import PackageDescription

// Lab logic: measurements, statistics, device facts, report JSON. Screens stay in the app.
let package = Package(
    name: "EdgeKernelLab",
    platforms: [.iOS("26.2")],
    products: [
        .library(name: "EdgeKernelLab", targets: ["EdgeKernelLab"]),
    ],
    targets: [
        .target(name: "EdgeKernelLab"),
        .testTarget(name: "EdgeKernelLabTests", dependencies: ["EdgeKernelLab"]),
    ]
)

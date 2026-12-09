// swift-tools-version: 6.0
import PackageDescription

// Logic of the sample app that needs tests. Screens stay in the app.
let package = Package(
    name: "SampleKit",
    platforms: [.iOS("26.2")],
    products: [
        .library(name: "SampleKit", targets: ["SampleKit"]),
    ],
    dependencies: [.package(path: "../EdgeKernel")],
    targets: [
        .target(
            name: "SampleKit",
            dependencies: [.product(name: "EdgeKernel", package: "EdgeKernel")]
        ),
        .testTarget(name: "SampleKitTests", dependencies: ["SampleKit"]),
    ]
)

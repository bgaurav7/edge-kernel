import EdgeKernel
import Foundation
import SampleKit

/// `--device-test` launch argument: run Performance, then Backends, with no one tapping.
/// Each run is saved to History (`Documents/lab-runs`), which can be copied off the device.
/// shortcut: for the device test only; it is not a user feature.
@MainActor
enum DeviceTest {
    static var requested: Bool { CommandLine.arguments.contains("--device-test") || backendsOnly || planner || groupChat }
    static var planner: Bool { CommandLine.arguments.contains("--device-test-planner") }
    static var groupChat: Bool { CommandLine.arguments.contains("--device-test-groupchat") }

    /// Writes the screen's text to `Documents/lab-runs/<name>.txt` so it can be copied off the device.
    private static func save(_ name: String, _ text: String) {
        let dir = ModelPathResolver.documentsURL.appendingPathComponent("lab-runs")
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        try? text.write(to: dir.appendingPathComponent("\(name).txt"), atomically: true, encoding: .utf8)
    }

    /// `--device-test-backends` runs only Backends: a second live model session crashes the core wrapper,
    /// so Backends must run before the shared Performance session exists.
    static var backendsOnly: Bool { CommandLine.arguments.contains("--device-test-backends") }

    static func run(_ container: AppContainer) async {
        if planner {
            let vm = container.plannerViewModel
            vm.run()
            while vm.running { try? await Task.sleep(for: .seconds(2)) }
            save("planner", vm.output)
            return
        }
        if groupChat {
            let vm = container.groupChatViewModel
            vm.start()
            while vm.running { try? await Task.sleep(for: .seconds(2)) }
            save("groupchat", vm.transcript)
            return
        }
        if backendsOnly {
            container.chatThreads.current.thread.close() // the chat tab's session would be a second live session
            let backends = container.backendsViewModel
            backends.run()
            while backends.running { try? await Task.sleep(for: .seconds(2)) }
            return
        }
        let performance = container.performanceViewModel
        performance.run()
        while performance.running { try? await Task.sleep(for: .seconds(2)) }
    }
}

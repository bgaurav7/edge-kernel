import SwiftUI
import UIKit

@main
struct EdgeKernelSampleApp: App {
    var body: some Scene {
        WindowGroup {
            if let container = AppContainer.make() {
                MainTabView(container: container)
                    // A Lab run takes minutes; the screen locking would stop it.
                    .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
                    .task { if DeviceTest.requested { await DeviceTest.run(container) } }
            } else {
                ModelStagingErrorView(message: AppContainer.stagingErrorMessage())
            }
        }
    }
}

private struct ModelStagingErrorView: View {
    let message: String

    var body: some View {
        ContentUnavailableView {
            Label("Model Not Staged", systemImage: "exclamationmark.triangle")
        } description: {
            Text(message)
        }
    }
}

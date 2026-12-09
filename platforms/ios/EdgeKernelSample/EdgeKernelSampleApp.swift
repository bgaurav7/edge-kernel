import SwiftUI

@main
struct EdgeKernelSampleApp: App {
    var body: some Scene {
        WindowGroup {
            if let container = AppContainer.make() {
                MainTabView(container: container)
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

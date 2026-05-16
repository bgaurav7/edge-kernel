import SwiftUI

@main
struct CortexKernelDemoApp: App {
    private let container = AppContainer()

    var body: some Scene {
        WindowGroup {
            MainTabView(container: container)
        }
    }
}

import SwiftUI

struct MainTabView: View {
    let container: AppContainer

    var body: some View {
        TabView {
            ChatView(viewModel: container.chatViewModel)
                .tabItem {
                    Label("Chat", systemImage: "bubble.left.and.bubble.right")
                }

            ExamplesView(container: container)
                .tabItem {
                    Label("Examples", systemImage: "square.grid.2x2")
                }

            LabView(container: container)
                .tabItem {
                    Label("Lab", systemImage: "gauge.with.needle")
                }

            SettingsView(viewModel: container.settingsViewModel)
                .tabItem {
                    Label("Settings", systemImage: "gearshape")
                }

            InfoView(viewModel: container.infoViewModel)
                .tabItem {
                    Label("Info", systemImage: "info.circle")
                }
        }
    }
}

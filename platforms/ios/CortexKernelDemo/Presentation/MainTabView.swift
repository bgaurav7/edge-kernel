import SwiftUI

struct MainTabView: View {
    let container: AppContainer

    var body: some View {
        TabView {
            ChatView(viewModel: container.chatViewModel)
                .tabItem {
                    Label("Chat", systemImage: "bubble.left.and.bubble.right")
                }

            SettingsView(viewModel: container.settingsViewModel)
                .tabItem {
                    Label("Settings", systemImage: "gearshape")
                }

            PluginsView(viewModel: container.pluginsViewModel)
                .tabItem {
                    Label("Plugins", systemImage: "puzzlepiece.extension")
                }

            InfoView(viewModel: container.infoViewModel)
                .tabItem {
                    Label("Info", systemImage: "info.circle")
                }
        }
    }
}

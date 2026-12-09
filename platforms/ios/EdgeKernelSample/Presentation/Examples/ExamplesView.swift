import SwiftUI

/// One list of small examples. Each opens full screen; back returns here.
struct ExamplesView: View {
    let container: AppContainer

    var body: some View {
        NavigationStack {
            List {
                NavigationLink("Tools") { ToolsView(viewModel: container.toolsViewModel) }
                NavigationLink("Structured output") { StructuredView(viewModel: container.structuredViewModel) }
                NavigationLink("Vision") { VisionView(viewModel: container.visionViewModel) }
                NavigationLink("Audio") { AudioView(viewModel: container.audioViewModel) }
            }
            .navigationTitle("Examples")
        }
    }
}

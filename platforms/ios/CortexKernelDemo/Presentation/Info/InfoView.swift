import SwiftUI

struct InfoView: View {
    @Bindable var viewModel: InfoViewModel

    var body: some View {
        NavigationStack {
            List {
                Section("Connector") {
                    LabeledContent("Type", value: viewModel.connectorName)
                    LabeledContent("Model ID", value: viewModel.modelId)
                    LabeledContent("Turns", value: "\(viewModel.turnCount)")
                }

                Section("SDK") {
                    LabeledContent("Phase", value: "2 — ChatCompletionAgent")
                    LabeledContent("Components") {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("CortexKernel")
                            Text("ServiceRegistry")
                            Text("ChatHistory")
                            Text("ChatCompletionAgent")
                        }
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    }
                }
            }
            .navigationTitle("Info")
        }
    }
}

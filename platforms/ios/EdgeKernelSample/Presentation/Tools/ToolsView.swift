import SampleKit
import SwiftUI

/// The model asks for a tool; a function filter asks you before it runs.
struct ToolsView: View {
    @Bindable var viewModel: ToolsViewModel

    var body: some View {
        NavigationStack {
            Form {
                Section("Ask for something that needs a tool") {
                    TextField("Prompt", text: $viewModel.prompt, axis: .vertical)
                    Button(viewModel.running ? "Running…" : "Run", action: viewModel.run)
                        .disabled(viewModel.running)
                }
                if !viewModel.output.isEmpty {
                    Section("Result") { Text(viewModel.output) }
                }
            }
            .navigationTitle("Tools")
            .alert(
                "Run \(viewModel.request?.name ?? "tool")?",
                isPresented: .constant(viewModel.request != nil),
                presenting: viewModel.request
            ) { request in
                Button("Allow") { viewModel.answer(request.id, allow: true) }
                Button("Decline", role: .cancel) { viewModel.answer(request.id, allow: false) }
            } message: { request in
                Text(request.arguments.map { "\($0.key): \($0.value)" }.sorted().joined(separator: "\n"))
            }
        }
    }
}

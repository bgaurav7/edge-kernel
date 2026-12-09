import SampleKit
import SwiftUI

/// The model fills in a fixed schema; the result is checked before it is shown.
struct StructuredView: View {
    @Bindable var viewModel: StructuredViewModel

    var body: some View {
        Form {
            Section("Text about a person") {
                TextField("Text", text: $viewModel.text, axis: .vertical)
                Button(viewModel.running ? "Extracting…" : "Extract", action: viewModel.run)
                    .disabled(viewModel.running)
            }
            if let card = viewModel.card {
                Section("Result") {
                    Text("Name: \(card.name)\nAge: \(card.age)\nCity: \(card.city)")
                }
            }
            if !viewModel.error.isEmpty {
                Section { Text(viewModel.error) }
            }
        }
        .navigationTitle("Structured output")
    }
}

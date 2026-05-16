import SwiftUI

struct SettingsView: View {
    @Bindable var viewModel: SettingsViewModel
    @State private var draft = ""
    @State private var showConfirmation = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextEditor(text: $draft)
                        .frame(minHeight: 120)
                } header: {
                    Text("System Instructions")
                } footer: {
                    Text("Defines the assistant persona. Applying clears chat history.")
                }

                Section {
                    Button("Apply & Reset Chat") {
                        viewModel.apply(draft)
                        showConfirmation = true
                    }
                }
            }
            .navigationTitle("Settings")
            .onAppear {
                viewModel.loadInstructions()
                draft = viewModel.instructions
            }
            .alert("Instructions Applied", isPresented: $showConfirmation) {
                Button("OK", role: .cancel) {}
            } message: {
                Text("System instructions updated. Chat history cleared.")
            }
        }
    }
}

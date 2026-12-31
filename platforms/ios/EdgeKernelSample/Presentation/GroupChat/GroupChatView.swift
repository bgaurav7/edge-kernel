import SwiftUI

/// Two agents take turns on one topic, round-robin, four replies in all.
struct GroupChatView: View {
    @Bindable var viewModel: GroupChatViewModel

    var body: some View {
        Form {
            Section("Topic") {
                TextField("Topic", text: $viewModel.topic, axis: .vertical)
                Button(viewModel.running ? "Talking…" : "Start", action: viewModel.start)
                    .disabled(viewModel.running)
                Button("Stop", action: viewModel.stop)
                    .disabled(!viewModel.running)
            }
            if !viewModel.transcript.isEmpty {
                Section("Chat") { Text(viewModel.transcript) }
            }
        }
        .navigationTitle("Group chat")
    }
}

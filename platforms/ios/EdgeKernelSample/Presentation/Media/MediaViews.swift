import PhotosUI
import SwiftUI

/// Pick an image, ask about it.
struct VisionView: View {
    @Bindable var viewModel: MediaViewModel
    @State private var item: PhotosPickerItem?

    var body: some View {
        MediaForm(viewModel: viewModel, title: "Vision") {
            PhotosPicker("Pick image", selection: $item, matching: .images)
            Button("Use sample image") { viewModel.useSample(Attachment.image, resource: "sample_image", ext: "jpg") }
        }
        .onChange(of: item) { _, new in
            guard let new else { return }
            Task {
                await viewModel.loadImage(new)
                item = nil
            }
        }
    }
}

/// Record a clip, ask about it.
struct AudioView: View {
    @Bindable var viewModel: MediaViewModel

    var body: some View {
        MediaForm(viewModel: viewModel, title: "Audio") {
            Button(viewModel.recording ? "Stop recording" : "Record", action: viewModel.toggleRecording)
            Button("Use sample clip") { viewModel.useSample(Attachment.audio, resource: "sample_audio", ext: "wav") }
                .disabled(viewModel.recording)
        }
    }
}

private struct MediaForm<Source: View>: View {
    @Bindable var viewModel: MediaViewModel
    let title: String
    @ViewBuilder let source: Source

    var body: some View {
        Form {
            Section("Input") {
                source
                Text(viewModel.attachment?.label ?? "Nothing attached yet.")
            }
            Section("Question") {
                TextField("Question", text: $viewModel.question, axis: .vertical)
                Button(viewModel.running ? "Asking…" : "Ask", action: viewModel.ask)
                    .disabled(viewModel.attachment == nil || viewModel.running || viewModel.recording)
            }
            if !viewModel.answer.isEmpty { Section("Answer") { Text(viewModel.answer) } }
            if !viewModel.error.isEmpty { Section { Text(viewModel.error) } }
        }
        .navigationTitle(title)
    }
}

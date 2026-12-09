import EdgeKernel
import EdgeKernelCoreKit
import Foundation
import Observation

enum Attachment {
    case image(Data)
    case audio(Data)

    var label: String {
        switch self {
        case .image(let d): "Image: \(d.count / 1024) KB"
        case .audio(let d): "Audio: \(d.count / 1024) KB"
        }
    }
}

/// One image or clip plus a question. One instance per screen; the screen sets the attachment kind.
@MainActor
@Observable
final class MediaViewModel {
    var question: String
    private(set) var attachment: Attachment?
    private(set) var recording = false
    private(set) var running = false
    private(set) var answer = ""
    private(set) var error = ""

    private let kernel: Kernel
    private let recorder = AudioRecorder()

    init(connector: any ChatCompletionConnector, question: String) throws {
        kernel = try Kernel.builder().withChatCompletion(connector).build()
        self.question = question
    }

    func attach(_ attachment: Attachment) {
        self.attachment = attachment
        answer = ""
        error = ""
    }

    func toggleRecording() {
        if recording {
            recording = false
            do { attach(.audio(try recorder.stop())) } catch { self.error = "Error: \(error.localizedDescription)" }
            return
        }
        Task {
            do {
                try await recorder.start()
                recording = true
                error = ""
            } catch {
                self.error = "Error: \(error.localizedDescription)"
            }
        }
    }

    func ask() {
        let question = question.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let attachment, !question.isEmpty, !running else { return }
        running = true
        answer = ""
        error = ""
        let kernel = kernel
        DispatchQueue.global(qos: .userInitiated).async {
            let result = Result {
                let agent = ChatCompletionAgent(kernel: kernel)
                switch attachment {
                case .image(let data): agent.history.addUserImage(imageData: data, mimeType: "image/jpeg")
                case .audio(let data): agent.history.addUserAudio(audioData: data)
                }
                try agent.validateCapabilities()
                return try agent.invoke(userMessage: question).result.text
            }
            Task { @MainActor in
                switch result {
                case .success(let text): self.answer = text
                case .failure(let e): self.error = "Error: \(e.localizedDescription)"
                }
                self.running = false
            }
        }
    }
}

import EdgeKernel
import EdgeKernelCoreKit
import Foundation
import Observation
import PhotosUI
import SwiftUI
import UIKit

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
    private var revision = 0 // bumped on every attach, so an answer for a replaced attachment is dropped
    private var imageLoad = 0 // bumped per picked image, so a slow older pick cannot overwrite a newer one

    init(connector: any ChatCompletionConnector, question: String) throws {
        kernel = try Kernel.builder().withChatCompletion(connector).build()
        self.question = question
        recorder.onFinish = { [weak self] ok in Task { @MainActor in self?.recordingEnded(ok) } }
    }

    func attach(_ attachment: Attachment) {
        revision += 1
        self.attachment = attachment
        answer = ""
        error = ""
    }

    /// Re-encodes as JPEG so HEIC and PNG picks all reach the model in one known format.
    func loadImage(_ item: PhotosPickerItem) async {
        imageLoad += 1
        let load = imageLoad
        do {
            guard let data = try await item.loadTransferable(type: Data.self),
                  let jpeg = UIImage(data: data)?.jpegData(compressionQuality: 0.9)
            else { throw MediaError(errorDescription: "Could not read that image.") }
            if load == imageLoad { attach(.image(jpeg)) }
        } catch {
            if load == imageLoad { self.error = "Error: \(error.localizedDescription)" }
        }
    }

    /// Attaches a clip or image bundled with the app, so the screen works without a microphone or photo library.
    func useSample(_ attachment: (Data) -> Attachment, resource: String, ext: String) {
        guard let url = Bundle.main.url(forResource: resource, withExtension: ext),
              let data = try? Data(contentsOf: url)
        else { error = "Error: sample \(resource).\(ext) is missing from the app."; return }
        attach(attachment(data))
    }

    // The recorder ended by itself (length cap or encoder error). A manual stop already cleared `recording`.
    private func recordingEnded(_ ok: Bool) {
        guard recording else { return }
        recording = false
        if ok {
            do { attach(.audio(try recorder.stop())) } catch { self.error = "Error: \(error.localizedDescription)" }
        } else {
            recorder.cancel()
            error = "Error: Recording failed."
        }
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
        let asked = revision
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
                defer { self.running = false }
                guard asked == self.revision else { return }
                switch result {
                case .success(let text): self.answer = text
                case .failure(let e): self.error = "Error: \(e.localizedDescription)"
                }
            }
        }
    }
}

private struct MediaError: LocalizedError {
    let errorDescription: String?
}

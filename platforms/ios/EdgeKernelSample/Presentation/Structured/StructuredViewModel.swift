import EdgeKernel
import EdgeKernelCoreKit
import Foundation
import Observation
import SampleKit

@MainActor
@Observable
final class StructuredViewModel {
    var text = "Ada Lovelace is 36 years old and lives in London."
    private(set) var card: PersonCard?
    private(set) var error = ""
    private(set) var running = false

    private let kernel: Kernel

    init(connector: any ChatCompletionConnector) throws {
        kernel = try Kernel.builder().withChatCompletion(connector).build()
    }

    /// Free text in, one validated record out: the model is held to a JSON schema.
    func run() {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty, !running else { return }
        running = true
        card = nil
        error = ""
        let kernel = kernel
        DispatchQueue.global(qos: .userInitiated).async {
            let result = Result {
                let reply = try ChatCompletionAgent(kernel: kernel).invokeWithSchema(
                    userMessage: "Extract the person from this text: \(text)",
                    jsonSchema: PersonSchema.jsonSchema)
                return try PersonSchema.parse(reply.result.text)
            }
            Task { @MainActor in
                switch result {
                case .success(let card): self.card = card
                case .failure(let e): self.error = "Error: \(e.localizedDescription)"
                }
                self.running = false
            }
        }
    }
}

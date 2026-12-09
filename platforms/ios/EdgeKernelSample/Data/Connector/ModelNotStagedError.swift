import Foundation

struct ModelNotStagedError: LocalizedError {
    let relativePath: String

    var errorDescription: String? {
        "Model not found.\n\nStage the Gemma model in:\nDocuments/\(relativePath)\n\nThen restart the application."
    }
}

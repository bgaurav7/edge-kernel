import Foundation

struct ModelNotStagedError: LocalizedError {
    let relativePath: String

    var errorDescription: String? {
        "LiteRT-LM model not found at Documents/\(relativePath). " +
            "Run `make dev i` from the cortexkernel repo to stage the model."
    }
}

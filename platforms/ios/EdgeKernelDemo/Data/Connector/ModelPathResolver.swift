import Foundation

nonisolated enum ModelPathResolver {
    static let defaultModelRelative = "litertlm/gemma-4-E2B-it.litertlm"

    static var documentsURL: URL {
        FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
    }

    static func resolve(_ relativePath: String = defaultModelRelative) -> String {
        documentsURL.appendingPathComponent(relativePath).path
    }

    static func exists(_ relativePath: String = defaultModelRelative) -> Bool {
        FileManager.default.fileExists(atPath: resolve(relativePath))
    }

    static func listModels() -> [String] {
        let dir = documentsURL.appendingPathComponent("litertlm")
        let files = (try? FileManager.default.contentsOfDirectory(
            at: dir, includingPropertiesForKeys: nil)) ?? []
        let found = files
            .filter { $0.pathExtension == "litertlm" }
            .map { "litertlm/\($0.lastPathComponent)" }
            .sorted()
        return found.isEmpty ? [defaultModelRelative] : found
    }
}

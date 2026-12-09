import Foundation

/// Sample-only persisted user context (not part of the orchestration SDK).
enum SampleUserContextStore {
    private static let key = "edgekernel_sample_user_context_note"

    static func save(_ note: String) {
        UserDefaults.standard.set(note.trimmingCharacters(in: .whitespacesAndNewlines), forKey: key)
    }

    static func load() -> String? {
        let value = UserDefaults.standard.string(forKey: key)?.trimmingCharacters(in: .whitespacesAndNewlines)
        return value?.isEmpty == false ? value : nil
    }
}

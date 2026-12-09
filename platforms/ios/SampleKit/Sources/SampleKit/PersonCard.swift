import Foundation

public struct PersonCard: Codable, Equatable, Sendable {
    public let name: String
    public let age: Int
    public let city: String
}

/// The one schema the Structured screen asks the model for, and the check on what comes back.
public enum PersonSchema {
    public static let jsonSchema = #"{"type":"object","properties":{"name":{"type":"string"},"age":{"type":"integer"},"city":{"type":"string"}},"required":["name","age","city"],"additionalProperties":false}"#

    public struct Invalid: Error, Equatable, LocalizedError {
        public let reason: String
        public var errorDescription: String? { reason }
    }

    /// Returns the card, or the reason the text is not one. Decoding is constrained, but never trusted.
    public static func parse(_ text: String) throws -> PersonCard {
        let data = Data(text.trimmingCharacters(in: .whitespacesAndNewlines).utf8)
        guard (try? JSONSerialization.jsonObject(with: data)) is [String: Any] else {
            throw Invalid(reason: "Not a JSON object.")
        }
        do {
            return try JSONDecoder().decode(PersonCard.self, from: data)
        } catch let error as DecodingError {
            throw Invalid(reason: describe(error))
        }
    }

    private static func describe(_ error: DecodingError) -> String {
        let context: DecodingError.Context
        switch error {
        case .keyNotFound(let key, let c): return expected(key.stringValue, c)
        // A fractional age comes back as dataCorrupted with no path; age is the only number here.
        case .dataCorrupted: return "age must be a whole number."
        case .typeMismatch(_, let c), .valueNotFound(_, let c): context = c
        @unknown default: return "Not a person."
        }
        return expected(context.codingPath.last?.stringValue ?? "value", context)
    }

    private static func expected(_ key: String, _ context: DecodingError.Context) -> String {
        key == "age" ? "age must be a whole number." : "\(key) must be text."
    }
}

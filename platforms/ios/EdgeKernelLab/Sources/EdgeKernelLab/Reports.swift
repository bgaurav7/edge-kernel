import Foundation

/// What one backend did on the same short prompt. An unavailable backend carries its reason and no numbers.
public struct BackendResult: Sendable, Equatable {
    public let backend: String
    public let available: Bool
    public let error: String
    public let ttftMs: Double
    public let tokensPerSec: Double
    public let tokens: Int

    public init(backend: String, available: Bool, error: String = "", ttftMs: Double = 0, tokensPerSec: Double = 0, tokens: Int = 0) {
        self.backend = backend; self.available = available; self.error = error
        self.ttftMs = ttftMs; self.tokensPerSec = tokensPerSec; self.tokens = tokens
    }
}

public enum LabReports {
    private static func envelope(_ kind: String, _ timestamp: Date, _ device: [String: String], _ model: String, _ backend: String) -> [String: Any] {
        ["kind": kind, "timestamp": Int(timestamp.timeIntervalSince1970 * 1000), "device": device, "model": model, "backend": backend]
    }

    private static func text(_ object: [String: Any]) throws -> String {
        String(decoding: try JSONSerialization.data(withJSONObject: object, options: [.prettyPrinted, .sortedKeys]), as: UTF8.self)
    }

    public static func backends(_ results: [BackendResult], device: [String: String], model: String, timestamp: Date) throws -> String {
        var o = envelope("backends", timestamp, device, model, "ALL")
        o["results"] = results.map {
            ["backend": $0.backend, "available": $0.available, "error": $0.error,
             "ttftMs": $0.ttftMs, "tokensPerSec": $0.tokensPerSec, "tokens": $0.tokens] as [String: Any]
        }
        return try text(o)
    }

    public static func accuracy(_ r: AccuracyResult, device: [String: String], model: String, backend: String, timestamp: Date) throws -> String {
        var o = envelope("accuracy", timestamp, device, model, backend)
        o["planned"] = r.total; o["answered"] = r.answered; o["correct"] = r.correct; o["accuracy"] = r.accuracy
        o["elapsedMs"] = r.elapsedMs; o["timedOut"] = r.timedOut
        o["bySubject"] = r.bySubject.mapValues { ["correct": $0.correct, "asked": $0.asked] }
        return try text(o)
    }

    public static func edgeEval(_ r: EvalResult, device: [String: String], model: String, backend: String, timestamp: Date) throws -> String {
        var o = envelope("edgemmeval", timestamp, device, model, backend)
        o["run"] = r.outcomes.count; o["passed"] = r.passed; o["passRate"] = r.passRate; o["elapsedMs"] = r.elapsedMs
        o["byModality"] = r.byModality.mapValues { ["passed": $0.correct, "run": $0.asked] }
        o["samples"] = r.outcomes.map {
            ["id": $0.sample.testId, "passed": $0.score.passed, "score": $0.score.value, "method": $0.score.method] as [String: Any]
        }
        return try text(o)
    }
}

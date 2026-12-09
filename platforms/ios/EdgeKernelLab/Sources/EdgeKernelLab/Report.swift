import Foundation

/// One finished Performance run as shareable JSON: device, model, backend, config and every metric.
public struct PerformanceReport: Sendable {
    public let device: [String: String]
    public let model: String
    public let backend: String
    public let prompt: String
    public let iterations: Int
    public let warmups: Int
    public let maxTokens: Int
    public let runs: [Run]
    public let timestamp: Date

    public init(device: [String: String], model: String, backend: String, prompt: String,
                iterations: Int, warmups: Int, maxTokens: Int, runs: [Run], timestamp: Date) {
        self.device = device; self.model = model; self.backend = backend; self.prompt = prompt
        self.iterations = iterations; self.warmups = warmups; self.maxTokens = maxTokens
        self.runs = runs; self.timestamp = timestamp
    }

    public var summary: Summary { Summary(runs: runs) }

    public func toJSON() throws -> String {
        let s = summary
        let object: [String: Any] = [
            "kind": "performance",
            "timestamp": Int(timestamp.timeIntervalSince1970 * 1000),
            "device": device,
            "model": model,
            "backend": backend,
            "config": ["prompt": prompt, "iterations": iterations, "warmups": warmups, "maxTokens": maxTokens],
            "runs": runs.map {
                ["warmup": $0.warmup, "ttftMs": $0.ttftMs, "totalMs": $0.totalMs, "tokens": $0.tokens,
                 "tokensPerSec": $0.tokensPerSec, "memDeltaMb": $0.memDeltaMb] as [String: Any]
            },
            "summary": [
                "ttftMs": Self.json(s.ttft), "totalMs": Self.json(s.total),
                "tokensPerSecMedian": s.tokensPerSecMedian, "memDeltaMaxMb": s.memDeltaMaxMb, "memStable": s.memStable,
            ] as [String: Any],
        ]
        let data = try JSONSerialization.data(withJSONObject: object, options: [.prettyPrinted, .sortedKeys])
        return String(decoding: data, as: UTF8.self)
    }

    private static func json(_ s: Stats) -> [String: Double] {
        ["min": s.min, "median": s.median, "p95": s.p95, "max": s.max, "mean": s.mean]
    }
}

public enum Prompts {
    public static let short = "Explain the water cycle in detail."
    public static let long = "You are a senior software engineer. Write a detailed technical design document for a "
        + "distributed rate-limiter service that operates at 100k RPS. Cover: architecture, data structures, "
        + "failure modes, consistency guarantees, and monitoring strategy. Be thorough."
}

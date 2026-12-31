import Foundation

/// One generation: first-token time, total time, streamed token count, memory change.
public struct Run: Sendable, Equatable {
    public let ttftMs: Double
    public let totalMs: Double
    public let tokens: Int
    public let memDeltaMb: Double
    public let warmup: Bool

    public init(ttftMs: Double, totalMs: Double, tokens: Int, memDeltaMb: Double, warmup: Bool) {
        self.ttftMs = ttftMs
        self.totalMs = totalMs
        self.tokens = tokens
        self.memDeltaMb = memDeltaMb
        self.warmup = warmup
    }

    /// Builds a run from the time each token arrived, in ms after the request started.
    /// With no token, first-token time is the total time (nothing was produced).
    public init(tokenAtMs: [Double], totalMs: Double, memDeltaMb: Double, warmup: Bool) {
        self.init(ttftMs: tokenAtMs.first ?? totalMs, totalMs: totalMs, tokens: tokenAtMs.count, memDeltaMb: memDeltaMb, warmup: warmup)
    }

    /// Decode speed: tokens over the time after the first one. Zero when there is no decode time.
    public var tokensPerSec: Double {
        let decodeMs = totalMs - max(0, ttftMs)
        return decodeMs > 0 ? Double(tokens) * 1000 / decodeMs : 0
    }
}

public struct Stats: Sendable, Equatable {
    public let min: Double, median: Double, p95: Double, max: Double, mean: Double
    public static let empty = Stats(min: 0, median: 0, p95: 0, max: 0, mean: 0)

    public init(min: Double, median: Double, p95: Double, max: Double, mean: Double) {
        self.min = min; self.median = median; self.p95 = p95; self.max = max; self.mean = mean
    }

    /// p95 is the sorted value at index min(Int(Double(n) * 0.95), n - 1).
    public init(of values: [Double]) {
        guard !values.isEmpty else { self = .empty; return }
        let sorted = values.sorted()
        let n = sorted.count
        let median = n % 2 == 0 ? (sorted[n / 2 - 1] + sorted[n / 2]) / 2 : sorted[n / 2]
        self.init(
            min: sorted[0], median: median, p95: sorted[Swift.min(Int(Double(n) * 0.95), n - 1)],
            max: sorted[n - 1], mean: values.reduce(0, +) / Double(n)
        )
    }
}

public struct Summary: Sendable, Equatable {
    /// Memory counts as stable when no measured run grew by this many MB.
    public static let memStableMb = 50.0

    public let ttft: Stats
    public let total: Stats
    public let tokensPerSecMedian: Double
    public let memDeltaMaxMb: Double
    public var memStable: Bool { memDeltaMaxMb < Self.memStableMb }

    /// Measured runs only; warm-ups are left out.
    public init(runs: [Run]) {
        let measured = runs.filter { !$0.warmup }
        ttft = Stats(of: measured.map(\.ttftMs))
        total = Stats(of: measured.map(\.totalMs))
        tokensPerSecMedian = Stats(of: measured.map(\.tokensPerSec)).median
        memDeltaMaxMb = measured.map(\.memDeltaMb).max() ?? 0
    }
}

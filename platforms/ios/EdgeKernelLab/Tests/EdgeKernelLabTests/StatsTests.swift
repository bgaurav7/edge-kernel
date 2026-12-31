import Foundation
import Testing
@testable import EdgeKernelLab

@Suite struct StatsTests {
    @Test func firstTokenAndTokensPerSecondComeFromTokenTimes() {
        // 5 tokens, first at 200 ms, request over at 1000 ms: 5 tokens in 800 ms of decode.
        let run = Run(tokenAtMs: [200, 400, 600, 800, 1000], totalMs: 1000, memDeltaMb: 0, warmup: false)
        #expect(run.ttftMs == 200)
        #expect(run.tokens == 5)
        #expect(abs(run.tokensPerSec - 6.25) < 1e-9)
    }

    @Test func noTokensGivesTotalAsFirstTokenAndZeroSpeed() {
        let run = Run(tokenAtMs: [], totalMs: 300, memDeltaMb: 0, warmup: false)
        #expect(run.ttftMs == 300)
        #expect(run.tokens == 0)
        #expect(run.tokensPerSec == 0)
    }

    @Test func oneTokenHasNoDecodeTimeSoSpeedIsZero() {
        let run = Run(tokenAtMs: [250], totalMs: 250, memDeltaMb: 0, warmup: false)
        #expect(run.ttftMs == 250)
        #expect(run.tokensPerSec == 0)
    }

    @Test func statsOfOddEvenOneAndNone() {
        let odd = Stats(of: [5, 1, 3])
        #expect([odd.min, odd.median, odd.p95, odd.max, odd.mean] == [1, 3, 5, 5, 3])
        #expect(Stats(of: [4, 1, 3, 2]).median == 2.5)
        let one = Stats(of: [7])
        #expect([one.min, one.median, one.p95, one.max, one.mean] == [7, 7, 7, 7, 7])
        #expect(Stats(of: []) == .empty)
    }

    @Test func p95IsTheHandComputedIndexForThreeTenAndTwentyValues() {
        // p95 index is min(Int(Double(n) * 0.95), n - 1): n=3 -> 2, n=10 -> 9, n=20 -> 19.
        #expect(Stats(of: [1, 2, 3]).p95 == 3)
        #expect(Stats(of: (1...10).map(Double.init)).p95 == 10)
        #expect(Stats(of: (1...20).map(Double.init)).p95 == 20)
    }

    @Test func p95IsTheLastButOneOfTwenty() {
        #expect(Stats(of: (1...20).map(Double.init)).p95 == 20)
        #expect(Stats(of: (1...10).map(Double.init)).p95 == 10)
    }

    @Test func summaryLeavesOutWarmupsAndFlagsUnstableMemory() {
        let runs = [
            Run(ttftMs: 900, totalMs: 5000, tokens: 10, memDeltaMb: 400, warmup: true),
            Run(ttftMs: 100, totalMs: 1100, tokens: 11, memDeltaMb: 10, warmup: false),
            Run(ttftMs: 200, totalMs: 1200, tokens: 11, memDeltaMb: 60, warmup: false),
        ]
        let s = Summary(runs: runs)
        #expect(s.ttft.median == 150)
        #expect(s.memDeltaMaxMb == 60)
        #expect(!s.memStable)
        #expect(Summary(runs: [Run(ttftMs: 1, totalMs: 2, tokens: 1, memDeltaMb: 49.9, warmup: false)]).memStable)
        #expect(Summary(runs: []).ttft == .empty)
    }

    @Test func reportJSONHasDeviceModelBackendConfigRunsAndSummary() throws {
        let report = PerformanceReport(
            device: ["model": "iPhone", "os": "iOS 26.2"], model: "gemma-4-E2B-it", backend: "AUTO", prompt: "short",
            iterations: 2, warmups: 1, maxTokens: 128,
            runs: [
                Run(ttftMs: 900, totalMs: 5000, tokens: 10, memDeltaMb: 1, warmup: true),
                Run(ttftMs: 100, totalMs: 1100, tokens: 11, memDeltaMb: 2, warmup: false),
            ],
            timestamp: Date(timeIntervalSince1970: 1)
        )
        let json = try #require(try JSONSerialization.jsonObject(with: Data(report.toJSON().utf8)) as? [String: Any])
        #expect((json["device"] as? [String: String])?["model"] == "iPhone")
        #expect(json["model"] as? String == "gemma-4-E2B-it")
        #expect(json["backend"] as? String == "AUTO")
        #expect((json["runs"] as? [Any])?.count == 2)
        let summary = try #require(json["summary"] as? [String: Any])
        #expect((summary["ttftMs"] as? [String: Double])?["median"] == 100)
        #expect(summary["tokensPerSecMedian"] as? Double == 11)
        #expect(summary["memStable"] as? Bool == true)
        #expect((json["config"] as? [String: Any])?["maxTokens"] as? Int == 128)
    }
}

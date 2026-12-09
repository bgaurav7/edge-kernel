import Foundation
import Testing
@testable import EdgeKernelLab

@Suite struct ReportsTests {
    private let device = ["model": "iPhone", "os": "iOS 26"]
    private func object(_ json: String) throws -> [String: Any] {
        try #require(try JSONSerialization.jsonObject(with: Data(json.utf8)) as? [String: Any])
    }

    @Test func accuracyReportCarriesDeviceModelBackendAndMetrics() throws {
        let q = Question(id: "q1", subject: "math", question: "?", choices: ["a", "b", "c", "d"], answer: "B")
        let result = AccuracyResult(answers: [Answer(question: q, reply: "B", predicted: "B")], total: 10, elapsedMs: 5, timedOut: true)
        let o = try object(try LabReports.accuracy(result, device: device, model: "gemma", backend: "AUTO", timestamp: Date(timeIntervalSince1970: 7)))
        #expect(o["kind"] as? String == "accuracy")
        #expect((o["device"] as? [String: String])?["model"] == "iPhone")
        #expect(o["model"] as? String == "gemma")
        #expect(o["backend"] as? String == "AUTO")
        #expect(o["planned"] as? Int == 10)
        #expect(o["accuracy"] as? Double == 1.0)
        #expect(o["timedOut"] as? Bool == true)
        #expect(((o["bySubject"] as? [String: [String: Int]])?["math"])?["asked"] == 1)
    }

    @Test func edgeEvalReportListsEverySample() throws {
        let s = EvalSample(testId: "T1", modality: "text", file: nil, prompt: "p", references: ["x"], concern: "")
        let r = EvalResult(outcomes: [EvalOutcome(sample: s, output: "x", score: EvalScore(value: 1, passed: true, method: "contains"))], elapsedMs: 3)
        let o = try object(try LabReports.edgeEval(r, device: device, model: "gemma", backend: "AUTO", timestamp: Date()))
        #expect(o["kind"] as? String == "edgemmeval")
        #expect(o["passed"] as? Int == 1)
        #expect((o["samples"] as? [[String: Any]])?.first?["id"] as? String == "T1")
    }

    @Test func backendsReportKeepsAnUnavailableBackendWithItsReason() throws {
        let results = [BackendResult(backend: "CPU", available: true, ttftMs: 400, tokensPerSec: 30, tokens: 32),
                       BackendResult(backend: "NPU", available: false, error: "no delegate")]
        let o = try object(try LabReports.backends(results, device: device, model: "gemma", timestamp: Date()))
        let rows = try #require(o["results"] as? [[String: Any]])
        #expect(rows[1]["available"] as? Bool == false)
        #expect(rows[1]["error"] as? String == "no delegate")
        #expect(rows[0]["tokensPerSec"] as? Double == 30)
    }
}

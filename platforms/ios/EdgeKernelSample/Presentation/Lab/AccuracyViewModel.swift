import EdgeKernel
import EdgeKernelCoreKit
import EdgeKernelLab
import Foundation
import Observation

/// Ask MMLU questions one at a time; the letter in each reply is the answer. Stops at the question count or the time cap.
@MainActor
@Observable
final class AccuracyViewModel {
    // shortcut: a fixed 30 minute cap, make it a setting if slow devices need more.
    private static let timeCapMs = 30.0 * 60 * 1000
    private static let maxTokens = 8

    var count = 10
    private(set) var running = false
    private(set) var status = ""
    private(set) var result: AccuracyResult?
    private(set) var report = ""
    private(set) var error = ""

    private let kernel: Kernel
    private let connector: any ChatCompletionConnector
    private let history: RunHistory
    private var task: Task<Void, Never>?

    init(connector: any ChatCompletionConnector, history: RunHistory) throws {
        self.connector = connector
        self.history = history
        kernel = try Kernel.builder().withChatCompletion(connector).build()
    }

    func stop() { task?.cancel() }

    func run() {
        guard !running else { return }
        running = true
        result = nil
        report = ""
        error = ""
        status = "Loading model…"
        task = Task {
            defer { running = false }
            do {
                let r = try await measure()
                let now = Date()
                report = try LabReports.accuracy(r, device: Device.snapshot(), model: try connector.fetchModelInfo().modelId, backend: "AUTO", timestamp: now)
                do {
                    _ = try history.save(kind: "accuracy", timestamp: Int64(now.timeIntervalSince1970 * 1000), headline: "\(r.correct)/\(r.answered) correct", report: report)
                } catch {
                    result = r
                    status = "Done, but saving failed: \(error.localizedDescription)"
                    return
                }
                result = r
                status = r.timedOut ? "Stopped at the time cap" : "Done"
            } catch is CancellationError {
                status = "Stopped"
            } catch {
                self.error = "Error: \(error.localizedDescription)"
                status = ""
            }
        }
    }

    private func measure() async throws -> AccuracyResult {
        guard let url = Bundle.main.url(forResource: "mmlu_subset", withExtension: "json") else {
            throw LabError.missing("mmlu_subset.json is not in the app bundle")
        }
        let questions = Array(try Mmlu.parse(Data(contentsOf: url)).prefix(count))
        var answers: [Answer] = []
        let clock = ContinuousClock()
        let start = clock.now
        var timedOut = false
        for (i, q) in questions.enumerated() {
            try Task.checkCancellation()
            if ms(clock.now - start) > Self.timeCapMs { timedOut = true; break }
            status = "Question \(i + 1)/\(questions.count)…"
            let reply = try await askOnce(kernel, Mmlu.prompt(q), maxTokens: Self.maxTokens)
            answers.append(Answer(question: q, reply: reply, predicted: Mmlu.extractLetter(reply)))
            result = AccuracyResult(answers: answers, total: questions.count, elapsedMs: ms(clock.now - start), timedOut: false)
        }
        return AccuracyResult(answers: answers, total: questions.count, elapsedMs: ms(clock.now - start), timedOut: timedOut)
    }
}

enum LabError: LocalizedError {
    case missing(String)
    var errorDescription: String? { if case .missing(let m) = self { m } else { nil } }
}

func ms(_ d: Duration) -> Double { Double(d.components.seconds) * 1000 + Double(d.components.attoseconds) / 1e15 }

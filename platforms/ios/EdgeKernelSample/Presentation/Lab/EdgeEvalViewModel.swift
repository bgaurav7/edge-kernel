import EdgeKernel
import EdgeKernelCoreKit
import EdgeKernelLab
import Foundation
import Observation

/// EdgeMMEval text, image and audio rows run one at a time. The dataset is staged by hand under `dir`.
@MainActor
@Observable
final class EdgeEvalViewModel {
    // shortcut: 64 tokens is enough for the references (words and short sentences); long outputs are core tests.
    private static let maxTokens = 64

    var limit = 10
    private(set) var running = false
    private(set) var status = ""
    private(set) var result: EvalResult?
    private(set) var report = ""
    private(set) var error = ""

    private let kernel: Kernel
    private let connector: any ChatCompletionConnector
    private let dir: URL
    private let history: RunHistory
    private var task: Task<Void, Never>?
    private var metadata: URL { dir.appendingPathComponent("metadata.jsonl") }

    init(connector: any ChatCompletionConnector, dir: URL, history: RunHistory) throws {
        self.connector = connector
        self.dir = dir
        self.history = history
        kernel = try Kernel.builder().withChatCompletion(connector).build()
        if !FileManager.default.fileExists(atPath: metadata.path) { error = missingMessage }
    }

    private var missingMessage: String {
        "EdgeMMEval is not on this device. Copy edge-mmeval/data/test/ (metadata.jsonl, images/, audio/) to \(dir.path)"
    }

    func stop() { task?.cancel() }

    func run() {
        guard !running else { return }
        guard FileManager.default.fileExists(atPath: metadata.path) else { error = missingMessage; return }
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
                report = try LabReports.edgeEval(r, device: Device.snapshot(), model: try connector.fetchModelInfo().modelId, backend: "AUTO", timestamp: now)
                do {
                    _ = try history.save(kind: "edgemmeval", timestamp: Int64(now.timeIntervalSince1970 * 1000), headline: "\(r.passed)/\(r.outcomes.count) passed", report: report)
                } catch {
                    result = r
                    status = "Done, but saving failed: \(error.localizedDescription)"
                    return
                }
                result = r
                status = "Done"
            } catch is CancellationError {
                status = "Stopped"
            } catch {
                self.error = "Error: \(error.localizedDescription)"
                status = ""
            }
        }
    }

    private func measure() async throws -> EvalResult {
        let all = EdgeEval.parse(try String(contentsOf: metadata, encoding: .utf8))
        // Spread the limit over the modalities so a short run still touches text, image and audio.
        var groups: [[EvalSample]] = []
        for m in ["text", "image", "audio"] { groups.append(all.filter { $0.modality == m }) }
        let picked = Array((0..<limit).flatMap { i in groups.compactMap { i < $0.count ? $0[i] : nil } }.prefix(limit))
        var outcomes: [EvalOutcome] = []
        let clock = ContinuousClock()
        let start = clock.now
        for (i, s) in picked.enumerated() {
            try Task.checkCancellation()
            status = "\(s.testId) (\(i + 1)/\(picked.count))…"
            let output: String
            do {
                if let name = s.file, EdgeEval.resolveFile(dir: dir, fileName: name) == nil {
                    throw LabError.missing("unsafe or oversized file: \(name)")
                }
                output = try await askOnce(kernel, s.prompt, maxTokens: Self.maxTokens) { agent in
                    guard let name = s.file,
                          let url = EdgeEval.resolveFile(dir: dir, fileName: name),
                          let data = try? Data(contentsOf: url) else { return }
                    if s.modality == "image" {
                        agent.history.addUserImage(imageData: data, mimeType: name.hasSuffix(".png") ? "image/png" : "image/jpeg")
                    } else if s.modality == "audio" {
                        agent.history.addUserAudio(audioData: data)
                    }
                }
            } catch is CancellationError {
                throw CancellationError()
            } catch {
                output = "__ERROR \(error.localizedDescription)"
            }
            outcomes.append(EvalOutcome(sample: s, output: output, score: EdgeEval.score(s, output)))
            result = EvalResult(outcomes: outcomes, elapsedMs: ms(clock.now - start))
        }
        return EvalResult(outcomes: outcomes, elapsedMs: ms(clock.now - start))
    }
}

import EdgeKernel
import EdgeKernelCoreKit
import EdgeKernelLab
import Foundation
import Observation

/// Warm up, then time N streamed generations: first token, total, tokens per second, memory.
@MainActor
@Observable
final class PerformanceViewModel {
    // shortcut: the cap keeps a run short on a phone; the model may stop sooner.
    private static let maxTokens = 128

    var iterations = 5
    var warmups = 1
    var longPrompt = false
    private(set) var running = false
    private(set) var status = ""
    private(set) var runs: [Run] = []
    private(set) var report: PerformanceReport?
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
        runs = []
        report = nil
        error = ""
        status = "Loading model…"
        task = Task {
            defer { running = false }
            do {
                report = try await measure()
                if let r = report, let json = try? r.toJSON() {
                    let sum = r.summary
                    do {
                        _ = try history.save(kind: "performance", timestamp: Int64(r.timestamp.timeIntervalSince1970 * 1000), headline: String(format: "%.1f tok/s, TTFT %.0f ms", sum.tokensPerSecMedian, sum.ttft.median), report: json)
                    } catch {
                        runs = report?.runs ?? runs
                        status = "Done, but saving failed: \(error.localizedDescription)"
                        return
                    }
                }
                runs = report?.runs ?? runs
                status = "Done"
            } catch is CancellationError {
                status = "Stopped"
            } catch {
                self.error = "Error: \(error.localizedDescription)"
                status = ""
            }
        }
    }

    private func measure() async throws -> PerformanceReport {
        let prompt = longPrompt ? Prompts.long : Prompts.short
        var device = Device.snapshot()
        for i in 1...(warmups + iterations) {
            let warmup = i <= warmups
            status = warmup ? "Warm-up \(i)/\(warmups)…" : "Run \(i - warmups)/\(iterations)…"
            runs.append(try await generate(prompt, warmup: warmup))
            try Task.checkCancellation()
        }
        device["thermal_end"] = Device.thermal()
        return PerformanceReport(
            device: device,
            model: try connector.fetchModelInfo().modelId,
            // shortcut: the sample connector is built with the AUTO accelerator; the backend that ran is not read back.
            backend: "AUTO",
            prompt: longPrompt ? "long" : "short",
            iterations: iterations, warmups: warmups, maxTokens: Self.maxTokens,
            runs: runs, timestamp: Date()
        )
    }

    private func generate(_ prompt: String, warmup: Bool) async throws -> Run {
        let options = AgentInvokeOptions(executionSettings: makeExecutionSettings(temperature: 0, maxTokens: Int32(Self.maxTokens)))
        let stream = try ChatCompletionAgent(kernel: kernel).invokeStreaming(userMessage: prompt, options: options)
        let clock = ContinuousClock()
        let start = clock.now
        let memBefore = Device.memoryMb()
        var tokenAtMs: [Double] = []
        // Each non-empty chunk counts as one token, as the old bench did.
        for try await chunk in stream where !chunk.text.isEmpty {
            tokenAtMs.append(Self.ms(clock.now - start))
        }
        return Run(tokenAtMs: tokenAtMs, totalMs: Self.ms(clock.now - start), memDeltaMb: Device.memoryMb() - memBefore, warmup: warmup)
    }

    private static func ms(_ d: Duration) -> Double {
        Double(d.components.seconds) * 1000 + Double(d.components.attoseconds) / 1e15
    }
}

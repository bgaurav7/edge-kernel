import EdgeKernel
import EdgeKernelCoreKit
import EdgeKernelLab
import Foundation
import Observation

/// The same short generation on CPU, GPU, NPU and AUTO. A backend that cannot run shows as unavailable, not as a failure.
@MainActor
@Observable
final class BackendsViewModel {
    // shortcut: 32 tokens keeps four loads short; Performance has the longer runs.
    private static let maxTokens = 32

    private(set) var running = false
    private(set) var status = ""
    private(set) var results: [BackendResult] = []
    private(set) var report = ""

    private let connectorFor: (AiAccelerator) -> any ChatCompletionConnector
    private let history: RunHistory
    private var task: Task<Void, Never>?

    init(connectorFor: @escaping (AiAccelerator) -> any ChatCompletionConnector, history: RunHistory) {
        self.connectorFor = connectorFor
        self.history = history
    }

    func stop() { task?.cancel() }

    func run() {
        guard !running else { return }
        running = true
        results = []
        report = ""
        status = "Starting…"
        task = Task {
            defer { running = false }
            do {
                var model = ""
                for backend in [AiAccelerator.cpu, .gpu, .npu, .auto] {
                    try Task.checkCancellation()
                    status = "\(Self.name(backend))…"
                    results.append(await measure(backend, model: &model))
                }
                let now = Date()
                report = try LabReports.backends(results, device: Device.snapshot(), model: model, timestamp: now)
                let headline = results.map { "\($0.backend) " + ($0.available ? String(format: "%.1f tok/s", $0.tokensPerSec) : "n/a") }.joined(separator: ", ")
                do {
                    _ = try history.save(kind: "backends", timestamp: Int64(now.timeIntervalSince1970 * 1000), headline: headline, report: report)
                } catch {
                    status = "Done, but saving failed: \(error.localizedDescription)"
                    return
                }
                status = "Done"
            } catch is CancellationError {
                status = "Stopped"
            } catch {
                status = "Error: \(error.localizedDescription)"
            }
        }
    }

    private func measure(_ backend: AiAccelerator, model: inout String) async -> BackendResult {
        let name = Self.name(backend)
        // The GPU and NPU delegates crash natively on the iOS simulator (a null dereference no catch can stop), so
        // they are reported as unavailable there. On a real iPhone they run; that is not verified yet.
        if Self.isSimulator, backend == .gpu || backend == .npu {
            return BackendResult(backend: name, available: false, error: "not supported on the iOS simulator")
        }
        do {
            let connector = connectorFor(backend)
            if model.isEmpty { model = try connector.fetchModelInfo().modelId }
            let kernel = try Kernel.builder().withChatCompletion(connector).build()
            let options = AgentInvokeOptions(executionSettings: makeExecutionSettings(temperature: 0, maxTokens: Int32(Self.maxTokens)))
            let stream = try ChatCompletionAgent(kernel: kernel).invokeStreaming(userMessage: Prompts.short, options: options)
            let clock = ContinuousClock()
            let start = clock.now
            var tokenAtMs: [Double] = []
            for try await chunk in stream where !chunk.text.isEmpty { tokenAtMs.append(ms(clock.now - start)) }
            let run = Run(tokenAtMs: tokenAtMs, totalMs: ms(clock.now - start), memDeltaMb: 0, warmup: false)
            return BackendResult(backend: name, available: true, ttftMs: run.ttftMs, tokensPerSec: run.tokensPerSec, tokens: run.tokens)
        } catch {
            return BackendResult(backend: name, available: false, error: error.localizedDescription)
        }
    }

    private static var isSimulator: Bool { ProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"] != nil }

    private static func name(_ a: AiAccelerator) -> String {
        switch a {
        case .cpu: "CPU"
        case .gpu: "GPU"
        case .npu: "NPU"
        default: "AUTO"
        }
    }
}

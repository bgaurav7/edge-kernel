import EdgeKernelLab
import SwiftUI

struct PerformanceView: View {
    @Bindable var viewModel: PerformanceViewModel

    var body: some View {
        Form {
            Section("Settings") {
                Picker("Iterations", selection: $viewModel.iterations) { ForEach([3, 5, 10], id: \.self) { Text("\($0)").tag($0) } }
                Picker("Warm-ups", selection: $viewModel.warmups) { ForEach([0, 1, 2], id: \.self) { Text("\($0)").tag($0) } }
                Picker("Prompt", selection: $viewModel.longPrompt) {
                    Text("Short").tag(false)
                    Text("Long").tag(true)
                }
                .pickerStyle(.segmented)
                if viewModel.running {
                    Button("Stop", role: .cancel, action: viewModel.stop)
                } else {
                    Button("Run benchmark", action: viewModel.run)
                }
            }
            if !viewModel.status.isEmpty { Section { Text(viewModel.status) } }
            if !viewModel.error.isEmpty { Section { Text(viewModel.error).foregroundStyle(.red) } }
            if !viewModel.runs.isEmpty { Section("Runs") { RunTable(runs: viewModel.runs) } }
            if let report = viewModel.report {
                Section("Summary (\(report.model), \(report.backend), \(report.prompt) prompt)") { SummaryRows(summary: report.summary) }
                Section("Device") {
                    ForEach(report.device.sorted(by: { $0.key < $1.key }), id: \.key) { Mono("\($0.key): \($0.value)") }
                }
                if let json = try? report.toJSON() {
                    Section { ShareLink("Share report (JSON)", item: json) }
                }
            }
        }
        .navigationTitle("Performance")
    }
}

private struct RunTable: View {
    let runs: [Run]

    var body: some View {
        Mono(" #    TTFT  Total  Tok Tok/s  MemΔ")
        ForEach(Array(runs.enumerated()), id: \.offset) { index, run in
            let label = run.warmup ? "W\(index + 1)" : "\(runs[...index].filter { !$0.warmup }.count)"
            Mono(String(format: "%2@ %6.0f %6.0f %4d %5.1f %5.1f", label as NSString, run.ttftMs, run.totalMs, run.tokens, run.tokensPerSec, run.memDeltaMb))
        }
    }
}

private struct SummaryRows: View {
    let summary: Summary

    var body: some View {
        Mono("            min  median     p95     max    mean")
        Mono(row("TTFT ms", summary.ttft))
        Mono(row("Total ms", summary.total))
        Mono(String(format: "Tok/s median %.1f", summary.tokensPerSecMedian))
        Mono(String(format: "Mem Δ max %.1f MB (%@)", summary.memDeltaMaxMb, (summary.memStable ? "stable" : "growing") as NSString))
    }

    private func row(_ label: String, _ s: Stats) -> String {
        String(format: "%@ %5.0f %7.0f %7.0f %7.0f %7.0f", label.padding(toLength: 9, withPad: " ", startingAt: 0) as NSString, s.min, s.median, s.p95, s.max, s.mean)
    }
}

private struct Mono: View {
    let text: String
    init(_ text: String) { self.text = text }

    var body: some View { Text(text).font(.system(.caption2, design: .monospaced)).lineLimit(1).minimumScaleFactor(0.7) }
}

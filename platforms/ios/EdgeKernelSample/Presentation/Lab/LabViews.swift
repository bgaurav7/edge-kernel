import EdgeKernelLab
import SwiftUI

struct Mono: View {
    let text: String
    init(_ text: String) { self.text = text }

    var body: some View { Text(text).font(.system(.caption2, design: .monospaced)).lineLimit(1).minimumScaleFactor(0.7) }
}

private func controls(running: Bool, label: String, run: @escaping () -> Void, stop: @escaping () -> Void) -> some View {
    Group {
        if running { Button("Stop", role: .cancel, action: stop) } else { Button(label, action: run) }
    }
}

struct BackendsView: View {
    @Bindable var viewModel: BackendsViewModel

    var body: some View {
        Form {
            Section {
                Text("Same short prompt, 32 tokens, on each backend. One that cannot run shows as unavailable.").font(.footnote)
                controls(running: viewModel.running, label: "Run backends", run: viewModel.run, stop: viewModel.stop)
            }
            if !viewModel.status.isEmpty { Section { Text(viewModel.status) } }
            if !viewModel.results.isEmpty {
                Section("Results") {
                    Mono("Backend      TTFT ms  Tok/s  Tok")
                    ForEach(viewModel.results, id: \.backend) { r in
                        Mono(r.available
                            ? String(format: "%@ %8.0f %6.1f %4d", r.backend.padding(toLength: 10, withPad: " ", startingAt: 0) as NSString, r.ttftMs, r.tokensPerSec, r.tokens)
                            : "\(r.backend.padding(toLength: 10, withPad: " ", startingAt: 0)) unavailable: \(r.error.prefix(80))")
                    }
                }
            }
            if !viewModel.report.isEmpty { Section { ShareLink("Share report (JSON)", item: viewModel.report) } }
        }
        .navigationTitle("Backends")
    }
}

struct AccuracyView: View {
    @Bindable var viewModel: AccuracyViewModel

    var body: some View {
        Form {
            Section {
                Picker("Questions", selection: $viewModel.count) { ForEach([10, 25, 100], id: \.self) { Text("\($0)").tag($0) } }
                controls(running: viewModel.running, label: "Run accuracy", run: viewModel.run, stop: viewModel.stop)
            }
            if !viewModel.status.isEmpty { Section { Text(viewModel.status) } }
            if !viewModel.error.isEmpty { Section { Text(viewModel.error).foregroundStyle(.red) } }
            if let r = viewModel.result {
                Section("Score") { Mono(String(format: "%d/%d correct (%.0f%%) in %.1f s", r.correct, r.answered, r.accuracy * 100, r.elapsedMs / 1000)) }
                Section("By subject") {
                    ForEach(r.bySubject.sorted(by: { $0.key < $1.key }), id: \.key) { Mono(String(format: "%@ %d/%d", $0.key.padding(toLength: 26, withPad: " ", startingAt: 0) as NSString, $0.value.correct, $0.value.asked)) }
                }
            }
            if !viewModel.report.isEmpty { Section { ShareLink("Share report (JSON)", item: viewModel.report) } }
        }
        .navigationTitle("Accuracy")
    }
}

struct EdgeEvalView: View {
    @Bindable var viewModel: EdgeEvalViewModel

    var body: some View {
        Form {
            Section {
                Picker("Samples", selection: $viewModel.limit) { ForEach([10, 25, 100], id: \.self) { Text("\($0)").tag($0) } }
                controls(running: viewModel.running, label: "Run EdgeMMEval", run: viewModel.run, stop: viewModel.stop)
            }
            if !viewModel.status.isEmpty { Section { Text(viewModel.status) } }
            if !viewModel.error.isEmpty { Section { Text(viewModel.error).foregroundStyle(.red) } }
            if let r = viewModel.result {
                Section("Result") {
                    Mono(String(format: "%d/%d passed (%.0f%%) in %.1f s", r.passed, r.outcomes.count, r.passRate * 100, r.elapsedMs / 1000))
                    ForEach(r.byModality.sorted(by: { $0.key < $1.key }), id: \.key) { Mono(String(format: "%@ %d/%d", $0.key.padding(toLength: 10, withPad: " ", startingAt: 0) as NSString, $0.value.correct, $0.value.asked)) }
                }
                Section("Samples") {
                    ForEach(r.outcomes, id: \.sample.testId) { o in
                        Mono(String(format: "%@ %@ %.2f %@", o.sample.testId.padding(toLength: 8, withPad: " ", startingAt: 0) as NSString, (o.score.passed ? "pass " : "FAIL ") as NSString, o.score.value, o.score.method as NSString))
                    }
                }
            }
            if !viewModel.report.isEmpty { Section { ShareLink("Share report (JSON)", item: viewModel.report) } }
        }
        .navigationTitle("EdgeMMEval")
    }
}

/// Past Lab runs on this device. Tap one to read its JSON, share it or delete it.
struct HistoryView: View {
    let history: RunHistory
    @State private var runs: [SavedRun] = []

    var body: some View {
        List {
            if runs.isEmpty {
                Text("No runs yet. Run Performance, Backends, Accuracy or EdgeMMEval and it appears here.")
            }
            ForEach(runs, id: \.name) { r in
                NavigationLink {
                    RunDetail(run: r) { history.delete(name: r.name); runs = history.list() }
                } label: {
                    VStack(alignment: .leading) {
                        Text("\(r.kind): \(r.headline)")
                        Text(Date(timeIntervalSince1970: Double(r.timestamp) / 1000).formatted()).font(.caption).foregroundStyle(.secondary)
                    }
                }
            }
        }
        .navigationTitle("History")
        .onAppear { runs = history.list() }
    }
}

private struct RunDetail: View {
    let run: SavedRun
    let onDelete: () -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("\(run.kind): \(run.headline)")
                ShareLink("Share report (JSON)", item: run.json)
                Button("Delete", role: .destructive) { onDelete(); dismiss() }
                Text(run.json).font(.system(.caption2, design: .monospaced))
            }
            .padding()
        }
        .navigationTitle(run.kind)
    }
}

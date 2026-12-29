import SwiftUI

/// The Lab list: each entry is a measurement screen.
struct LabView: View {
    let container: AppContainer

    var body: some View {
        NavigationStack {
            List {
                entry("Performance", "Time to first token, tokens per second, memory") { PerformanceView(viewModel: container.performanceViewModel) }
                entry("Backends", "The same run on CPU, GPU, NPU and AUTO") { BackendsView(viewModel: container.backendsViewModel) }
                entry("Accuracy", "MMLU questions: score, time, by subject") { AccuracyView(viewModel: container.accuracyViewModel) }
                entry("EdgeMMEval", "Text, image and audio samples with pass rates") { EdgeEvalView(viewModel: container.edgeEvalViewModel) }
                entry("History", "Past runs on this device") { HistoryView(history: container.history) }
            }
            .navigationTitle("Lab")
        }
    }

    private func entry<D: View>(_ title: String, _ blurb: String, @ViewBuilder destination: @escaping () -> D) -> some View {
        NavigationLink(destination: destination) {
            VStack(alignment: .leading) {
                Text(title)
                Text(blurb).font(.caption).foregroundStyle(.secondary)
            }
        }
    }
}

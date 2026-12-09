import SwiftUI

/// Device measurements. Performance is built; Backends and Accuracy come next.
struct LabView: View {
    let container: AppContainer

    var body: some View {
        NavigationStack {
            List {
                NavigationLink {
                    PerformanceView(viewModel: container.performanceViewModel)
                } label: {
                    VStack(alignment: .leading) {
                        Text("Performance")
                        Text("Time to first token, tokens per second, memory")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                ForEach(["Backends", "Accuracy"], id: \.self) { name in
                    VStack(alignment: .leading) {
                        Text(name)
                        Text("Not available yet")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .navigationTitle("Lab")
        }
    }
}

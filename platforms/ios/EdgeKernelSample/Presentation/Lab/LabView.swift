import SwiftUI

/// Device measurements. The screens listed here are not built yet.
struct LabView: View {
    var body: some View {
        NavigationStack {
            List(["Performance", "Backends", "Accuracy"], id: \.self) { name in
                VStack(alignment: .leading) {
                    Text(name)
                    Text("Not available yet")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Lab")
        }
    }
}

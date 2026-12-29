import SwiftUI

/// The model plans tool steps as JSON; the app checks the plan, then runs the steps in order.
struct PlannerView: View {
    @Bindable var viewModel: PlannerViewModel

    var body: some View {
        Form {
            Section("Goal") {
                TextField("Goal", text: $viewModel.goal, axis: .vertical)
                Button(viewModel.running ? "Planning…" : "Plan and run", action: viewModel.run)
                    .disabled(viewModel.running)
            }
            if !viewModel.output.isEmpty {
                Section("Result") { Text(viewModel.output) }
            }
        }
        .navigationTitle("Planner")
    }
}

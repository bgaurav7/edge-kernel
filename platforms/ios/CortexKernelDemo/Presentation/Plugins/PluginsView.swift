import CortexKernel
import SwiftUI

struct PluginsView: View {
    @Bindable var viewModel: PluginsViewModel

    var body: some View {
        NavigationStack {
            Group {
                if viewModel.plugins.isEmpty {
                    ContentUnavailableView(
                        "No Plugins",
                        systemImage: "puzzlepiece",
                        description: Text("Register plugins via KernelBuilder.addPlugin(_:)")
                    )
                } else {
                    List {
                        ForEach(viewModel.plugins, id: \.name) { plugin in
                            PluginSection(plugin: plugin, viewModel: viewModel)
                        }
                    }
                    .listStyle(.insetGrouped)
                }
            }
            .navigationTitle("Plugins")
        }
    }
}

// MARK: - Plugin section

private struct PluginSection: View {
    let plugin: Plugin
    @Bindable var viewModel: PluginsViewModel
    @State private var isExpanded = true

    var body: some View {
        Section(isExpanded: $isExpanded) {
            ForEach(Array(plugin.functions.values), id: \.metadata.name) { fn in
                FunctionRow(fn: fn, plugin: plugin, viewModel: viewModel)
            }
        } header: {
            VStack(alignment: .leading, spacing: 2) {
                Text(plugin.name).font(.headline)
                if !plugin.description.isEmpty {
                    Text(plugin.description).font(.caption).foregroundStyle(.secondary)
                }
            }
            .padding(.vertical, 4)
        }
    }
}

// MARK: - Function row + inline invocation

private struct FunctionRow: View {
    let fn: KernelFunctionDefinition
    let plugin: Plugin
    @Bindable var viewModel: PluginsViewModel

    private var isSelected: Bool {
        viewModel.selectedPluginName == plugin.name &&
        viewModel.selectedFunctionName == fn.metadata.name
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button {
                if isSelected { viewModel.clearSelection() }
                else { viewModel.selectFunction(pluginName: plugin.name, functionName: fn.metadata.name) }
            } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(fn.metadata.name)
                            .font(.subheadline.bold())
                            .foregroundStyle(.primary)
                        if !fn.metadata.description.isEmpty {
                            Text(fn.metadata.description)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    Spacer()
                    Image(systemName: isSelected ? "chevron.up" : "chevron.down")
                        .foregroundStyle(.secondary)
                        .font(.caption)
                }
            }
            .buttonStyle(.plain)

            if isSelected {
                InvocationPanel(viewModel: viewModel)
                    .transition(.opacity.combined(with: .move(edge: .top)))
            }
        }
        .animation(.easeInOut(duration: 0.2), value: isSelected)
    }
}

// MARK: - Invocation panel

private struct InvocationPanel: View {
    @Bindable var viewModel: PluginsViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            // Argument inputs
            ForEach(Array(viewModel.argumentValues.keys.sorted()), id: \.self) { key in
                TextField(key, text: Binding(
                    get: { viewModel.argumentValues[key] ?? "" },
                    set: { viewModel.setArgument(key, value: $0) }
                ))
                .textFieldStyle(.roundedBorder)
                .font(.callout)
            }

            Button("Invoke") { viewModel.invoke() }
                .buttonStyle(.borderedProminent)
                .controlSize(.small)

            // Result
            if let result = viewModel.lastResult {
                let isError: Bool
                let text: String
                switch result {
                case .success(let v):
                    isError = false; text = v
                case .failure(let msg):
                    isError = true; text = msg
                }

                VStack(alignment: .leading, spacing: 4) {
                    Text("Result — \(viewModel.lastInvoked ?? "")")
                        .font(.caption2)
                        .foregroundStyle(isError ? .red : .secondary)
                    Text(text)
                        .font(.caption.monospaced())
                        .foregroundStyle(isError ? .red : .primary)
                        .padding(8)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(
                            RoundedRectangle(cornerRadius: 6)
                                .fill(isError
                                    ? Color.red.opacity(0.08)
                                    : Color(.secondarySystemBackground))
                        )
                }
            }
        }
        .padding(.top, 4)
    }
}

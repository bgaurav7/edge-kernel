import SwiftUI

struct InfoView: View {
    @Bindable var viewModel: InfoViewModel

    var body: some View {
        NavigationStack {
            List {
                Section("Connector") {
                    LabeledContent("Type", value: viewModel.connectorName)
                    LabeledContent("Model ID", value: viewModel.modelId)
                    LabeledContent("Turns", value: "\(viewModel.turnCount)")
                }

                Section("SDK") {
                    LabeledContent("Phase", value: "1–4 — Kernel, Agent, Templates, Plugins")
                    LabeledContent("Components") {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("CortexKernel")
                            Text("ChatCompletionAgent")
                            Text("KernelPromptTemplate")
                            Text("PluginRegistry")
                        }
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    }
                }

                if let error = viewModel.pluginError {
                    Section {
                        Text(error)
                            .font(.caption)
                            .foregroundStyle(.red)
                    }
                }

                Section {
                    if viewModel.plugins.isEmpty {
                        Text("No plugins registered.")
                            .foregroundStyle(.secondary)
                    } else {
                        ForEach(viewModel.plugins) { plugin in
                            PluginInfoSection(plugin: plugin, viewModel: viewModel)
                        }
                    }
                } header: {
                    Text("Plugins")
                } footer: {
                    Text("Enable plugins and manually invoke functions.")
                }
            }
            .navigationTitle("Info")
        }
    }
}

private struct PluginInfoSection: View {
    let plugin: PluginSummary
    @Bindable var viewModel: InfoViewModel
    @State private var isExpanded = false

    var body: some View {
        DisclosureGroup(isExpanded: $isExpanded) {
            ForEach(plugin.functions) { fn in
                FunctionInfoRow(fn: fn, plugin: plugin, viewModel: viewModel)
            }
        } label: {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(plugin.name).font(.headline)
                    if !plugin.description.isEmpty {
                        Text(plugin.description)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
                Spacer()
                Toggle("", isOn: Binding(
                    get: { plugin.isEnabled },
                    set: { viewModel.setPluginEnabled(pluginName: plugin.name, enabled: $0) }
                ))
                .labelsHidden()
            }
        }
    }
}

private struct FunctionInfoRow: View {
    let fn: FunctionSummary
    let plugin: PluginSummary
    @Bindable var viewModel: InfoViewModel

    private var isSelected: Bool {
        viewModel.selectedPluginName == plugin.name &&
        viewModel.selectedFunctionName == fn.name
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button {
                if isSelected { viewModel.clearSelection() }
                else { viewModel.selectFunction(pluginName: plugin.name, functionName: fn.name) }
            } label: {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(fn.name)
                            .font(.subheadline.bold())
                            .foregroundStyle(.primary)
                        if !fn.description.isEmpty {
                            Text(fn.description)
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
            .disabled(!plugin.isEnabled)

            if isSelected, plugin.isEnabled {
                VStack(alignment: .leading, spacing: 10) {
                    ForEach(fn.parameters, id: \.name) { param in
                        TextField(param.name, text: Binding(
                            get: { viewModel.argumentValues[param.name] ?? "" },
                            set: { viewModel.setArgument(param.name, value: $0) }
                        ))
                        .textFieldStyle(.roundedBorder)
                        .font(.callout)
                    }

                    Button(viewModel.isInvoking ? "Invoking…" : "Invoke") {
                        Task { await viewModel.invoke() }
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.small)
                    .disabled(viewModel.isInvoking)

                    if let result = viewModel.lastResult {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Result — \(viewModel.lastInvoked ?? "")")
                                .font(.caption2)
                                .foregroundStyle(result.success ? Color.secondary : Color.red)
                            Text(result.value ?? result.errorMessage ?? "")
                                .font(.caption.monospaced())
                                .foregroundStyle(result.success ? Color.primary : Color.red)
                                .padding(8)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .background(
                                    RoundedRectangle(cornerRadius: 6)
                                        .fill(result.success
                                            ? Color(.secondarySystemBackground)
                                            : Color.red.opacity(0.08))
                                )
                        }
                    }
                }
                .padding(.top, 4)
            }
        }
        .animation(.easeInOut(duration: 0.2), value: isSelected)
    }
}

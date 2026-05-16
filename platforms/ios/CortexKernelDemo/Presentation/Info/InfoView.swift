import SwiftUI

struct InfoView: View {
    @Bindable var viewModel: InfoViewModel

    var body: some View {
        NavigationStack {
            List {
                Section("Model") {
                    let model = viewModel.modelInfo
                    LabeledContent("Connector", value: model.connectorName)
                    LabeledContent("Model", value: model.modelName)
                    LabeledContent("ID", value: model.modelId)
                    LabeledContent("Family", value: model.modelFamily)
                    LabeledContent("Backend", value: model.backend)
                    LabeledContent("Context", value: "\(model.contextWindow) tokens")
                    LabeledContent("Modalities", value: model.supportedModalities.joined(separator: ", "))
                    LabeledContent("Turns", value: "\(model.turnCount)")
                }

                if let diag = viewModel.diagnostics {
                    Section("Token usage") {
                        LabeledContent("Prompt", value: "\(diag.promptTokens)")
                        LabeledContent("Completion", value: "\(diag.completionTokens)")
                        LabeledContent("Total", value: "\(diag.totalTokens)")
                    }
                    Section("Execution") {
                        LabeledContent("Duration", value: "\(diag.executionMs) ms")
                    }
                    if let thinking = diag.thinkingContent {
                        Section("Thinking") {
                            Text(thinking)
                                .font(.caption)
                        }
                    }
                    if !diag.toolCalls.isEmpty {
                        Section("Last tool calls") {
                            ForEach(diag.toolCalls, id: \.id) { call in
                                VStack(alignment: .leading, spacing: 4) {
                                    Text("\(call.pluginName).\(call.functionName)")
                                        .font(.caption.weight(.semibold))
                                    Text("\(call.success ? "success" : "failure") · \(call.durationMs) ms")
                                        .font(.caption2)
                                    Text(call.result)
                                        .font(.caption2.monospaced())
                                }
                            }
                        }
                    }
                }

                Section("SDK") {
                    LabeledContent("Phase", value: "1–7 — through Diagnostics")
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
                    Text("Plugin toggles for chat are in Settings. Invoke functions here for testing.")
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
                Image(systemName: plugin.isEnabled ? "checkmark.circle" : "xmark.circle")
                    .foregroundStyle(plugin.isEnabled ? .green : .secondary)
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

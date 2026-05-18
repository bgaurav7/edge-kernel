import SwiftUI
import CortexKernel
import CortexKernelCore

struct InfoView: View {
    @Bindable var viewModel: InfoViewModel

    var body: some View {
        NavigationStack {
            List {
                Section("Model") {
                    let model = viewModel.modelInfo
                    LabeledContent("ID", value: model.modelId)
                    LabeledContent("Name", value: model.displayName ?? model.modelId)
                    LabeledContent("Connector", value: model.attributes["connector_name"] ?? "Unknown")
                    LabeledContent("Family", value: model.attributes["model_family"] ?? "N/A")
                    LabeledContent("Backend", value: model.attributes["backend"] ?? "N/A")
                    LabeledContent("Context", value: "\(model.attributes["context_window"] ?? "Unknown") tokens")
                    LabeledContent("Modalities", value: model.attributes["supported_modalities"] ?? "text")
                }

                if let diag = viewModel.diagnostics {
                    if let usage = diag.usage {
                        Section("Token usage") {
                            LabeledContent("Prompt", value: "\(usage.promptTokens)")
                            LabeledContent("Completion", value: "\(usage.completionTokens)")
                            LabeledContent("Total", value: "\(usage.totalTokens)")
                        }
                    }
                    if let timings = diag.timings {
                        Section("Execution") {
                            LabeledContent("Duration", value: "\(timings.totalMs) ms")
                        }
                    }
                    if let thinking = diag.thinking {
                        Section("Thinking") {
                            Text(thinking)
                                .font(.caption)
                        }
                    }
                    if !diag.toolCalls.isEmpty {
                        Section("Last tool calls") {
                            ForEach(diag.toolCalls, id: \.call.id) { record in
                                let plugin = record.call.name.split(separator: ".").first.map(String.init) ?? ""
                                let function = record.call.name.split(separator: ".").dropFirst().joined(separator: ".")
                                let label = function.isEmpty ? record.call.name : "\(plugin).\(function)"
                                let ok = !record.result.hasPrefix("Error:")
                                VStack(alignment: .leading, spacing: 4) {
                                    Text("\(label) — \(ok ? "ok" : "failed") (0 ms)")
                                        .font(.caption.weight(.semibold))
                                    Text(record.result)
                                        .font(.caption2.monospaced())
                                }
                            }
                        }
                    }
                }

                Section("Embedding") {
                    TextField("Sample text", text: $viewModel.embeddingSampleText)
                    Button(viewModel.isGeneratingEmbedding ? "Generating…" : "Generate embedding") {
                        Task { await viewModel.generateEmbedding() }
                    }
                    .disabled(viewModel.isGeneratingEmbedding)
                    if let err = viewModel.embeddingError {
                        Text(err).font(.caption).foregroundStyle(.red)
                    }
                    if let preview = viewModel.embeddingPreview {
                        Text(preview).font(.caption.monospaced())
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

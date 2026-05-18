import CortexKernel

import CortexKernelCore

import SwiftUI

struct SettingsView: View {
    @Bindable var viewModel: SettingsViewModel
    @State private var draft = ""
    @State private var showConfirmation = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Toggle("Token-by-token streaming", isOn: Binding(
                        get: { viewModel.isStreamingEnabled },
                        set: { viewModel.setStreamingEnabled($0) }
                    ))
                    Stepper(
                        "Max tool iterations: \(viewModel.maxToolIterations)",
                        value: Binding(
                            get: { viewModel.maxToolIterations },
                            set: { viewModel.setMaxToolIterations($0) }
                        ),
                        in: 1...20
                    )
                    Toggle("Show thinking in chat", isOn: Binding(
                        get: { viewModel.showThinking },
                        set: { viewModel.setShowThinking($0) }
                    ))
                    Toggle("Show diagnostics on Info", isOn: Binding(
                        get: { viewModel.showDiagnostics },
                        set: { viewModel.setShowDiagnostics($0) }
                    ))
                } header: {
                    Text("Execution")
                }

                Section {
                    Toggle("Structured Output (JSON Mode)", isOn: Binding(
                        get: { viewModel.isJsonModeEnabled && viewModel.modelInfo.supportsStructuredOutput() },
                        set: { viewModel.setJsonModeEnabled($0) }
                    ))
                    .disabled(!viewModel.modelInfo.supportsStructuredOutput())

                    Picker("Tool Choice", selection: Binding(
                        get: { viewModel.toolChoiceMode },
                        set: { viewModel.setToolChoiceMode($0) }
                    )) {
                        ForEach(ToolChoiceMode.allCases, id: \.self) { mode in
                            Text(String(describing: mode).uppercased()).tag(mode)
                        }
                    }
                    .disabled(!viewModel.modelInfo.supportsToolCalling())
                } header: {
                    Text("Advanced Inference")
                }

                Section {
                    ForEach(viewModel.plugins) { plugin in
                        Toggle(plugin.name, isOn: Binding(
                            get: { plugin.isEnabled },
                            set: { viewModel.setPluginEnabled(plugin.name, enabled: $0) }
                        ))
                    }
                } header: {
                    Text("Plugins")
                } footer: {
                    Text("Disabled plugins are excluded from automatic tool calling in chat.")
                }

                Section {
                    MemoryContextSection(viewModel: viewModel)
                } header: {
                    Text("Memory (demo)")
                } footer: {
                    Text("Persist a user context note and recall it into system instructions. Uses CortexKernelMemory for a smoke greet.")
                }

                Section {
                    TextEditor(text: $draft)
                        .frame(minHeight: 120)
                } header: {
                    Text("System Instructions")
                } footer: {
                    Text("Defines the assistant persona. Applying clears chat history.")
                }

                Section {
                    Button("Apply & Reset Chat") {
                        viewModel.apply(draft)
                        showConfirmation = true
                    }
                }

                Section {
                    Picker("Template", selection: Binding(
                        get: { viewModel.selectedTemplate?.templateId ?? "none" },
                        set: { id in
                            if id == "none" {
                                viewModel.onSelectTemplate(nil)
                            } else if let match = viewModel.templates.first(where: { $0.templateId == id }) {
                                viewModel.onSelectTemplate(match)
                            }
                        }
                    )) {
                        Text("None").tag("none")
                        ForEach(viewModel.templates) { tmpl in
                            Text(tmpl.name).tag(tmpl.templateId)
                        }
                    }

                    if let active = viewModel.activeTemplate {
                        Text("Active for chat: \(active.name)")
                            .font(.caption)
                            .foregroundStyle(.tint)
                    }
                } header: {
                    Text("Prompt Templates")
                } footer: {
                    Text("Pick a template, edit variables, apply for chat, or send the rendered prompt directly.")
                }

                if let error = viewModel.templateError {
                    Section {
                        Text(error)
                            .foregroundStyle(.red)
                            .font(.caption)
                    }
                }

                if let template = viewModel.selectedTemplate {
                    Section("Variables") {
                        ForEach(template.variableNames, id: \.self) { key in
                            if key == "text" || key == "code" {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(key)
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                    TextEditor(text: Binding(
                                        get: { viewModel.templateVariables[key] ?? "" },
                                        set: { viewModel.setVariable(key, value: $0) }
                                    ))
                                    .frame(minHeight: 80)
                                }
                            } else {
                                TextField(key, text: Binding(
                                    get: { viewModel.templateVariables[key] ?? "" },
                                    set: { viewModel.setVariable(key, value: $0) }
                                ))
                            }
                        }
                    }

                    if !viewModel.renderedPreview.isEmpty {
                        Section("Preview") {
                            Text(viewModel.renderedPreview)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }

                    Section {
                        Button("Apply Template") {
                            viewModel.applyTemplate()
                        }
                        .disabled(
                            viewModel.renderedPreview.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
                            viewModel.previewHasUnresolvedPlaceholders
                        )

                        Button("Send as Prompt →") {
                            Task { await viewModel.sendTemplatePrompt() }
                        }
                        .disabled(
                            viewModel.renderedPreview.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ||
                            viewModel.previewHasUnresolvedPlaceholders
                        )

                        if viewModel.showTemplateAppliedConfirmation {
                            Text("Template applied. Chat messages will use this template.")
                                .font(.caption)
                                .foregroundStyle(.green)
                        }

                        Button("Clear Template", role: .destructive) {
                            viewModel.onSelectTemplate(nil)
                        }
                    }
                }
            }
            .navigationTitle("Settings")
            .onAppear {
                viewModel.loadInstructions()
                draft = viewModel.instructions
            }
            .alert("Instructions Applied", isPresented: $showConfirmation) {
                Button("OK", role: .cancel) {}
            } message: {
                Text("System instructions updated. Chat history cleared.")
            }
        }
    }
}

private struct MemoryContextSection: View {
    @Bindable var viewModel: SettingsViewModel
    @State private var contextDraft = ""

    var body: some View {
        TextField("User context", text: $contextDraft, axis: .vertical)
            .lineLimit(2...6)
            .onAppear { contextDraft = viewModel.savedUserContext }
        HStack {
            Button("Save") { viewModel.saveUserContext(contextDraft) }
            Button("Recall") { viewModel.recallUserContext() }
        }
        if let status = viewModel.memoryStatusMessage {
            Text(status).font(.caption).foregroundStyle(.secondary)
        }
    }
}

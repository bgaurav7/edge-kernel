import CortexKernel
import SwiftUI

struct SettingsView: View {
    @Bindable var viewModel: SettingsViewModel
    @State private var draft = ""
    @State private var showConfirmation = false

    var body: some View {
        NavigationStack {
            Form {
                // ── System Instructions ──────────────────────────────────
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

                // ── Prompt Templates ─────────────────────────────────────
                Section {
                    Picker("Template", selection: Binding(
                        get: { viewModel.selectedTemplate?.name ?? "None" },
                        set: { name in
                            let match = viewModel.templates.first { $0.name == name }
                            viewModel.selectTemplate(match)
                        }
                    )) {
                        Text("None").tag("None")
                        ForEach(viewModel.templates, id: \.name) { tmpl in
                            Text(tmpl.name).tag(tmpl.name)
                        }
                    }
                } header: {
                    Text("Prompt Templates")
                } footer: {
                    Text("Pick a template, fill variables, then send to chat.")
                }

                // Variable editor
                if let template = viewModel.selectedTemplate {
                    Section("Variables") {
                        ForEach(template.variables, id: \.self) { key in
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

                    // Rendered preview
                    if !viewModel.renderedPreview.isEmpty {
                        Section("Preview") {
                            Text(viewModel.renderedPreview)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }

                    Section {
                        Button("Send as Prompt →") {
                            Task { await viewModel.sendTemplatePrompt() }
                        }
                        .disabled(viewModel.renderedPreview.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)

                        if viewModel.showTemplateSentConfirmation {
                            Text("Prompt sent to chat.")
                                .font(.caption)
                                .foregroundStyle(.green)
                        }

                        Button("Clear Template", role: .destructive) {
                            viewModel.selectTemplate(nil)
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

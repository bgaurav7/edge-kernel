import SwiftUI
import CortexKernel

// MARK: - Stub connector

/// Simulated connector for Phase 2 demo. Returns canned replies after a short
/// delay so the UI can exercise loading state without a real LiteRT-LM model.
private final class StubConnector: ChatCompletionConnector {
    static let modelId = "stub-v1"

    private let replies = [
        "Hello! I'm a stub connector. Connect a real LiteRT-LM model to enable on-device AI.",
        "CortexKernel Phase 2 is working. ChatCompletionAgent is managing this conversation.",
        "Multi-turn history is active — I remember our previous messages within this session.",
        "This is a simulated response. Plug in a real ChatCompletionConnector for live inference.",
        "The kernel, service registry, and agent layer are all wired up correctly.",
    ]
    private var index = 0

    func runCompletion(
        messages: [ChatMessage],
        settings: ExecutionSettings
    ) throws -> [ChatMessageContent] {
        let reply = replies[index % replies.count]
        index += 1
        return [ChatMessageContent(content: reply, modelId: Self.modelId)]
    }
}

// MARK: - UI message model

struct ChatUiMessage: Identifiable {
    let id = UUID()
    let role: AuthorRole
    let text: String
    var isError: Bool = false
}

// MARK: - ViewModel

@Observable
final class ChatViewModel {
    static let defaultInstructions = "You are a helpful assistant."

    private let stub = StubConnector()
    private let kernel: CortexKernel
    private var agent: ChatCompletionAgent

    var messages: [ChatUiMessage] = []
    var isLoading = false
    var error: String? = nil
    var instructions = defaultInstructions

    init() {
        kernel = CortexKernel.builder().addConnector(stub).build()
        agent = ChatCompletionAgent(
            kernel: kernel,
            instructions: Self.defaultInstructions
        )
    }

    func send(_ text: String) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !isLoading else { return }

        messages.append(ChatUiMessage(role: .user, text: trimmed))
        isLoading = true
        error = nil

        Task.detached { [weak self] in
            guard let self else { return }
            // Simulate inference latency
            try? await Task.sleep(nanoseconds: 700_000_000)
            do {
                let response = try self.agent.invoke(trimmed)
                await MainActor.run {
                    self.messages.append(ChatUiMessage(role: .assistant, text: response.text))
                    self.isLoading = false
                }
            } catch {
                await MainActor.run {
                    self.messages.append(ChatUiMessage(
                        role: .assistant,
                        text: "Error: \(error.localizedDescription)",
                        isError: true
                    ))
                    self.error = error.localizedDescription
                    self.isLoading = false
                }
            }
        }
    }

    func clear() {
        agent = ChatCompletionAgent(kernel: kernel, instructions: instructions)
        messages = []
        error = nil
    }

    func applyInstructions(_ text: String) {
        instructions = text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            ? Self.defaultInstructions
            : text.trimmingCharacters(in: .whitespacesAndNewlines)
        clear()
    }

    var modelId: String { StubConnector.modelId }
    var turnCount: Int { messages.filter { $0.role == .assistant }.count }
}

// MARK: - Message bubble

private struct MessageBubble: View {
    let message: ChatUiMessage

    var body: some View {
        HStack {
            if message.role == .user { Spacer(minLength: 60) }
            Text(message.text)
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(bubbleColor)
                .foregroundStyle(foregroundColor)
                .clipShape(RoundedRectangle(cornerRadius: 18))
                .textSelection(.enabled)
            if message.role != .user { Spacer(minLength: 60) }
        }
    }

    private var bubbleColor: Color {
        if message.isError { return .red.opacity(0.15) }
        return message.role == .user ? Color.accentColor : Color(.systemGray5)
    }

    private var foregroundColor: Color {
        message.role == .user ? .white : .primary
    }
}

// MARK: - Typing indicator

private struct TypingIndicator: View {
    @State private var phase = 0

    var body: some View {
        HStack(spacing: 4) {
            ForEach(0..<3, id: \.self) { i in
                Circle()
                    .frame(width: 7, height: 7)
                    .opacity(phase == i ? 1 : 0.3)
            }
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 10)
        .background(Color(.systemGray5))
        .clipShape(RoundedRectangle(cornerRadius: 18))
        .frame(maxWidth: .infinity, alignment: .leading)
        .onAppear {
            Timer.scheduledTimer(withTimeInterval: 0.4, repeats: true) { _ in
                withAnimation(.easeInOut(duration: 0.2)) {
                    phase = (phase + 1) % 3
                }
            }
        }
    }
}

// MARK: - Chat tab

private struct ChatTab: View {
    let viewModel: ChatViewModel
    @State private var inputText = ""

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                messageList
                Divider()
                inputBar
            }
            .navigationTitle("CortexKernel")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .principal) {
                    HStack(spacing: 6) {
                        Image("Logo")
                            .resizable()
                            .scaledToFit()
                            .frame(width: 20, height: 20)
                        Text("CortexKernel")
                            .font(.headline)
                    }
                }
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Clear") { viewModel.clear() }
                        .disabled(viewModel.messages.isEmpty)
                }
            }
        }
    }

    private var messageList: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: 6) {
                    if viewModel.messages.isEmpty {
                        emptyState
                    }
                    ForEach(viewModel.messages) { msg in
                        MessageBubble(message: msg)
                            .id(msg.id)
                            .padding(.horizontal, 8)
                    }
                    if viewModel.isLoading {
                        TypingIndicator()
                            .padding(.horizontal, 16)
                            .id("typing")
                    }
                }
                .padding(.vertical, 8)
            }
            .onChange(of: viewModel.messages.count) { _, _ in
                withAnimation {
                    if viewModel.isLoading {
                        proxy.scrollTo("typing", anchor: .bottom)
                    } else if let last = viewModel.messages.last {
                        proxy.scrollTo(last.id, anchor: .bottom)
                    }
                }
            }
        }
    }

    private var emptyState: some View {
        VStack(spacing: 12) {
            Image(systemName: "bubble.left.and.bubble.right")
                .font(.system(size: 40))
                .foregroundStyle(.secondary)
            Text("Start a conversation")
                .font(.headline)
                .foregroundStyle(.secondary)
            Text("Type a message below to chat with the agent.")
                .font(.subheadline)
                .foregroundStyle(.tertiary)
                .multilineTextAlignment(.center)
        }
        .padding(.top, 80)
        .padding(.horizontal)
    }

    private var inputBar: some View {
        HStack(alignment: .bottom, spacing: 8) {
            TextField("Message…", text: $inputText, axis: .vertical)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Color(.systemGray6))
                .clipShape(RoundedRectangle(cornerRadius: 20))
                .lineLimit(1...5)

            Button(action: sendMessage) {
                Image(systemName: "arrow.up.circle.fill")
                    .font(.system(size: 32))
                    .foregroundStyle(sendEnabled ? Color.accentColor : Color.secondary)
            }
            .disabled(!sendEnabled)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
    }

    private var sendEnabled: Bool {
        !inputText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && !viewModel.isLoading
    }

    private func sendMessage() {
        let text = inputText
        inputText = ""
        viewModel.send(text)
    }
}

// MARK: - Settings tab

private struct SettingsTab: View {
    let viewModel: ChatViewModel
    @State private var draft = ""
    @State private var showConfirmation = false

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextEditor(text: $draft)
                        .frame(minHeight: 120)
                } header: {
                    Text("System Instructions")
                } footer: {
                    Text("Defines the assistant's persona. Applied immediately — chat history is cleared.")
                }

                Section {
                    Button("Apply & Reset Chat") {
                        viewModel.applyInstructions(draft)
                        showConfirmation = true
                    }
                    .tint(.accentColor)
                }
            }
            .navigationTitle("Settings")
            .onAppear { draft = viewModel.instructions }
            .alert("Instructions Applied", isPresented: $showConfirmation) {
                Button("OK", role: .cancel) {}
            } message: {
                Text("System instructions updated. Chat history cleared.")
            }
        }
    }
}

// MARK: - Info tab

private struct InfoTab: View {
    let viewModel: ChatViewModel

    var body: some View {
        NavigationStack {
            List {
                Section("Connector") {
                    LabeledContent("Type", value: "StubConnector (demo)")
                    LabeledContent("Model ID", value: viewModel.modelId)
                    LabeledContent("Turns", value: "\(viewModel.turnCount)")
                }

                Section("SDK") {
                    LabeledContent("Phase", value: "2 — ChatCompletionAgent")
                    LabeledContent("Components") {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("CortexKernel")
                            Text("ServiceRegistry")
                            Text("ChatHistory")
                            Text("ChatCompletionAgent")
                        }
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    }
                }

                Section("Architecture") {
                    Text("Sample UI → ChatViewModel → ChatCompletionAgent → ChatHistory → CortexKernel → ServiceRegistry → ChatCompletionConnector → cortexkernel-core → LiteRT-LM")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Info")
        }
    }
}

// MARK: - Root

struct ContentView: View {
    @State private var viewModel = ChatViewModel()

    var body: some View {
        TabView {
            ChatTab(viewModel: viewModel)
                .tabItem {
                    Label("Chat", systemImage: "bubble.left.and.bubble.right")
                }

            SettingsTab(viewModel: viewModel)
                .tabItem {
                    Label("Settings", systemImage: "gearshape")
                }

            InfoTab(viewModel: viewModel)
                .tabItem {
                    Label("Info", systemImage: "info.circle")
                }
        }
    }
}

#Preview {
    ContentView()
}

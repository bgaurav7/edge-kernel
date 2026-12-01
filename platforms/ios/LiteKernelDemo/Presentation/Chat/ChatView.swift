import SwiftUI

struct ChatView: View {
    @Bindable var viewModel: ChatViewModel
    @State private var showError = false

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                messageList
                ChatInputBar(
                    canSend: viewModel.canSend,
                    onSend: { viewModel.onIntent(.send($0)) },
                    onSendImage: { data, mime, prompt in viewModel.onIntent(.sendImage(data, mime, prompt)) },
                    onSendAudio: { data, mime, prompt in viewModel.onIntent(.sendAudio(data, mime, prompt)) },
                    onClear: { viewModel.onIntent(.clear) },
                    canStop: viewModel.canStop,
                    onStop: { viewModel.onIntent(.stopGeneration) }
                )
            }
            .navigationTitle("Chat")
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Clear") { viewModel.onIntent(.clear) }
                        .disabled(viewModel.messages.isEmpty)
                }
            }
            .onChange(of: viewModel.error) { _, newValue in
                showError = newValue != nil
            }
            .alert("Error", isPresented: $showError) {
                Button("OK") { viewModel.onIntent(.dismissError) }
            } message: {
                Text(viewModel.error ?? "")
            }
        }
    }

    @ViewBuilder
    private var messageList: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: 6) {
                    if viewModel.messages.isEmpty && !viewModel.isLoading {
                        emptyState
                    }
                    ForEach(viewModel.messages) { message in
                        MessageBubble(message: message)
                            .id(message.id)
                    }
                    // Show typing indicator only during non-streaming loading
                    if viewModel.isLoading && !viewModel.messages.contains(where: { $0.isStreaming }) {
                        TypingIndicator()
                            .id("typing")
                    }
                }
                .padding(.vertical, 8)
            }
            .onChange(of: viewModel.messages.count) { _, _ in scrollToBottom(proxy: proxy) }
            .onChange(of: viewModel.isLoading) { _, _ in scrollToBottom(proxy: proxy) }
            .onChange(of: viewModel.messages.last?.text) { _, _ in scrollToBottom(proxy: proxy) }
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

    private func scrollToBottom(proxy: ScrollViewProxy) {
        withAnimation {
            if viewModel.isLoading {
                proxy.scrollTo("typing", anchor: .bottom)
            } else if let last = viewModel.messages.last {
                proxy.scrollTo(last.id, anchor: .bottom)
            }
        }
    }
}

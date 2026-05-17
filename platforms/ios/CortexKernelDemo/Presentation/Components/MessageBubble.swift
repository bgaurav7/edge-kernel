import UIKit

import CortexKernel
import CortexKernelCore

import SwiftUI

struct MessageBubble: View {
    let message: ChatMessageUi

    var body: some View {
        VStack(alignment: message.role == .user ? .trailing : .leading, spacing: 6) {
            if message.role != .user, !message.toolCalls.isEmpty {
                ToolCallTimelineView(toolCalls: message.toolCalls)
            }
            if let thinking = message.thinkingContent {
                ThinkingCard(thinking: thinking)
            }
            if let imageData = message.imageData, let uiImage = UIImage(data: imageData) {
                Image(uiImage: uiImage)
                    .resizable()
                    .aspectRatio(contentMode: .fit)
                    .frame(maxWidth: 240, maxHeight: 320)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .padding(.bottom, 4)
            }
            HStack {
                if message.role == .user { Spacer(minLength: 60) }
                Text(displayText)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)
                    .background(bubbleColor)
                    .foregroundStyle(foregroundColor)
                    .clipShape(RoundedRectangle(cornerRadius: 18))
                    .textSelection(.enabled)
                if message.role != .user { Spacer(minLength: 60) }
            }
        }
    }

    private var displayText: String {
        guard message.isStreaming else { return message.text }
        return message.text.isEmpty ? "▋" : message.text + "▋"
    }

    private var bubbleColor: Color {
        if message.isError { return .red.opacity(0.15) }
        return message.role == .user ? Color.accentColor : Color(.systemGray5)
    }

    private var foregroundColor: Color {
        message.role == .user ? .white : .primary
    }
}

private struct ToolCallTimelineView: View {
    let toolCalls: [ToolCallUi]
    @State private var expanded = true

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button {
                expanded.toggle()
            } label: {
                Text(expanded ? "Tool calls (\(toolCalls.count))" : "Tool calls (\(toolCalls.count)) ▾")
                    .font(.caption.weight(.semibold))
            }
            if expanded {
                VStack(alignment: .leading, spacing: 8) {
                    ForEach(toolCalls, id: \.id) { call in
                        ToolCallRow(call: call)
                        if call.id != toolCalls.last?.id {
                            Divider()
                        }
                    }
                }
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.systemGray6))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

private struct ToolCallRow: View {
    let call: ToolCallUi

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("\(call.pluginName).\(call.functionName)")
                .font(.caption.weight(.semibold))
            if !call.arguments.isEmpty {
                Text("Args: \(call.arguments.map { "\($0.key)=\($0.value)" }.joined(separator: ", "))")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            Text("\(call.success ? "success" : "failure") · \(call.durationMs) ms")
                .font(.caption2)
                .foregroundStyle(call.success ? Color.secondary : Color.red)
            Text(call.result)
                .font(.caption2)
                .monospaced()
        }
    }
}

private struct ThinkingCard: View {
    let thinking: String
    @State private var expanded = false

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Button {
                expanded.toggle()
            } label: {
                Text(expanded ? "Thinking" : "Thinking (tap to expand)")
                    .font(.caption.weight(.semibold))
            }
            if expanded {
                Text(thinking)
                    .font(.caption)
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.tertiarySystemFill))
        .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}

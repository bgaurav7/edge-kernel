import SwiftUI

struct MessageBubble: View {
    let message: ChatMessageViewData

    var body: some View {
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

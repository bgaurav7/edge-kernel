import SwiftUI
import PhotosUI

struct ChatInputBar: View {
    let canSend: Bool
    let onSend: (String) -> Void
    let onSendImage: (Data, String, String) -> Void
    let onClear: () -> Void
    var canStop: Bool = false
    var onStop: (() -> Void)? = nil

    @State private var text = ""
    @State private var selectedItem: PhotosPickerItem?

    var body: some View {
        HStack(alignment: .bottom, spacing: 8) {
            PhotosPicker(selection: $selectedItem, matching: .images) {
                Image(systemName: "plus.circle")
                    .font(.system(size: 24))
            }
            .disabled(!canSend)
            .onChange(of: selectedItem) { _, newItem in
                Task {
                    if let data = try? await newItem?.loadTransferable(type: Data.self) {
                        onSendImage(data, "image/jpeg", text)
                        text = ""
                    }
                    selectedItem = nil
                }
            }

            TextField("Message…", text: $text, axis: .vertical)
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Color(.systemGray6))
                .clipShape(RoundedRectangle(cornerRadius: 20))
                .lineLimit(1...5)
                .disabled(!canSend)

            if canStop, let onStop {
                Button(action: onStop) {
                    Image(systemName: "stop.circle.fill")
                        .font(.system(size: 32))
                        .foregroundStyle(Color.red)
                }
            } else {
                Button(action: send) {
                    Image(systemName: "arrow.up.circle.fill")
                        .font(.system(size: 32))
                        .foregroundStyle(canSend && !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                            ? Color.accentColor
                            : Color.secondary)
                }
                .disabled(!canSend || text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }

            Button("Clear", action: onClear)
                .font(.caption)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
    }

    private func send() {
        let value = text
        text = ""
        onSend(value)
    }
}

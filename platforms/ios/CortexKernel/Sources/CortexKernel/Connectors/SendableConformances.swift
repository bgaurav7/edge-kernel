// SendableConformances.swift
//
// CortexKernelCore is compiled with Swift 4 compatibility mode and therefore
// does not emit Sendable declarations for its value types. Since these types
// are all pure value types (structs/enums) with no internal reference semantics,
// retroactive @unchecked Sendable conformances are safe.

@preconcurrency import CortexKernelCore

// Value types — unconditionally safe to send across concurrency boundaries.
extension ChatMessage: @unchecked @retroactive Sendable {}
extension ChatRole: @unchecked @retroactive Sendable {}
extension ContentPart: @unchecked @retroactive Sendable {}
extension ContentPartType: @unchecked @retroactive Sendable {}
extension ExecutionSettings: @unchecked @retroactive Sendable {}
extension FinishReason: @unchecked @retroactive Sendable {}
extension InferenceResult: @unchecked @retroactive Sendable {}
extension ModelInfo: @unchecked @retroactive Sendable {}
extension StreamingChunk: @unchecked @retroactive Sendable {}
extension TokenUsage: @unchecked @retroactive Sendable {}
extension ToolCall: @unchecked @retroactive Sendable {}
extension ToolDefinition: @unchecked @retroactive Sendable {}
extension ToolParameter: @unchecked @retroactive Sendable {}
extension ToolParameterType: @unchecked @retroactive Sendable {}
extension ToolResult: @unchecked @retroactive Sendable {}

/// Boxes a connector for crossing into unstructured concurrency (e.g. `Task` inside `AsyncThrowingStream`).
struct SendableChatConnector: @unchecked Sendable {
    let connector: any ChatCompletionConnector

    init(_ connector: any ChatCompletionConnector) {
        self.connector = connector
    }
}

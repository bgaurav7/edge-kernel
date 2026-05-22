import CortexKernelCore

import Testing
@testable import CortexKernel

// MARK: - Foundational alias parity

@Suite("Core type alias parity — foundational types")
struct CoreTypeAliasFoundationalTests {

    @Test("ChatRole alias resolves")
    func chatRoleAlias() {
        let role: ChatRole = .user
        #expect(role == .user)
    }

    @Test("ContentPartType alias resolves")
    func contentPartTypeAlias() {
        let t: ContentPartType = .text
        #expect(t == .text)
    }

    @Test("FinishReason alias resolves")
    func finishReasonAlias() {
        let r: FinishReason = .stop
        #expect(r == .stop)
    }

    @Test("TokenUsage alias constructs and fields readable")
    func tokenUsageAlias() {
        let usage = TokenUsage(promptTokens: 10, completionTokens: 5, totalTokens: 15)
        #expect(usage.promptTokens == 10)
        #expect(usage.completionTokens == 5)
        #expect(usage.totalTokens == 15)
    }

    @Test("ModelInfo alias constructs")
    func modelInfoAlias() {
        let info = ModelInfo(modelId: "parity-test-v1", attributes: [:])
        #expect(info.modelId == "parity-test-v1")
    }

    @Test("StreamingChunk alias constructs")
    func streamChunkAlias() {
        let chunk = StreamingChunk(text: "hello", index: 0, metadata: [:])
        #expect(chunk.text == "hello")
        #expect(chunk.index == 0)
    }

    @Test("InferenceResult alias constructs")
    func inferenceResultAlias() {
        let result = makeInferenceResult(text: "ok")
        #expect(result.text == "ok")
    }

    @Test("ExecutionSettings alias constructs with defaults")
    func executionSettingsAlias() {
        let settings = defaultExecutionSettings()
        #expect(settings.maxTokens == 0 || settings.maxTokens >= 0)
    }

    @Test("ToolCall alias constructs")
    func toolCallAlias() {
        let call = ToolCall(id: "tc-alias-1", name: "testFn", arguments: [:])
        #expect(call.id == "tc-alias-1")
        #expect(call.name == "testFn")
    }

    @Test("ToolResult alias constructs")
    func toolResultAlias() {
        let result = ToolResult(callId: "tc-alias-1", name: "testFn", result: "done", isError: false)
        #expect(result.callId == "tc-alias-1")
    }

    @Test("ToolParameterType alias resolves")
    func toolParameterTypeAlias() {
        let t: ToolParameterType = .string
        #expect(t == .string)
    }
}

// MARK: - Advanced alias parity (Phase 1 expansion)

@Suite("Core type alias parity — advanced types")
struct CoreTypeAliasAdvancedTests {

    @Test("ToolCallChunk alias resolves via metatype")
    func toolCallChunkAlias() {
        let metatype: ToolCallChunk.Type = ToolCallChunk.self
        #expect(metatype == ToolCallChunk.self)
    }

    @Test("ToolChoice alias resolves via metatype")
    func toolChoiceAlias() {
        let metatype: ToolChoice.Type = ToolChoice.self
        #expect(metatype == ToolChoice.self)
    }

    @Test("ToolChoiceMode alias resolves via metatype")
    func toolChoiceModeAlias() {
        let metatype: ToolChoiceMode.Type = ToolChoiceMode.self
        #expect(metatype == ToolChoiceMode.self)
    }

    @Test("ConstrainedDecoding alias resolves via metatype")
    func constrainedDecodingAlias() {
        let metatype: ConstrainedDecoding.Type = ConstrainedDecoding.self
        #expect(metatype == ConstrainedDecoding.self)
    }

    @Test("ConstraintType alias resolves via metatype")
    func constraintTypeAlias() {
        let metatype: ConstraintType.Type = ConstraintType.self
        #expect(metatype == ConstraintType.self)
    }

    @Test("StreamingCapability alias resolves via metatype")
    func streamingCapabilityAlias() {
        let metatype: StreamingCapability.Type = StreamingCapability.self
        #expect(metatype == StreamingCapability.self)
    }

    @Test("ChatCompletionConnector alias resolves to core protocol")
    func chatCompletionConnectorAlias() {
        #expect((any ChatCompletionConnector).self == (any CortexKernelCore.ChatCompletionConnector).self)
    }

    @Test("EmbeddingConnector alias resolves to core protocol")
    func embeddingConnectorAlias() {
        #expect((any EmbeddingConnector).self == (any CortexKernelCore.EmbeddingGenerationConnector).self)
    }

    @Test("StreamingListener alias resolves to core protocol")
    func streamingListenerAlias() {
        #expect((any StreamingListener).self == (any CortexKernelCore.StreamingCallback).self)
    }
}

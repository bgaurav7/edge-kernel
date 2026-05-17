import CortexKernelCore

import Testing
@testable import CortexKernel

@Suite("AgentInvokeOptions")
struct AgentInvokeOptionsTests {

    @Test("withAutoToolChoice sets AUTO mode")
    func autoToolChoice() {
        let options = AgentInvokeOptions().withAutoToolChoice()
        #expect(options.executionSettings.toolChoice?.mode == ToolChoiceMode.auto)
    }

    @Test("withNoToolChoice sets NONE mode")
    func noToolChoice() {
        let options = AgentInvokeOptions().withNoToolChoice()
        #expect(options.executionSettings.toolChoice?.mode == ToolChoiceMode.none)
    }

    @Test("withSpecificTool sets REQUIRED mode and toolId")
    func specificToolChoice() {
        let options = AgentInvokeOptions().withSpecificTool("weather")
        #expect(options.executionSettings.toolChoice?.mode == ToolChoiceMode.required)
        #expect(options.executionSettings.toolChoice?.forcedToolName == "weather")
    }

    @Test("constrained decoding can be set on settings")
    func jsonDecoding() {
        var options = AgentInvokeOptions()
        options.executionSettings.constrainedDecoding = .json()
        #expect(options.executionSettings.constrainedDecoding?.type == .jsonSchema)
        #expect(options.executionSettings.constrainedDecoding?.constraint == "{}")
    }

    @Test("schema decoding can be set on settings")
    func schemaDecoding() {
        var options = AgentInvokeOptions()
        options.executionSettings.constrainedDecoding = .jsonSchema("{\"type\":\"object\"}")
        #expect(options.executionSettings.constrainedDecoding?.type == .jsonSchema)
        #expect(options.executionSettings.constrainedDecoding?.constraint == "{\"type\":\"object\"}")
    }
}

import CortexKernelCore

import XCTest
@testable import CortexKernel

final class ExecutionSettingsTests: XCTestCase {
    func testExecutionSettingsFactoryPreservesAllFields() {
        let toolChoice = ToolChoice.tool("myTool")
        let constraint = ConstrainedDecoding.json()
        
        let settings = makeExecutionSettings(
            temperature: 0.7,
            maxTokens: 100,
            topP: 0.9,
            toolChoice: toolChoice,
            constrainedDecoding: constraint,
            enableThinking: true,
            stopSequences: ["END"],
            candidateCount: 1
        )

        XCTAssertEqual(settings.temperature, 0.7)
        XCTAssertEqual(settings.maxTokens, 100)
        XCTAssertEqual(settings.topP, 0.9)
        XCTAssertEqual(settings.enableThinking, true)
        XCTAssertEqual(settings.toolChoice?.mode, toolChoice.mode)
        XCTAssertEqual(settings.toolChoice?.forcedToolName, toolChoice.forcedToolName)
        XCTAssertEqual(settings.constrainedDecoding?.type, constraint.type)
        XCTAssertEqual(settings.constrainedDecoding?.constraint, constraint.constraint)
        XCTAssertEqual(settings.stopSequences, ["END"])
        XCTAssertEqual(settings.candidateCount, 1)
    }
}

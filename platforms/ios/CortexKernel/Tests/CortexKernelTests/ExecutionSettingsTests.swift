import XCTest
import CortexKernelCore
@testable import CortexKernel

final class ExecutionSettingsTests: XCTestCase {
    func testExecutionSettingsFactoryPreservesAllFields() {
        let toolChoice = ToolChoice(mode: .required, toolId: "myTool")
        let constraint = ConstrainedDecoding(type: .json, schema: "{}")
        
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
        XCTAssertEqual(settings.toolChoice, toolChoice)
        XCTAssertEqual(settings.constrainedDecoding, constraint)
        XCTAssertEqual(settings.stopSequences, ["END"])
        XCTAssertEqual(settings.candidateCount, 1)
    }
}

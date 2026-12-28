import EdgeKernelCoreKit

import Testing
@testable import EdgeKernel

@Suite("ToolCallChunkAssembler")
struct ToolCallChunkAssemblerTests {

    private func chunk(
        index: Int32,
        id: String? = nil,
        name: String? = nil,
        args: String = ""
    ) -> ToolCallChunk {
        ToolCallChunk(index: index, id: id, name: name, argumentsDelta: args)
    }

    @Test("single complete chunk finalizes one tool call")
    func singleChunk() {
        let assembler = ToolCallChunkAssembler()
        _ = assembler.processChunk(chunk(index: 0, id: "call_1", name: "getWeather", args: "{\"city\":\"Mumbai\"}"))
        let finalized = assembler.finalizeInference()
        #expect(finalized.count == 1)
        #expect(finalized[0].id == "call_1")
        #expect(finalized[0].name == "getWeather")
        #expect(finalized[0].arguments["city"] == "Mumbai")
    }

    @Test("multi-chunk arguments are concatenated")
    func multiChunk() {
        let assembler = ToolCallChunkAssembler()
        _ = assembler.processChunk(chunk(index: 0, id: "call_1", name: "getWeather", args: "{\"city\":"))
        _ = assembler.processChunk(chunk(index: 0, args: "\"Mumbai\"}"))
        let finalized = assembler.finalizeInference()
        #expect(finalized.count == 1)
        #expect(finalized[0].arguments["city"] == "Mumbai")
    }

    @Test("interleaved tool calls finalize in index order")
    func interleaved() {
        let assembler = ToolCallChunkAssembler()
        _ = assembler.processChunk(chunk(index: 0, id: "c0", name: "fnA", args: "{\"a\":"))
        _ = assembler.processChunk(chunk(index: 1, id: "c1", name: "fnB", args: "{\"b\":"))
        _ = assembler.processChunk(chunk(index: 0, args: "\"1\"}"))
        _ = assembler.processChunk(chunk(index: 1, args: "\"2\"}"))
        let finalized = assembler.finalizeInference()
        #expect(finalized.count == 2)
        #expect(finalized[0].name == "fnA")
        #expect(finalized[0].arguments["a"] == "1")
        #expect(finalized[1].name == "fnB")
        #expect(finalized[1].arguments["b"] == "2")
    }

    @Test("invalid JSON yields empty arguments without throwing")
    func invalidJson() {
        let assembler = ToolCallChunkAssembler()
        _ = assembler.processChunk(chunk(index: 0, id: "c0", name: "fn", args: "{not valid json"))
        let finalized = assembler.finalizeInference()
        #expect(finalized.count == 1)
        #expect(finalized[0].arguments.isEmpty)
    }

    @Test("mixed JSON value types parse to strings")
    func mixedTypes() {
        let assembler = ToolCallChunkAssembler()
        _ = assembler.processChunk(chunk(index: 0, id: "c0", name: "fn", args: "{\"q\":\"a, b: c\",\"n\":1.5,\"b\":true,\"o\":{\"x\":[1,2]},\"s\":\"say \\\"hi\\\" é\"}"))
        let finalized = assembler.finalizeInference()
        #expect(finalized.count == 1)
        #expect(finalized[0].arguments.count == 5)
        #expect(finalized[0].arguments["q"] == "a, b: c")
        #expect(finalized[0].arguments["n"] == "1.5")
        #expect(finalized[0].arguments["b"] == "true")
        #expect(finalized[0].arguments["o"] == "{\"x\":[1,2]}")
        #expect(finalized[0].arguments["s"] == "say \"hi\" é")
    }

    @Test("null and false values parse to compact text")
    func nullAndFalse() {
        let assembler = ToolCallChunkAssembler()
        _ = assembler.processChunk(chunk(index: 0, id: "c0", name: "fn", args: "{\"n\":null,\"f\":false,\"a\":[1,2]}"))
        let args = assembler.finalizeInference()[0].arguments
        #expect(args["n"] == "null")
        #expect(args["f"] == "false")
        #expect(args["a"] == "[1,2]")
    }

    @Test("top-level scalar JSON yields empty arguments")
    func topLevelScalars() {
        for input in ["\"just a string\"", "1.5", "true", "null"] {
            let assembler = ToolCallChunkAssembler()
            _ = assembler.processChunk(chunk(index: 0, id: "c0", name: "fn", args: input))
            let finalized = assembler.finalizeInference()
            #expect(finalized.count == 1)
            #expect(finalized[0].arguments.isEmpty, "input \(input) should yield empty map")
        }
    }

    @Test("non-object JSON yields empty arguments")
    func nonObject() {
        let assembler = ToolCallChunkAssembler()
        _ = assembler.processChunk(chunk(index: 0, id: "c0", name: "fn", args: "[1]"))
        let finalized = assembler.finalizeInference()
        #expect(finalized.count == 1)
        #expect(finalized[0].arguments.isEmpty)
    }

    @Test("getAssembledCalls preview has id and name but empty args")
    func previewVsFinalize() {
        let assembler = ToolCallChunkAssembler()
        _ = assembler.processChunk(chunk(index: 0, id: "call_1", name: "getWeather", args: "{\"city\":\"Mumbai\"}"))
        let preview = assembler.getAssembledCalls()
        #expect(preview.count == 1)
        #expect(preview[0].id == "call_1")
        #expect(preview[0].name == "getWeather")
        #expect(preview[0].arguments.isEmpty)
        #expect(assembler.finalizeInference()[0].arguments["city"] == "Mumbai")
    }
}

import CortexKernel
import Foundation

/// Sample plugin that demonstrates the CortexKernel plugin API.
///
/// Functions are intentionally simple so developers can verify invocation
/// without an LLM or network connection.
enum EchoPlugin {
    static let plugin: Plugin = {
        let p = Plugin(name: "Echo", description: "Demonstrates CortexKernel plugin capabilities.")
        p.addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "Echo",
                name: "echo",
                description: "Returns the input text unchanged.",
                parameters: [KernelParameterMetadata(name: "text", description: "Text to echo back")]
            ),
            handler: { args in .success(args["text"] ?? "") }
        ))
        p.addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "Echo",
                name: "reverse",
                description: "Reverses the characters of the input text.",
                parameters: [KernelParameterMetadata(name: "text", description: "Text to reverse")]
            ),
            handler: { args in .success(String((args["text"] ?? "").reversed())) }
        ))
        p.addFunction(KernelFunctionDefinition(
            metadata: KernelFunctionMetadata(
                pluginName: "Echo",
                name: "wordCount",
                description: "Counts the number of words in the input text.",
                parameters: [KernelParameterMetadata(name: "text", description: "Text to count words in")]
            ),
            handler: { args in
                let text = args["text"] ?? ""
                let count = text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                    ? 0
                    : text.components(separatedBy: .whitespacesAndNewlines).filter { !$0.isEmpty }.count
                return .success("\(count) word\(count == 1 ? "" : "s")")
            }
        ))
        return p
    }()
}

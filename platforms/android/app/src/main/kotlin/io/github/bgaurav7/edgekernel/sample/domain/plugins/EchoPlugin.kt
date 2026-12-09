package io.github.bgaurav7.edgekernel.sample.domain.plugins

import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import io.github.bgaurav7.edgekernel.plugins.KernelParameterMetadata
import io.github.bgaurav7.edgekernel.plugins.Plugin
import io.github.bgaurav7.edgekernel.plugins.kernelFunction

/**
 * Sample plugin that demonstrates the EdgeKernel plugin API.
 *
 * Functions are intentionally simple so developers can verify
 * invocation without an LLM or network connection.
 */
object EchoPlugin {
    val plugin: Plugin = Plugin.builder(
        name = "Echo",
        description = "Demonstrates EdgeKernel plugin capabilities with simple text operations.",
    )
        .addFunction(kernelFunction(
            name = "echo",
            description = "Returns the input text unchanged.",
            parameters = listOf(KernelParameterMetadata("text", "Text to echo back")),
        ) { args ->
            FunctionResult.Success(args["text"] ?: "")
        })
        .addFunction(kernelFunction(
            name = "reverse",
            description = "Reverses the characters of the input text.",
            parameters = listOf(KernelParameterMetadata("text", "Text to reverse")),
        ) { args ->
            FunctionResult.Success((args["text"] ?: "").reversed())
        })
        .addFunction(kernelFunction(
            name = "wordCount",
            description = "Counts the number of words in the input text.",
            parameters = listOf(KernelParameterMetadata("text", "Text to count words in")),
        ) { args ->
            val text = args["text"] ?: ""
            val count = if (text.isBlank()) 0 else text.trim().split(Regex("\\s+")).size
            FunctionResult.Success("$count word${if (count == 1) "" else "s"}")
        })
        .build()
}

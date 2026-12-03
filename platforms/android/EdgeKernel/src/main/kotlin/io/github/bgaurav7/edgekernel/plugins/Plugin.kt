package io.github.bgaurav7.edgekernel.plugins

/**
 * A named, self-contained collection of [KernelFunctionDefinition]s.
 *
 * Plugins are registered with [io.github.bgaurav7.edgekernel.kernel.KernelBuilder.withPlugin]
 * and functions are looked up via [PluginRegistry.getFunction] then invoked on
 * [KernelFunctionDefinition].
 *
 * Use [Plugin.builder] for ergonomic construction:
 *
 * ```kotlin
 * val plugin = Plugin.builder("Weather", "Provides weather data")
 *     .addFunction(kernelFunction("getForecast", "Returns weather forecast") { args ->
 *         FunctionResult.Success("Sunny in ${args["city"]}")
 *     })
 *     .build()
 * ```
 */
class Plugin private constructor(
    val name: String,
    val description: String,
    val functions: Map<String, KernelFunctionDefinition>,
) {
    companion object {
        fun builder(name: String, description: String = ""): Builder = Builder(name, description)
    }

    class Builder internal constructor(
        private val name: String,
        private val description: String,
    ) {
        private val functions = mutableMapOf<String, KernelFunctionDefinition>()

        /**
         * Adds [fn] to this plugin, attaching the plugin name to its metadata.
         */
        fun addFunction(fn: KernelFunctionDefinition): Builder {
            val stamped = KernelFunctionDefinition(
                metadata = fn.metadata.copy(pluginName = name),
                handler = fn::invoke,
            )
            functions[stamped.metadata.name] = stamped
            return this
        }

        fun build(): Plugin = Plugin(name, description, functions.toMap())
    }
}

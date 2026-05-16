package com.cortexswarm.cortexkernel.plugins

/**
 * Marks a class as a CortexKernel plugin.
 *
 * The plugin name defaults to the simple class name when left blank.
 * All public methods annotated with [KernelFunction] are auto-registered
 * when the plugin is added to a [PluginRegistry].
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class KernelPlugin(
    val name: String = "",
    val description: String = "",
)

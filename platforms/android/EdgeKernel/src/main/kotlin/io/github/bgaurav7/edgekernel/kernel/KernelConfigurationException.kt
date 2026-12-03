package io.github.bgaurav7.edgekernel.kernel

/**
 * Thrown when [KernelBuilder.build] detects an invalid configuration.
 */
class KernelConfigurationException(message: String) : IllegalStateException(message)

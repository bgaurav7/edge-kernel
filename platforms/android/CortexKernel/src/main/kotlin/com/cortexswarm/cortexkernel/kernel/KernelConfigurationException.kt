package com.cortexswarm.cortexkernel.kernel

/**
 * Thrown when [KernelBuilder.build] detects an invalid configuration.
 */
class KernelConfigurationException(message: String) : IllegalStateException(message)

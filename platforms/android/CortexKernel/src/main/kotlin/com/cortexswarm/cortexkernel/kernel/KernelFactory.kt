package com.cortexswarm.cortexkernel.kernel

import com.cortexswarm.cortexkernel.connectors.ChatCompletionConnector

/**
 * Static factory helpers for common [CortexKernel] configurations.
 *
 * Prefer [CortexKernel.builder] for full control; use these for quick setup in
 * samples and tests.
 */
object KernelFactory {

    fun createWithConnector(connector: ChatCompletionConnector): CortexKernel =
        KernelBuilder().addChatCompletionConnector(connector).build()
}

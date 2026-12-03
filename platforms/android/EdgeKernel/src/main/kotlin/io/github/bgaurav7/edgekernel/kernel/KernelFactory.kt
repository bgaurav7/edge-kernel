package io.github.bgaurav7.edgekernel.kernel

import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.connectors.ChatCompletionConnector

/**
 * Static factory helpers for common [Kernel] configurations.
 *
 * Prefer [Kernel.builder] for full control; use these for quick setup in
 * samples and tests.
 */
object KernelFactory {

    fun createWithConnector(connector: ChatCompletionConnector): Kernel =
        KernelBuilder().withChatCompletion(connector).build()
}

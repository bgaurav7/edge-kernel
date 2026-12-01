package io.github.bgaurav7.litekernel.kernel

import io.github.bgaurav7.litekernel.Kernel
import io.github.bgaurav7.litekernel.connectors.ChatCompletionConnector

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

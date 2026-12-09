package io.github.bgaurav7.edgekernel.sample.data

import io.github.bgaurav7.edgekernel.Kernel
import io.github.bgaurav7.edgekernel.runtime.AgentThread

/** One chat conversation: its runtime thread and a kernel whose connector uses that thread's session. */
class ChatThread(val thread: AgentThread, val kernel: Kernel) : AutoCloseable {
    override fun close() = thread.close()
}

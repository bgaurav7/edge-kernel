package io.github.bgaurav7.litekernel.runtime

import io.github.bgaurav7.litekernel.core.runtime.InferenceSession

/**
 * A lifecycle-managing wrapper for an [InferenceSession].
 *
 * `SessionHandle` implements [AutoCloseable], enabling use with Kotlin's `use { }` block
 * for deterministic session cleanup. When closed, it calls [InferenceSession.close],
 * releasing KV cache residency and model pool resources.
 *
 * **Tier-2 usage:**
 * ```kotlin
 * val runtime = LiteKernelRuntime.getRuntime()
 * runtime.withSession(modelPath = "model.task") { handle ->
 *     val connector = LiteRtLm.makeChatCompletion(handle.session, aiSettings)
 *     connector.runCompletion(history, settings)
 * }
 * ```
 *
 * Prefer [InferenceRuntime.withSession] for scoped usage.
 */
class SessionHandle(val session: InferenceSession) : AutoCloseable {
    override fun close() = session.close()
}

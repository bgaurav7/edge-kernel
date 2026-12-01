package io.github.bgaurav7.litekernel.runtime

import io.github.bgaurav7.litekernel.core.runtime.InferenceRuntime
import io.github.bgaurav7.litekernel.core.runtime.InferenceSession
import io.github.bgaurav7.litekernel.core.runtime.SessionOptions

/**
 * Creates a session with default `INTERACTIVE` priority and no additional options.
 *
 * Convenience overload — use the full [InferenceRuntime.createSession] for fine-grained
 * control over priority, keep-alive, tagging, and background execution.
 */
fun InferenceRuntime.createSession(modelPath: String): InferenceSession =
    createSession(modelPath, SessionOptionsDefaults.interactive())

/**
 * Executes a scoped block with a managed session.
 *
 * The session is created before the block and automatically closed when the block exits,
 * regardless of whether it throws. Uses [SessionHandle.use] for deterministic cleanup.
 *
 * **Example:**
 * ```kotlin
 * val result = runtime.withSession(modelPath = "model.task") { handle ->
 *     val connector = LiteRtLm.makeChatCompletion(handle.session, aiSettings)
 *     connector.runCompletion(history, settings)
 * }
 * ```
 *
 * @param modelPath The model path to bind the session to.
 * @param options Session configuration (priority, keep-alive, tag, background mode).
 * @param block A lambda receiving the [SessionHandle]. The handle is valid only within this scope.
 * @return The value returned by [block].
 */
inline fun <T> InferenceRuntime.withSession(
    modelPath: String,
    options: SessionOptions = SessionOptionsDefaults.interactive(),
    block: (SessionHandle) -> T
): T = SessionHandle(createSession(modelPath, options)).use(block)

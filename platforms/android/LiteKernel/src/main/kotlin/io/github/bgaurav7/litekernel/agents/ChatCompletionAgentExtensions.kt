package io.github.bgaurav7.litekernel.agents

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Suspend extension overloads for [ChatCompletionAgent].
 *
 * These are additive convenience wrappers that dispatch the blocking [ChatCompletionAgent.invoke]
 * to [Dispatchers.IO] automatically. Use them inside coroutine scopes to avoid manual
 * `withContext(Dispatchers.IO)` boilerplate:
 *
 * ```kotlin
 * // Before
 * viewModelScope.launch(Dispatchers.IO) {
 *     val response = agent.invoke("Hello")
 * }
 *
 * // After — launch on Default/Main; extension handles the IO dispatch
 * viewModelScope.launch {
 *     val response = agent.invokeOnIO("Hello")
 * }
 * ```
 *
 * **Why an extension function?** Kotlin does not allow a `fun` and a `suspend fun` with the
 * same parameter list in the same class. These extensions are the backward-compatible way to
 * add suspend wrappers without changing or hiding the original synchronous API.
 */

/**
 * Suspend convenience wrapper for [ChatCompletionAgent.invoke].
 *
 * Dispatches to [Dispatchers.IO] automatically. Equivalent to:
 * ```kotlin
 * withContext(Dispatchers.IO) { invoke(userMessage, options, plugins) }
 * ```
 */
suspend fun ChatCompletionAgent.invokeOnIO(
    userMessage: String,
    options: AgentInvokeOptions = AgentInvokeOptions(),
    plugins: io.github.bgaurav7.litekernel.plugins.PluginRegistry? = null,
): AgentResponse = withContext(Dispatchers.IO) {
    invoke(userMessage, options, plugins)
}

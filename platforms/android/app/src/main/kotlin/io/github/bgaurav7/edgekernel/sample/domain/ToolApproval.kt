package io.github.bgaurav7.edgekernel.sample.domain

import io.github.bgaurav7.edgekernel.plugins.FunctionFilter
import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CompletableFuture

/** A tool call waiting for the user. */
data class ToolRequest(val id: Long, val name: String, val arguments: Map<String, String>)

/**
 * Asks the user before a tool runs. [filter] blocks the calling thread until [answer] or [close],
 * so run the agent off the main thread. Anything but an explicit "allow" declines.
 */
class ToolApproval {
    private val lock = Any()
    private var nextId = 0L
    private var decision: CompletableFuture<Boolean>? = null
    private var closed = false
    private val _pending = MutableStateFlow<ToolRequest?>(null)
    val pending: StateFlow<ToolRequest?> = _pending.asStateFlow()

    val filter = FunctionFilter { call, next ->
        if (ask(call.name, call.arguments.toMap())) next(call) else FunctionResult.Error(DECLINED)
    }

    /** Ignored unless [id] is the request that is waiting now. */
    fun answer(id: Long, allow: Boolean) {
        synchronized(lock) {
            if (_pending.value?.id == id) decision?.complete(allow)
        }
    }

    /** Declines the waiting call and every later one. */
    fun close() {
        synchronized(lock) {
            closed = true
            decision?.complete(false)
        }
    }

    private fun ask(name: String, arguments: Map<String, String>): Boolean {
        val future = CompletableFuture<Boolean>()
        synchronized(lock) {
            if (closed || decision != null) return false
            decision = future
            _pending.value = ToolRequest(++nextId, name, arguments)
        }
        return try {
            future.get()
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        } finally {
            synchronized(lock) {
                decision = null
                _pending.value = null
            }
        }
    }

    companion object {
        const val DECLINED = "The user declined this tool call."
    }
}

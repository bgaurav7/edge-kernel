package io.github.bgaurav7.litekernel.runtime

import io.github.bgaurav7.litekernel.core.runtime.ExecutionPriority
import io.github.bgaurav7.litekernel.core.runtime.SessionOptions

/**
 * Helpers for [SessionOptions]. Gluecodium Kotlin exposes a no-arg constructor only;
 * use [sessionOptions] when non-default fields are needed.
 */
object SessionOptionsDefaults {
    fun interactive(): SessionOptions = SessionOptions()
}

fun sessionOptions(
    priority: ExecutionPriority = ExecutionPriority.INTERACTIVE,
    keepAliveSeconds: Int? = null,
    tag: String? = null,
    backgroundExecution: Boolean = false,
    agentScopeTag: String? = null,
): SessionOptions = SessionOptions().apply {
    this.priority = priority
    this.keepAliveSeconds = keepAliveSeconds
    this.tag = tag
    this.backgroundExecution = backgroundExecution
    this.agentScopeTag = agentScopeTag
}

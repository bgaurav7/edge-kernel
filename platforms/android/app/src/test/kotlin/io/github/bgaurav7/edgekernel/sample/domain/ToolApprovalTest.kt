package io.github.bgaurav7.edgekernel.sample.domain

import io.github.bgaurav7.edgekernel.connectors.ToolCall
import io.github.bgaurav7.edgekernel.plugins.FunctionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

class ToolApprovalTest {
    private val approval = ToolApproval()
    private var runs = 0
    private val call = ToolCall("1", "Echo-reverse", mapOf("text" to "edge"))

    private fun invoke(): CompletableFuture<FunctionResult> = CompletableFuture.supplyAsync {
        approval.filter.invoke(call) { runs++; FunctionResult.Success("ran") }
    }

    private fun awaitRequest(): ToolRequest {
        repeat(500) {
            approval.pending.value?.let { return it }
            Thread.sleep(10)
        }
        error("no request")
    }

    private fun CompletableFuture<FunctionResult>.result() = get(5, TimeUnit.SECONDS)

    @Test
    fun `allowed call runs once and shows what will run`() {
        val future = invoke()
        val request = awaitRequest()
        assertEquals("Echo-reverse", request.name)
        assertEquals(mapOf("text" to "edge"), request.arguments)
        assertEquals(0, runs)
        approval.answer(request.id, true)
        assertTrue(future.result() is FunctionResult.Success)
        assertEquals(1, runs)
        assertNull(approval.pending.value)
    }

    @Test
    fun `declined call does not run and returns the refusal`() {
        val future = invoke()
        approval.answer(awaitRequest().id, false)
        assertEquals(ToolApproval.DECLINED, (future.result() as FunctionResult.Error).message)
        assertEquals(0, runs)
    }

    @Test
    fun `an answer for an earlier request does not approve the next one`() {
        val first = invoke()
        val stale = awaitRequest().id
        approval.answer(stale, false)
        first.result()

        val second = invoke()
        val request = awaitRequest()
        approval.answer(stale, true)
        Thread.sleep(100)
        assertEquals(0, runs)
        approval.answer(request.id, false)
        second.result()
        assertEquals(0, runs)
    }

    @Test
    fun `close declines the waiting call and every later one`() {
        val waiting = invoke()
        awaitRequest()
        approval.close()
        assertTrue(waiting.result() is FunctionResult.Error)
        assertTrue(invoke().result() is FunctionResult.Error)
        assertEquals(0, runs)
    }
}

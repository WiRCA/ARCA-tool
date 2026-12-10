package org.wirca.arca.controller

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CaseEventStreamTest {
    @Test
    fun `events have increasing case-local ids and preserve data envelope`() {
        val stream = CaseEventStream(0L)

        val first = stream.publish(1L, mapOf("type" to "addcauseevent", "causeFrom" to "10"))
        val second = stream.publish(1L, mapOf("type" to "deleterelationevent"))
        val otherCase = stream.publish(2L, mapOf("type" to "nodemovedevent"))

        assertEquals(1L, first.id)
        assertEquals(2L, second.id)
        assertEquals(1L, otherCase.id)
        assertEquals(2L, stream.latestEventId(1L))
        assertEquals(listOf(first, second), stream.awaitEvents(1L, 0L, 0L))
        assertEquals(emptyList<IndexedCaseEvent>(), stream.awaitEvents(1L, 2L, 0L))
    }

    @Test
    fun `long polling wakes when a new case event is published`() {
        val stream = CaseEventStream(0L)
        val waiting = CountDownLatch(1)
        var received = emptyList<IndexedCaseEvent>()
        val thread = Thread {
            waiting.countDown()
            received = stream.awaitEvents(9L, 0L, 2_000L)
        }
        thread.start()
        assertTrue(waiting.await(1, TimeUnit.SECONDS))
        Thread.sleep(20)
        val event = stream.publish(9L, mapOf("type" to "nodemovedevent", "causeId" to "3"))
        thread.join(1_000)

        assertEquals(listOf(event), received)
        assertTrue(!thread.isAlive)
    }

    @Test
    fun `a cursor from before a restart is rejected`() {
        val cursor = CaseEventStream(1_000L).apply { repeat(2) { publish(1L, mapOf("type" to "old")) } }.latestEventId(1L)
        val restarted = CaseEventStream(2_000L)

        assertThrows<StaleCaseEventCursorException> { restarted.awaitEvents(1L, cursor, 0L) }
        repeat(3) { restarted.publish(1L, mapOf("type" to "new")) }
        assertThrows<StaleCaseEventCursorException> { restarted.awaitEvents(1L, cursor, 0L) }
        assertEquals(3, restarted.awaitEvents(1L, 2_000L, 0L).size)
    }

    @Test
    fun `negative event ids and timeouts are rejected`() {
        val stream = CaseEventStream(0L)

        assertThrows<IllegalArgumentException> { stream.awaitEvents(1L, -1L, 0L) }
        assertThrows<IllegalArgumentException> { stream.awaitEvents(1L, 0L, -1L) }
    }

    @Test
    fun `retention gaps and future cursors are rejected for page resynchronization`() {
        val stream = CaseEventStream(0L)
        repeat(201) { stream.publish(3L, mapOf("type" to "changed")) }

        assertThrows<StaleCaseEventCursorException> { stream.awaitEvents(3L, 0L, 0L) }
        assertEquals(3L, stream.awaitEvents(3L, 2L, 0L).first().id)
        assertThrows<StaleCaseEventCursorException> { stream.awaitEvents(3L, 202L, 0L) }
    }
}

package org.wirca.arca.controller

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.stereotype.Component
import java.util.concurrent.locks.ReentrantLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.concurrent.withLock

data class IndexedCaseEvent(
    val id: Long,
    val data: Map<String, Any?>,
)

class StaleCaseEventCursorException : RuntimeException("Event cursor is outside the retained history")

/**
 * The events of each case, numbered upwards from [initialId].
 *
 * Numbering starts from the start time of the process. The ids are then always larger than before a restart, and a page
 * that was opened before it is told to reload instead of missing the first new events.
 */
@Component
class CaseEventStream internal constructor(private val initialId: Long) {
    @Autowired
    constructor() : this(System.currentTimeMillis())

    private val streams = ConcurrentHashMap<Long, EventBuffer>()

    fun latestEventId(caseId: Long): Long = stream(caseId).latestId()

    fun publish(caseId: Long, data: Map<String, Any?>): IndexedCaseEvent =
        stream(caseId).publish(data)

    fun awaitEvents(
        caseId: Long,
        lastReceived: Long,
        timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
    ): List<IndexedCaseEvent> = stream(caseId).awaitAfter(lastReceived, timeoutMillis)

    private fun stream(caseId: Long): EventBuffer =
        streams.computeIfAbsent(caseId) { EventBuffer(initialId + 1) }

    private class EventBuffer(private var nextId: Long) {
        private val lock = ReentrantLock()
        private val eventAvailable = lock.newCondition()
        private val events = ArrayDeque<IndexedCaseEvent>()

        fun latestId(): Long = lock.withLock { nextId - 1 }

        fun publish(data: Map<String, Any?>): IndexedCaseEvent = lock.withLock {
            val event = IndexedCaseEvent(nextId++, data.toMap())
            events.addLast(event)
            if (events.size > HISTORY_LIMIT) {
                events.removeFirst()
            }
            eventAvailable.signalAll()
            event
        }

        fun awaitAfter(lastReceived: Long, timeoutMillis: Long): List<IndexedCaseEvent> {
            require(lastReceived >= 0) { "Last received event id cannot be negative" }
            require(timeoutMillis >= 0) { "Event wait timeout cannot be negative" }
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
            lock.withLock {
                while (true) {
                    val oldestId = events.firstOrNull()?.id ?: nextId
                    if (lastReceived > nextId - 1 || lastReceived < oldestId - 1) {
                        throw StaleCaseEventCursorException()
                    }
                    val pending = events.filter { it.id > lastReceived }
                    if (pending.isNotEmpty()) {
                        return pending
                    }
                    val remaining = deadline - System.nanoTime()
                    if (remaining <= 0) {
                        return emptyList()
                    }
                    try {
                        eventAvailable.awaitNanos(remaining)
                    } catch (exception: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return emptyList()
                    }
                }
            }
        }
    }

    companion object {
        private const val HISTORY_LIMIT = 200
        const val DEFAULT_TIMEOUT_MILLIS = 25_000L
    }
}

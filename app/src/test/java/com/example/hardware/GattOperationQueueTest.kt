package com.example.hardware

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GattOperationQueueTest {

    @Test
    fun `starts the next operation only after the callback of the previous one`() = runTest {
        val queue = GattOperationQueue()
        val started = mutableListOf<Int>()
        val first = async { queue.run { started += 1; true } }
        val second = async { queue.run { started += 2; true } }

        runCurrent()
        assertEquals(listOf(1), started)

        queue.complete(true)
        runCurrent()
        assertEquals(listOf(1, 2), started)

        queue.complete(false)
        assertTrue(first.await())
        assertFalse(second.await())
    }

    @Test
    fun `fails and moves on when an operation does not start or never calls back`() = runTest {
        val queue = GattOperationQueue(timeoutMs = 100)
        assertFalse(queue.run { false })
        assertFalse(queue.run { true })
        assertTrue(queue.run { queue.complete(true); true })
    }
}

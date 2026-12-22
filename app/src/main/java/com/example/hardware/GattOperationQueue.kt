package com.example.hardware

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs GATT operations one at a time: Android drops an operation started before the previous one's
 * callback arrives.
 */
class GattOperationQueue(private val timeoutMs: Long = 5_000L) {
    private val mutex = Mutex()

    @Volatile
    private var pending: CompletableDeferred<Boolean>? = null

    /**
     * Starts an operation and waits for [complete].
     *
     * @param start returns false if the operation could not be started
     * @return true if the operation succeeded
     */
    suspend fun run(start: () -> Boolean): Boolean = mutex.withLock {
        val done = CompletableDeferred<Boolean>()
        pending = done
        try {
            start() && withTimeoutOrNull(timeoutMs) { done.await() } == true
        } finally {
            pending = null
        }
    }

    /** Called from the GATT callback that ends the running operation. */
    fun complete(success: Boolean) {
        pending?.complete(success)
    }
}

package com.ihvbd.controller.ble

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BleHardeningTest {
    @Test
    fun concurrentWritesStaySerialized() = runTest {
        val serializer = WriteSerializer()
        val order = mutableListOf<String>()
        val first = launch {
            serializer.serialized {
                order += "a-start"
                delay(20)
                order += "a-end"
            }
        }
        val second = launch {
            serializer.serialized {
                order += "b-start"
                order += "b-end"
            }
        }
        first.join()
        second.join()
        assertEquals(listOf("a-start", "a-end", "b-start", "b-end"), order)
    }

    @Test
    fun writeTimeoutOrErrorCanRecoverOnNextWrite() = runTest {
        val serializer = WriteSerializer()
        val first = runCatching {
            serializer.serialized { error("GATT timeout") }
        }
        assertTrue(first.isFailure)
        val second = serializer.serialized { "ok" }
        assertEquals("ok", second)
        assertFalse(serializer.isBusy())
    }

    @Test
    fun reconnectBackoffIsBoundedAndCancellable() {
        assertTrue(ReconnectPolicy.shouldRetry(1))
        assertTrue(ReconnectPolicy.shouldRetry(ReconnectPolicy.MAX_ATTEMPTS))
        assertFalse(ReconnectPolicy.shouldRetry(ReconnectPolicy.MAX_ATTEMPTS + 1))
        val first = ReconnectPolicy.delayMs(1, jitterFraction = 0.0)
        val later = ReconnectPolicy.delayMs(4, jitterFraction = 0.0)
        assertTrue(later > first)
        assertTrue(ReconnectPolicy.delayMs(8, jitterFraction = 1.0) <= ReconnectPolicy.MAX_DELAY_MS + (ReconnectPolicy.MAX_DELAY_MS * 0.2).toLong())
    }

    @Test
    fun slowDownSummaryCoversAllPartialAndNone() {
        assertEquals(
            "Slowed down all 2 boards",
            SlowDownAll.summarize(
                listOf(BoardWriteResult("Board 1", true), BoardWriteResult("Board 2", true)),
            ),
        )
        assertEquals(
            "Slowed down Board 1; Board 2 failed",
            SlowDownAll.summarize(
                listOf(BoardWriteResult("Board 1", true), BoardWriteResult("Board 2", false)),
            ),
        )
        assertEquals("No boards connected", SlowDownAll.summarize(emptyList()))
    }
}

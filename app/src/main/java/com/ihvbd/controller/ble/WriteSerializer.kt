package com.ihvbd.controller.ble

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WriteSerializer {
    private val mutex = Mutex()

    suspend fun <T> serialized(block: suspend () -> T): T = mutex.withLock { block() }

    fun isBusy(): Boolean = mutex.isLocked
}

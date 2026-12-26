package com.ihvbd.controller.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothStatusCodes
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Serializes GATT writes so each operation waits for its callback (or times out)
 * instead of relying on hardcoded sleeps.
 */
class GattQueue(
    private val log: (String) -> Unit = {},
) {
    private val mutex = Mutex()
    private var pendingWrite: CompletableDeferred<Int>? = null
    private var pendingDescriptor: CompletableDeferred<Int>? = null

    @Volatile
    var writeType: Int = GattWritePolicy.WRITE_TYPE_DEFAULT
        private set

    @Volatile
    var writeProperties: Int = 0
        private set

    fun configureWriteCharacteristic(characteristic: BluetoothGattCharacteristic) {
        writeProperties = characteristic.properties
        writeType = GattWritePolicy.chooseWriteType(writeProperties)
        log("Write characteristic ${GattWritePolicy.describe(writeProperties, writeType)}")
    }

    fun onCharacteristicWrite(status: Int) {
        log("onCharacteristicWrite status=$status")
        pendingWrite?.complete(status)
    }

    fun onDescriptorWrite(status: Int) {
        log("onDescriptorWrite status=$status")
        pendingDescriptor?.complete(status)
    }

    fun failAll(status: Int = BluetoothGatt.GATT_FAILURE) {
        pendingWrite?.complete(status)
        pendingDescriptor?.complete(status)
    }

    @SuppressLint("MissingPermission")
    suspend fun writeCharacteristic(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        timeoutMs: Long = 5_000,
    ) {
        mutex.withLock {
            val deferred = CompletableDeferred<Int>()
            pendingWrite = deferred
            val start = writeCompat(gatt, characteristic, value, writeType)
            log("writeCharacteristic started=${start.started} result=${start.detail} writeType=${writeTypeName()}")
            if (!start.started) {
                pendingWrite = null
                error("Characteristic write was rejected by the stack (${start.detail})")
            }
            val status = try {
                if (writeType == GattWritePolicy.WRITE_TYPE_NO_RESPONSE) {
                    // Some stacks never deliver onCharacteristicWrite for no-response writes.
                    withTimeoutOrNull(800) { deferred.await() } ?: BluetoothGatt.GATT_SUCCESS
                } else {
                    withTimeout(timeoutMs) { deferred.await() }
                }
            } catch (timeout: TimeoutCancellationException) {
                pendingWrite = null
                log("writeCharacteristic timeout queueDepth=${queueDepth()}")
                throw timeout
            }
            pendingWrite = null
            log("writeCharacteristic complete status=$status queueDepth=${queueDepth()}")
            if (status != BluetoothGatt.GATT_SUCCESS) {
                error("Characteristic write failed with status $status")
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun writeDescriptor(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray,
        timeoutMs: Long = 5_000,
    ) {
        mutex.withLock {
            val deferred = CompletableDeferred<Int>()
            pendingDescriptor = deferred
            val started = writeDescriptorCompat(gatt, descriptor, value)
            log("writeDescriptor started=$started")
            if (!started) {
                pendingDescriptor = null
                error("Descriptor write was rejected by the stack")
            }
            val status = try {
                withTimeout(timeoutMs) { deferred.await() }
            } catch (timeout: TimeoutCancellationException) {
                pendingDescriptor = null
                log("writeDescriptor timeout queueDepth=${queueDepth()}")
                throw timeout
            }
            pendingDescriptor = null
            log("writeDescriptor complete status=$status queueDepth=${queueDepth()}")
            if (status != BluetoothGatt.GATT_SUCCESS) {
                error("Descriptor write failed with status $status")
            }
        }
    }

    fun writeInfo(): String = GattWritePolicy.describe(writeProperties, writeType)

    fun queueDepth(): Int {
        var depth = 0
        if (pendingWrite != null) depth += 1
        if (pendingDescriptor != null) depth += 1
        if (mutex.isLocked) depth += 1
        return depth
    }

    @SuppressLint("MissingPermission")
    private fun writeCompat(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
        type: Int,
    ): WriteStart {
        return if (Build.VERSION.SDK_INT >= 33) {
            val code = gatt.writeCharacteristic(characteristic, value, type)
            WriteStart(code == BluetoothStatusCodes.SUCCESS, "statusCode=$code")
        } else {
            @Suppress("DEPRECATION")
            characteristic.writeType = type
            @Suppress("DEPRECATION")
            characteristic.value = value
            @Suppress("DEPRECATION")
            val ok = gatt.writeCharacteristic(characteristic)
            WriteStart(ok, "boolean=$ok")
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeDescriptorCompat(
        gatt: BluetoothGatt,
        descriptor: BluetoothGattDescriptor,
        value: ByteArray,
    ): Boolean {
        return if (Build.VERSION.SDK_INT >= 33) {
            gatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            descriptor.value = value
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(descriptor)
        }
    }

    private fun writeTypeName(): String =
        if (writeType == GattWritePolicy.WRITE_TYPE_NO_RESPONSE) {
            "WRITE_TYPE_NO_RESPONSE"
        } else {
            "WRITE_TYPE_DEFAULT"
        }

    private data class WriteStart(val started: Boolean, val detail: String)
}

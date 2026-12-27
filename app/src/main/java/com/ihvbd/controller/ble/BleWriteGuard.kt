package com.ihvbd.controller.ble

import com.ihvbd.controller.protocol.Commands
import com.ihvbd.controller.protocol.Gear
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

object BleWriteGuard {
    suspend fun <T> run(block: suspend () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (timeout: TimeoutCancellationException) {
            Result.failure(timeout)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}

class BleControlWrites(
    private val writeBytes: suspend (ByteArray, String) -> Unit,
    private val writeText: suspend (String) -> Unit,
    private val pause: suspend (Long) -> Unit,
) {
    suspend fun setGear(target: Gear, current: Gear) {
        if (current == target) return
        val sequence = if (target == Gear.SPORT) Commands.gearUpSequence() else Commands.gearDownSequence()
        sequence.forEachIndexed { index, frame ->
            writeBytes(frame, "gear ${Commands.toHex(frame)}")
            if (index != sequence.lastIndex) pause(Commands.GEAR_FRAME_SPACING_MS)
        }
    }

    suspend fun applyHeldTargets(label: String, frames: List<ByteArray>) {
        frames.forEachIndexed { index, frame ->
            writeBytes(frame, "$label ${Commands.toHex(frame)}")
            if (index != frames.lastIndex) pause(Commands.GEAR_FRAME_SPACING_MS)
        }
    }

    suspend fun setUnits(mph: Boolean) {
        writeText(Commands.unitSet(mph))
        pause(80)
        writeBytes(Commands.unitBinary(mph), "unit binary")
    }
}

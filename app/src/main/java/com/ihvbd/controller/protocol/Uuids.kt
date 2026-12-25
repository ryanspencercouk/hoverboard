package com.ihvbd.controller.protocol

import java.util.UUID

object HoverUuids {
    val SERVICE: UUID = UUID.fromString("bb0cc0f0-efc4-11ed-a05b-0002a5d5c51b")
    val WRITE: UUID = UUID.fromString("bb0cc0f1-efc4-11ed-a05b-0002a5d5c51b")
    val NOTIFY: UUID = UUID.fromString("bb0cc0f4-efc4-11ed-a05b-0002a5d5c51b")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /** Service UUID bytes reversed, as they appear in the raw advertisement. */
    const val SERVICE_UUID_REVERSED_HEX = "1BC5D5A502005BA0ED11C4EFF0C00CBB"

    const val DEFAULT_PASSWORD = "000000"
    const val MODEL_IHVBD01 = "ihvbd01"
}

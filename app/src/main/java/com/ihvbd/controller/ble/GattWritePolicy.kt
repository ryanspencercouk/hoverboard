package com.ihvbd.controller.ble

object GattWritePolicy {
    const val PROPERTY_WRITE = 0x08
    const val PROPERTY_WRITE_NO_RESPONSE = 0x04
    const val WRITE_TYPE_DEFAULT = 0x02
    const val WRITE_TYPE_NO_RESPONSE = 0x01

    fun chooseWriteType(properties: Int): Int {
        val write = properties and PROPERTY_WRITE != 0
        val noResponse = properties and PROPERTY_WRITE_NO_RESPONSE != 0
        return when {
            write -> WRITE_TYPE_DEFAULT
            noResponse -> WRITE_TYPE_NO_RESPONSE
            else -> WRITE_TYPE_DEFAULT
        }
    }

    fun describe(properties: Int, writeType: Int): String {
        val typeName = if (writeType == WRITE_TYPE_NO_RESPONSE) {
            "WRITE_TYPE_NO_RESPONSE"
        } else {
            "WRITE_TYPE_DEFAULT"
        }
        return "properties=0x${properties.toString(16).uppercase()} " +
            "WRITE=${properties and PROPERTY_WRITE != 0} " +
            "WRITE_NR=${properties and PROPERTY_WRITE_NO_RESPONSE != 0} " +
            "writeType=$typeName"
    }
}

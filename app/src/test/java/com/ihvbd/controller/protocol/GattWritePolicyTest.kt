package com.ihvbd.controller.protocol

import com.ihvbd.controller.ble.DiagExport
import com.ihvbd.controller.ble.DiagLine
import com.ihvbd.controller.ble.GattWritePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GattWritePolicyTest {
    @Test
    fun prefersWriteWithResponseWhenSupported() {
        val properties = GattWritePolicy.PROPERTY_WRITE or GattWritePolicy.PROPERTY_WRITE_NO_RESPONSE
        assertEquals(GattWritePolicy.WRITE_TYPE_DEFAULT, GattWritePolicy.chooseWriteType(properties))
    }

    @Test
    fun usesNoResponseWhenThatIsTheOnlyWriteProperty() {
        assertEquals(
            GattWritePolicy.WRITE_TYPE_NO_RESPONSE,
            GattWritePolicy.chooseWriteType(GattWritePolicy.PROPERTY_WRITE_NO_RESPONSE),
        )
    }

    @Test
    fun exportIncludesConnectionHeaderAndFullLog() {
        val text = DiagExport.format(
            lines = listOf(
                DiagLine(0L, DiagLine.Direction.TX, "AA5F0608BB"),
                DiagLine(1L, DiagLine.Direction.RX, "AAF606A70BBB"),
            ),
            deviceName = "ihvbd01",
            mac = "AA:BB:CC:DD:EE:FF",
            model = "ihvbd01",
            writeInfo = "properties=0xC writeType=WRITE_TYPE_DEFAULT",
            authSummary = "Trusted",
            linkState = "CONNECTED",
        )
        assertTrue(text.contains("deviceName=ihvbd01"))
        assertTrue(text.contains("mac=AA:BB:CC:DD:EE:FF"))
        assertTrue(text.contains("model=ihvbd01"))
        assertTrue(text.contains("TX  AA5F0608BB"))
        assertTrue(text.contains("RX  AAF606A70BBB"))
    }
}

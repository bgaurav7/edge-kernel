package io.github.bgaurav7.edgekernel.lab

import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceTest {
    @Test
    fun `thermal below API 29 is unknown without reading the status`() {
        assertEquals("UNKNOWN", Device.thermalName(28) { error("status must not be read below API 29") })
    }
}

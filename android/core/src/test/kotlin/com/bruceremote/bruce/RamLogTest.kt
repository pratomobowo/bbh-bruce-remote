package com.bruceremote.bruce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RamLogTest {
    // Same layout as ramProfileLog()'s printf in Bruce's src/core/ram_profile.cpp.
    private fun line(stage: String, dma: Int) =
        "[RAMLOG] t=  5123ms stage=%-20s | heap free=%7d minEver=%7d | internal free=%7d largest=%7d dma=%7d | psram free=%8d"
            .format(stage, 101234, 90000, 98000, 45056, dma, 0)

    @Test
    fun parsesSample() {
        val s = RamLog.parse(line("feature-start", 31744))
        assertNotNull(s)
        assertEquals("feature-start", s!!.stage)
        assertEquals(101234, s.heapFree)
        assertEquals(98000, s.internalFree)
        assertEquals(31744, s.dmaLargest)
        assertFalse(s.bleFits)
    }

    @Test
    fun bleFitsAtThreshold() {
        assertTrue(RamLog.parse(line("ble-scan-post-init", 48 * 1024))!!.bleFits)
    }

    @Test
    fun keepsStageNamesWithSpaces() {
        // Bruce logs RAM_LOG("ble-scan pre-init"), padded to 20 columns.
        assertEquals("ble-scan pre-init", RamLog.parse(line("ble-scan pre-init", 1024))!!.stage)
    }

    @Test
    fun ignoresOtherLines() {
        assertNull(RamLog.parse("Selected: BLE Scan"))
        assertNull(RamLog.parse("INFO: heap free=1234"))
    }

    @Test
    fun detectsBleLowRam() {
        assertTrue(RamLog.isBleLowRam("ERR: Low RAM: free WiFi/SD first"))
        assertTrue(RamLog.isBleLowRam("[RAM] Low contiguous DMA memory for BLE, attempting to free WiFi..."))
        assertFalse(RamLog.isBleLowRam("ERR: No devices found"))
        assertFalse(RamLog.isBleLowRam("Low RAM somewhere in a label"))
    }
}

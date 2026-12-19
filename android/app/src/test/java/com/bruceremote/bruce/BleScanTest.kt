package com.bruceremote.bruce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleScanTest {
    private fun run(vararg lines: String): BleScanState? {
        var s: BleScanState? = null
        for (l in lines) s = BleScan.fold(s, l)
        return s
    }

    @Test
    fun foldsAFullScan() {
        val s = run(
            "BLESCAN start",
            "BLESCAN dev\t-42\tAA:BB:CC:DD:EE:01\tMi Band 7",
            "BLESCAN dev\t-88\t11:22:33:44:55:66\t",
            "BLESCAN end 2",
        )!!
        assertTrue(s.done)
        assertEquals(2, s.reportedCount)
        assertEquals(2, s.devices.size)
        val strong = s.sorted.first()
        assertEquals("Mi Band 7", strong.name)
        assertEquals(-42, strong.rssi)
        assertEquals(4, strong.bars)
        assertTrue(strong.hasName)
    }

    @Test
    fun startResetsPreviousResults() {
        val s = run(
            "BLESCAN start",
            "BLESCAN dev\t-50\tAA:AA:AA:AA:AA:AA\tOld",
            "BLESCAN start",
            "BLESCAN dev\t-60\tBB:BB:BB:BB:BB:BB\tNew",
        )!!
        assertFalse(s.done)
        assertEquals(1, s.devices.size)
        assertEquals("New", s.devices.first().name)
    }

    @Test
    fun sameAddressKeepsLatestReadingNotDuplicate() {
        val s = run(
            "BLESCAN start",
            "BLESCAN dev\t-80\tAA:BB:CC:DD:EE:FF\tPhone",
            "BLESCAN dev\t-55\tAA:BB:CC:DD:EE:FF\tPhone",
            "BLESCAN end 1",
        )!!
        assertEquals(1, s.devices.size)
        assertEquals(-55, s.devices.first().rssi)
    }

    @Test
    fun nameWithTabsIsKeptWhole() {
        val s = run("BLESCAN start", "BLESCAN dev\t-70\t01:02:03:04:05:06\tmy\tgadget")!!
        assertEquals("my\tgadget", s.devices.first().name)
    }

    @Test
    fun noNameIsNotTreatedAsNamed() {
        val s = run("BLESCAN start", "BLESCAN dev\t-70\t01:02:03:04:05:06\t<no name>")!!
        assertFalse(s.devices.first().hasName)
    }

    @Test
    fun endWithoutStartStillWorks() {
        val s = run("BLESCAN dev\t-65\t0A:0B:0C:0D:0E:0F\tX", "BLESCAN end 1")!!
        assertTrue(s.done)
        assertEquals(1, s.devices.size)
    }

    @Test
    fun malformedDeviceLineIsIgnored() {
        val s = run("BLESCAN start", "BLESCAN dev\tnotanumber\tAA", "BLESCAN dev\t-60\t", "BLESCAN end 0")
        assertEquals(0, s!!.devices.size)
    }

    @Test
    fun barsMapAcrossRssiRange() {
        fun bars(r: Int) = BleDevice(r, "x", "y").bars
        assertEquals(4, bars(-55))
        assertEquals(3, bars(-65))
        assertEquals(2, bars(-75))
        assertEquals(1, bars(-85))
        assertEquals(0, bars(-100))
    }

    @Test
    fun nonFeedLineLeavesStateUntouched() {
        val before = run("BLESCAN start", "BLESCAN dev\t-60\tAA:BB:CC:DD:EE:FF\tX")
        val after = BleScan.fold(before, "COMMAND: wifi scan")
        assertEquals(before, after)
        assertFalse(BleScan.isFeedLine("COMMAND: wifi scan"))
        assertTrue(BleScan.isFeedLine("BLESCAN start"))
    }

    @Test
    fun freshParserIgnoresStrayLine() {
        assertNull(BleScan.fold(null, "random serial noise"))
    }
}

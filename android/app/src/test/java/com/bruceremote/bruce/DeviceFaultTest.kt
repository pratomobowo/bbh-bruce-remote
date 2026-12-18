package com.bruceremote.bruce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceFaultTest {
    @Test
    fun detectsBrownout() {
        assertEquals(DeviceFault.BROWNOUT, DeviceFault.fromLine("Brownout detector was triggered"))
        assertEquals(DeviceFault.BROWNOUT, DeviceFault.fromLine("rst:0xf (BROWNOUT_RST),boot:0x13 (SPI_FAST_FLASH_BOOT)"))
    }

    @Test
    fun detectsWatchdogResets() {
        assertEquals(DeviceFault.WATCHDOG, DeviceFault.fromLine("rst:0x7 (TG0WDT_SYS_RESET),boot:0x13"))
        assertEquals(DeviceFault.WATCHDOG, DeviceFault.fromLine("rst:0x10 (RTCWDT_RTC_RESET),boot:0x13"))
        assertEquals(DeviceFault.WATCHDOG, DeviceFault.fromLine("E (5001) task_wdt: Task watchdog got triggered."))
    }

    @Test
    fun detectsCrash() {
        assertEquals(DeviceFault.CRASH, DeviceFault.fromLine("Guru Meditation Error: Core  1 panic'ed (LoadProhibited)."))
        assertEquals(DeviceFault.CRASH, DeviceFault.fromLine("abort() was called at PC 0x4008"))
    }

    @Test
    fun ignoresOrdinaryBootAndOutput() {
        assertNull(DeviceFault.fromLine("rst:0x1 (POWERON_RESET),boot:0x13 (SPI_FAST_FLASH_BOOT)"))
        assertNull(DeviceFault.fromLine("rst:0xc (SW_CPU_RESET),boot:0x13"))
        assertNull(DeviceFault.fromLine("Esc Pressed"))
        assertNull(DeviceFault.fromLine("Scanning.."))
    }

    @Test
    fun escPressedEchoIsHiddenAsNoise() {
        assertEquals(true, BruceLines.isRemoteNoise("Esc Pressed"))
        assertEquals(true, BruceLines.isRemoteNoise("Next Page Pressed"))
        assertEquals(false, BruceLines.isRemoteNoise("Pressed the wrong thing"))
    }
}

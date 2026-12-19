package com.bruceremote.desktop.serial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopSerialLinkTest {
    @Test
    fun identifiesChipFromVidOrDescription() {
        assertEquals("CP210x", DesktopSerialLink.chipFor(0x10C4, "whatever"))
        assertEquals("CP210x", DesktopSerialLink.chipFor(-1, "Silicon Labs CP210x UART Bridge"))
        assertEquals("CH34x", DesktopSerialLink.chipFor(0x1A86, ""))
        assertEquals("FTDI", DesktopSerialLink.chipFor(0x0403, ""))
        assertEquals("ESP USB-JTAG", DesktopSerialLink.chipFor(0x303A, ""))
        assertEquals("USB-Serial", DesktopSerialLink.chipFor(-1, "USB Serial Device (COM5)"))
        assertEquals("Serial", DesktopSerialLink.chipFor(-1, "Standard Serial over Bluetooth"))
    }

    @Test
    fun espBridgesArePreselectable() {
        // A CP2102 DevKit should be flagged so the UI can preselect it; a plain serial port should not.
        assertTrue(DesktopPortInfo("COM5", "CP210x UART Bridge", "CP210x", 0x10C4, 0xEA60).looksLikeEsp)
        assertTrue(DesktopPortInfo("COM7", "USB-JTAG", "ESP USB-JTAG", 0x303A, 0x1001).looksLikeEsp)
        assertFalse(DesktopPortInfo("COM1", "Communications Port", "Serial", -1, -1).looksLikeEsp)
    }
}

package com.bruceremote.bruce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuFilterTest {
    private fun menu(type: String, vararg labels: String) =
        BruceMenu(240, 135, type, "Main Menu", labels.toList(), active = 0)

    @Test
    fun hidesModuleEntriesOnMainMenuButKeepsIndices() {
        val m = menu("main_menu", "WiFi", "BLE", "RF", "RFID", "IR", "NRF24", "Files", "GPS", "Config")
        val v = MenuFilter.visible(m, wifiBleOnly = true)
        assertEquals(listOf("WiFi", "BLE", "Files", "Config"), v.map { it.label })
        // Bruce indices are preserved so "options N" still selects the right entry.
        assertEquals(listOf(0, 1, 6, 8), v.map { it.index })
    }

    @Test
    fun filterOffShowsEverything() {
        val m = menu("main_menu", "WiFi", "RF", "IR")
        assertEquals(3, MenuFilter.visible(m, wifiBleOnly = false).size)
    }

    @Test
    fun submenusAreNeverFiltered() {
        // A WiFi submenu entry that happens to be called "IR" must not disappear.
        val m = menu("sub_menu", "Scan", "IR", "GPS")
        assertEquals(3, MenuFilter.visible(m, wifiBleOnly = true).size)
    }

    @Test
    fun matchesLabelsLoosely() {
        assertTrue(MenuFilter.needsModule(" lora "))
        assertTrue(MenuFilter.needsModule("Wire Tools"))
        assertFalse(MenuFilter.needsModule("WiFi"))
        assertFalse(MenuFilter.needsModule("BLE"))
        assertFalse(MenuFilter.needsModule("Others"))
    }
}

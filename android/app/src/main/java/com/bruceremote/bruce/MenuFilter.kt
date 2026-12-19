package com.bruceremote.bruce

/**
 * Hides main-menu entries that need an external module (CC1101, IR, NFC...) a bare ESP32 doesn't
 * have, so the list only shows what works with the built-in radios: WiFi and BLE.
 *
 * Only the view is filtered. Every entry keeps its Bruce index, so choosing one still sends the
 * right `options N`, and turning the filter off shows everything again.
 */
object MenuFilter {
    data class Entry(val index: Int, val label: String)

    // Names come from Bruce's MenuItemInterface constructors (src/core/menu_items/*.h).
    private val NEEDS_MODULE = setOf(
        "rf", "rfid", "ir", "fm", "nrf24", "gps", "lora", "ethernet", "wire tools",
    )

    fun needsModule(label: String): Boolean = label.trim().lowercase() in NEEDS_MODULE

    fun visible(menu: BruceMenu, wifiBleOnly: Boolean): List<Entry> {
        val all = menu.options.mapIndexed { i, label -> Entry(i, label) }
        if (!wifiBleOnly || menu.type != "main_menu") return all
        return all.filterNot { needsModule(it.label) }
    }
}

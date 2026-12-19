package com.bruceremote.bruce

/**
 * Reads Bruce's RAM diagnostics from the serial log.
 *
 * Bruce prints a `[RAMLOG]` line at boot, WiFi/BLE bring-up and (with our firmware patch) each
 * time a feature starts. On boards without PSRAM, BLE only starts when the largest contiguous
 * DMA-capable block is at least [BLE_MIN_DMA] bytes; WiFi use fragments that memory, which is
 * the usual reason BLE "doesn't work" after WiFi was used.
 */
object RamLog {
    /** Bruce's RADIO_BLE_MIN_DMA_BLOCK (src/core/radio_mem.h). */
    const val BLE_MIN_DMA = 48 * 1024

    data class Sample(val stage: String, val heapFree: Int, val internalFree: Int, val dmaLargest: Int) {
        val bleFits: Boolean get() = dmaLargest >= BLE_MIN_DMA
    }

    private val LINE = Regex(
        """\[RAMLOG]\s+t=\s*\d+ms\s+stage=(.*?)\s*\|\s*heap free=\s*(\d+).*?internal free=\s*(\d+).*?dma=\s*(\d+)"""
    )

    // "ERR: Low RAM: free WiFi/SD first" from ble_scan_setup, and the radio_mem.h warning
    // printed just before Bruce tries to free WiFi to make room.
    private val BLE_LOW = listOf(
        Regex("""^ERR: Low RAM\b.*"""),
        Regex("""^\[RAM] Low contiguous DMA memory for BLE.*"""),
    )

    fun parse(line: String): Sample? {
        val m = LINE.find(line) ?: return null
        val (stage, heap, internal, dma) = m.destructured
        return Sample(stage, heap.toInt(), internal.toInt(), dma.toInt())
    }

    fun isBleLowRam(line: String): Boolean = BLE_LOW.any { it.matches(line.trim()) }
}

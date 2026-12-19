package com.bruceremote.esp

/**
 * Reads the bytes that arrive while we try to reach the bootloader and works out what the chip did.
 * The ESP32 ROM announces its boot mode in plain text at 115200, the same check esptool makes.
 */
class BootSniffer {
    enum class Verdict { SILENT, DOWNLOAD_MODE, NORMAL_BOOT, NOISE }

    var bytes = 0L
        private set
    private val tail = StringBuilder()

    fun reset() {
        bytes = 0
        tail.setLength(0)
    }

    fun feed(buf: ByteArray, n: Int) {
        for (i in 0 until n) {
            val c = buf[i].toInt() and 0xFF
            // Keep readable text only; a firmware talking at another baud is counted, not stored.
            if (c in 0x20..0x7E) tail.append(c.toChar()) else if (c == '\n'.code) tail.append(' ')
        }
        bytes += n
        if (tail.length > MAX_TAIL) tail.delete(0, tail.length - MAX_TAIL)
    }

    val sawDownloadMode: Boolean get() = tail.contains("waiting for download") || tail.contains("DOWNLOAD_BOOT")

    /** The strapping value the ROM printed (`boot:0x13`), or null when it printed none. */
    val bootMode: String? get() = BOOT_RE.findAll(tail).lastOrNull()?.groupValues?.get(1)

    val verdict: Verdict
        get() = when {
            sawDownloadMode -> Verdict.DOWNLOAD_MODE
            bootMode != null -> Verdict.NORMAL_BOOT
            bytes >= NOISE_MIN_BYTES -> Verdict.NOISE
            else -> Verdict.SILENT
        }

    companion object {
        private const val MAX_TAIL = 800
        private const val NOISE_MIN_BYTES = 16
        private val BOOT_RE = Regex("""boot:0x([0-9a-fA-F]+)""")
    }
}

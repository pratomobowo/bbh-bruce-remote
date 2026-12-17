package com.bruceremote.bruce

import java.io.ByteArrayOutputStream

/**
 * Splits Bruce's serial output into text lines and binary screen packets.
 *
 * Screen packets (from "display start") are `0xAA, size, fn, payload...` and share the wire with
 * normal text. A packet is only accepted when its fn and size are consistent with the tft_logger
 * format; anything else is treated as text, so a stray 0xAA in log output does not derail parsing.
 */
class BruceStreamParser(
    private val onLine: (String) -> Unit,
    private val onPacket: (ByteArray) -> Unit,
) {
    private val text = ByteArrayOutputStream(256)
    private var packet: ByteArray? = null
    private var packetPos = 0

    // 0 = text, 1 = saw 0xAA, 2 = saw size (waiting fn)
    private var headerState = 0
    private var headerSize = 0

    fun feed(data: ByteArray, length: Int = data.size) {
        for (i in 0 until length) feedByte(data[i].toInt() and 0xFF)
    }

    private fun feedByte(b: Int) {
        val p = packet
        if (p != null) {
            p[packetPos++] = b.toByte()
            if (packetPos == p.size) {
                packet = null
                onPacket(p)
            }
            return
        }
        when (headerState) {
            1 -> {
                if (b in MIN_PACKET..MAX_PACKET) {
                    headerSize = b
                    headerState = 2
                } else {
                    headerState = 0
                    appendText(HEADER)
                    feedByte(b)
                }
            }
            2 -> {
                headerState = 0
                if (isValidHeader(b, headerSize)) {
                    flushText()
                    val np = ByteArray(headerSize)
                    np[0] = HEADER.toByte()
                    np[1] = headerSize.toByte()
                    np[2] = b.toByte()
                    if (headerSize == 3) onPacket(np) else { packet = np; packetPos = 3 }
                } else {
                    appendText(HEADER)
                    appendText(headerSize)
                    feedByte(b)
                }
            }
            else -> {
                if (b == HEADER) headerState = 1 else appendText(b)
            }
        }
    }

    private fun appendText(b: Int) {
        when (b) {
            '\n'.code -> flushText()
            '\r'.code -> Unit
            else -> {
                text.write(b)
                if (text.size() >= MAX_LINE) flushText()
            }
        }
    }

    private fun flushText() {
        if (text.size() == 0) return
        val line = text.toString(Charsets.UTF_8.name())
        text.reset()
        onLine(line)
    }

    /** Emits a pending partial line (e.g. the "# " prompt) after the stream goes quiet. */
    fun flushPending() {
        if (packet == null && headerState == 0) flushText()
    }

    companion object {
        const val HEADER = 0xAA
        private const val MIN_PACKET = 3
        private const val MAX_PACKET = 128
        private const val MAX_LINE = 2048

        /** Exact packet size per fn for fixed-layout packets; -1 = variable length with a minimum. */
        private val FIXED_SIZE = mapOf(
            0 to 5, 1 to 13, 2 to 13, 3 to 15, 4 to 15, 5 to 11, 6 to 11, 7 to 17, 8 to 17,
            9 to 13, 10 to 13, 11 to 13, 12 to 19, 13 to 17, 19 to 9, 20 to 11, 21 to 11, 99 to 8,
        )
        private val MIN_SIZE = mapOf(14 to 13, 15 to 13, 16 to 13, 17 to 13, 18 to 12)

        fun isValidHeader(fn: Int, size: Int): Boolean {
            FIXED_SIZE[fn]?.let { return it == size }
            MIN_SIZE[fn]?.let { return size >= it }
            return false
        }
    }
}

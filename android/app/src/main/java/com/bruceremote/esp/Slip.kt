package com.bruceremote.esp

import java.io.ByteArrayOutputStream

object Slip {
    const val END: Int = 0xC0
    const val ESC: Int = 0xDB
    const val ESC_END: Int = 0xDC
    const val ESC_ESC: Int = 0xDD

    fun encode(payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(payload.size + 8)
        out.write(END)
        for (b in payload) {
            when (b.toInt() and 0xFF) {
                END -> { out.write(ESC); out.write(ESC_END) }
                ESC -> { out.write(ESC); out.write(ESC_ESC) }
                else -> out.write(b.toInt())
            }
        }
        out.write(END)
        return out.toByteArray()
    }
}

/**
 * Incremental SLIP decoder: bytes outside a frame are ignored (boot log noise).
 *
 * Every END both closes a frame and opens the next one. Line noise that happens to contain an END
 * would otherwise swallow the real frame that follows it.
 */
class SlipDecoder {
    private val frame = ByteArrayOutputStream(512)
    private var inFrame = false
    private var escaping = false

    /** Feeds one byte; returns a complete frame when one ends, else null. */
    fun feed(byte: Int): ByteArray? {
        val b = byte and 0xFF
        if (!inFrame) {
            if (b == Slip.END) {
                inFrame = true
                frame.reset()
            }
            return null
        }
        if (escaping) {
            escaping = false
            when (b) {
                Slip.ESC_END -> frame.write(Slip.END)
                Slip.ESC_ESC -> frame.write(Slip.ESC)
                else -> { inFrame = false; frame.reset() }
            }
            return null
        }
        return when (b) {
            Slip.END -> {
                if (frame.size() == 0) {
                    // Back-to-back END bytes: treat the second as the start of the next frame.
                    null
                } else {
                    val done = frame.toByteArray()
                    frame.reset()
                    done
                }
            }
            Slip.ESC -> { escaping = true; null }
            else -> {
                frame.write(b)
                // No ROM reply is anywhere near this long: it is noise, so wait for the next END.
                if (frame.size() > MAX_FRAME) reset()
                null
            }
        }
    }

    fun reset() {
        frame.reset()
        inFrame = false
        escaping = false
    }

    private companion object {
        const val MAX_FRAME = 8192
    }
}

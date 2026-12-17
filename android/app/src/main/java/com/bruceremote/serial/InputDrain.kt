package com.bruceremote.serial

import java.io.IOException

/** The USB-serial bridge keeps sending stale data that cannot come from the UART; only a replug clears it. */
class StuckBridgeException :
    IOException("Chip USB-serial nyangkut (terus mengirim data sampah). Cabut ESP32, tunggu 10 detik, colok lagi.")

object InputDrain {
    const val MAX_DRAIN_MS = 500L
    private const val BUFFER_SLACK_BYTES = 4096L

    /**
     * Calls [readOnce] until the line goes quiet, for at most [MAX_DRAIN_MS].
     *
     * A chatty firmware may legitimately never go quiet, so running out of time is not an error by itself.
     * Receiving far more than [baud] allows is: some CP2102s end up replaying the same packet forever.
     */
    fun drain(baud: Int, nowMs: () -> Long = { System.nanoTime() / 1_000_000L }, readOnce: () -> Int) {
        val start = nowMs()
        var total = 0L
        while (true) {
            val n = readOnce()
            if (n <= 0) return
            total += n
            val elapsed = nowMs() - start
            if (elapsed >= MAX_DRAIN_MS) {
                val lineLimit = baud / 10L * elapsed / 1000L
                if (total > lineLimit * 2 + BUFFER_SLACK_BYTES) throw StuckBridgeException()
                return
            }
        }
    }
}

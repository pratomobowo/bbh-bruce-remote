package com.bruceremote.serial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class InputDrainTest {
    private var now = 0L

    /** Simulates a line that delivers [bytes] every [everyMs] and never goes quiet. */
    private fun endless(bytes: Int, everyMs: Long): () -> Int = { now += everyMs; bytes }

    @Test
    fun stopsWhenLineGoesQuiet() {
        val reads = ArrayDeque(listOf(64, 64, 10, 0, 99))
        InputDrain.drain(115200, { now }) { now += 5; reads.removeFirst() }
        assertEquals(listOf(99), reads.toList())
    }

    @Test
    fun chattyFirmwareIsBoundedButNotAnError() {
        InputDrain.drain(115200, { now }, endless(bytes = 115, everyMs = 10))
        assertTrue(now in InputDrain.MAX_DRAIN_MS..InputDrain.MAX_DRAIN_MS + 20)
    }

    @Test
    fun impossibleDataRateMeansStuckBridge() {
        // Measured on a wedged CP2102: 46-byte packets at ~87 KB/s while the UART was disabled.
        try {
            InputDrain.drain(115200, { now }, endless(bytes = 87, everyMs = 1))
            fail("expected stuck bridge")
        } catch (_: StuckBridgeException) {
        }
        assertTrue(now <= InputDrain.MAX_DRAIN_MS + 1)
    }
}

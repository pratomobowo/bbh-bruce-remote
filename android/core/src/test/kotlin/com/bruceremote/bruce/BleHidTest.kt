package com.bruceremote.bruce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleHidTest {
    private val mediaMenu = listOf(
        "ScreenShot", "Play/Pause", "Stop", "Next Track", "Prev Track",
        "Volume +", "Volume -", "Hold Vol +", "Mute", "Main Menu",
    )

    @Test
    fun recognisesMediaMenuAndKeepsRealIndices() {
        val b = BleHid.mediaButtons(mediaMenu)!!
        fun idx(k: BleHid.Media) = b.first { it.kind == k }.index
        assertEquals(1, idx(BleHid.Media.PLAY_PAUSE))
        assertEquals(3, idx(BleHid.Media.NEXT))
        assertEquals(4, idx(BleHid.Media.PREV))
        assertEquals(5, idx(BleHid.Media.VOL_UP))
        assertEquals(6, idx(BleHid.Media.VOL_DOWN))
        assertEquals(8, idx(BleHid.Media.MUTE))
        assertEquals(2, idx(BleHid.Media.STOP))
        assertEquals(0, idx(BleHid.Media.SCREENSHOT))
    }

    @Test
    fun padIsInDisplayOrderNotMenuOrder() {
        val b = BleHid.mediaButtons(mediaMenu)!!
        assertEquals(
            listOf(
                BleHid.Media.PREV, BleHid.Media.PLAY_PAUSE, BleHid.Media.NEXT,
                BleHid.Media.VOL_DOWN, BleHid.Media.MUTE, BleHid.Media.VOL_UP,
                BleHid.Media.STOP, BleHid.Media.SCREENSHOT,
            ),
            b.map { it.kind },
        )
    }

    @Test
    fun indicesSurviveUpstreamReorder() {
        val reordered = listOf("Play/Pause", "Next Track", "Prev Track", "Volume +", "Volume -", "Mute")
        val b = BleHid.mediaButtons(reordered)!!
        assertEquals(0, b.first { it.kind == BleHid.Media.PLAY_PAUSE }.index)
        assertEquals(1, b.first { it.kind == BleHid.Media.NEXT }.index)
    }

    @Test
    fun ordinaryMenuIsNotAMediaRemote() {
        assertNull(BleHid.mediaButtons(listOf("WiFi", "BLE", "RF", "Config")))
        assertNull(BleHid.mediaButtons(emptyList()))
    }

    @Test
    fun detectsPresenterFromScreenRows() {
        assertTrue(BleHid.isPresenter(listOf("PRESENTER", "Time", "<< PREV | SEL | NEXT >>")))
        assertTrue(BleHid.isPresenter(listOf("presenter")))
        assertFalse(BleHid.isPresenter(listOf("Scanning..", "Mi Band 7")))
        assertFalse(BleHid.isPresenter(emptyList()))
    }
}

package com.bruceremote.bruce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleBeaconTest {
    // What Bruce's iBeacon screen actually draws (drawMainBorderWithTitle + padprintln lines).
    private val beaconScreen = listOf(
        "iBeacon",
        "",
        "UUID:e4c159a0-8c82-11e6-bdf4-0800200c9a66",
        "",
        "Press Any key to STOP.",
    )

    // The BLE menu merely lists iBeacon as an option — no live broadcast, no stop hint.
    private val bleMenu = listOf(
        "BLE Menu", "Media Cmds", "BLE Scan", "iBeacon", "Bad BLE", "BLE Spam", "BLE Sniffer",
    )

    @Test
    fun recognisesLiveBeaconScreen() {
        assertTrue(BleBeacon.isBeacon(beaconScreen))
    }

    @Test
    fun doesNotTriggerOnBleMenuThatMerelyListsIBeacon() {
        // Guard against the obvious false positive: the menu contains the word but isn't broadcasting.
        assertFalse(BleBeacon.isBeacon(bleMenu))
    }

    @Test
    fun needsBothTitleAndStopHint() {
        assertFalse(BleBeacon.isBeacon(listOf("iBeacon", "UUID:abc")))
        assertFalse(BleBeacon.isBeacon(listOf("Press Any key to STOP.")))
    }

    @Test
    fun parsesProximityUuid() {
        assertEquals("e4c159a0-8c82-11e6-bdf4-0800200c9a66", BleBeacon.parse(beaconScreen).uuid)
    }

    @Test
    fun uuidNullBeforeItIsDrawn() {
        // The title+stop can be on screen a frame before the UUID line arrives.
        val early = listOf("iBeacon", "", "Press Any key to STOP.")
        assertTrue(BleBeacon.isBeacon(early))
        assertNull(BleBeacon.parse(early).uuid)
    }

    @Test
    fun parseToleratesSpacingAroundUuid() {
        val rows = listOf("iBeacon", "  UUID:  11223344-5566  ", "Press Any key to STOP.")
        assertEquals("11223344-5566", BleBeacon.parse(rows).uuid)
    }
}

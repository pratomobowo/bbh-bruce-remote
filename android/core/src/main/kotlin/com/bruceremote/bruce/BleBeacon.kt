package com.bruceremote.bruce

/**
 * Recognises Bruce's iBeacon broadcast screen from the native screen-text rows, so the app can show a
 * tidy native status panel (what it's transmitting + a STOP button) in place of the raw mirror.
 *
 * Read-only by design: the broadcast's name, UUID, major and minor are fixed in Bruce's firmware, and
 * this app neither sets nor edits them. There is deliberately no UUID editor — letting a user forge an
 * arbitrary proximity UUID is exactly how a real venue's beacon would be impersonated. So this is just a
 * status view over the fixed Bruce beacon plus a stop control; it adds no new capability.
 */
object BleBeacon {
    /** What the iBeacon screen is reporting: the proximity UUID it prints, if shown yet. */
    data class BeaconState(val uuid: String?)

    /**
     * True only when Bruce is actually on its iBeacon broadcast screen. Both markers are required so the
     * BLE menu (whose list merely *contains* an "iBeacon" option) never trips this: the stop hint is
     * drawn only once the beacon is live.
     */
    fun isBeacon(rows: List<String>): Boolean {
        val hasTitle = rows.any { it.contains("iBeacon", ignoreCase = true) }
        val hasStop = rows.any { it.contains("Press Any key to STOP", ignoreCase = true) }
        return hasTitle && hasStop
    }

    /** Pull the proximity UUID from the "UUID:...." line Bruce draws, or null if it isn't on screen yet. */
    fun parse(rows: List<String>): BeaconState {
        val line = rows.firstOrNull { it.trim().startsWith("UUID:", ignoreCase = true) }
        val uuid = line?.trim()?.substring(5)?.trim()?.takeIf { it.isNotEmpty() }
        return BeaconState(uuid)
    }
}

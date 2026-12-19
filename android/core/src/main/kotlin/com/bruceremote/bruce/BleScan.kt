package com.bruceremote.bruce

/** One device seen by Bruce's BLE scan, parsed from the firmware's `BLESCAN dev` feed lines. */
data class BleDevice(val rssi: Int, val address: String, val name: String) {
    val hasName: Boolean get() = name.isNotBlank() && name != "<no name>"

    /** 0..4 bars from RSSI, the usual rough BLE mapping. */
    val bars: Int get() = when {
        rssi >= -60 -> 4
        rssi >= -70 -> 3
        rssi >= -80 -> 2
        rssi >= -90 -> 1
        else -> 0
    }
}

/** A BLE scan in progress or finished: devices seen so far, newest-strongest first. */
data class BleScanState(
    val devices: List<BleDevice> = emptyList(),
    val done: Boolean = false,
    val reportedCount: Int = 0,
) {
    /** Devices sorted by signal, strongest first; named ones win ties. */
    val sorted: List<BleDevice> get() = devices.sortedWith(
        compareByDescending<BleDevice> { it.rssi }.thenByDescending { it.hasName },
    )
}

/**
 * Folds the firmware's BLE-scan feed into a [BleScanState].
 *
 * The feed is plain serial lines, one scan being:
 *   BLESCAN start
 *   BLESCAN dev\t<rssi>\t<addr>\t<name>   (zero or more; name may be empty)
 *   BLESCAN end <count>
 */
object BleScan {
    private const val PREFIX = "BLESCAN"

    fun isFeedLine(line: String): Boolean = line.trimStart().startsWith(PREFIX)

    /** Applies one line to [state], returning the new state, or [state] unchanged if the line is not ours. */
    fun fold(state: BleScanState?, line: String): BleScanState? {
        val t = line.trimStart()
        if (!t.startsWith(PREFIX)) return state
        val rest = t.removePrefix(PREFIX).trim()
        return when {
            rest == "start" -> BleScanState()
            rest.startsWith("end") -> {
                val base = state ?: BleScanState()
                base.copy(done = true, reportedCount = rest.removePrefix("end").trim().toIntOrNull() ?: base.devices.size)
            }
            rest.startsWith("dev") -> {
                val dev = parseDevice(rest.removePrefix("dev")) ?: return state
                val base = state ?: BleScanState()
                // A device can re-advertise within one scan; keep the latest reading, not a duplicate.
                val merged = base.devices.filterNot { it.address.equals(dev.address, ignoreCase = true) } + dev
                base.copy(devices = merged)
            }
            else -> state
        }
    }

    private fun parseDevice(payload: String): BleDevice? {
        // payload starts with the tab after "dev": <rssi>\t<addr>\t<name...>
        val parts = payload.removePrefix("\t").split('\t')
        if (parts.size < 2) return null
        val rssi = parts[0].trim().toIntOrNull() ?: return null
        val address = parts[1].trim()
        if (address.isEmpty()) return null
        val name = if (parts.size >= 3) parts.subList(2, parts.size).joinToString("\t").trim() else ""
        return BleDevice(rssi, address, name)
    }
}

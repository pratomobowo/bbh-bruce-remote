package com.bruceremote.bruce

/** Why the ESP32 restarted on its own, as read from its boot/panic output on the serial line. */
enum class DeviceFault(val title: String, val hint: String) {
    BROWNOUT(
        "ESP32 restart: tegangan drop (brownout)",
        "Daya dari port USB HP kurang kuat, biasanya saat WiFi memancar. " +
            "Coba hub USB berdaya / powerbank di jalur OTG, kabel lebih pendek, atau kabel yang bagus.",
    ),
    WATCHDOG(
        "ESP32 restart: fitur macet (watchdog)",
        "Firmware nge-hang lalu di-reset otomatis. Kalau terjadi di fitur yang sama terus, " +
            "catat fitur dan langkahnya.",
    ),
    CRASH(
        "ESP32 crash (error firmware)",
        "Bruce crash lalu restart. Cek tab Term untuk baris 'Guru Meditation' / 'Backtrace' " +
            "dan catat fitur yang lagi dipakai.",
    ),
    ;

    companion object {
        private val WDT_RESET = Regex("""rst:0x[0-9a-fA-F]+ \((TG[01]WDT_SYS_RESET|RTCWDT_\w+|OWDT_RESET)\)""")

        /** Returns the fault a serial line reveals, or null for ordinary output. */
        fun fromLine(line: String): DeviceFault? = when {
            line.contains("Brownout detector was triggered", ignoreCase = true) ||
                line.contains("BROWNOUT_RST") -> BROWNOUT
            line.contains("Task watchdog got triggered", ignoreCase = true) ||
                line.contains("Interrupt wdt timeout", ignoreCase = true) ||
                WDT_RESET.containsMatchIn(line) -> WATCHDOG
            line.contains("Guru Meditation Error") ||
                line.contains("abort() was called") -> CRASH
            else -> null
        }
    }
}

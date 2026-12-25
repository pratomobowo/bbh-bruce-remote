package com.bruceremote.bruce

/**
 * BBH Tools feeds (PROTOCOL.md v1.4, fase 1-3): WIDS, JAM, CAPTURE, SENTRY,
 * PROFILE, KARMA. Same shape as [BleScan]: data models + pure `fold(state, line)`
 * parsers over the firmware's serial lines. The ViewModel folds every line
 * through the feeds it cares about; non-matching lines return state unchanged.
 */

// ============================ WIDS (F2) ============================

/** One device in the WIDS table. `dev` lines carry mac/vendor/rssi/count/type; `det` lines enrich ssid/channel/flags. */
data class WidsEntry(
    val mac: String,
    val vendor: String = "",
    val rssi: Int = 0,
    val count: Int = 0,
    val type: String = "ap", // "ap" | "probe"
    val ssid: String = "",
    val channel: Int = 0,
    val known: Boolean = false,
    val evilTwin: Boolean = false,
) {
    val label: String get() = ssid.ifBlank { "<hidden>" }
}

data class WidsState(
    val entries: List<WidsEntry> = emptyList(),
    val reportedCount: Int? = null,
) {
    val sorted: List<WidsEntry> get() = entries.sortedByDescending { it.rssi }
}

object WidsFeed {
    private const val PREFIX = "WIDS"

    fun isFeedLine(line: String): Boolean = line.trimStart().startsWith(PREFIX)

    fun fold(state: WidsState?, line: String): WidsState? {
        val t = line.trimStart()
        if (!t.startsWith(PREFIX)) return state
        val rest = t.removePrefix(PREFIX)
        return when {
            rest.startsWith(" count=") -> {
                val base = state ?: WidsState()
                base.copy(reportedCount = rest.substringAfter("count=").trim().toIntOrNull())
            }
            rest.startsWith(" dev\t") -> {
                val parts = rest.removePrefix(" dev\t").split('\t')
                if (parts.size < 5) return state
                val mac = parts[0].trim()
                if (mac.isEmpty()) return state
                val entry = WidsEntry(
                    mac = mac,
                    vendor = parts[1].trim(),
                    rssi = parts[2].trim().toIntOrNull() ?: 0,
                    count = parts[3].trim().toIntOrNull() ?: 0,
                    type = parts[4].trim().ifBlank { "ap" },
                )
                val base = state ?: WidsState()
                // Re-scans update the existing record instead of duplicating it.
                val merged = base.entries.filterNot { it.mac.equals(entry.mac, ignoreCase = true) } + entry
                base.copy(entries = merged)
            }
            rest.startsWith(" det\t") -> {
                val parts = rest.removePrefix(" det\t").split('\t')
                if (parts.size < 4) return state
                val mac = parts[0].trim()
                if (mac.isEmpty()) return state
                val ssid = parts[1].trim()
                val channel = parts[2].removePrefix("ch").toIntOrNull() ?: 0
                val flags = parts[3]
                val known = flags.contains("known")
                val evil = flags.contains("evil-twin")
                val base = state ?: WidsState()
                val idx = base.entries.indexOfFirst { it.mac.equals(mac, ignoreCase = true) }
                val entries = if (idx >= 0) {
                    val old = base.entries[idx]
                    base.entries.toMutableList().also {
                        it[idx] = old.copy(ssid = ssid, channel = channel, known = known, evilTwin = evil)
                    }
                } else {
                    base.entries + WidsEntry(mac = mac, ssid = ssid, channel = channel, known = known, evilTwin = evil)
                }
                base.copy(entries = entries)
            }
            else -> state
        }
    }
}

// ============================ JAM (F3) ============================

/** Total Denial progress: `JAM state=<idle|wifi|ble|combo> remaining=<ms>` once per second + final cycles line. */
data class JamState(
    val state: String = "idle",
    val remainingMs: Long = 0,
    val cycles: Long = 0,
) {
    val running: Boolean get() = state != "idle"
}

object JamFeed {
    private const val PREFIX = "JAM"

    fun isFeedLine(line: String): Boolean = line.trimStart().startsWith(PREFIX)

    fun fold(state: JamState?, line: String): JamState? {
        val t = line.trimStart()
        if (!t.startsWith(PREFIX)) return state
        val rest = t.removePrefix(PREFIX).trim()
        if (!rest.startsWith("state=")) return state
        var s = state ?: JamState()
        for (tok in rest.split(Regex("\\s+"))) {
            val k = tok.substringBefore('=')
            val v = tok.substringAfter('=')
            when (k) {
                "state" -> s = s.copy(state = v)
                "remaining" -> s = s.copy(remainingMs = v.toLongOrNull() ?: 0)
                "cycles" -> s = s.copy(cycles = v.toLongOrNull() ?: s.cycles)
            }
        }
        return s
    }
}

// ============================ CAPTURE (F4) ============================

data class CaptureEntry(
    val path: String,
    val ssid: String = "",
    val bssid: String = "",
    val channel: Int = 0,
    val status: String = "pending", // pending | cracked | failed
    val tsMs: Long = 0,
)

data class CaptureState(
    val entries: List<CaptureEntry> = emptyList(),
    val reportedCount: Int? = null,
)

object CaptureFeed {
    private const val PREFIX = "CAPTURE"

    fun isFeedLine(line: String): Boolean = line.trimStart().startsWith(PREFIX)

    fun fold(state: CaptureState?, line: String): CaptureState? {
        val t = line.trimStart()
        if (!t.startsWith(PREFIX)) return state
        val rest = t.removePrefix(PREFIX)
        return when {
            // `CAPTURE list (<n>)` header: the rec lines that follow are the full list.
            rest.startsWith(" list ") -> {
                val base = state ?: CaptureState()
                base.copy(
                    entries = emptyList(),
                    reportedCount = rest.substringAfter("(").trimEnd(')').toIntOrNull(),
                )
            }
            // `CAPTURE saved <path> handshake <ssid>` — one capture just happened.
            rest.startsWith(" saved ") -> {
                val body = rest.removePrefix(" saved ")
                val hs = body.indexOf(" handshake ")
                val path = if (hs >= 0) body.substring(0, hs) else body.substringBefore(' ')
                val ssid = if (hs >= 0) body.substring(hs + " handshake ".length) else ""
                val base = state ?: CaptureState()
                base.copy(entries = base.entries + CaptureEntry(path = path, ssid = ssid))
            }
            // `CAPTURE rec\t<path>\t<ssid>\t<bssid>\tch<n>\t<status>\t<ts>`
            rest.startsWith(" rec\t") -> {
                val parts = rest.removePrefix(" rec\t").split('\t')
                if (parts.size < 6) return state
                val base = state ?: CaptureState()
                base.copy(
                    entries = base.entries + CaptureEntry(
                        path = parts[0],
                        ssid = parts[1],
                        bssid = parts[2],
                        channel = parts[3].removePrefix("ch").toIntOrNull() ?: 0,
                        status = parts[4],
                        tsMs = parts[5].toLongOrNull() ?: 0,
                    ),
                )
            }
            else -> state
        }
    }
}

// ============================ SENTRY (F6) ============================

data class SentryChannel(val channel: Int, val frames: Int, val ssids: Int, val bestRssi: Int)

data class SentryState(
    val channels: List<SentryChannel> = emptyList(),
    val durationMs: Long? = null,
    val done: Boolean = false,
)

object SentryFeed {
    private const val PREFIX = "SENTRY"

    fun isFeedLine(line: String): Boolean = line.trimStart().startsWith(PREFIX)

    fun fold(state: SentryState?, line: String): SentryState? {
        val t = line.trimStart()
        if (!t.startsWith(PREFIX)) return state
        val rest = t.removePrefix(PREFIX).trim()
        return when {
            rest.startsWith("start ") -> {
                val base = state ?: SentryState()
                base.copy(
                    channels = emptyList(),
                    done = false,
                    durationMs = rest.substringAfter("durationMs=").substringBefore(' ').toLongOrNull()
                        ?: base.durationMs,
                )
            }
            rest.startsWith("ch=") -> {
                var ch = 0
                var frames = 0
                var ssids = 0
                var best = -128
                for (tok in rest.split(Regex("\\s+"))) {
                    val k = tok.substringBefore('=')
                    val v = tok.substringAfter('=').toIntOrNull() ?: continue
                    when (k) {
                        "ch" -> ch = v
                        "frames" -> frames = v
                        "ssids" -> ssids = v
                        "best" -> best = v
                    }
                }
                val base = state ?: SentryState()
                base.copy(channels = base.channels + SentryChannel(ch, frames, ssids, best))
            }
            rest.startsWith("done") -> {
                val base = state ?: SentryState()
                base.copy(done = true)
            }
            else -> state
        }
    }
}

// ============================ PROFILE (F1) ============================

/** One entry from `PROFILE item <name> | <n> steps | <desc> | <path>`. */
data class ProfileItem(val name: String, val steps: Int, val description: String, val path: String)

/** ProfileRunner progress: start / step=i/n do=x state=y / end. `available` fills from `profile list`. */
data class ProfileState(
    val name: String = "",
    val stepIndex: Int = 0,
    val stepCount: Int = 0,
    val currentStep: String = "",
    val stepState: String = "", // running | done | failed
    val done: Boolean = false,
    val allOk: Boolean? = null,
    val available: List<ProfileItem> = emptyList(),
    val listedCount: Int? = null,
) {
    val running: Boolean get() = name.isNotEmpty() && !done
    val progress: Float get() = if (stepCount > 0) stepIndex.toFloat() / stepCount else 0f
}

object ProfileFeed {
    private const val PREFIX = "PROFILE"

    fun isFeedLine(line: String): Boolean = line.trimStart().startsWith(PREFIX)

    fun fold(state: ProfileState?, line: String): ProfileState? {
        val t = line.trimStart()
        if (!t.startsWith(PREFIX)) return state
        val rest = t.removePrefix(PREFIX).trim()
        return when {
            rest.startsWith("list ") -> {
                val base = state ?: ProfileState()
                base.copy(
                    available = emptyList(),
                    listedCount = rest.substringAfter("(").trimEnd(')').toIntOrNull(),
                )
            }
            rest.startsWith("item ") -> {
                val base = state ?: ProfileState()
                val parts = rest.removePrefix("item ").split(" | ")
                if (parts.size < 4) return state
                val item = ProfileItem(
                    name = parts[0].trim(),
                    steps = parts[1].trim().removeSuffix("steps").trim().toIntOrNull() ?: 0,
                    description = parts[2].trim(),
                    path = parts[3].trim(),
                )
                base.copy(available = base.available + item)
            }
            rest.startsWith("start ") -> ProfileState(name = rest.removePrefix("start ").trim())
            rest.startsWith("step=") -> {
                val base = state ?: ProfileState()
                var idx = base.stepIndex
                var count = base.stepCount
                var step = ""
                var st = ""
                for (tok in rest.split(Regex("\\s+"))) {
                    val k = tok.substringBefore('=')
                    val v = tok.substringAfter('=')
                    when (k) {
                        "step" -> {
                            val p = v.split('/')
                            idx = p.getOrNull(0)?.toIntOrNull() ?: idx
                            count = p.getOrNull(1)?.toIntOrNull() ?: count
                        }
                        "do" -> step = v
                        "state" -> st = v
                    }
                }
                base.copy(stepIndex = idx, stepCount = count, currentStep = step, stepState = st)
            }
            rest.startsWith("end ") -> {
                val body = rest.removePrefix("end ")
                val base = state ?: ProfileState()
                base.copy(
                    done = true,
                    allOk = body.endsWith("done"),
                    name = body.substringBefore(' ').ifBlank { base.name },
                )
            }
            else -> state
        }
    }
}

// ============================ KARMA (F7) ============================

/** Known-SSID list changes (`karma add|del|clear`); the plain `known (n)` list body shows in the terminal view. */
data class KarmaState(
    val known: List<String> = emptyList(),
    val lastAction: String = "",
    val lastCount: Int? = null,
)

object KarmaFeed {
    private const val PREFIX = "KARMA"

    fun isFeedLine(line: String): Boolean = line.trimStart().startsWith(PREFIX)

    /** "<ssid> (<n> total)" / "<ssid> (<n> left)" -> n */
    private fun tailCount(body: String): Int? {
        val idx = body.lastIndexOf(" (")
        if (idx < 0) return null
        return body.substring(idx + 2).trim().trimEnd(')').substringBefore(' ').toIntOrNull()
    }

    private fun splitSsid(body: String): String {
        val idx = body.lastIndexOf(" (")
        return if (idx >= 0) body.substring(0, idx) else body
    }

    fun fold(state: KarmaState?, line: String): KarmaState? {
        val t = line.trimStart()
        if (!t.startsWith(PREFIX)) return state
        val rest = t.removePrefix(PREFIX).trim()
        return when {
            rest.startsWith("known add ") -> {
                val base = state ?: KarmaState()
                val body = rest.removePrefix("known add ")
                val ssid = splitSsid(body)
                if (ssid.isEmpty()) return state
                val known = base.known.filterNot { it.equals(ssid, ignoreCase = true) } + ssid
                base.copy(known = known, lastAction = "add:$ssid", lastCount = tailCount(body))
            }
            rest.startsWith("known del ") -> {
                val base = state ?: KarmaState()
                val body = rest.removePrefix("known del ")
                val ssid = splitSsid(body)
                base.copy(
                    known = base.known.filterNot { it.equals(ssid, ignoreCase = true) },
                    lastAction = "del:$ssid",
                    lastCount = tailCount(body),
                )
            }
            rest == "known cleared" -> (state ?: KarmaState()).copy(known = emptyList(), lastAction = "clear")
            rest.startsWith("known (") -> {
                val base = state ?: KarmaState()
                base.copy(lastCount = rest.substringAfter("(").trimEnd(')').toIntOrNull())
            }
            else -> state
        }
    }
}

// ============================ JOURNAL (F8) ============================

/**
 * Engagement journal report: the firmware prints `JOURNAL start`, the raw
 * markdown, then `JOURNAL end`. Unlike the other feeds this one collects the
 * UNPREFIXED markdown lines between the markers, so the ViewModel folds it
 * ungated (every line goes through JournalFeed.fold).
 */
data class JournalState(
    val lines: List<String> = emptyList(),
    val collecting: Boolean = false,
    val done: Boolean = false,
)

object JournalFeed {
    private const val PREFIX = "JOURNAL"

    fun isFeedLine(line: String): Boolean = line.trimStart().startsWith(PREFIX)

    fun fold(state: JournalState?, line: String): JournalState? {
        val t = line.trimStart()
        val s = state ?: JournalState()
        return when {
            t == "$PREFIX start" -> s.copy(lines = emptyList(), collecting = true, done = false)
            t == "$PREFIX end" -> s.copy(collecting = false, done = true)
            s.collecting -> s.copy(lines = s.lines + line)
            else -> s
        }
    }
}

// ============================ combined helper ============================

object BbhFeeds {
    private val prefixes = listOf("WIDS", "JAM", "CAPTURE", "SENTRY", "PROFILE", "KARMA", "JOURNAL")

    /** True when the line belongs to any BBH Tools feed (used to skip NOISE classification). */
    fun isFeedLine(line: String): Boolean {
        val t = line.trimStart()
        return prefixes.any { t.startsWith(it) }
    }
}

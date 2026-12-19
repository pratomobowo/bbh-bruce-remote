package com.bruceremote.bruce

import org.json.JSONObject

data class BruceMenu(
    val width: Int,
    val height: Int,
    val type: String,
    val title: String,
    val options: List<String>,
    val active: Int,
    // Bruce >=1.3.0-remote reports whether a menu is actually on screen. Null when the firmware
    // predates it (then the app falls back to "a feature is running when there are no options").
    val menuVisible: Boolean? = null,
    // Present only while Bruce's on-screen text keyboard is open (so the app can offer the phone
    // keyboard instead). Null on older firmware, which never sends the object.
    val keyboard: Keyboard? = null,
) {
    /** A text-entry prompt Bruce is waiting on (WiFi password, SSID, filename...). */
    data class Keyboard(
        val title: String,
        val mask: Boolean,
        val max: Int,
    )

    /** True when Bruce is inside a running feature rather than showing a selectable menu. */
    val inFeature: Boolean get() = menuVisible?.not() ?: options.isEmpty()

    val typeLabel: String
        get() = when (type) {
            "main_menu" -> "MAIN"
            "sub_menu" -> "SUB"
            else -> "MENU"
        }

    companion object {
        private val OPTION_RE = Regex("""\{"n":(\d+),"label":"(.*?)"\}(?=\s*,\s*\{"n"|\s*\])""")
        private val NUM_RE = { key: String -> Regex(""""$key"\s*:\s*(-?\d+)""") }
        private val STR_RE = { key: String -> Regex(""""$key"\s*:\s*"(.*?)"\s*,""") }

        /** Finds the optionsJSON object inside a serial line (Bruce may prefix it with "# "). */
        fun extract(line: String): String? {
            val start = line.indexOf("{\"width\"")
            if (start < 0) return null
            val end = line.lastIndexOf('}')
            if (end <= start) return null
            return line.substring(start, end + 1)
        }

        fun parse(json: String): BruceMenu? =
            runCatching { parseStrict(json) }.getOrNull() ?: runCatching { parseLoose(json) }.getOrNull()

        private fun parseStrict(json: String): BruceMenu {
            val o = JSONObject(json)
            val arr = o.getJSONArray("options")
            val opts = (0 until arr.length()).map { arr.getJSONObject(it).getString("label") }
            return BruceMenu(
                width = o.optInt("width"),
                height = o.optInt("height"),
                type = o.optString("menu"),
                title = o.optString("menu_title"),
                options = opts,
                active = o.optInt("active"),
                menuVisible = if (o.has("menu_visible")) o.optBoolean("menu_visible") else null,
                keyboard = if (o.has("keyboard")) {
                    val k = o.getJSONObject("keyboard")
                    if (k.optBoolean("active")) {
                        Keyboard(title = k.optString("title"), mask = k.optBoolean("mask"), max = k.optInt("max"))
                    } else null
                } else null,
            )
        }

        // Bruce builds the JSON by string concatenation without escaping, so a label containing a
        // quote breaks strict parsing. Fall back to pattern matching in that case.
        private fun parseLoose(json: String): BruceMenu {
            val opts = OPTION_RE.findAll(json).map { it.groupValues[2] }.toList()
            require(opts.isNotEmpty() || json.contains("\"options\":[]"))
            return BruceMenu(
                width = NUM_RE("width").find(json)?.groupValues?.get(1)?.toInt() ?: 0,
                height = NUM_RE("height").find(json)?.groupValues?.get(1)?.toInt() ?: 0,
                type = STR_RE("menu").find(json)?.groupValues?.get(1) ?: "",
                title = STR_RE("menu_title").find(json)?.groupValues?.get(1) ?: "",
                options = opts,
                active = NUM_RE("active").find(json)?.groupValues?.get(1)?.toInt() ?: 0,
                menuVisible = Regex(""""menu_visible"\s*:\s*(true|false)""").find(json)?.groupValues?.get(1)?.toBooleanStrictOrNull(),
                keyboard = parseKeyboardLoose(json),
            )
        }

        // The keyboard object is simple ("title" holds no "}"), so matching its braces is enough.
        private val KB_RE = Regex(""""keyboard"\s*:\s*\{([^}]*)\}""")

        private fun parseKeyboardLoose(json: String): Keyboard? {
            val inner = KB_RE.find(json)?.groupValues?.get(1) ?: return null
            val active = Regex(""""active"\s*:\s*(true|false)""").find(inner)?.groupValues?.get(1)
            if (active != "true") return null
            return Keyboard(
                title = Regex(""""title"\s*:\s*"(.*)"\s*$""").find(inner.trim())?.groupValues?.get(1)
                    ?: Regex(""""title"\s*:\s*"(.*?)"""").find(inner)?.groupValues?.get(1) ?: "",
                mask = Regex(""""mask"\s*:\s*(true|false)""").find(inner)?.groupValues?.get(1)?.toBoolean() ?: false,
                max = Regex(""""max"\s*:\s*(-?\d+)""").find(inner)?.groupValues?.get(1)?.toInt() ?: 0,
            )
        }
    }
}

enum class LineKind { NORMAL, ERROR, WARN, SUCCESS, INFO, COMMAND, SENT, SYSTEM }

object BruceLines {
    private val NOISE = listOf(
        Regex("""^COMMAND: (optionsJSON|nav|navigate|navigation|options?)\b.*"""),
        Regex("""^\[CLI] Result:.*"""),
        Regex("""^Actual Menu:.*"""),
        Regex("""^Options available:\s*$"""),
        Regex("""^[> ]\d+ - .*"""),
        Regex("""^Selected option \d+:.*"""),
        Regex(""".*Released after \d+ms.*"""),
        Regex("""^#\s*$"""),
        Regex("""^(Next|Prev|Esc|Up|Down|Select|Next Page|Prev Page) Pressed\s*$"""),
    )

    /** Strips the "# " prompt Bruce prints before the next line of output. */
    fun clean(line: String): String {
        var s = line
        while (s.startsWith("# ")) s = s.substring(2)
        return s
    }

    fun isRemoteNoise(line: String): Boolean = BruceMenu.extract(line) != null || NOISE.any { it.matches(line) }

    fun kindOf(line: String): LineKind = when {
        line.startsWith("ERR") -> LineKind.ERROR
        line.startsWith("WARN") -> LineKind.WARN
        line.startsWith("SUCCESS") -> LineKind.SUCCESS
        line.startsWith("INFO") || line.startsWith("MESSAGE") || line.startsWith("[RAMLOG]") -> LineKind.INFO
        line.startsWith("COMMAND:") -> LineKind.COMMAND
        else -> LineKind.NORMAL
    }
}

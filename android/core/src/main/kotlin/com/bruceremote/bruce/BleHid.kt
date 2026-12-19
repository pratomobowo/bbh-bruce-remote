package com.bruceremote.bruce

/**
 * Recognises Bruce's BLE HID remotes from the state feed so the app can show a tailored control pad
 * instead of a text menu: Media Cmds is a loopOptions menu, Presenter mode draws its own screen.
 */
object BleHid {
    enum class Media { PLAY_PAUSE, NEXT, PREV, VOL_UP, VOL_DOWN, MUTE, STOP, SCREENSHOT }

    /** One media action: which key, the label to show, and the menu index to select on the device. */
    data class MediaButton(val kind: Media, val label: String, val index: Int)

    private val LABELS: Map<String, Pair<Media, String>> = mapOf(
        "play/pause" to (Media.PLAY_PAUSE to "PLAY / PAUSE"),
        "next track" to (Media.NEXT to "NEXT"),
        "prev track" to (Media.PREV to "PREV"),
        "volume +" to (Media.VOL_UP to "VOL +"),
        "volume -" to (Media.VOL_DOWN to "VOL -"),
        "mute" to (Media.MUTE to "MUTE"),
        "stop" to (Media.STOP to "STOP"),
        "screenshot" to (Media.SCREENSHOT to "SCREENSHOT"),
    )

    // Display order of the pad, independent of the menu's own order.
    private val ORDER = listOf(
        Media.PREV, Media.PLAY_PAUSE, Media.NEXT,
        Media.VOL_DOWN, Media.MUTE, Media.VOL_UP,
        Media.STOP, Media.SCREENSHOT,
    )

    /**
     * Buttons for Bruce's BLE media menu, each carrying the real menu index to select, or null if the
     * given options are not that menu. Matching by label keeps the indices correct if upstream reorders.
     */
    fun mediaButtons(options: List<String>): List<MediaButton>? {
        val norm = options.map { it.trim().lowercase() }
        if ("play/pause" !in norm || "next track" !in norm) return null
        val byKind = HashMap<Media, MediaButton>()
        options.forEachIndexed { i, label ->
            LABELS[label.trim().lowercase()]?.let { (kind, disp) ->
                byKind.putIfAbsent(kind, MediaButton(kind, disp, i))
            }
        }
        return ORDER.mapNotNull { byKind[it] }
    }

    /** Presenter mode draws a "PRESENTER" banner; detect it from the native screen-text rows. */
    fun isPresenter(rows: List<String>): Boolean =
        rows.any { it.contains("PRESENTER", ignoreCase = true) }
}

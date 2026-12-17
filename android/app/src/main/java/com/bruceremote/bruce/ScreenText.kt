package com.bruceremote.bruce

/**
 * A text-only view of Bruce's screen, rebuilt from the tft_logger draw stream.
 *
 * Bruce renders non-menu screens (scan progress, connection status, AP info, live counters) as
 * plain text draws. The pixel mirror reproduces those poorly: packets are dropped when a frame
 * draws more than the device's 40-entry queue, duplicate redraws are suppressed on the device, and
 * the app has to guess the font. Instead of chasing pixels, this collects the text draws and lays
 * them out as real rows, so those screens read cleanly with the app's own font.
 *
 * Fed one [DrawOp] at a time from the main thread, same as [ScreenRenderer].
 */
class ScreenText {
    /** One laid-out row of the screen. [y] is the device pixel row; [text] is left-to-right. */
    data class TextRow(val y: Int, val text: String, val color: Int)

    // Keyed by the device text row (y / cell height) so successive prints on the same baseline
    // merge instead of stacking. Each row keeps its fragments ordered by x.
    private class Frag(val x: Int, val text: String, val color: Int)

    private val rows = sortedMapOf<Int, MutableList<Frag>>()
    private var cellH = 8
    private var changed = false

    fun apply(op: DrawOp) {
        when (op) {
            is DrawOp.ScreenInfo, is DrawOp.FillScreen -> clear()
            is DrawOp.Text -> addText(op)
            else -> Unit // shapes/lines/images don't carry readable text
        }
    }

    private fun addText(op: DrawOp.Text) {
        val raw = op.text.trimEnd('\u0000')
        cellH = 8 * op.size
        var y = op.y
        raw.split('\n').forEach { line ->
            val clean = line.trimEnd()
            if (clean.isNotBlank()) {
                val key = y / maxOf(1, cellH)
                val x = when (op.align) {
                    DrawOp.Align.LEFT -> op.x
                    DrawOp.Align.CENTER -> op.x - clean.length * 3 * op.size
                    DrawOp.Align.RIGHT -> op.x - clean.length * 6 * op.size
                }
                val list = rows.getOrPut(key) { mutableListOf() }
                // A redraw at the same spot replaces what was there; otherwise append in x order.
                list.removeAll { kotlin.math.abs(it.x - x) < 3 * op.size }
                list.add(Frag(x, clean, op.fg))
                list.sortBy { it.x }
                changed = true
            }
            y += cellH
        }
    }

    fun clear() {
        if (rows.isNotEmpty()) changed = true
        rows.clear()
    }

    /** True (and resets) when the text changed since the last call, so the UI can recompose. */
    fun consumeChanged(): Boolean = changed.also { changed = false }

    /** The current screen as ordered rows, blanks collapsed. */
    fun snapshot(): List<TextRow> = rows.entries
        .map { (key, frags) ->
            val text = buildString {
                var cursor = 0
                for (f in frags) {
                    val col = f.x / maxOf(1, cellH / 8 * 6)
                    if (col > cursor && isNotEmpty()) append(" ".repeat(minOf(col - cursor, 2)))
                    append(f.text)
                    cursor = col + f.text.length
                }
            }.trim()
            TextRow(key * cellH, text, frags.firstOrNull()?.color ?: 0)
        }
        .filter { it.text.isNotBlank() }

    /** Plain multi-line text, for a quick status readout. */
    fun asText(): String = snapshot().joinToString("\n") { it.text }
}

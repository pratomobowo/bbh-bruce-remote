package com.bruceremote.bruce

/** One drawing call recorded by Bruce's tft_logger, decoded from a screen packet. */
sealed interface DrawOp {
    data class ScreenInfo(val width: Int, val height: Int, val rotation: Int) : DrawOp
    data class FillScreen(val color: Int) : DrawOp
    data class Rect(val x: Int, val y: Int, val w: Int, val h: Int, val color: Int, val fill: Boolean) : DrawOp
    data class RoundRect(
        val x: Int, val y: Int, val w: Int, val h: Int, val r: Int, val color: Int, val fill: Boolean,
    ) : DrawOp
    data class Circle(val x: Int, val y: Int, val r: Int, val color: Int, val fill: Boolean) : DrawOp
    data class Ellipse(val x: Int, val y: Int, val rx: Int, val ry: Int, val color: Int, val fill: Boolean) : DrawOp
    data class Triangle(
        val x1: Int, val y1: Int, val x2: Int, val y2: Int, val x3: Int, val y3: Int, val color: Int, val fill: Boolean,
    ) : DrawOp
    data class Line(val x0: Int, val y0: Int, val x1: Int, val y1: Int, val color: Int, val width: Int = 1) : DrawOp
    data class Arc(
        val x: Int, val y: Int, val r: Int, val ir: Int, val startAngle: Int, val endAngle: Int, val color: Int,
    ) : DrawOp
    data class Text(
        val align: Align, val x: Int, val y: Int, val size: Int, val fg: Int, val bg: Int?, val text: String,
    ) : DrawOp
    data class Image(val x: Int, val y: Int, val center: Boolean, val path: String) : DrawOp
    data class Pixel(val x: Int, val y: Int, val color: Int) : DrawOp

    enum class Align { LEFT, CENTER, RIGHT }

    companion object {
        /** Converts RGB565 to opaque ARGB8888. */
        fun rgb565(c: Int): Int {
            val r = (c shr 11) and 0x1F
            val g = (c shr 5) and 0x3F
            val b = c and 0x1F
            return (0xFF shl 24) or ((r * 255 / 31) shl 16) or ((g * 255 / 63) shl 8) or (b * 255 / 31)
        }

        fun decode(p: ByteArray): DrawOp? {
            if (p.size < 3 || (p[0].toInt() and 0xFF) != BruceStreamParser.HEADER) return null
            val fn = p[2].toInt() and 0xFF
            fun u(i: Int) = ((p[3 + 2 * i].toInt() and 0xFF) shl 8) or (p[4 + 2 * i].toInt() and 0xFF)
            fun s(i: Int) = u(i).toShort().toInt()
            fun c(i: Int) = rgb565(u(i))
            fun str(from: Int) = String(p, from, p.size - from, Charsets.UTF_8)
            return when (fn) {
                99 -> ScreenInfo(u(0), u(1), p[7].toInt() and 0xFF)
                0 -> FillScreen(c(0))
                1, 2 -> Rect(s(0), s(1), s(2), s(3), c(4), fn == 2)
                3, 4 -> RoundRect(s(0), s(1), s(2), s(3), s(4), c(5), fn == 4)
                5, 6 -> Circle(s(0), s(1), s(2), c(3), fn == 6)
                7, 8 -> Triangle(s(0), s(1), s(2), s(3), s(4), s(5), c(6), fn == 8)
                9, 10 -> Ellipse(s(0), s(1), s(2), s(3), c(4), fn == 10)
                11 -> Line(s(0), s(1), s(2), s(3), c(4))
                12 -> Arc(s(0), s(1), s(2), s(3), u(4), u(5), c(6))
                13 -> Line(s(0), s(1), s(2), s(3), c(5), maxOf(1, u(4)))
                14, 15, 16, 17 -> {
                    val align = when (fn) { 14 -> Align.CENTER; 15 -> Align.RIGHT; else -> Align.LEFT }
                    val fg = u(3)
                    val bg = u(4)
                    // TFT_eSPI uses bg == fg to mean "transparent background".
                    Text(align, s(0), s(1), maxOf(1, u(2)), rgb565(fg), if (bg == fg) null else rgb565(bg), str(13))
                }
                18 -> Image(s(0), s(1), u(2) == 1, str(12))
                19 -> Pixel(s(0), s(1), c(2))
                20 -> Rect(s(0), s(1), 1, s(2), c(3), true)
                21 -> Rect(s(0), s(1), s(2), 1, c(3), true)
                else -> null
            }
        }
    }
}

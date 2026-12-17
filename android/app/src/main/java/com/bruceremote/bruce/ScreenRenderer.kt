package com.bruceremote.bruce

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface

/**
 * Re-draws Bruce's screen into a Bitmap from the tft_logger stream. Must be used from one thread
 * (the main thread), since the bitmap is also read by Compose there.
 */
class ScreenRenderer(width: Int = 320, height: Int = 240) {
    var bitmap: Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        private set
    private var canvas = Canvas(bitmap)

    private val fill = Paint().apply { style = Paint.Style.FILL; isAntiAlias = false }
    private val stroke = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1f; isAntiAlias = false }
    private val textPaint = Paint().apply {
        typeface = Typeface.MONOSPACE
        isAntiAlias = true
        isSubpixelText = true
    }
    private val rect = RectF()
    private val path = Path()

    init {
        bitmap.eraseColor(Color.BLACK)
    }

    val width: Int get() = bitmap.width
    val height: Int get() = bitmap.height

    fun resize(w: Int, h: Int) {
        if (w <= 0 || h <= 0 || w > 1024 || h > 1024) return
        if (w == bitmap.width && h == bitmap.height) return
        bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLACK)
        canvas = Canvas(bitmap)
    }

    fun clear() = bitmap.eraseColor(Color.BLACK)

    fun apply(op: DrawOp) {
        when (op) {
            is DrawOp.ScreenInfo -> {
                resize(op.width, op.height)
                clear()
            }
            is DrawOp.FillScreen -> bitmap.eraseColor(op.color)
            is DrawOp.Rect -> {
                if (op.fill) {
                    fill.color = op.color
                    canvas.drawRect(
                        op.x.toFloat(), op.y.toFloat(), (op.x + op.w).toFloat(), (op.y + op.h).toFloat(), fill
                    )
                } else {
                    stroke.color = op.color
                    stroke.strokeWidth = 1f
                    canvas.drawRect(
                        op.x + 0.5f, op.y + 0.5f, op.x + op.w - 0.5f, op.y + op.h - 0.5f, stroke
                    )
                }
            }
            is DrawOp.RoundRect -> {
                val p = paintFor(op.color, op.fill)
                rect.set(op.x.toFloat(), op.y.toFloat(), (op.x + op.w).toFloat(), (op.y + op.h).toFloat())
                if (!op.fill) rect.inset(0.5f, 0.5f)
                canvas.drawRoundRect(rect, op.r.toFloat(), op.r.toFloat(), p)
            }
            is DrawOp.Circle -> canvas.drawCircle(
                op.x + 0.5f, op.y + 0.5f, op.r.toFloat(), paintFor(op.color, op.fill)
            )
            is DrawOp.Ellipse -> {
                rect.set((op.x - op.rx).toFloat(), (op.y - op.ry).toFloat(), (op.x + op.rx).toFloat(), (op.y + op.ry).toFloat())
                canvas.drawOval(rect, paintFor(op.color, op.fill))
            }
            is DrawOp.Triangle -> {
                path.reset()
                path.moveTo(op.x1.toFloat(), op.y1.toFloat())
                path.lineTo(op.x2.toFloat(), op.y2.toFloat())
                path.lineTo(op.x3.toFloat(), op.y3.toFloat())
                path.close()
                canvas.drawPath(path, paintFor(op.color, op.fill))
            }
            is DrawOp.Line -> {
                stroke.color = op.color
                stroke.strokeWidth = op.width.toFloat()
                canvas.drawLine(op.x0 + 0.5f, op.y0 + 0.5f, op.x1 + 0.5f, op.y1 + 0.5f, stroke)
                stroke.strokeWidth = 1f
            }
            is DrawOp.Arc -> {
                // TFT_eSPI angles start at 6 o'clock; Android's start at 3 o'clock. Both run clockwise.
                val thickness = maxOf(1, op.r - op.ir)
                val radius = (op.r + op.ir) / 2f
                stroke.color = op.color
                stroke.strokeWidth = thickness.toFloat()
                rect.set(op.x - radius, op.y - radius, op.x + radius, op.y + radius)
                var sweep = (op.endAngle - op.startAngle).toFloat()
                if (sweep < 0) sweep += 360f
                canvas.drawArc(rect, op.startAngle + 90f, sweep, false, stroke)
                stroke.strokeWidth = 1f
            }
            is DrawOp.Text -> drawText(op)
            is DrawOp.Image -> {
                // Images live on the device's SD/LittleFS; show where they would be.
                stroke.color = 0xFF3A4A5A.toInt()
                canvas.drawRect(op.x + 0.5f, op.y + 0.5f, op.x + 31.5f, op.y + 31.5f, stroke)
            }
            is DrawOp.Pixel -> {
                fill.color = op.color
                canvas.drawRect(op.x.toFloat(), op.y.toFloat(), op.x + 1f, op.y + 1f, fill)
            }
        }
    }

    private fun paintFor(color: Int, filled: Boolean): Paint =
        if (filled) fill.also { it.color = color } else stroke.also { it.color = color; it.strokeWidth = 1f }

    private fun drawText(op: DrawOp.Text) {
        val cellW = 6f * op.size
        val cellH = 8f * op.size
        textPaint.textSize = cellH
        textPaint.textScaleX = 1f
        val glyphW = textPaint.measureText("M").takeIf { it > 0 } ?: cellW
        textPaint.textScaleX = cellW / glyphW
        val fm = textPaint.fontMetrics
        val baselineOffset = (cellH - (fm.descent - fm.ascent)) / 2f - fm.ascent

        var x = op.x.toFloat()
        var y = op.y.toFloat()
        op.text.split('\n').forEachIndexed { index, line ->
            if (index > 0) {
                x = 0f
                y += cellH
            }
            if (line.isEmpty()) return@forEachIndexed
            val w = line.length * cellW
            val left = when (op.align) {
                DrawOp.Align.LEFT -> x
                DrawOp.Align.CENTER -> x - w / 2f
                DrawOp.Align.RIGHT -> x - w
            }
            op.bg?.let {
                fill.color = it
                canvas.drawRect(left, y, left + w, y + cellH, fill)
            }
            textPaint.color = op.fg
            line.forEachIndexed { i, ch ->
                canvas.drawText(ch.toString(), left + i * cellW, y + baselineOffset, textPaint)
            }
        }
    }
}

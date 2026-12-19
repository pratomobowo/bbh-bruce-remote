package com.bruceremote.desktop.ui

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/** The same neon palette the Android app uses, so the desktop build reads as the same product. */
object Cyber {
    val Bg = Color(0xFF05070B)
    val Surface = Color(0xFF0A1017)
    val SurfaceHi = Color(0xFF101A25)
    val Line = Color(0xFF1B2A3A)
    val Cyan = Color(0xFF00F0FF)
    val Magenta = Color(0xFFFF2BD6)
    val Lime = Color(0xFF3DFF8C)
    val Amber = Color(0xFFFFC23D)
    val Red = Color(0xFFFF3B5C)
    val Violet = Color(0xFF8B5CFF)
    val Text = Color(0xFFE4F6FF)
    val TextDim = Color(0xFF7D93A8)
    val TextFaint = Color(0xFF475A6C)
}

object CyberType {
    val Title = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = 2.sp)
    val Label = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.5.sp)
    val Body = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp)
    val BodyBold = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp)
    val Small = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
    val Mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp)
    val Tiny = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp)
}

/** A chamfered-corner shape (cut top-left and bottom-right), the app's signature panel outline. */
fun chamfer(cut: Float) = GenericShape { size, _ ->
    val c = cut.coerceAtMost(minOf(size.width, size.height) / 2f)
    moveTo(c, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height - c)
    lineTo(size.width - c, size.height)
    lineTo(0f, size.height)
    lineTo(0f, c)
    close()
}

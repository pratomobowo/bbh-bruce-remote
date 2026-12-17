package com.bruceremote.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.bruceremote.R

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

val Mono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

@OptIn(ExperimentalTextApi::class)
val Display = FontFamily(
    Font(R.font.orbitron, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(R.font.orbitron, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(R.font.orbitron, FontWeight.Black, variationSettings = FontVariation.Settings(FontVariation.weight(900))),
)

object CyberType {
    val Title = TextStyle(fontFamily = Display, fontWeight = FontWeight.Black, fontSize = 20.sp, letterSpacing = 2.sp)
    val Heading = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 1.5.sp)
    val Label = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp)
    val Body = TextStyle(fontFamily = Mono, fontSize = 14.sp, lineHeight = 20.sp)
    val BodyBold = Body.copy(fontWeight = FontWeight.Bold)
    val Small = TextStyle(fontFamily = Mono, fontSize = 12.sp, lineHeight = 16.sp)
    val Tiny = TextStyle(fontFamily = Mono, fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.5.sp)
    val Big = TextStyle(fontFamily = Display, fontWeight = FontWeight.Black, fontSize = 34.sp, letterSpacing = 1.sp)
}

@Composable
fun BruceRemoteTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = Cyber.Cyan,
        onPrimary = Cyber.Bg,
        secondary = Cyber.Magenta,
        onSecondary = Cyber.Bg,
        tertiary = Cyber.Lime,
        background = Cyber.Bg,
        onBackground = Cyber.Text,
        surface = Cyber.Surface,
        onSurface = Cyber.Text,
        surfaceVariant = Cyber.SurfaceHi,
        onSurfaceVariant = Cyber.TextDim,
        outline = Cyber.Line,
        error = Cyber.Red,
    )
    val base = Typography()
    val typography = Typography(
        bodyLarge = CyberType.Body,
        bodyMedium = CyberType.Body,
        bodySmall = CyberType.Small,
        labelLarge = CyberType.Label,
        labelMedium = CyberType.Label,
        labelSmall = CyberType.Tiny,
        titleLarge = CyberType.Title,
        titleMedium = CyberType.Heading,
        titleSmall = CyberType.Label,
        headlineSmall = base.headlineSmall.copy(fontFamily = Display),
    )
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}

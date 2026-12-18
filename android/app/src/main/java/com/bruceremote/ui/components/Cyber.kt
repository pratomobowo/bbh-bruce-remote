package com.bruceremote.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bruceremote.ui.theme.Cyber
import com.bruceremote.ui.theme.CyberType
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Rectangle with the top-left and bottom-right corners cut at 45°. */
@Composable
fun rememberChamfer(cut: Dp = 12.dp): Shape {
    val d = LocalDensity.current.density
    return remember(cut, d) {
        val px = cut.value * d
        GenericShape { size, _ ->
            val k = minOf(px, size.minDimension / 2f)
            moveTo(k, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width, size.height - k)
            lineTo(size.width - k, size.height)
            lineTo(0f, size.height)
            lineTo(0f, k)
            close()
        }
    }
}

/** Dark grid backdrop with a slow scanning line. */
@Composable
fun CyberBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "bg")
    val scan by t.animateFloat(
        0f, 1f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "scan"
    )
    Box(
        modifier
            .fillMaxSize()
            .background(Cyber.Bg)
            .drawWithContent {
                val step = 28.dp.toPx()
                val grid = Cyber.Cyan.copy(alpha = 0.045f)
                var x = 0f
                while (x < size.width) {
                    drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1f)
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f)
                    y += step
                }
                drawRect(
                    Brush.radialGradient(
                        listOf(Cyber.Violet.copy(alpha = 0.10f), Color.Transparent),
                        center = Offset(size.width * 0.85f, 0f),
                        radius = size.maxDimension * 0.7f,
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(Cyber.Cyan.copy(alpha = 0.07f), Color.Transparent),
                        center = Offset(0f, size.height),
                        radius = size.maxDimension * 0.6f,
                    )
                )
                val sy = scan * size.height
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Cyber.Cyan.copy(alpha = 0.05f), Color.Transparent),
                        startY = sy - 60f, endY = sy + 60f,
                    ),
                    topLeft = Offset(0f, sy - 60f),
                    size = Size(size.width, 120f),
                )
                drawContent()
            },
        content = content,
    )
}

/** Panel with chamfered corners, neon edge and corner ticks. */
@Composable
fun CyberPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    accent: Color = Cyber.Cyan,
    contentPadding: Dp = 14.dp,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = rememberChamfer(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Cyber.SurfaceHi.copy(alpha = 0.92f), Cyber.Surface.copy(alpha = 0.92f))))
            .border(
                1.dp,
                Brush.linearGradient(listOf(accent.copy(alpha = 0.75f), Cyber.Line, Cyber.Line, accent.copy(alpha = 0.45f))),
                shape,
            )
            .drawWithContent {
                drawContent()
                val tick = 10.dp.toPx()
                val w = 2.dp.toPx()
                // top-right and bottom-left ticks mirror the chamfered corners
                drawLine(accent, Offset(size.width - tick, w / 2), Offset(size.width, w / 2), w)
                drawLine(accent, Offset(size.width - w / 2, 0f), Offset(size.width - w / 2, tick), w)
                drawLine(accent, Offset(0f, size.height - w / 2), Offset(tick, size.height - w / 2), w)
                drawLine(accent, Offset(w / 2, size.height - tick), Offset(w / 2, size.height), w)
            }
            .padding(contentPadding),
    ) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.size(width = 3.dp, height = 14.dp).background(accent))
                Spacer(Modifier.width(8.dp))
                Text(title.uppercase(), style = CyberType.Label, color = accent, maxLines = 1)
                Spacer(Modifier.weight(1f))
                trailing()
            }
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Cyber.Cyan,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    filled: Boolean = false,
    compact: Boolean = false,
    /** Called with true on finger down and false on release/cancel; for hold-to-repeat keys. */
    onPressChange: ((Boolean) -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    if (onPressChange != null) {
        val latest by rememberUpdatedState(onPressChange)
        LaunchedEffect(pressed) { latest(pressed) }
        // A key held while the screen leaves composition must not keep repeating.
        DisposableEffect(Unit) { onDispose { latest(false) } }
    }
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "press")
    val shape = rememberChamfer(if (compact) 7.dp else 10.dp)
    val color = if (enabled) accent else Cyber.TextFaint
    val bg by animateColorAsState(
        when {
            filled && enabled -> if (pressed) accent.copy(alpha = 0.8f) else accent
            pressed -> accent.copy(alpha = 0.22f)
            else -> accent.copy(alpha = if (enabled) 0.08f else 0.03f)
        },
        label = "bg",
    )
    Row(
        modifier
            .scale(scale)
            .shadow(if (enabled && (filled || pressed)) 14.dp else 0.dp, shape, ambientColor = accent, spotColor = accent)
            .clip(shape)
            .background(bg)
            .border(1.dp, color.copy(alpha = if (enabled) 0.9f else 0.4f), shape)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = if (compact) 10.dp else 16.dp, vertical = if (compact) 7.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val fg = if (filled && enabled) Cyber.Bg else color
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(if (compact) 16.dp else 18.dp))
            if (text.isNotEmpty()) Spacer(Modifier.width(8.dp))
        }
        if (text.isNotEmpty()) {
            Text(
                text.uppercase(),
                style = if (compact) CyberType.Label else CyberType.Label.copy(fontSize = CyberType.Label.fontSize * 1.1f),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun NeonChip(text: String, color: Color = Cyber.Cyan, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val shape = rememberChamfer(5.dp)
    Box(
        modifier
            .clip(shape)
            .background(color.copy(alpha = 0.1f))
            .border(1.dp, color.copy(alpha = 0.6f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(text.uppercase(), style = CyberType.Tiny, color = color, maxLines = 1)
    }
}

@Composable
fun StatusDot(color: Color, pulsing: Boolean, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    val t = rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(
        0.25f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a"
    )
    Box(modifier.size(size + 8.dp), contentAlignment = Alignment.Center) {
        if (pulsing) {
            Box(Modifier.size(size + 8.dp).alpha(a * 0.35f).clip(CircleShape).background(color))
        }
        Box(Modifier.size(size).clip(CircleShape).background(color))
    }
}

/** Small LED that lights briefly each time [pulse] changes (RX/TX activity). */
@Composable
fun ActivityLed(label: String, pulse: Long, color: Color) {
    var lit by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(pulse) {
        if (pulse != 0L) {
            lit = 1f
            delay(90)
            lit = 0f
        }
    }
    val a by animateFloatAsState(lit, tween(if (lit > 0f) 30 else 260), label = "led")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(7.dp).clip(CircleShape)
                .background(color.copy(alpha = 0.18f + 0.82f * a))
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = CyberType.Tiny, color = Cyber.TextDim)
    }
}

/** Title with a chromatic-aberration offset that occasionally glitches. */
@Composable
fun GlitchTitle(text: String, modifier: Modifier = Modifier) {
    var jitter by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2500L + Random.nextLong(3500))
            repeat(4) {
                jitter = (Random.nextFloat() - 0.5f) * 6f
                delay(55)
            }
            jitter = 0f
        }
    }
    Box(modifier) {
        Text(
            text, style = CyberType.Title, color = Cyber.Magenta.copy(alpha = 0.7f),
            modifier = Modifier.padding(start = (1.5f + jitter.coerceAtLeast(0f)).dp)
        )
        Text(
            text, style = CyberType.Title, color = Cyber.Cyan.copy(alpha = 0.7f),
            modifier = Modifier.padding(top = 1.dp, start = (-jitter).coerceAtLeast(0f).dp)
        )
        Text(text, style = CyberType.Title, color = Cyber.Text, modifier = Modifier.padding(start = 0.75f.dp))
    }
}

@Composable
fun NeonProgress(progress: Float, modifier: Modifier = Modifier, color: Color = Cyber.Cyan, indeterminate: Boolean = false) {
    val t = rememberInfiniteTransition(label = "prog")
    val sweep by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing)), label = "sweep")
    val animated by animateFloatAsState(progress, tween(250), label = "p")
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val segW = 6.dp.toPx()
        val gap = 2.dp.toPx()
        val count = ((size.width + gap) / (segW + gap)).toInt().coerceAtLeast(1)
        for (i in 0 until count) {
            val x = i * (segW + gap)
            val frac = (i + 1f) / count
            val on = if (indeterminate) {
                val pos = sweep * (count + 8) - 8
                i >= pos && i < pos + 8
            } else frac <= animated + 0.0001f
            drawRect(
                color = if (on) color else color.copy(alpha = 0.10f),
                topLeft = Offset(x, 0f),
                size = Size(segW, size.height),
            )
        }
    }
}

@Composable
fun SettingRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onChecked: (Boolean) -> Unit,
    accent: Color = Cyber.Cyan,
) {
    Row(
        Modifier.fillMaxWidth().clickable { onChecked(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = CyberType.BodyBold, color = Cyber.Text)
            if (subtitle != null) Text(subtitle, style = CyberType.Small, color = Cyber.TextDim)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Cyber.Bg,
                checkedTrackColor = accent,
                checkedBorderColor = accent,
                uncheckedThumbColor = Cyber.TextDim,
                uncheckedTrackColor = Cyber.Surface,
                uncheckedBorderColor = Cyber.Line,
            ),
        )
    }
}

/** Ring-and-arrows control pad used for Bruce navigation. */
@Composable
fun DPad(
    onUp: () -> Unit,
    onDown: () -> Unit,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    onOk: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 196.dp,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(Cyber.Surface.copy(alpha = 0.9f), r)
            drawCircle(Cyber.Cyan.copy(alpha = 0.55f), r - 1.dp.toPx(), style = Stroke(1.5.dp.toPx()))
            drawCircle(Cyber.Line, r * 0.62f, style = Stroke(1.dp.toPx()))
            // diagonal separators
            val inner = r * 0.62f
            for (k in 0 until 4) {
                val ang = Math.toRadians(45.0 + 90.0 * k)
                val cx = center.x
                val cy = center.y
                drawLine(
                    Cyber.Line,
                    Offset(cx + (inner * kotlin.math.cos(ang)).toFloat(), cy + (inner * kotlin.math.sin(ang)).toFloat()),
                    Offset(cx + ((r - 4) * kotlin.math.cos(ang)).toFloat(), cy + ((r - 4) * kotlin.math.sin(ang)).toFloat()),
                    1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
        val btn = size * 0.30f
        PadKey("▲", onUp, Modifier.align(Alignment.TopCenter).padding(top = size * 0.03f).size(btn))
        PadKey("▼", onDown, Modifier.align(Alignment.BottomCenter).padding(bottom = size * 0.03f).size(btn))
        PadKey("◀", onLeft, Modifier.align(Alignment.CenterStart).padding(start = size * 0.03f).size(btn))
        PadKey("▶", onRight, Modifier.align(Alignment.CenterEnd).padding(end = size * 0.03f).size(btn))
        OkKey(onOk, Modifier.size(size * 0.40f))
    }
}

@Composable
private fun PadKey(glyph: String, onClick: () -> Unit, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val c by animateColorAsState(if (pressed) Cyber.Cyan else Cyber.Cyan.copy(alpha = 0.75f), label = "k")
    Box(
        modifier
            .clip(CircleShape)
            .background(if (pressed) Cyber.Cyan.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(source, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, color = c, style = CyberType.Heading, textAlign = TextAlign.Center)
    }
}

@Composable
private fun OkKey(onClick: () -> Unit, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, label = "ok")
    Box(
        modifier
            .scale(scale)
            .shadow(18.dp, CircleShape, ambientColor = Cyber.Magenta, spotColor = Cyber.Magenta)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Cyber.Magenta, Cyber.Magenta.copy(alpha = 0.55f))))
            .border(2.dp, Cyber.Magenta.copy(alpha = 0.9f), CircleShape)
            .clickable(source, indication = null, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text("OK", style = CyberType.Heading, color = Cyber.Bg)
    }
}

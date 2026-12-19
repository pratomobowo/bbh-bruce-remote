package com.bruceremote.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.StateFlow

/** Thin alias so the screens read cleanly; StateFlow always has a value, so this never flickers. */
@Composable
fun <T> StateFlow<T>.collectAsStateSafe(): State<T> = collectAsState()

/** A titled, chamfered neon panel — the app's standard container. */
@Composable
fun CyberPanel(title: String, accent: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = chamfer(9f)
    Column(
        modifier.fillMaxWidth().clip(shape).background(Cyber.Surface).border(1.dp, accent.copy(alpha = 0.5f), shape)
            .padding(14.dp),
    ) {
        Text(title, style = CyberType.Label, color = accent)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

/** A chamfered neon action button. */
@Composable
fun NeonButton(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fill: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = chamfer(7f)
    val base = modifier
        .then(if (fill) Modifier.fillMaxWidth() else Modifier.width(140.dp))
        .clip(shape)
        .background(accent.copy(alpha = if (enabled) 0.14f else 0.05f))
        .border(1.dp, accent.copy(alpha = if (enabled) 0.8f else 0.25f), shape)
        .alpha(if (enabled) 1f else 0.5f)
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 13.dp)
    Box(base, contentAlignment = Alignment.Center) {
        Text(label, style = CyberType.BodyBold, color = accent)
    }
}

/** A two-state segmented choice chip. */
@Composable
fun SegButton(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val shape = chamfer(6f)
    Box(
        Modifier.clip(shape)
            .background(if (selected) accent.copy(alpha = 0.18f) else Cyber.SurfaceHi)
            .border(1.dp, if (selected) accent else Cyber.Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(label, style = CyberType.Label, color = if (selected) accent else Cyber.TextDim)
    }
}

/** A clickable checkbox + label row drawn in the neon style. */
@Composable
fun CheckRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val accent = if (checked) Cyber.Lime else Cyber.TextDim
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) }.alpha(if (enabled) 1f else 0.5f),
    ) {
        Box(
            Modifier.height(16.dp).width(16.dp).clip(chamfer(3f))
                .background(if (checked) Cyber.Lime.copy(alpha = 0.2f) else Color.Transparent)
                .border(1.dp, accent, chamfer(3f)),
            contentAlignment = Alignment.Center,
        ) { if (checked) Text("x", style = CyberType.Tiny, color = Cyber.Lime) }
        Spacer(Modifier.width(8.dp))
        Text(label, style = CyberType.Small, color = Cyber.Text)
    }
}

package com.bruceremote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bruceremote.BruceViewModel
import com.bruceremote.TermLine
import com.bruceremote.bruce.LineKind
import com.bruceremote.ui.components.CyberPanel
import com.bruceremote.ui.components.NeonButton
import com.bruceremote.ui.components.NeonChip
import com.bruceremote.ui.components.rememberChamfer
import com.bruceremote.ui.theme.Cyber
import com.bruceremote.ui.theme.CyberType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun colorFor(kind: LineKind): Color = when (kind) {
    LineKind.ERROR -> Cyber.Red
    LineKind.WARN -> Cyber.Amber
    LineKind.SUCCESS -> Cyber.Lime
    LineKind.INFO -> Cyber.Cyan
    LineKind.COMMAND -> Cyber.Violet
    LineKind.SENT -> Cyber.Magenta
    LineKind.SYSTEM -> Cyber.Lime.copy(alpha = 0.8f)
    LineKind.NORMAL -> Cyber.Text
}

private val QUICK = listOf("help", "info", "free", "uptime", "date", "optionsJSON")

@Composable
fun TerminalScreen(vm: BruceViewModel) {
    val lines by vm.terminal.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    val history = remember { mutableListOf<String>() }

    fun submit() {
        if (input.isBlank()) return
        vm.sendCommand(input)
        history.remove(input)
        history.add(input)
        input = ""
    }

    Column(Modifier.fillMaxSize().imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CyberPanel(
            Modifier.weight(1f).fillMaxWidth(),
            title = "Serial terminal",
            accent = Cyber.Lime,
            contentPadding = 12.dp,
            trailing = {
                NeonChip(
                    if (settings.hideNoise) "filter: on" else "filter: off",
                    if (settings.hideNoise) Cyber.Lime else Cyber.TextDim,
                    onClick = { vm.updateSettings { it.copy(hideNoise = !it.hideNoise) } },
                )
                IconButton(onClick = vm::clearTerminal) {
                    Icon(Icons.Filled.Delete, "Bersihkan", tint = Cyber.TextDim)
                }
            },
        ) {
            TerminalLog(lines, Modifier.fillMaxSize())
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            QUICK.forEach { cmd ->
                NeonButton(cmd, onClick = { vm.sendCommand(cmd) }, compact = true, accent = Cyber.Violet)
            }
            if (history.isNotEmpty()) {
                NeonButton("↑ last", onClick = { input = history.last() }, compact = true, accent = Cyber.TextDim)
            }
        }

        val shape = rememberChamfer(10.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .clip(shape)
                .background(Cyber.Surface)
                .border(1.dp, Cyber.Lime.copy(alpha = 0.6f), shape)
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("❯", style = CyberType.BodyBold, color = Cyber.Lime)
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = input,
                onValueChange = { input = it.replace("\n", "") },
                singleLine = true,
                textStyle = CyberType.Body.copy(color = Cyber.Text),
                cursorBrush = SolidColor(Cyber.Lime),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                decorationBox = { inner ->
                    if (input.isEmpty()) {
                        Text("ketik command Bruce, mis. help", style = CyberType.Body, color = Cyber.TextFaint)
                    }
                    inner()
                },
            )
            IconButton(onClick = { submit() }) {
                Icon(Icons.AutoMirrored.Filled.Send, "Kirim", tint = Cyber.Lime)
            }
        }
    }
}

@Composable
private fun TerminalLog(lines: List<TermLine>, modifier: Modifier) {
    val state = rememberLazyListState()
    val atBottom by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= info.totalItemsCount - 2
        }
    }
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty() && atBottom) state.scrollToItem(lines.size - 1)
    }
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    if (lines.isEmpty()) {
        Text(
            "Output serial Bruce akan muncul di sini.",
            style = CyberType.Small, color = Cyber.TextFaint, modifier = Modifier.padding(4.dp),
        )
        return
    }
    LazyColumn(modifier, state = state) {
        items(lines, key = { it.id }) { line ->
            Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
                Text(fmt.format(Date(line.time)), style = CyberType.Tiny, color = Cyber.TextFaint, modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.width(8.dp))
                Text(line.text, style = CyberType.Small, color = colorFor(line.kind))
            }
        }
        item { Spacer(Modifier.height(4.dp)) }
    }
}

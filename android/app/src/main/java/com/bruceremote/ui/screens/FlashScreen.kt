package com.bruceremote.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bruceremote.BruceViewModel
import com.bruceremote.FirmwareChoice
import com.bruceremote.FlashUi
import com.bruceremote.TermLine
import com.bruceremote.esp.FlashStage
import com.bruceremote.ui.components.CyberPanel
import com.bruceremote.ui.components.NeonButton
import com.bruceremote.ui.components.NeonChip
import com.bruceremote.ui.components.NeonProgress
import com.bruceremote.ui.components.SettingRow
import com.bruceremote.ui.components.rememberChamfer
import com.bruceremote.ui.theme.Cyber
import com.bruceremote.ui.theme.CyberType

@Composable
fun FlashScreen(vm: BruceViewModel, wide: Boolean) {
    val flashing by vm.flash.collectAsStateWithLifecycle()
    val view = LocalView.current
    // Keep the screen awake during a flash so the OS does not sleep the USB bus mid-write.
    DisposableEffect(flashing.running) {
        view.keepScreenOn = flashing.running
        onDispose { view.keepScreenOn = false }
    }
    if (wide) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                TargetPanel(vm)
                FirmwarePanel(vm)
                OptionsPanel(vm)
            }
            Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ProgressPanel(vm)
                LogPanel(vm, Modifier.weight(1f).fillMaxWidth())
            }
        }
    } else {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ProgressPanel(vm)
            FirmwarePanel(vm)
            OptionsPanel(vm)
            TargetPanel(vm)
            LogPanel(vm, Modifier.fillMaxWidth().height(260.dp))
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TargetPanel(vm: BruceViewModel) {
    val link by vm.linkState.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    val flash by vm.flash.collectAsStateWithLifecycle()
    val dev = link.device ?: devices.firstOrNull()
    CyberPanel(Modifier.fillMaxWidth(), title = "Target") {
        InfoRow("PORT", dev?.let { "${it.name} · ${it.chip}" } ?: "— tidak ada device —")
        InfoRow("CHIP", flash.chip?.name ?: "belum terdeteksi")
        InfoRow("MAC", flash.chip?.mac ?: "—")
        InfoRow("FLASH", "4 MB (WROOM-32/32U)")
        Spacer(Modifier.height(8.dp))
        Text(
            "App coba auto-reset dulu (DTR/RTS). Kalau gagal, app menunggu ±30 detik: tahan tombol " +
                "BOOT di board sampai muncul \"Sync OK\".",
            style = CyberType.Tiny, color = Cyber.TextDim,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = CyberType.Tiny, color = Cyber.TextFaint, modifier = Modifier.width(64.dp))
        Text(value, style = CyberType.Small, color = Cyber.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FirmwarePanel(vm: BruceViewModel) {
    val choice by vm.firmware.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val flash by vm.flash.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.chooseFile(uri)
    }
    CyberPanel(Modifier.fillMaxWidth(), title = "Firmware", accent = Cyber.Magenta) {
        SourceCard(
            title = "Bruce Headless · rilis terbaru",
            subtitle = settings.firmwareUrl.removePrefix("https://"),
            selected = choice is FirmwareChoice.Release,
            enabled = !flash.running,
        ) { vm.chooseRelease() }
        Spacer(Modifier.height(8.dp))
        val local = choice as? FirmwareChoice.LocalFile
        SourceCard(
            title = "File .bin lokal",
            subtitle = local?.let { "${it.name}" + if (it.size > 0) " · ${it.size / 1024} KB" else "" }
                ?: "Pilih file dari penyimpanan",
            selected = local != null,
            enabled = !flash.running,
        ) { picker.launch(arrayOf("application/octet-stream", "*/*")) }
    }
}

@Composable
private fun SourceCard(title: String, subtitle: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = rememberChamfer(9.dp)
    val c = if (selected) Cyber.Magenta else Cyber.Line
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) Cyber.Magenta.copy(alpha = 0.10f) else Cyber.Surface.copy(alpha = 0.5f))
            .border(1.dp, c, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(16.dp).clip(rememberChamfer(4.dp)).border(1.5.dp, c, rememberChamfer(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(8.dp).clip(rememberChamfer(2.dp)).background(Cyber.Magenta))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = CyberType.BodyBold, color = if (selected) Cyber.Text else Cyber.TextDim)
            Text(subtitle, style = CyberType.Tiny, color = Cyber.TextDim, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionsPanel(vm: BruceViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val flash by vm.flash.collectAsStateWithLifecycle()
    CyberPanel(Modifier.fillMaxWidth(), title = "Options", accent = Cyber.Violet) {
        Text("BAUD RATE", style = CyberType.Tiny, color = Cyber.TextFaint)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BruceViewModel.FLASH_BAUDS.forEach { b ->
                OptionChip("$b", s.flashBaud == b, !flash.running) { vm.updateSettings { it.copy(flashBaud = b) } }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("OFFSET", style = CyberType.Tiny, color = Cyber.TextFaint)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionChip("AUTO", s.offsetOverride == null, !flash.running) { vm.updateSettings { it.copy(offsetOverride = null) } }
            OptionChip("0x0", s.offsetOverride == 0, !flash.running) { vm.updateSettings { it.copy(offsetOverride = 0) } }
            OptionChip("0x10000", s.offsetOverride == 0x10000, !flash.running) {
                vm.updateSettings { it.copy(offsetOverride = 0x10000) }
            }
        }
        Spacer(Modifier.height(6.dp))
        SettingRow(
            "Verifikasi MD5", "Cocokkan isi flash dengan file setelah ditulis",
            s.verify, { v -> vm.updateSettings { it.copy(verify = v) } }, Cyber.Violet,
        )
        SettingRow(
            "BOOT manual", "Lewati auto-reset, langsung tunggu tombol BOOT (kalau auto-reset selalu gagal)",
            s.manualBoot, { v -> vm.updateSettings { it.copy(manualBoot = v) } }, Cyber.Amber,
        )
        SettingRow(
            "Izinkan chip beda", "Tetap flash walau firmware bukan untuk ESP32 klasik (jarang perlu)",
            s.allowChipMismatch, { v -> vm.updateSettings { it.copy(allowChipMismatch = v) } }, Cyber.Red,
        )
    }
}

@Composable
private fun OptionChip(text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = rememberChamfer(6.dp)
    val c = if (selected) Cyber.Violet else Cyber.Line
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) Cyber.Violet.copy(alpha = 0.18f) else Color.Transparent)
            .border(1.dp, c, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text, style = CyberType.Small, color = if (selected) Cyber.Text else Cyber.TextDim)
    }
}

@Composable
private fun ProgressPanel(vm: BruceViewModel) {
    val f by vm.flash.collectAsStateWithLifecycle()
    val accent = when (f.resultOk) {
        true -> Cyber.Lime
        false -> Cyber.Red
        null -> Cyber.Cyan
    }
    CyberPanel(
        Modifier.fillMaxWidth(), title = "Flash", accent = accent,
        trailing = { f.stage?.let { NeonChip(it.name, accent) } },
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${(f.progress * 100).toInt()}", style = CyberType.Big, color = accent)
            Text("%", style = CyberType.Heading, color = accent, modifier = Modifier.padding(bottom = 6.dp, start = 2.dp))
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                if (f.totalBytes > 0) {
                    Text("${f.doneBytes / 1024} / ${f.totalBytes / 1024} KB", style = CyberType.Small, color = Cyber.TextDim)
                }
                if (f.speedKBps > 0f) {
                    Text("%.1f KB/s".format(f.speedKBps), style = CyberType.Small, color = Cyber.TextDim)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val indeterminate = f.running && (f.stage == FlashStage.CONNECT || f.stage == FlashStage.ERASE ||
            f.stage == FlashStage.VERIFY || f.stage == null || f.stage == FlashStage.DETECT)
        NeonProgress(f.progress, color = accent, indeterminate = indeterminate)
        Spacer(Modifier.height(14.dp))
        StageStepper(f)
        f.resultMessage?.let {
            Spacer(Modifier.height(12.dp))
            Text(
                (if (f.resultOk == true) "✓ " else "✕ ") + it,
                style = CyberType.BodyBold, color = accent,
            )
        }
        if (f.waitingBoot) {
            Spacer(Modifier.height(12.dp))
            BootPrompt()
        }
        if (f.running) {
            Spacer(Modifier.height(10.dp))
            Text(
                "⚠ Jangan cabut kabel atau tutup aplikasi sampai selesai.",
                style = CyberType.Small, color = Cyber.Amber,
            )
        }
        Spacer(Modifier.height(14.dp))
        if (f.running) {
            NeonButton(
                "Batalkan", onClick = vm::cancelFlash, icon = Icons.Filled.Close,
                accent = Cyber.Red, modifier = Modifier.fillMaxWidth(),
            )
        } else {
            NeonButton(
                "Flash firmware", onClick = vm::startFlash, icon = Icons.Filled.PlayArrow,
                accent = Cyber.Magenta, filled = true, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Shown while the loader waits for the BOOT button, so the instruction is not buried in the log. */
@Composable
private fun BootPrompt() {
    val shape = rememberChamfer(9.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Cyber.Amber.copy(alpha = 0.12f))
            .border(1.dp, Cyber.Amber, shape)
            .padding(12.dp),
    ) {
        Text("TAHAN TOMBOL BOOT DI BOARD", style = CyberType.BodyBold, color = Cyber.Amber)
        Spacer(Modifier.height(4.dp))
        Text(
            "Jangan dilepas sampai log menulis \"Sync OK\". Kalau 5 detik belum nyambung, sambil BOOT " +
                "tetap ditahan pencet tombol EN sekali.",
            style = CyberType.Small, color = Cyber.Text,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StageStepper(f: FlashUi) {
    val t = rememberInfiniteTransition(label = "step")
    val pulse by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "p")
    val current = f.stage?.ordinal ?: -1
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlashStage.entries.forEach { s ->
            val done = s.ordinal < current || (f.resultOk == true && s.ordinal <= current)
            val active = s.ordinal == current && f.running
            val failed = s.ordinal == current && f.resultOk == false
            val c = when {
                failed -> Cyber.Red
                done -> Cyber.Lime
                active -> Cyber.Cyan
                else -> Cyber.TextFaint
            }
            val shape = rememberChamfer(5.dp)
            Row(
                Modifier
                    .clip(shape)
                    .background(c.copy(alpha = if (active || done || failed) 0.12f else 0.04f))
                    .border(1.dp, c.copy(alpha = 0.7f), shape)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).alpha(if (active) pulse else 1f).clip(rememberChamfer(1.dp)).background(c))
                Spacer(Modifier.width(6.dp))
                Text(s.name, style = CyberType.Tiny, color = c)
            }
        }
    }
}

@Composable
private fun LogPanel(vm: BruceViewModel, modifier: Modifier) {
    val log by vm.flashLog.collectAsStateWithLifecycle()
    CyberPanel(modifier, title = "Log", accent = Cyber.Lime, contentPadding = 12.dp) {
        if (log.isEmpty()) {
            Text("Belum ada aktivitas.", style = CyberType.Small, color = Cyber.TextFaint)
        } else {
            LogList(log, Modifier.fillMaxWidth().heightIn(min = 80.dp))
        }
    }
}

@Composable
fun LogList(lines: List<TermLine>, modifier: Modifier) {
    val state = rememberLazyListState()
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) state.scrollToItem(lines.size - 1)
    }
    LazyColumn(modifier, state = state) {
        items(lines, key = { it.id }) { line ->
            Text(line.text, style = CyberType.Small, color = colorFor(line.kind))
        }
    }
}

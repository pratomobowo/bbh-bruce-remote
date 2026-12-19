package com.bruceremote.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bruceremote.bruce.LineKind
import com.bruceremote.desktop.FirmwareChoice
import com.bruceremote.desktop.FlashController
import com.bruceremote.desktop.FlashLine
import com.bruceremote.esp.FlashStage
import kotlinx.coroutines.delay
import java.io.File

private fun stageLabel(s: FlashStage?): String = when (s) {
    FlashStage.DOWNLOAD -> "Mengambil firmware"
    FlashStage.CONNECT -> "Masuk bootloader"
    FlashStage.DETECT -> "Deteksi chip"
    FlashStage.ERASE -> "Menghapus flash"
    FlashStage.WRITE -> "Menulis"
    FlashStage.VERIFY -> "Verifikasi"
    FlashStage.REBOOT -> "Reboot"
    null -> ""
}

private fun lineColor(k: LineKind): Color = when (k) {
    LineKind.ERROR -> Cyber.Red
    LineKind.WARN -> Cyber.Amber
    LineKind.SUCCESS -> Cyber.Lime
    LineKind.NORMAL -> Cyber.Text
    else -> Cyber.TextDim
}

@Composable
fun FlashApp(controller: FlashController, onBrowse: () -> File?) {
    val ports by controller.ports.collectAsStateSafe()
    val flash by controller.flash.collectAsStateSafe()
    val log by controller.log.collectAsStateSafe()

    var selectedPort by remember { mutableStateOf<String?>(null) }
    var useLocalFile by remember { mutableStateOf(false) }
    var localFile by remember { mutableStateOf<File?>(null) }
    var verify by remember { mutableStateOf(true) }
    var allowMismatch by remember { mutableStateOf(false) }

    // Enumerate ports on launch and keep a preselected ESP port if the user hasn't chosen.
    LaunchedEffect(Unit) { controller.refreshPorts() }
    LaunchedEffect(ports) {
        if (selectedPort == null || ports.none { it.systemName == selectedPort }) {
            selectedPort = (ports.firstOrNull { it.looksLikeEsp } ?: ports.firstOrNull())?.systemName
        }
    }

    Box(Modifier.fillMaxSize().background(Cyber.Bg).padding(20.dp)) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("BRUCE REMOTE  ·  DESKTOP FLASHER", style = CyberType.Title, color = Cyber.Cyan)

            CyberPanel("TARGET", Cyber.Cyan) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) { PortDropdown(ports.map { it.systemName to "${it.systemName}  ·  ${it.chip}" }, selectedPort) { selectedPort = it } }
                    NeonButton("↻ REFRESH", Cyber.Violet, enabled = !flash.running) { controller.refreshPorts() }
                }
                if (ports.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Ga ada COM port kedetek. Colok ESP32 & pastikan driver CP210x keinstal.", style = CyberType.Tiny, color = Cyber.TextDim)
                }
            }

            CyberPanel("FIRMWARE", Cyber.Magenta) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SegButton("RELEASE TERBARU", !useLocalFile, Cyber.Magenta) { useLocalFile = false }
                    SegButton("FILE .BIN", useLocalFile, Cyber.Magenta) { useLocalFile = true }
                }
                Spacer(Modifier.height(8.dp))
                if (useLocalFile) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NeonButton("PILIH FILE", Cyber.Violet, enabled = !flash.running) { onBrowse()?.let { localFile = it } }
                        Text(localFile?.name ?: "belum ada file", style = CyberType.Small, color = Cyber.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Text("Bruce headless (patched) dari GitHub Release terbaru.", style = CyberType.Tiny, color = Cyber.TextDim)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CheckRow("Verify MD5", verify, enabled = !flash.running) { verify = it }
                    CheckRow("Izinkan chip beda", allowMismatch, enabled = !flash.running) { allowMismatch = it }
                }
            }

            val canFlash = selectedPort != null && !flash.running && (!useLocalFile || localFile != null)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(if (flash.running) "FLASHING..." else "⚡ FLASH", Cyber.Lime, enabled = canFlash, fill = true, modifier = Modifier.weight(1f)) {
                    val choice = if (useLocalFile) FirmwareChoice.LocalFile(localFile!!) else FirmwareChoice.Release
                    controller.startFlash(selectedPort!!, choice, verify = verify, allowChipMismatch = allowMismatch)
                }
                if (flash.running) NeonButton("STOP", Cyber.Red) { controller.cancel() }
            }

            if (flash.waitingBoot) {
                CyberPanel("TAHAN BOOT", Cyber.Amber) {
                    Text("Auto-reset ga nyampe. Tahan tombol BOOT di board (lepas EN/RST sebentar kalau ada), sampai kedetek.", style = CyberType.Small, color = Cyber.Amber)
                }
            }

            if (flash.running || flash.stage != null) {
                FlashProgress(flash.stage, flash.doneBytes, flash.totalBytes, flash.speedKBps, flash.chip?.name)
            }
            flash.resultMessage?.let {
                val c = if (flash.resultOk == true) Cyber.Lime else Cyber.Red
                Text(it, style = CyberType.BodyBold, color = c)
            }

            CyberPanel("LOG", Cyber.Violet, modifier = Modifier.weight(1f)) {
                LogView(log, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun FlashProgress(stage: FlashStage?, done: Long, total: Long, speed: Float, chip: String?) {
    CyberPanel("PROGRESS", Cyber.Cyan) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stageLabel(stage).ifEmpty { "..." }, style = CyberType.Label, color = Cyber.Cyan)
            chip?.let { Text(it, style = CyberType.Label, color = Cyber.Lime) }
        }
        Spacer(Modifier.height(8.dp))
        val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
        if (fraction != null) {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(8.dp), color = Cyber.Cyan, trackColor = Cyber.Line)
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(8.dp), color = Cyber.Cyan, trackColor = Cyber.Line)
        }
        Spacer(Modifier.height(6.dp))
        val detail = buildString {
            if (total > 0) append("${done / 1024} / ${total / 1024} KB")
            if (speed > 0) append("   ·   ${"%.0f".format(speed)} KB/s")
        }
        if (detail.isNotBlank()) Text(detail, style = CyberType.Tiny, color = Cyber.TextDim)
    }
}

@Composable
private fun LogView(lines: List<FlashLine>, modifier: Modifier) {
    val scroll = rememberScrollState()
    LaunchedEffect(lines.size) { scroll.scrollTo(scroll.maxValue) }
    Column(modifier.verticalScroll(scroll)) {
        if (lines.isEmpty()) Text("—", style = CyberType.Mono, color = Cyber.TextFaint)
        lines.forEach { Text(it.text, style = CyberType.Mono, color = lineColor(it.kind)) }
    }
}

@Composable
private fun PortDropdown(items: List<Pair<String, String>>, selected: String?, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = items.firstOrNull { it.first == selected }?.second ?: "— pilih port —"
    Box {
        Box(
            Modifier.fillMaxWidth().clip(chamfer(6f)).background(Cyber.SurfaceHi).border(1.dp, Cyber.Line, chamfer(6f))
                .clickable { open = true }.padding(horizontal = 12.dp, vertical = 12.dp),
        ) { Text(label, style = CyberType.Body, color = Cyber.Text, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (items.isEmpty()) DropdownMenuItem(text = { Text("tidak ada port") }, onClick = { open = false })
            items.forEach { (name, disp) ->
                DropdownMenuItem(text = { Text(disp, style = CyberType.Body) }, onClick = { onSelect(name); open = false })
            }
        }
    }
}

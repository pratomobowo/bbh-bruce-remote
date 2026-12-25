package com.bruceremote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bruceremote.BruceViewModel
import com.bruceremote.ui.components.CyberPanel
import com.bruceremote.ui.components.GlitchTitle
import com.bruceremote.ui.components.NeonButton
import com.bruceremote.ui.components.NeonChip
import com.bruceremote.ui.components.NeonProgress
import com.bruceremote.ui.components.rememberChamfer
import com.bruceremote.ui.theme.Cyber
import com.bruceremote.ui.theme.CyberType

/**
 * BBH Tools — native UI for the custom BBH HCK toolbox (PROTOCOL v1.4/v1.5).
 *
 * Every card sends one serial CLI command (`vm.sendCommand`) and renders the
 * firmware feed that comes back — WIDS / JAM / CAPTURE / SENTRY / PROFILE /
 * KARMA / JOURNAL — as native Compose widgets. Raw feeds stay in the Term tab.
 */
@Composable
fun ToolsScreen(vm: BruceViewModel, wide: Boolean) {
    val wids by vm.wids.collectAsStateWithLifecycle()
    val jam by vm.jam.collectAsStateWithLifecycle()
    val capture by vm.capture.collectAsStateWithLifecycle()
    val sentry by vm.sentry.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val karma by vm.karma.collectAsStateWithLifecycle()
    val journal by vm.journal.collectAsStateWithLifecycle()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlitchTitle("BBH TOOLS")
        Text(
            "Toolbox custom BBH HCK — tiap kartu ngirim command serial dan merender feed-nya native. Feed mentah: tab Term.",
            style = CyberType.Tiny,
            color = Cyber.TextDim,
        )

        // ================= F3: Total Denial =================
        CyberPanel(
            accent = Cyber.Magenta,
            title = "Total Denial (WiFi+BLE)",
            trailing = {
                NeonChip(
                    if (jam.running) "JAM ${jam.state.uppercase()}" else "idle",
                    if (jam.running) Cyber.Lime else Cyber.TextDim,
                )
            },
        ) {
            Text(
                "Deauth jam WiFi + adv spam BLE dalam satu loop (arbiter-lite: link app tetap hidup).",
                style = CyberType.Tiny, color = Cyber.TextDim,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonChip("30s", Cyber.Magenta, onClick = { vm.sendCommand("total_denial 30") })
                NeonChip("1m", Cyber.Magenta, onClick = { vm.sendCommand("total_denial 60") })
                NeonChip("5m", Cyber.Magenta, onClick = { vm.sendCommand("total_denial 300") })
                NeonChip("10m", Cyber.Magenta, onClick = { vm.sendCommand("total_denial 600") })
            }
            if (jam.running) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Sisa ${jam.remainingMs / 1000}s · siklus ${jam.cycles}",
                    style = CyberType.Small, color = Cyber.Lime,
                )
                Spacer(Modifier.height(4.dp))
                NeonProgress(0f, indeterminate = true, color = Cyber.Magenta)
            }
        }

        // ================= F2: WIDS =================
        CyberPanel(
            accent = Cyber.Cyan,
            title = "WIDS — siapa yang lewat",
            trailing = { NeonChip("${wids.entries.size} dev", Cyber.Cyan) },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonButton("Scan + dump", onClick = { vm.sendCommand("wids scan") }, accent = Cyber.Cyan, compact = true)
                NeonButton("Tampilkan", onClick = { vm.sendCommand("wids show") }, accent = Cyber.TextDim, compact = true)
            }
            Spacer(Modifier.height(6.dp))
            if (wids.entries.isEmpty()) {
                DimText("Belum ada record — tap Scan + dump.")
            } else {
                wids.sorted.take(12).forEach { e ->
                    FeedRow(
                        left = "${e.label}  ${e.mac}" + (e.vendor.ifBlank { "" }.let { if (it.isBlank()) "" else "  ($it)" }),
                        right = "${e.rssi}dBm ch${e.channel} x${e.count}",
                    )
                    val flags = buildList {
                        if (e.known) add("known")
                        if (e.evilTwin) add("evil-twin?")
                        if (e.type != "ap") add(e.type)
                    }
                    if (flags.isNotEmpty()) {
                        Row(
                        Modifier.padding(start = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        flags.forEach { NeonChip(it, if (it == "known") Cyber.Lime else Cyber.Violet) }
                    }
                    }
                }
                if (wids.entries.size > 12) {
                    DimText("+${wids.entries.size - 12} lainnya — lihat /wids.json di device")
                }
            }
        }

        // ================= F1: Profiles =================
        CyberPanel(
            accent = Cyber.Violet,
            title = "Profiles — attack combo",
            trailing = {
                if (profile.running) NeonChip("RUNNING", Cyber.Lime)
                else if (profile.done) NeonChip(
                    if (profile.allOk == true) "DONE" else "FAILED",
                    if (profile.allOk == true) Cyber.Lime else Cyber.Magenta,
                )
            },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonButton("Muat daftar", onClick = { vm.sendCommand("profile list") }, accent = Cyber.Violet, compact = true)
            }
            if (profile.running) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "${profile.name} — step ${profile.stepIndex}/${profile.stepCount}: ${profile.currentStep} (${profile.stepState})",
                    style = CyberType.Small, color = Cyber.Violet,
                )
                Spacer(Modifier.height(4.dp))
                NeonProgress(profile.progress, color = Cyber.Violet)
            } else if (profile.done) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Profile ${profile.name} selesai: ${if (profile.allOk == true) "semua step OK" else "ada step gagal"}",
                    style = CyberType.Small, color = if (profile.allOk == true) Cyber.Lime else Cyber.Magenta,
                )
            }
            if (profile.available.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                profile.available.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, style = CyberType.Small, color = Cyber.Cyan)
                            Text("${item.steps} steps · ${item.description}", style = CyberType.Tiny, color = Cyber.TextDim)
                        }
                        NeonButton(
                            "Run",
                            onClick = { vm.sendCommand("profile run ${item.name}") },
                            accent = Cyber.Violet, compact = true,
                        )
                    }
                }
            } else if (profile.listedCount == 0) {
                DimText("Kosong — taruh /profiles/*.json di SD device.")
            }
        }

        // ================= F4: Capture =================
        CyberPanel(
            accent = Cyber.Lime,
            title = "Capture pipeline",
            trailing = { NeonChip("${capture.entries.size} cap", Cyber.Lime) },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonButton("Watch 3", onClick = { vm.sendCommand("capture watch 3") }, accent = Cyber.Lime, compact = true)
                NeonButton("Muat daftar", onClick = { vm.sendCommand("capture list") }, accent = Cyber.TextDim, compact = true)
            }
            Spacer(Modifier.height(6.dp))
            if (capture.entries.isEmpty()) {
                DimText("Belum ada capture — Watch 3 = scan, ambil top-3 RSSI, simpan handshake + metadata.")
            } else {
                capture.entries.takeLast(10).forEach { c ->
                    FeedRow(left = c.ssid.ifBlank { c.path.substringAfterLast('/') }, right = "ch${c.channel}")
                    NeonChip(c.status, if (c.status == "cracked") Cyber.Lime else if (c.status == "failed") Cyber.Magenta else Cyber.TextDim)
                }
            }
        }

        // ================= F6: Sentry =================
        CyberPanel(
            accent = Cyber.Amber,
            title = "Sentry — channel census",
            trailing = {
                if (sentry.done) NeonChip("DONE ${sentry.channels.size}ch", Cyber.Lime)
            },
        ) {
            Text(
                "Hop monitor semua channel: frame count + SSID beacon/probe + RSSI terkuat.",
                style = CyberType.Tiny, color = Cyber.TextDim,
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonChip("10s", Cyber.Amber, onClick = { vm.sendCommand("sentry 10") })
                NeonChip("30s", Cyber.Amber, onClick = { vm.sendCommand("sentry 30") })
                NeonChip("60s", Cyber.Amber, onClick = { vm.sendCommand("sentry 60") })
            }
            if (sentry.channels.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                sentry.channels.forEach { c ->
                    FeedRow(left = "ch${c.channel}", right = "${c.frames} frames · ${c.ssids} ssid · best ${c.bestRssi}")
                }
            }
        }

        // ================= F7: Karma known =================
        var karmaSsid by remember { mutableStateOf("") }
        CyberPanel(
            accent = Cyber.Red,
            title = "Karma known SSID",
            trailing = { NeonChip("${karma.known.size}", Cyber.Violet) },
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = karmaSsid,
                    onValueChange = { karmaSsid = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    textStyle = CyberType.Small,
                    placeholder = { Text("SSID", style = CyberType.Tiny, color = Cyber.TextDim) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            val s = karmaSsid.trim()
                            if (s.isNotEmpty()) vm.sendCommand("karma add $s")
                        },
                    ),
                )
                NeonButton(
                    "Add",
                    onClick = {
                        val s = karmaSsid.trim()
                        if (s.isNotEmpty()) {
                            vm.sendCommand("karma add $s")
                            karmaSsid = ""
                        }
                    },
                    accent = Cyber.Lime, compact = true,
                )
            }
            Spacer(Modifier.height(6.dp))
            if (karma.known.isEmpty()) {
                DimText("Belum ada known SSID — WIDS menandai record dengan flag known.")
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    karma.known.forEach { s ->
                        NeonChip(s, Cyber.Red, onClick = { vm.sendCommand("karma del $s") })
                    }
                }
                Spacer(Modifier.height(6.dp))
                NeonButton("Clear all", onClick = { vm.sendCommand("karma clear") }, accent = Cyber.TextDim, compact = true)
            }
            if (karma.lastAction.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                DimText("last: ${karma.lastAction}" + (karma.lastCount?.let { " ($it)" } ?: ""))
            }
        }

        // ================= F8: Journal =================
        CyberPanel(
            accent = Cyber.TextDim,
            title = "Engagement journal",
            trailing = {
                if (journal.done) NeonChip("REPORT OK", Cyber.Lime)
            },
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonButton("Buat report", onClick = { vm.sendCommand("journal report") }, accent = Cyber.Cyan, compact = true)
                NeonButton("Tail 20", onClick = { vm.sendCommand("journal tail 20") }, accent = Cyber.TextDim, compact = true)
            }
            if (journal.lines.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                val scroll = rememberScrollState()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 80.dp, max = 240.dp)
                        .clip(rememberChamfer(8.dp))
                        .background(Color(0xFF02060A))
                        .verticalScroll(scroll),
                ) {
                    journal.lines.forEach { ln ->
                        Text(ln, style = CyberType.Tiny, color = Cyber.TextDim)
                    }
                }
            } else {
                DimText("Report = timeline semua kegiatan rig (profile/jam/capture/wids/sentry) → /journal-report.md di device.")
            }
        }

        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun DimText(text: String) {
    Text(text, style = CyberType.Tiny, color = Cyber.TextDim)
}

@Composable
private fun FeedRow(left: String, right: String) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(left, style = CyberType.Tiny, color = Cyber.TextDim, maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Text(right, style = CyberType.Tiny, color = Cyber.Cyan)
    }
}

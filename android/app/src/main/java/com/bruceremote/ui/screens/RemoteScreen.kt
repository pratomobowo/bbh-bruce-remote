package com.bruceremote.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bruceremote.BruceViewModel
import com.bruceremote.LinkStatus
import com.bruceremote.bruce.BruceMenu
import com.bruceremote.bruce.MenuFilter
import com.bruceremote.bruce.RamLog
import com.bruceremote.ui.components.CyberPanel
import com.bruceremote.ui.components.DPad
import com.bruceremote.ui.components.NeonButton
import com.bruceremote.ui.components.NeonChip
import com.bruceremote.ui.components.NeonProgress
import com.bruceremote.ui.components.rememberChamfer
import com.bruceremote.bruce.BleBeacon
import com.bruceremote.bruce.BleDevice
import com.bruceremote.bruce.BleHid
import com.bruceremote.bruce.BleScanState
import com.bruceremote.ui.theme.Cyber
import com.bruceremote.ui.theme.CyberType

@Composable
fun RemoteScreen(vm: BruceViewModel, wide: Boolean, onOpenLink: () -> Unit) {
    val link by vm.linkState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        vm.setRemoteVisible(true)
        onDispose { vm.setRemoteVisible(false) }
    }

    if (link.status != LinkStatus.ONLINE) {
        OfflineState(vm, link.status, onOpenLink)
        return
    }

    val unresponsive by vm.unresponsive.collectAsStateWithLifecycle()
    val fault by vm.fault.collectAsStateWithLifecycle()
    val menu by vm.menu.collectAsStateWithLifecycle()
    val bleLowRam by vm.bleLowRam.collectAsStateWithLifecycle()
    val ram by vm.ram.collectAsStateWithLifecycle()
    val bleScan by vm.bleScan.collectAsStateWithLifecycle()
    val screenTextVersion by vm.screenTextVersion.collectAsStateWithLifecycle()
    val mediaButtons = remember(menu) { menu?.let { BleHid.mediaButtons(it.options) } }
    val isPresenter = remember(screenTextVersion) { BleHid.isPresenter(vm.screenText.snapshot().map { it.text }) }
    val beacon = remember(screenTextVersion) {
        val rows = vm.screenText.snapshot().map { it.text }
        if (BleBeacon.isBeacon(rows)) BleBeacon.parse(rows) else null
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            fault?.let {
                FaultBanner(it.title, it.hint, onDismiss = vm::dismissFault)
                Spacer(Modifier.height(10.dp))
            }
            if (unresponsive) {
                UnresponsiveBanner()
                Spacer(Modifier.height(10.dp))
            }
            if (bleLowRam) {
                BleLowRamBanner(ram, onDismiss = vm::dismissBleLowRam)
                Spacer(Modifier.height(10.dp))
            }
            bleScan?.let {
                BleScanPanel(it, onDismiss = vm::dismissBleScan)
                Spacer(Modifier.height(10.dp))
            }
            mediaButtons?.let {
                MediaRemotePanel(it, onPress = vm::choose)
                Spacer(Modifier.height(10.dp))
            }
            if (isPresenter) {
                PresenterPanel(onPrev = { vm.nav("prev") }, onSel = { vm.nav("sel") }, onNext = { vm.nav("next") })
                Spacer(Modifier.height(10.dp))
            }
            beacon?.let {
                BeaconPanel(it, onStop = { vm.nav("esc") })
                Spacer(Modifier.height(10.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (wide) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(1.15f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            MirrorPanel(vm, Modifier.fillMaxWidth())
                            ControlDeck(vm, Modifier.fillMaxWidth(), padSize = 210.dp)
                        }
                        MenuPanel(vm, Modifier.weight(1f).fillMaxSize())
                    }
                } else {
                    var showMirror by rememberSaveable { mutableStateOf(true) }
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showMirror) MirrorPanel(vm, Modifier.fillMaxWidth(), onCollapse = { showMirror = false })
                        MenuPanel(
                            vm, Modifier.weight(1f).fillMaxWidth(),
                            onExpandMirror = if (showMirror) null else ({ showMirror = true }),
                        )
                        ControlDeck(vm, Modifier.fillMaxWidth(), padSize = 168.dp)
                    }
                }
            }
        }
        // When Bruce opens its on-screen keyboard (WiFi password, SSID...), float the phone keyboard
        // over everything so the user can type the whole string instead of nudging keys one by one.
        menu?.keyboard?.let { kb ->
            KeyboardSheet(
                kb,
                onSubmit = { vm.sendKeyboardText(it, kb.mask) },
                onCancel = { vm.cancelKeyboard() },
            )
        }
    }
}

/** Floating text-entry overlay mirroring Bruce's on-screen keyboard; sends the whole string at once. */
@Composable
private fun KeyboardSheet(
    kb: BruceMenu.Keyboard,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var text by rememberSaveable(kb.title, kb.mask, kb.max) { mutableStateOf("") }
    var reveal by rememberSaveable(kb.title) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(kb.title, kb.mask) { runCatching { focus.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.74f))
            // Swallow taps on the scrim so controls underneath can't be hit; dismiss is explicit.
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        CyberPanel(
            Modifier.padding(20.dp).fillMaxWidth().widthIn(max = 460.dp),
            title = "Input ke Bruce",
            accent = Cyber.Cyan,
            trailing = { if (kb.mask) NeonChip("PASSWORD", Cyber.Violet) },
        ) {
            Text(
                kb.title.ifBlank { "Masukkan teks" },
                style = CyberType.Body, color = Cyber.TextDim,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = (if (kb.max > 0) v.take(kb.max) else v).replace("\n", "") },
                singleLine = true,
                visualTransformation = if (kb.mask && !reveal) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (kb.mask) KeyboardType.Password else KeyboardType.Text,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { onSubmit(text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Cyber.Text,
                    unfocusedTextColor = Cyber.Text,
                    cursorColor = Cyber.Cyan,
                    focusedBorderColor = Cyber.Cyan,
                    unfocusedBorderColor = Cyber.Line,
                    focusedContainerColor = Cyber.Surface.copy(alpha = 0.6f),
                    unfocusedContainerColor = Cyber.Surface.copy(alpha = 0.6f),
                ),
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (kb.mask) {
                    NeonChip(if (reveal) "SEMBUNYIKAN" else "LIHAT", Cyber.Violet, onClick = { reveal = !reveal })
                }
                Spacer(Modifier.weight(1f))
                if (kb.max > 0) {
                    Text("${text.length}/${kb.max}", style = CyberType.Small, color = Cyber.TextFaint)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton("Batal", onClick = onCancel, accent = Cyber.Amber, modifier = Modifier.weight(1f))
                NeonButton(
                    "Kirim", onClick = { onSubmit(text) }, filled = true,
                    accent = Cyber.Lime, modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FaultBanner(title: String, hint: String, onDismiss: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(rememberChamfer(8.dp))
            .background(Cyber.Red.copy(alpha = 0.10f))
            .border(1.dp, Cyber.Red.copy(alpha = 0.7f), rememberChamfer(8.dp))
            .clickable(onClick = onDismiss)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = CyberType.BodyBold, color = Cyber.Red)
        Text(hint, style = CyberType.Small, color = Cyber.TextDim)
        Text("Ketuk untuk tutup", style = CyberType.Small, color = Cyber.TextFaint)
    }
}

/** Bruce refused to start BLE because WiFi left too little contiguous DMA memory. */
/** Native pad for Bruce's BLE media remote: big buttons that select the real menu options by index. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaRemotePanel(buttons: List<BleHid.MediaButton>, onPress: (Int) -> Unit) {
    CyberPanel(Modifier.fillMaxWidth(), title = "MEDIA REMOTE", accent = Cyber.Magenta) {
        Text("Kirim tombol media ke device yang kepair ke ESP.", style = CyberType.Tiny, color = Cyber.TextDim)
        Spacer(Modifier.height(10.dp))
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            buttons.forEach { b ->
                val accent = when (b.kind) {
                    BleHid.Media.PLAY_PAUSE -> Cyber.Lime
                    BleHid.Media.VOL_UP, BleHid.Media.VOL_DOWN, BleHid.Media.MUTE -> Cyber.Cyan
                    BleHid.Media.STOP -> Cyber.Red
                    else -> Cyber.Violet
                }
                PadButton(b.label, accent, onClick = { onPress(b.index) })
            }
        }
    }
}

/** Native pad for Bruce's BLE presenter: maps to the device nav keys it reads (prev/sel/next). */
@Composable
private fun PresenterPanel(onPrev: () -> Unit, onSel: () -> Unit, onNext: () -> Unit) {
    CyberPanel(Modifier.fillMaxWidth(), title = "PRESENTER", accent = Cyber.Violet) {
        Text("Remote slide ke device yang kepair. SEL buat timer.", style = CyberType.Tiny, color = Cyber.TextDim)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { PadButton("◀ PREV", Cyber.Violet, onClick = onPrev, fill = true) }
            Box(Modifier.weight(1f)) { PadButton("● SEL", Cyber.Cyan, onClick = onSel, fill = true) }
            Box(Modifier.weight(1f)) { PadButton("NEXT ▶", Cyber.Violet, onClick = onNext, fill = true) }
        }
    }
}

/**
 * Native status view of Bruce's iBeacon broadcast: shows the fixed proximity UUID it's transmitting and
 * a STOP that stands in for the device's "press any key" (nav esc breaks the firmware's advertise loop).
 */
@Composable
private fun BeaconPanel(state: BleBeacon.BeaconState, onStop: () -> Unit) {
    CyberPanel(
        Modifier.fillMaxWidth(),
        title = "iBEACON",
        accent = Cyber.Amber,
        trailing = { Text("● TRANSMIT", style = CyberType.Label, color = Cyber.Amber) },
    ) {
        Text("Broadcast beacon proximity fixed dari BBH HCK.", style = CyberType.Tiny, color = Cyber.TextDim)
        Spacer(Modifier.height(8.dp))
        Text("UUID", style = CyberType.Label, color = Cyber.TextFaint)
        Text(
            state.uuid ?: "memulai...",
            style = CyberType.Small, color = Cyber.Text,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(12.dp))
        PadButton("■ STOP", Cyber.Red, onClick = onStop, fill = true)
    }
}

/** A chamfered neon button used by the HID pads. */
@Composable
private fun PadButton(label: String, accent: Color, onClick: () -> Unit, fill: Boolean = false) {
    val shape = rememberChamfer(7.dp)
    val base = Modifier
        .then(if (fill) Modifier.fillMaxWidth() else Modifier.widthIn(min = 104.dp))
        .clip(shape)
        .background(accent.copy(alpha = 0.12f))
        .border(1.dp, accent.copy(alpha = 0.75f), shape)
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 14.dp)
    Box(base, contentAlignment = Alignment.Center) {
        Text(label, style = CyberType.BodyBold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Native view of Bruce's BLE scan: a live, signal-sorted device list from the BLESCAN feed. */
@Composable
private fun BleScanPanel(scan: BleScanState, onDismiss: () -> Unit) {
    val devices = scan.sorted
    CyberPanel(
        Modifier.fillMaxWidth(),
        title = "BLE SCAN",
        accent = Cyber.Cyan,
        trailing = {
            val label = if (!scan.done) "memindai..." else "${devices.size} device"
            Text(label, style = CyberType.Label, color = if (scan.done) Cyber.Lime else Cyber.Cyan)
            Spacer(Modifier.width(10.dp))
            IconButton(onClick = onDismiss, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Filled.Close, "tutup", tint = Cyber.TextDim)
            }
        },
    ) {
        if (devices.isEmpty()) {
            Text(
                if (scan.done) "Ga ada device BLE kedetek." else "Nunggu device muncul...",
                style = CyberType.Small, color = Cyber.TextDim,
            )
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 240.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(devices, key = { it.address }) { BleDeviceRow(it) }
            }
        }
    }
}

@Composable
private fun BleDeviceRow(dev: BleDevice) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(rememberChamfer(6.dp))
            .background(Cyber.Surface.copy(alpha = 0.6f))
            .border(1.dp, Cyber.Line, rememberChamfer(6.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SignalBars(dev.bars)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (dev.hasName) dev.name else "(tanpa nama)",
                style = CyberType.Body,
                color = if (dev.hasName) Cyber.Text else Cyber.TextDim,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(dev.address.uppercase(), style = CyberType.Tiny, color = Cyber.TextFaint, maxLines = 1)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "${dev.rssi} dBm",
            style = CyberType.Small,
            color = when {
                dev.bars >= 3 -> Cyber.Lime
                dev.bars >= 2 -> Cyber.Amber
                else -> Cyber.Red
            },
        )
    }
}

/** Four rising bars; [filled] of them lit by signal strength. */
@Composable
private fun SignalBars(filled: Int) {
    val color = when {
        filled >= 3 -> Cyber.Lime
        filled >= 2 -> Cyber.Amber
        filled >= 1 -> Cyber.Red
        else -> Cyber.TextFaint
    }
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until 4) {
            Box(
                Modifier
                    .width(4.dp)
                    .height((5 + i * 4).dp)
                    .clip(rememberChamfer(1.dp))
                    .background(if (i < filled) color else Cyber.Line),
            )
        }
    }
}

@Composable
private fun BleLowRamBanner(ram: RamLog.Sample?, onDismiss: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(rememberChamfer(8.dp))
            .background(Cyber.Amber.copy(alpha = 0.10f))
            .border(1.dp, Cyber.Amber.copy(alpha = 0.7f), rememberChamfer(8.dp))
            .clickable(onClick = onDismiss)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("RAM ESP ga cukup buat nyalain BLE", style = CyberType.BodyBold, color = Cyber.Amber)
        val detail = ram?.let {
            "Blok RAM terbesar ${it.dmaLargest / 1024} KB, BLE butuh ${RamLog.BLE_MIN_DMA / 1024} KB. "
        } ?: ""
        Text(
            detail + "Biasanya karena WiFi udah dipakai duluan. Cabut-colok ESP, lalu buka BLE " +
                "sebelum fitur WiFi.",
            style = CyberType.Small, color = Cyber.TextDim,
        )
        Text("Ketuk untuk tutup", style = CyberType.Small, color = Cyber.TextFaint)
    }
}

@Composable
private fun UnresponsiveBanner() {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(rememberChamfer(8.dp))
            .background(Cyber.Amber.copy(alpha = 0.10f))
            .border(1.dp, Cyber.Amber.copy(alpha = 0.7f), rememberChamfer(8.dp))
            .padding(12.dp),
    ) {
        Text(
            "ESP32 tidak membalas. Mungkin crash/bootloop atau kabel longgar. " +
                "Cabut-colok lalu Connect ulang; kalau sering, cek daya/antena.",
            style = CyberType.Small, color = Cyber.Amber,
        )
    }
}

@Composable
private fun OfflineState(vm: BruceViewModel, status: LinkStatus, onOpenLink: () -> Unit) {
    val devices by vm.devices.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CyberPanel(Modifier.padding(8.dp).width(460.dp), title = "No signal", accent = Cyber.Magenta) {
            val t = rememberInfiniteTransition(label = "nosig")
            val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
            Text(
                when (status) {
                    LinkStatus.CONNECTING -> "MENGHUBUNGKAN..."
                    LinkStatus.FLASHING -> "SEDANG FLASH..."
                    else -> "ESP32 TIDAK TERHUBUNG"
                },
                style = CyberType.Heading, color = Cyber.Magenta, modifier = Modifier.alpha(a),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "1. Colok ESP32 ke HP/tablet pakai kabel data + adaptor OTG.\n" +
                    "2. Izinkan akses USB saat diminta.\n" +
                    "3. Belum ada Bruce? Buka tab FLASH dulu.",
                style = CyberType.Small, color = Cyber.TextDim,
            )
            Spacer(Modifier.height(16.dp))
            if (status == LinkStatus.CONNECTING || status == LinkStatus.FLASHING) {
                NeonProgress(0f, indeterminate = true, color = Cyber.Magenta)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (devices.isNotEmpty()) {
                        NeonButton("Connect", onClick = { vm.connect(devices.first()) }, filled = true, accent = Cyber.Lime)
                    }
                    NeonButton("Devices", onClick = { vm.refreshDevices(); onOpenLink() })
                }
            }
        }
    }
}

@Composable
private fun MirrorPanel(vm: BruceViewModel, modifier: Modifier, onCollapse: (() -> Unit)? = null) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val live by vm.screenLive.collectAsStateWithLifecycle()
    // Native text is the default: it reads Bruce's non-menu screens cleanly. The pixel view is a
    // raw fallback for debugging exactly what the device drew.
    var raw by rememberSaveable { mutableStateOf(false) }

    CyberPanel(
        modifier,
        title = "Layar Bruce",
        contentPadding = 12.dp,
        trailing = {
            if (live && settings.mirror) LiveBadge()
            if (settings.mirror) {
                NeonChip(
                    if (raw) "PIXEL" else "TEKS",
                    if (raw) Cyber.Violet else Cyber.Cyan,
                    modifier = Modifier.padding(start = 6.dp),
                    onClick = { raw = !raw },
                )
            }
            Switch(
                checked = settings.mirror,
                onCheckedChange = { vm.setMirror(it) },
                modifier = Modifier.padding(start = 8.dp),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Cyber.Bg, checkedTrackColor = Cyber.Cyan,
                    uncheckedTrackColor = Cyber.Surface, uncheckedBorderColor = Cyber.Line,
                ),
            )
            if (onCollapse != null) {
                IconButton(onClick = onCollapse, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.KeyboardArrowUp, "Sembunyikan", tint = Cyber.TextDim)
                }
            }
        },
    ) {
        if (!settings.mirror) {
            val shape = rememberChamfer(10.dp)
            Box(
                Modifier.fillMaxWidth().height(90.dp).clip(shape)
                    .background(Color.Black).border(1.dp, Cyber.Line, shape),
            ) { HintOverlay("Layar mati — pakai daftar menu di bawah") }
        } else if (raw) {
            PixelMirror(vm, live)
        } else {
            NativeScreen(vm, live)
        }
    }
}

/** Bruce's screen as native text rows, rebuilt from the draw stream. */
@Composable
private fun NativeScreen(vm: BruceViewModel, live: Boolean) {
    val version by vm.screenTextVersion.collectAsStateWithLifecycle()
    val rows = remember(version) { vm.screenText.snapshot() }
    val shape = rememberChamfer(10.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .clip(shape)
            .background(Color(0xFF02060A))
            .border(1.dp, Cyber.Cyan.copy(alpha = 0.35f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (rows.isEmpty()) {
            HintOverlay(
                if (live) "BBH HCK di menu — lihat daftar di bawah.\nLayar teks muncul saat fitur jalan (scan, status)."
                else "Tekan tombol navigasi untuk memuat layar",
            )
        } else {
            val scroll = rememberScrollState()
            LaunchedEffect(version) { scroll.animateScrollTo(scroll.maxValue) }
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                rows.forEach { ln ->
                    Text(
                        ln.text,
                        style = CyberType.Small.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = screenColor(ln.color),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** Raw pixel reproduction of the device framebuffer, with CRT styling. For debugging. */
@Composable
private fun PixelMirror(vm: BruceViewModel, live: Boolean) {
    val version by vm.screenVersion.collectAsStateWithLifecycle()
    val bmp = vm.renderer.bitmap
    val ratio = bmp.width.toFloat() / bmp.height.toFloat()
    val shape = rememberChamfer(10.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(ratio.coerceIn(0.5f, 2.5f))
            .clip(shape)
            .background(Color.Black)
            .border(1.dp, Cyber.Violet.copy(alpha = 0.35f), shape),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION") version
            val b = vm.renderer.bitmap
            drawImage(
                b.asImageBitmap(),
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(b.width, b.height),
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                filterQuality = FilterQuality.None,
            )
            var y = 0f
            val step = 3.dp.toPx()
            while (y < size.height) {
                drawLine(Color.Black.copy(alpha = 0.18f), Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
            drawRect(
                Brush.radialGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)),
                    center = center, radius = size.maxDimension * 0.75f,
                )
            )
        }
        if (!live) HintOverlay("Tekan tombol navigasi untuk memuat layar")
    }
}

@Composable
private fun LiveBadge() {
    val t = rememberInfiniteTransition(label = "live")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "a")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).alpha(a).clip(rememberChamfer(2.dp)).background(Cyber.Red))
        Spacer(Modifier.width(5.dp))
        Text("LIVE", style = CyberType.Label, color = Cyber.Red)
    }
}

@Composable
private fun HintOverlay(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text, style = CyberType.Small, color = Cyber.TextDim, textAlign = TextAlign.Center,
            modifier = Modifier.padding(24.dp),
        )
    }
}

@Composable
private fun MenuPanel(vm: BruceViewModel, modifier: Modifier, onExpandMirror: (() -> Unit)? = null) {
    val menu by vm.menu.collectAsStateWithLifecycle()
    CyberPanel(
        modifier,
        title = menu?.title?.ifBlank { null } ?: "Menu",
        accent = Cyber.Magenta,
        contentPadding = 12.dp,
        trailing = {
            menu?.let { NeonChip(it.typeLabel, Cyber.Magenta) }
            if (onExpandMirror != null) {
                IconButton(onClick = onExpandMirror, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.KeyboardArrowDown, "Tampilkan layar", tint = Cyber.TextDim)
                }
            }
            IconButton(onClick = { vm.refreshMenu() }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Refresh, "Refresh", tint = Cyber.TextDim)
            }
        },
    ) {
        val m = menu
        if (m == null) {
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                Text("Menunggu data menu dari BBH HCK...", style = CyberType.Small, color = Cyber.TextDim)
                Spacer(Modifier.height(10.dp))
                NeonProgress(0f, indeterminate = true, color = Cyber.Magenta)
            }
        } else if (m.inFeature) {
            RunningFeatureState(vm)
        } else {
            val settings by vm.settings.collectAsStateWithLifecycle()
            MenuList(
                m,
                entries = MenuFilter.visible(m, settings.wifiBleOnly),
                onChoose = vm::choose,
                onShowAll = { vm.updateSettings { it.copy(wifiBleOnly = false) } },
            )
        }
    }
}

/** Shown when Bruce is inside a running feature (scan, attack, status) with no selectable options. */
@Composable
private fun RunningFeatureState(vm: BruceViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val version by vm.screenTextVersion.collectAsStateWithLifecycle()
    val rows = remember(version) { vm.screenText.snapshot() }

    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(7.dp).clip(rememberChamfer(2.dp)).background(Cyber.Lime))
            Spacer(Modifier.width(8.dp))
            Text("FITUR AKTIF", style = CyberType.Label, color = Cyber.Lime)
        }
        if (rows.isNotEmpty()) {
            val scroll = rememberScrollState()
            LaunchedEffect(version) { scroll.animateScrollTo(scroll.maxValue) }
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(rememberChamfer(8.dp))
                    .background(Color(0xFF02060A))
                    .border(1.dp, Cyber.Lime.copy(alpha = 0.3f), rememberChamfer(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .verticalScroll(scroll),
            ) {
                rows.forEach { ln ->
                    Text(
                        ln.text,
                        style = CyberType.Small.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = screenColor(ln.color), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Text(
                if (settings.mirror) "BBH HCK sedang menjalankan fitur. Status layar akan muncul di sini."
                else "Nyalakan \"Layar Bruce\" di atas untuk melihat status fitur yang sedang jalan.",
                style = CyberType.Small, color = Cyber.TextDim,
            )
        }
        val ram by vm.ram.collectAsStateWithLifecycle()
        ram?.let { r ->
            Text(
                "RAM: blok terbesar ${r.dmaLargest / 1024} KB · BLE butuh ${RamLog.BLE_MIN_DMA / 1024} KB",
                style = CyberType.Small,
                color = if (r.bleFits) Cyber.Lime else Cyber.Amber,
            )
        }
        Text(
            "Di dalam fitur, pindah pilihan pakai ◀ ▶ (kebanyakan fitur Bruce ga baca ▲ ▼). " +
                "OK buat pilih, BACK buat keluar.",
            style = CyberType.Small, color = Cyber.TextFaint,
        )
    }
}

/**
 * Maps a device RGB color (already ARGB) to something readable on the near-black panel. Bruce's
 * default foreground is white/light, which is fine; only (near-)black would vanish, so lift that.
 */
private fun screenColor(argb: Int): Color {
    val rgb = argb and 0xFFFFFF
    val lum = (rgb shr 16 and 0xFF) + (rgb shr 8 and 0xFF) + (rgb and 0xFF)
    return if (lum < 40) Cyber.Text else Color(0xFF000000.toInt() or rgb)
}

@Composable
private fun MenuList(
    menu: BruceMenu,
    entries: List<MenuFilter.Entry>,
    onChoose: (Int) -> Unit,
    onShowAll: () -> Unit,
) {
    val state = rememberLazyListState()
    val hidden = menu.options.size - entries.size
    // Scroll by position in the visible list; entries keep their Bruce index for selection.
    val activePos = entries.indexOfFirst { it.index == menu.active }
    LaunchedEffect(menu.active, entries.size) {
        if (activePos >= 0) state.animateScrollToItem((activePos - 2).coerceAtLeast(0))
    }
    LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(entries, key = { "${it.index}:${it.label}" }) { e ->
            MenuRow(e.index, e.label, e.index == menu.active) { onChoose(e.index) }
        }
        if (hidden > 0) {
            item(key = "hidden") {
                Text(
                    "$hidden menu modul disembunyikan (Mode WiFi/BLE) · ketuk untuk tampilkan",
                    style = CyberType.Small, color = Cyber.TextFaint,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onShowAll)
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun MenuRow(index: Int, label: String, active: Boolean, onClick: () -> Unit) {
    val shape = rememberChamfer(8.dp)
    val accent = if (active) Cyber.Cyan else Cyber.Line
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (active) Brush.horizontalGradient(listOf(Cyber.Cyan.copy(alpha = 0.22f), Cyber.Cyan.copy(alpha = 0.03f)))
                else Brush.horizontalGradient(listOf(Cyber.Surface.copy(alpha = 0.6f), Cyber.Surface.copy(alpha = 0.6f)))
            )
            .border(1.dp, accent.copy(alpha = if (active) 0.8f else 0.6f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(18.dp).background(if (active) Cyber.Cyan else Color.Transparent))
        Spacer(Modifier.width(10.dp))
        Text("%02d".format(index), style = CyberType.Small, color = if (active) Cyber.Cyan else Cyber.TextFaint)
        Spacer(Modifier.width(12.dp))
        Text(
            label, style = if (active) CyberType.BodyBold else CyberType.Body,
            color = if (active) Cyber.Text else Cyber.TextDim,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Text(if (active) "◆" else "›", style = CyberType.Body, color = if (active) Cyber.Cyan else Cyber.TextFaint)
    }
}

@Composable
private fun ControlDeck(vm: BruceViewModel, modifier: Modifier, padSize: androidx.compose.ui.unit.Dp) {
    CyberPanel(modifier, title = "Control", contentPadding = 12.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DPad(
                onUp = { vm.nav("up") },
                onDown = { vm.nav("down") },
                onLeft = { vm.nav("prev") },
                onRight = { vm.nav("next") },
                onOk = { vm.nav("sel") },
                size = padSize,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NeonButton(
                    "Back", onClick = { vm.back() }, icon = Icons.AutoMirrored.Filled.ArrowBack,
                    accent = Cyber.Amber, modifier = Modifier.fillMaxWidth(),
                    onPressChange = { vm.holdNav("esc", it) },
                )
                Text(
                    "Tahan BACK untuk paksa keluar dari fitur yang sibuk",
                    style = CyberType.Small, color = Cyber.TextFaint,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonButton("Pg ◀", onClick = { vm.nav("prevpage") }, compact = true, modifier = Modifier.weight(1f))
                    NeonButton("Pg ▶", onClick = { vm.nav("nextpage") }, compact = true, modifier = Modifier.weight(1f))
                }
                NeonButton(
                    "Refresh", onClick = { vm.refreshMenu() }, icon = Icons.Filled.Refresh,
                    compact = true, accent = Cyber.Violet, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

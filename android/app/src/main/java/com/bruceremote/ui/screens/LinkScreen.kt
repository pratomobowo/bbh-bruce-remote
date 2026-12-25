package com.bruceremote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bruceremote.BruceViewModel
import com.bruceremote.LinkStatus
import com.bruceremote.Settings
import com.bruceremote.serial.UsbDeviceInfo
import com.bruceremote.ui.components.CyberPanel
import com.bruceremote.ui.components.NeonButton
import com.bruceremote.ui.components.NeonChip
import com.bruceremote.ui.components.SettingRow
import com.bruceremote.ui.components.rememberChamfer
import com.bruceremote.ui.theme.Cyber
import com.bruceremote.ui.theme.CyberType

@Composable
fun LinkScreen(vm: BruceViewModel, wide: Boolean) {
    LaunchedEffect(Unit) { vm.refreshDevices() }
    if (wide) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(
                Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DevicesPanel(vm)
                RemoteSettingsPanel(vm)
            }
            Column(
                Modifier.weight(1f).fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FirmwareSourcePanel(vm)
                PinMapPanel()
            }
        }
    } else {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DevicesPanel(vm)
            RemoteSettingsPanel(vm)
            FirmwareSourcePanel(vm)
            PinMapPanel()
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DevicesPanel(vm: BruceViewModel) {
    val devices by vm.devices.collectAsStateWithLifecycle()
    val link by vm.linkState.collectAsStateWithLifecycle()
    CyberPanel(
        Modifier.fillMaxWidth(), title = "USB devices",
        trailing = {
            IconButton(onClick = vm::refreshDevices) { Icon(Icons.Filled.Refresh, "Scan", tint = Cyber.Cyan) }
        },
    ) {
        if (devices.isEmpty()) {
            Text("Tidak ada device serial terdeteksi.", style = CyberType.Body, color = Cyber.TextDim)
            Spacer(Modifier.height(6.dp))
            Text(
                "Pastikan kabelnya kabel data (bukan cuma charge), adaptor OTG terpasang, dan HP/tablet mendukung USB host.",
                style = CyberType.Small, color = Cyber.TextFaint,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                devices.forEach { d -> DeviceRow(vm, d, link.device?.deviceId == d.deviceId, link.status) }
            }
        }
    }
}

@Composable
private fun DeviceRow(vm: BruceViewModel, d: UsbDeviceInfo, isCurrent: Boolean, status: LinkStatus) {
    val shape = rememberChamfer(9.dp)
    val online = isCurrent && status == LinkStatus.ONLINE
    val c = if (online) Cyber.Lime else Cyber.Line
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (online) Cyber.Lime.copy(alpha = 0.08f) else Cyber.Surface.copy(alpha = 0.5f))
            .border(1.dp, c, shape)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(d.name, style = CyberType.BodyBold, color = Cyber.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NeonChip(d.chip, Cyber.Cyan)
                NeonChip("%04X:%04X".format(d.vid, d.pid), Cyber.TextDim)
            }
        }
        Spacer(Modifier.width(10.dp))
        when {
            online -> NeonButton("Putus", onClick = { vm.disconnect() }, compact = true, accent = Cyber.Red)
            isCurrent && status == LinkStatus.CONNECTING -> NeonChip("linking", Cyber.Amber)
            isCurrent && status == LinkStatus.FLASHING -> NeonChip("flashing", Cyber.Magenta)
            else -> NeonButton(
                "Connect", onClick = { vm.connect(d) }, compact = true, accent = Cyber.Lime,
                enabled = status == LinkStatus.OFFLINE,
            )
        }
    }
}

@Composable
private fun RemoteSettingsPanel(vm: BruceViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    CyberPanel(Modifier.fillMaxWidth(), title = "Remote", accent = Cyber.Magenta) {
        SettingRow(
            "Screen mirror", "Gambar ulang layar BBH HCK di app (display start)",
            s.mirror, { vm.setMirror(it) }, Cyber.Magenta,
        )
        SettingRow(
            "Auto refresh menu", "Minta daftar menu tiap 1,5 detik saat tab Remote terbuka",
            s.autoRefresh, { v -> vm.updateSettings { it.copy(autoRefresh = v) } }, Cyber.Magenta,
        )
        SettingRow(
            "Saring noise terminal", "Sembunyikan output polling & navigasi",
            s.hideNoise, { v -> vm.updateSettings { it.copy(hideNoise = v) } }, Cyber.Magenta,
        )
        SettingRow(
            "Mode WiFi/BLE", "Sembunyikan menu yang butuh modul tambahan (RF, IR, RFID, NRF24, GPS...)",
            s.wifiBleOnly, { v -> vm.updateSettings { it.copy(wifiBleOnly = v) } }, Cyber.Magenta,
        )
    }
}

@Composable
private fun FirmwareSourcePanel(vm: BruceViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    var url by remember(s.firmwareUrl) { mutableStateOf(s.firmwareUrl) }
    CyberPanel(Modifier.fillMaxWidth(), title = "Firmware source", accent = Cyber.Violet) {
        Text("URL file .bin rilis Bruce headless", style = CyberType.Small, color = Cyber.TextDim)
        Spacer(Modifier.height(8.dp))
        val shape = rememberChamfer(8.dp)
        BasicTextField(
            value = url,
            onValueChange = { url = it.trim() },
            textStyle = CyberType.Small.copy(color = Cyber.Text),
            cursorBrush = SolidColor(Cyber.Violet),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Cyber.Bg.copy(alpha = 0.6f))
                .border(1.dp, Cyber.Violet.copy(alpha = 0.6f), shape)
                .padding(12.dp),
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NeonButton(
                "Simpan", onClick = { vm.updateSettings { it.copy(firmwareUrl = url) } },
                compact = true, accent = Cyber.Violet, enabled = url.startsWith("http") && url != s.firmwareUrl,
            )
            NeonButton(
                "Default", onClick = { vm.updateSettings { it.copy(firmwareUrl = Settings.DEFAULT_FIRMWARE_URL) } },
                compact = true, accent = Cyber.TextDim,
            )
        }
    }
}

private val PINS = listOf(
    "I2C" to "SDA 21 · SCL 22",
    "SPI" to "SCK 18 · MISO 19 · MOSI 23",
    "CC1101" to "CS 5 · GDO0 32",
    "NRF24" to "CS 33 · CE 25",
    "SD CARD" to "CS 13",
    "PN532" to "CS 27",
    "IR" to "TX 26 · RX 35",
    "RF 1-pin" to "TX 14 · RX 34",
    "UART/GPS" to "RX 16 · TX 17",
    "BOOT" to "GPIO0 = Select",
)

@Composable
private fun PinMapPanel() {
    CyberPanel(Modifier.fillMaxWidth(), title = "Pin map · ESP32 headless", accent = Cyber.Amber) {
        PINS.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(k, style = CyberType.Tiny, color = Cyber.Amber, modifier = Modifier.width(84.dp).padding(top = 2.dp))
                Text(v, style = CyberType.Small, color = Cyber.Text)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Semua pin bisa diubah dari menu Bruce: Config › Set Device pins.",
            style = CyberType.Tiny, color = Cyber.TextDim,
        )
    }
}

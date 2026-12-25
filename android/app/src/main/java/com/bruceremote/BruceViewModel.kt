package com.bruceremote

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bruceremote.bruce.BruceLines
import com.bruceremote.bruce.BruceMenu
import com.bruceremote.bruce.BruceStreamParser
import com.bruceremote.bruce.DeviceFault
import com.bruceremote.bruce.DrawOp
import com.bruceremote.bruce.LineKind
import com.bruceremote.bruce.BbhFeeds
import com.bruceremote.bruce.BleScan
import com.bruceremote.bruce.BleScanState
import com.bruceremote.bruce.CaptureFeed
import com.bruceremote.bruce.CaptureState
import com.bruceremote.bruce.JamFeed
import com.bruceremote.bruce.JamState
import com.bruceremote.bruce.JournalFeed
import com.bruceremote.bruce.JournalState
import com.bruceremote.bruce.KarmaFeed
import com.bruceremote.bruce.KarmaState
import com.bruceremote.bruce.ProfileFeed
import com.bruceremote.bruce.ProfileState
import com.bruceremote.bruce.SentryFeed
import com.bruceremote.bruce.SentryState
import com.bruceremote.bruce.WidsFeed
import com.bruceremote.bruce.WidsState
import com.bruceremote.bruce.RamLog
import com.bruceremote.bruce.ScreenRenderer
import com.bruceremote.bruce.ScreenText
import com.bruceremote.esp.BootloaderUnreachable
import com.bruceremote.esp.ChipInfo
import com.bruceremote.esp.EspException
import com.bruceremote.esp.EspLoader
import com.bruceremote.esp.FirmwareDownloader
import com.bruceremote.esp.FirmwareImage
import com.bruceremote.esp.FlashCancelled
import com.bruceremote.esp.FlashStage
import com.bruceremote.esp.ImageKind
import com.bruceremote.serial.UsbDeviceInfo
import com.bruceremote.serial.UsbSerialLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LinkStatus { OFFLINE, CONNECTING, ONLINE, FLASHING }

data class LinkState(
    val status: LinkStatus = LinkStatus.OFFLINE,
    val device: UsbDeviceInfo? = null,
    val baud: Int = UsbSerialLink.LINK_BAUD,
)

data class TermLine(val id: Long, val text: String, val kind: LineKind, val time: Long)

data class FlashUi(
    val running: Boolean = false,
    val stage: FlashStage? = null,
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    val speedKBps: Float = 0f,
    val chip: ChipInfo? = null,
    val resultOk: Boolean? = null,
    val resultMessage: String? = null,
    // The loader is waiting for the user to hold the BOOT button.
    val waitingBoot: Boolean = false,
) {
    val progress: Float get() = if (totalBytes > 0) (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
}

sealed interface FirmwareChoice {
    data object Release : FirmwareChoice
    data class LocalFile(val uri: Uri, val name: String, val size: Long) : FirmwareChoice
}

data class Settings(
    val mirror: Boolean = true,
    val autoRefresh: Boolean = true,
    val hideNoise: Boolean = true,
    // Show only what works with the ESP32's own radios (WiFi + BLE) in the main menu.
    val wifiBleOnly: Boolean = true,
    val flashBaud: Int = 460800,
    val verify: Boolean = true,
    val allowChipMismatch: Boolean = false,
    // Skip the DTR/RTS auto-reset and go straight to waiting for the BOOT button.
    val manualBoot: Boolean = false,
    val firmwareUrl: String = DEFAULT_FIRMWARE_URL,
    val offsetOverride: Int? = null,
) {
    companion object {
        val DEFAULT_FIRMWARE_URL =
            "https://github.com/${BuildConfig.FIRMWARE_REPO}/releases/latest/download/Bruce-esp32-headless.bin"
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BruceViewModel(app: Application) : AndroidViewModel(app) {
    private val link = UsbSerialLink(app)
    private val prefs = app.getSharedPreferences("bruce_remote", Context.MODE_PRIVATE)
    private val serialWriter = Dispatchers.IO.limitedParallelism(1)

    private val _devices = MutableStateFlow<List<UsbDeviceInfo>>(emptyList())
    val devices: StateFlow<List<UsbDeviceInfo>> = _devices.asStateFlow()

    private val _link = MutableStateFlow(LinkState())
    val linkState: StateFlow<LinkState> = _link.asStateFlow()

    private val _menu = MutableStateFlow<BruceMenu?>(null)
    val menu: StateFlow<BruceMenu?> = _menu.asStateFlow()

    val renderer = ScreenRenderer()
    val screenText = ScreenText()
    private val _screenVersion = MutableStateFlow(0)
    val screenVersion: StateFlow<Int> = _screenVersion.asStateFlow()
    private val _screenTextVersion = MutableStateFlow(0)
    val screenTextVersion: StateFlow<Int> = _screenTextVersion.asStateFlow()
    private val _screenLive = MutableStateFlow(false)
    val screenLive: StateFlow<Boolean> = _screenLive.asStateFlow()
    // True when we are connected and polling but Bruce has gone quiet (crash / bootloop / wrong baud).
    private val _unresponsive = MutableStateFlow(false)
    val unresponsive: StateFlow<Boolean> = _unresponsive.asStateFlow()

    // Set when the ESP32's own boot/panic output shows it restarted by itself (brownout, crash...).
    private val _fault = MutableStateFlow<DeviceFault?>(null)
    val fault: StateFlow<DeviceFault?> = _fault.asStateFlow()

    // Latest [RAMLOG] sample, and whether Bruce just refused to start BLE for lack of RAM.
    private val _ram = MutableStateFlow<RamLog.Sample?>(null)
    val ram: StateFlow<RamLog.Sample?> = _ram.asStateFlow()
    private val _bleLowRam = MutableStateFlow(false)
    val bleLowRam: StateFlow<Boolean> = _bleLowRam.asStateFlow()
    private val _bleScan = MutableStateFlow<BleScanState?>(null)
    val bleScan: StateFlow<BleScanState?> = _bleScan.asStateFlow()

    // BBH Tools feeds (PROTOCOL v1.4/v1.5) — folded like BleScan in startStreaming().
    private val _wids = MutableStateFlow(WidsState())
    val wids: StateFlow<WidsState> = _wids.asStateFlow()
    private val _jam = MutableStateFlow(JamState())
    val jam: StateFlow<JamState> = _jam.asStateFlow()
    private val _capture = MutableStateFlow(CaptureState())
    val capture: StateFlow<CaptureState> = _capture.asStateFlow()
    private val _sentry = MutableStateFlow(SentryState())
    val sentry: StateFlow<SentryState> = _sentry.asStateFlow()
    private val _profile = MutableStateFlow(ProfileState())
    val profile: StateFlow<ProfileState> = _profile.asStateFlow()
    private val _karma = MutableStateFlow(KarmaState())
    val karma: StateFlow<KarmaState> = _karma.asStateFlow()
    private val _journal = MutableStateFlow(JournalState())
    val journal: StateFlow<JournalState> = _journal.asStateFlow()

    private val _terminal = MutableStateFlow<List<TermLine>>(emptyList())
    val terminal: StateFlow<List<TermLine>> = _terminal.asStateFlow()

    private val _flash = MutableStateFlow(FlashUi())
    val flash: StateFlow<FlashUi> = _flash.asStateFlow()
    private val _flashLog = MutableStateFlow<List<TermLine>>(emptyList())
    val flashLog: StateFlow<List<TermLine>> = _flashLog.asStateFlow()

    private val _firmware = MutableStateFlow<FirmwareChoice>(FirmwareChoice.Release)
    val firmware: StateFlow<FirmwareChoice> = _firmware.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _rxPulse = MutableStateFlow(0L)
    val rxPulse: StateFlow<Long> = _rxPulse.asStateFlow()
    private val _txPulse = MutableStateFlow(0L)
    val txPulse: StateFlow<Long> = _txPulse.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val lineChannel = Channel<String>(Channel.UNLIMITED)
    private val packetChannel = Channel<ByteArray>(Channel.UNLIMITED)
    private val parser = BruceStreamParser(
        onLine = { lineChannel.trySend(it) },
        onPacket = { packetChannel.trySend(it) },
    )
    @Volatile private var lastRxAt = 0L
    @Volatile private var lastTxAt = 0L
    private var lineId = 0L
    private val flashLineId = java.util.concurrent.atomic.AtomicLong()
    private var remoteVisible = false
    private var flashJob: Job? = null
    @Volatile private var cancelFlash = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device: UsbDevice? = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION") intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> onUsbAttached()
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    if (link.isDevice(device) && _link.value.status != LinkStatus.FLASHING) {
                        disconnect("Kabel USB dicabut")
                    }
                    refreshDevices()
                }
            }
        }
    }

    init {
        ContextCompat.registerReceiver(
            app,
            usbReceiver,
            IntentFilter().apply {
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        viewModelScope.launch { for (first in lineChannel) handleLines(first) }
        viewModelScope.launch { for (first in packetChannel) handlePackets(first) }
        viewModelScope.launch { idleFlushLoop() }
        viewModelScope.launch { pollLoop() }
        refreshDevices()
    }

    override fun onCleared() {
        runCatching { getApplication<Application>().unregisterReceiver(usbReceiver) }
        link.close()
    }

    // ------------------------------------------------------------------ devices / link

    fun refreshDevices() {
        _devices.value = runCatching { link.listDevices() }.getOrDefault(emptyList())
    }

    fun onUsbAttached() {
        refreshDevices()
        val st = _link.value.status
        if (st == LinkStatus.OFFLINE) _devices.value.singleOrNull()?.let { connect(it) }
    }

    fun connect(device: UsbDeviceInfo) {
        if (_link.value.status == LinkStatus.CONNECTING || _link.value.status == LinkStatus.FLASHING) return
        viewModelScope.launch {
            _link.value = LinkState(LinkStatus.CONNECTING, device)
            try {
                if (!link.requestPermission(device)) {
                    _link.value = LinkState()
                    toast("Izin USB ditolak")
                    return@launch
                }
                withContext(Dispatchers.IO) { link.open(device, UsbSerialLink.LINK_BAUD) }
                startStreaming()
                _link.value = LinkState(LinkStatus.ONLINE, device, link.baudRate)
                system("Terhubung ke ${device.name} (${device.chip}) @ ${link.baudRate}")
                delay(500)
                if (_settings.value.mirror) setMirror(true) else refreshMenu()
            } catch (e: Exception) {
                link.close()
                _link.value = LinkState()
                toast("Gagal konek: ${e.message}")
            }
        }
    }

    fun disconnect(reason: String? = null) {
        link.close()
        _link.value = LinkState()
        _menu.value = null
        _screenLive.value = false
        _fault.value = null
        _ram.value = null
        _bleLowRam.value = false
        _bleScan.value = null
        _wids.value = WidsState()
        _jam.value = JamState()
        _capture.value = CaptureState()
        _sentry.value = SentryState()
        _profile.value = ProfileState()
        _karma.value = KarmaState()
        _journal.value = JournalState()
        reason?.let { toast(it); system(it) }
        refreshDevices()
    }

    private fun startStreaming() {
        link.startReading(
            onData = { bytes ->
                lastRxAt = System.currentTimeMillis()
                synchronized(parser) { parser.feed(bytes) }
                _rxPulse.value = lastRxAt
                if (_unresponsive.value) _unresponsive.value = false
            },
            onError = { e ->
                viewModelScope.launch {
                    if (_link.value.status == LinkStatus.ONLINE) disconnect("Koneksi terputus: ${e.message ?: "USB error"}")
                }
            },
        )
    }

    // ------------------------------------------------------------------ incoming data

    private fun handleLines(first: String) {
        val batch = mutableListOf(first)
        while (true) batch += lineChannel.tryReceive().getOrNull() ?: break
        val hide = _settings.value.hideNoise
        val added = mutableListOf<TermLine>()
        for (raw in batch) {
            val line = BruceLines.clean(raw)
            DeviceFault.fromLine(line)?.let { f ->
                if (_fault.value != f) _fault.value = f
            }
            RamLog.parse(line)?.let { _ram.value = it }
            if (RamLog.isBleLowRam(line)) _bleLowRam.value = true
            _journal.value = JournalFeed.fold(_journal.value, line)!! // ungated: collects raw markdown between JOURNAL markers
            if (BleScan.isFeedLine(line)) { _bleScan.value = BleScan.fold(_bleScan.value, line); continue }
            if (BbhFeeds.isFeedLine(line)) {
                _wids.value = WidsFeed.fold(_wids.value, line)!!
                _jam.value = JamFeed.fold(_jam.value, line)!!
                _capture.value = CaptureFeed.fold(_capture.value, line)!!
                _sentry.value = SentryFeed.fold(_sentry.value, line)!!
                _profile.value = ProfileFeed.fold(_profile.value, line)!!
                _karma.value = KarmaFeed.fold(_karma.value, line)!!
                continue
            }
            BruceMenu.extract(line)?.let { json ->
                BruceMenu.parse(json)?.let { m ->
                    _menu.value = m
                    if (m.width > 0 && m.height > 0 && (renderer.width != m.width || renderer.height != m.height)) {
                        renderer.resize(m.width, m.height)
                        _screenVersion.update { it + 1 }
                    }
                }
            }
            if (line.isBlank()) continue
            if (hide && BruceLines.isRemoteNoise(line)) continue
            added += TermLine(lineId++, line, BruceLines.kindOf(line), System.currentTimeMillis())
        }
        if (added.isNotEmpty()) appendTerminal(added)
    }

    private fun handlePackets(first: ByteArray) {
        var count = 0
        var p: ByteArray? = first
        while (p != null && count < 2000) {
            DrawOp.decode(p)?.let {
                renderer.apply(it)
                screenText.apply(it)
            }
            count++
            p = packetChannel.tryReceive().getOrNull()
        }
        _screenLive.value = true
        _screenVersion.update { it + 1 }
        if (screenText.consumeChanged()) _screenTextVersion.update { it + 1 }
    }

    private fun appendTerminal(lines: List<TermLine>) {
        _terminal.update { (it + lines).takeLast(MAX_TERMINAL_LINES) }
    }

    private suspend fun idleFlushLoop() {
        while (viewModelScope.isActive) {
            delay(250)
            if (lastRxAt != 0L && System.currentTimeMillis() - lastRxAt > 200) {
                synchronized(parser) { parser.flushPending() }
            }
        }
    }

    private suspend fun pollLoop() {
        while (viewModelScope.isActive) {
            delay(1500)
            val s = _settings.value
            val online = _link.value.status == LinkStatus.ONLINE
            // optionsJSON walks Bruce's shared `options` vector from the serial task while the main
            // task may be rewriting it, so keep this fallback poll sparse. Every user action
            // already refreshes the menu right after it (refreshSoon).
            if (online && s.autoRefresh && remoteVisible &&
                System.currentTimeMillis() - lastTxAt > POLL_IDLE_MS
            ) {
                write("optionsJSON")
            }
            // We have sent commands but heard nothing back for a while: surface it instead of
            // showing a stale screen. Reset happens as soon as any byte arrives (startStreaming).
            _unresponsive.value = online && remoteVisible &&
                lastTxAt > 0 && System.currentTimeMillis() - lastRxAt > NO_REPLY_MS
        }
    }

    fun setRemoteVisible(visible: Boolean) {
        remoteVisible = visible
        if (visible) refreshMenu()
    }

    // ------------------------------------------------------------------ commands

    private fun write(cmd: String) {
        if (_link.value.status != LinkStatus.ONLINE) return
        lastTxAt = System.currentTimeMillis()
        _txPulse.value = lastTxAt
        viewModelScope.launch(serialWriter) {
            // Re-check on the writer thread: a flash may have started and reopened the port in
            // bootloader mode between the call above and this block. Never inject CLI bytes then.
            if (_link.value.status != LinkStatus.ONLINE || !link.isOpen) return@launch
            try {
                link.write((cmd + "\n").toByteArray())
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { toast("Gagal kirim: ${e.message}") }
            }
        }
    }

    fun sendCommand(cmd: String) {
        val c = cmd.trim()
        if (c.isEmpty()) return
        if (_link.value.status != LinkStatus.ONLINE) {
            toast("Belum terhubung ke ESP32")
            return
        }
        appendTerminal(listOf(TermLine(lineId++, "> $c", LineKind.SENT, System.currentTimeMillis())))
        write(c)
        refreshSoon(600)
    }

    fun nav(action: String) {
        write("nav $action")
        refreshSoon(350)
    }

    // Bruce's input task wipes every key flag about every 75 ms, so one `nav esc` is only seen by
    // a feature that happens to poll inside that window. WiFi scans and attack loops often don't,
    // and the tap is lost. Holding a key re-sends it until released, like holding the real button.
    private var holdJob: Job? = null
    @Volatile private var holdRepeating = false
    @Volatile private var holdEndedAt = 0L

    /** Press (down = true) or release a key that should auto-repeat while held. */
    fun holdNav(action: String, down: Boolean) {
        holdJob?.cancel()
        if (!down) {
            if (holdRepeating) {
                holdRepeating = false
                holdEndedAt = System.currentTimeMillis()
                refreshSoon(400)
            }
            return
        }
        holdJob = viewModelScope.launch {
            delay(HOLD_START_MS)
            holdRepeating = true
            val until = System.currentTimeMillis() + HOLD_MAX_MS
            while (isActive && System.currentTimeMillis() < until && _link.value.status == LinkStatus.ONLINE) {
                write("nav $action")
                delay(HOLD_REPEAT_MS)
            }
        }
    }

    /** Back/Esc tap. Ignored when it is just the release of a hold that already repeated Esc. */
    fun back() {
        if (holdRepeating || System.currentTimeMillis() - holdEndedAt < 300) return
        nav("esc")
    }

    fun dismissFault() {
        _fault.value = null
    }

    fun dismissBleLowRam() {
        _bleLowRam.value = false
    }

    fun dismissBleScan() {
        _bleScan.value = null
    }

    // Bruce's on-screen keyboard is open: hand it a whole string at once instead of nudging keys.
    // The firmware intercepts "kb send"/"kb cancel" before the CLI, so these never hit backToMenu.
    fun sendKeyboardText(text: String, masked: Boolean) {
        val shown = if (masked) "•".repeat(text.length.coerceAtMost(32)) else text
        appendTerminal(listOf(TermLine(lineId++, "⌨ $shown", LineKind.SENT, System.currentTimeMillis())))
        write("kb send $text")
        refreshSoon(500)
    }

    fun cancelKeyboard() {
        write("kb cancel")
        refreshSoon(400)
    }

    fun choose(index: Int) {
        _menu.update { it?.copy(active = index) }
        write("options $index")
        refreshSoon(500)
    }

    fun refreshMenu() = write("optionsJSON")

    private fun refreshSoon(ms: Long) {
        viewModelScope.launch {
            delay(ms)
            refreshMenu()
        }
    }

    fun setMirror(on: Boolean) {
        updateSettings { it.copy(mirror = on) }
        if (_link.value.status != LinkStatus.ONLINE) return
        if (on) {
            renderer.clear()
            screenText.clear()
            _screenVersion.update { it + 1 }
            _screenTextVersion.update { it + 1 }
            write("display start")
        } else {
            write("display stop")
            _screenLive.value = false
        }
        refreshSoon(700)
    }

    fun clearTerminal() {
        _terminal.value = emptyList()
    }

    // ------------------------------------------------------------------ settings

    fun updateSettings(change: (Settings) -> Settings) {
        val s = change(_settings.value)
        _settings.value = s
        prefs.edit()
            .putBoolean("mirror", s.mirror)
            .putBoolean("autoRefresh", s.autoRefresh)
            .putBoolean("hideNoise", s.hideNoise)
            .putBoolean("wifiBleOnly", s.wifiBleOnly)
            .putInt("flashBaud", s.flashBaud)
            .putBoolean("verify", s.verify)
            .putBoolean("allowChipMismatch", s.allowChipMismatch)
            .putBoolean("manualBoot", s.manualBoot)
            .putString("firmwareUrl", s.firmwareUrl)
            .putInt("offsetOverride", s.offsetOverride ?: -1)
            .apply()
    }

    private fun loadSettings(): Settings {
        val d = Settings()
        return Settings(
            mirror = prefs.getBoolean("mirror", d.mirror),
            autoRefresh = prefs.getBoolean("autoRefresh", d.autoRefresh),
            hideNoise = prefs.getBoolean("hideNoise", d.hideNoise),
            wifiBleOnly = prefs.getBoolean("wifiBleOnly", d.wifiBleOnly),
            flashBaud = prefs.getInt("flashBaud", d.flashBaud),
            verify = prefs.getBoolean("verify", d.verify),
            allowChipMismatch = prefs.getBoolean("allowChipMismatch", d.allowChipMismatch),
            manualBoot = prefs.getBoolean("manualBoot", d.manualBoot),
            firmwareUrl = prefs.getString("firmwareUrl", null)?.takeIf { it.isNotBlank() } ?: d.firmwareUrl,
            offsetOverride = prefs.getInt("offsetOverride", -1).takeIf { it >= 0 },
        )
    }

    // ------------------------------------------------------------------ flashing

    fun chooseRelease() {
        _firmware.value = FirmwareChoice.Release
    }

    fun chooseFile(uri: Uri) {
        val resolver = getApplication<Application>().contentResolver
        var name = uri.lastPathSegment ?: "firmware.bin"
        var size = -1L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    name = c.getString(0) ?: name
                    size = c.getLong(1)
                }
            }
        }
        _firmware.value = FirmwareChoice.LocalFile(uri, name, size)
    }

    fun cancelFlash() {
        cancelFlash = true
    }

    fun startFlash() {
        if (flashJob?.isActive == true) return
        val device = _link.value.device ?: _devices.value.firstOrNull()
        if (device == null) {
            toast("Colok ESP32 dulu lewat kabel OTG")
            return
        }
        cancelFlash = false
        _flashLog.value = emptyList()
        _flash.value = FlashUi(running = true)
        val choice = _firmware.value
        val s = _settings.value

        flashJob = viewModelScope.launch {
            var reopened = false
            try {
                if (!link.requestPermission(device)) throw EspException("Izin USB ditolak")

                val image = withContext(Dispatchers.IO) { loadImage(choice, s) }
                val check = FirmwareImage.inspect(image, FLASH_SIZE)
                check.warnings.forEach { flashLog("! $it", LineKind.WARN) }
                if (check.kind == ImageKind.UNKNOWN && s.offsetOverride == null) {
                    throw EspException("File bukan image ESP32 yang valid")
                }
                if (check.chipMismatch && !s.allowChipMismatch) {
                    throw EspException(
                        "Firmware ini untuk chip lain, bukan ESP32 klasik. Flash dibatalkan. " +
                            "Kalau yakin, aktifkan \"Izinkan chip beda\" di Flash."
                    )
                }
                val offset = s.offsetOverride ?: check.kind.offset
                flashLog("Image: ${check.kind.label}, offset 0x${offset.toString(16)}")

                _link.value = LinkState(LinkStatus.FLASHING, device, UsbSerialLink.ROM_BAUD)
                _menu.value = null
                _screenLive.value = false

                withContext(Dispatchers.IO) {
                    // The streaming reader only stops when the port closes, so reopen for the flasher.
                    // holdInReset keeps the chip in reset from the instant the port opens, so firmware
                    // running at another baud stays quiet until we ask for the bootloader.
                    val auto = !s.manualBoot
                    link.close()
                    link.open(device, UsbSerialLink.ROM_BAUD, holdInReset = auto)
                    reopened = true
                    fun newLoader() = EspLoader(
                        io = link.blockingIo(),
                        log = { flashLog(it) },
                        isCancelled = { cancelFlash },
                    )
                    var loader = newLoader()
                    stage(FlashStage.CONNECT)
                    var chip: ChipInfo? = null
                    if (auto) {
                        // Closing + reopening toggles the bridge's UART (CP210x IFC_ENABLE off→on), the
                        // strongest reset of the USB-serial chip an app can do, so try once more after it.
                        for (round in 1..AUTO_CONNECT_ROUNDS) {
                            if (cancelFlash) throw FlashCancelled()
                            try {
                                chip = loader.connect()
                                break
                            } catch (e: BootloaderUnreachable) {
                                flashLog("Auto-reset gagal: ${e.message}", LineKind.WARN)
                                runCatching { link.close() }
                                Thread.sleep(300)
                                // The last reopen leaves the lines released for the BOOT-button fallback.
                                link.open(device, UsbSerialLink.ROM_BAUD, holdInReset = round < AUTO_CONNECT_ROUNDS)
                                loader = newLoader()
                            }
                        }
                    }
                    if (chip == null) {
                        if (auto) flashLog("Beralih ke mode BOOT manual", LineKind.WARN)
                        _flash.update { it.copy(waitingBoot = true) }
                        try {
                            chip = loader.connectManual(if (auto) MANUAL_WAIT_MS else MANUAL_WAIT_LONG_MS)
                        } finally {
                            _flash.update { it.copy(waitingBoot = false) }
                        }
                    }
                    val chipOk = chip ?: throw EspException("Gagal masuk mode bootloader")
                    _flash.update { it.copy(chip = chipOk) }
                    stage(FlashStage.DETECT)
                    if (s.flashBaud != UsbSerialLink.ROM_BAUD) {
                        try {
                            loader.changeBaud(s.flashBaud)
                        } catch (e: EspException) {
                            flashLog("Baud ${s.flashBaud} gagal, lanjut di ${UsbSerialLink.ROM_BAUD}", LineKind.WARN)
                            link.blockingIo().setBaudRate(UsbSerialLink.ROM_BAUD)
                        }
                    }
                    loader.spiAttach()
                    loader.spiSetParams(FLASH_SIZE)

                    val started = System.nanoTime()
                    loader.flashCompressed(
                        image, offset,
                        onStage = { stage(it) },
                        onProgress = { done, total ->
                            val secs = (System.nanoTime() - started) / 1e9f
                            _flash.update {
                                it.copy(
                                    doneBytes = done.toLong(),
                                    totalBytes = total.toLong(),
                                    speedKBps = if (secs > 0) done / 1024f / secs else 0f,
                                )
                            }
                        },
                    )
                    if (s.verify) {
                        stage(FlashStage.VERIFY)
                        loader.verifyMd5(image, offset)
                    }
                    stage(FlashStage.REBOOT)
                    loader.hardReset()
                }
                flashLog("Selesai! Bruce sedang booting...", LineKind.SUCCESS)
                _flash.update { it.copy(running = false, resultOk = true, resultMessage = "Flash berhasil") }
            } catch (e: FlashCancelled) {
                flashLog("Dibatalkan", LineKind.WARN)
                _flash.update { it.copy(running = false, resultOk = false, resultMessage = "Dibatalkan") }
            } catch (e: Exception) {
                flashLog("ERROR: ${e.message}", LineKind.ERROR)
                _flash.update { it.copy(running = false, resultOk = false, resultMessage = e.message ?: "Gagal") }
            } finally {
                if (reopened) {
                    val ok = _flash.value.resultOk == true
                    withContext(Dispatchers.IO) {
                        if (!ok) {
                            // Leave the bootloader so whatever firmware is on the chip runs again.
                            runCatching {
                                val io = link.blockingIo()
                                io.setDtrRts(false, true)
                                Thread.sleep(100)
                                io.setDtrRts(false, false)
                            }
                        }
                        link.close()
                    }
                }
                _link.value = LinkState()
                if (_flash.value.resultOk == true) delay(2500)
                refreshDevices()
                _devices.value.firstOrNull { it.deviceId == device.deviceId }?.let { connect(it) }
            }
        }
    }

    private fun loadImage(choice: FirmwareChoice, s: Settings): ByteArray = when (choice) {
        FirmwareChoice.Release -> {
            stage(FlashStage.DOWNLOAD)
            flashLog("Download ${s.firmwareUrl}")
            val bytes = FirmwareDownloader.download(s.firmwareUrl, { cancelFlash }) { done, total ->
                _flash.update { it.copy(doneBytes = done, totalBytes = if (total > 0) total else done) }
            }
            flashLog("Download selesai (${bytes.size / 1024} KB)")
            bytes
        }
        is FirmwareChoice.LocalFile -> {
            stage(FlashStage.DOWNLOAD)
            val resolver = getApplication<Application>().contentResolver
            val bytes = resolver.openInputStream(choice.uri)?.use { it.readBytes() }
                ?: throw EspException("Tidak bisa membaca ${choice.name}")
            flashLog("File ${choice.name} (${bytes.size / 1024} KB)")
            bytes
        }
    }

    private fun stage(s: FlashStage) {
        _flash.update {
            it.copy(stage = s, doneBytes = if (s == FlashStage.WRITE) 0 else it.doneBytes, speedKBps = 0f)
        }
    }

    private fun flashLog(text: String, kind: LineKind = LineKind.NORMAL) {
        val line = TermLine(flashLineId.incrementAndGet(), text, kind, System.currentTimeMillis())
        _flashLog.update { (it + line).takeLast(400) }
    }

    // ------------------------------------------------------------------ misc

    private fun system(text: String) =
        appendTerminal(listOf(TermLine(lineId++, text, LineKind.SYSTEM, System.currentTimeMillis())))

    private fun toast(msg: String) {
        _events.tryEmit(msg)
    }

    companion object {
        const val MAX_TERMINAL_LINES = 2000
        const val NO_REPLY_MS = 9000
        const val POLL_IDLE_MS = 3500L
        const val HOLD_START_MS = 350L
        const val HOLD_REPEAT_MS = 70L
        const val HOLD_MAX_MS = 6000L
        /** Auto-reset rounds (each on a freshly opened port) before falling back to the BOOT button. */
        const val AUTO_CONNECT_ROUNDS = 2
        const val MANUAL_WAIT_MS = 30_000L
        const val MANUAL_WAIT_LONG_MS = 45_000L
        const val FLASH_SIZE = 4 * 1024 * 1024
        val FLASH_BAUDS = listOf(115200, 460800, 921600)
    }
}

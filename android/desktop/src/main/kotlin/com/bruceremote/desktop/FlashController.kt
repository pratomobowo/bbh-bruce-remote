package com.bruceremote.desktop

import com.bruceremote.bruce.LineKind
import com.bruceremote.desktop.serial.DesktopPortInfo
import com.bruceremote.desktop.serial.DesktopSerialLink
import com.bruceremote.esp.BootloaderUnreachable
import com.bruceremote.esp.ChipInfo
import com.bruceremote.esp.EspException
import com.bruceremote.esp.EspLoader
import com.bruceremote.esp.FirmwareDownloader
import com.bruceremote.esp.FirmwareImage
import com.bruceremote.esp.FlashCancelled
import com.bruceremote.esp.FlashStage
import com.bruceremote.esp.ImageKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class FlashLine(val id: Long, val text: String, val kind: LineKind)

data class FlashUiState(
    val running: Boolean = false,
    val stage: FlashStage? = null,
    val chip: ChipInfo? = null,
    val doneBytes: Long = 0,
    val totalBytes: Long = 0,
    val speedKBps: Float = 0f,
    val waitingBoot: Boolean = false,
    val resultOk: Boolean? = null,
    val resultMessage: String? = null,
)

sealed interface FirmwareChoice {
    data object Release : FirmwareChoice
    data class LocalFile(val file: File) : FirmwareChoice
}

/**
 * Desktop flash orchestration, the counterpart of BruceViewModel.startFlash on Android. It reuses the
 * exact same shared flasher (EspLoader over a SerialIo) and reset strategy — auto-reset rounds, then a
 * BOOT-button fallback — only swapping the transport for a COM port. Pure state via StateFlow so the
 * Compose UI (and tests) can observe without any Android or framework dependency.
 */
class FlashController(
    private val link: DesktopSerialLink = DesktopSerialLink(),
    private val firmwareRepo: String = DEFAULT_FIRMWARE_REPO,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    @Volatile private var cancelFlag = false
    private val lineId = AtomicLong()

    private val _ports = MutableStateFlow<List<DesktopPortInfo>>(emptyList())
    val ports: StateFlow<List<DesktopPortInfo>> = _ports.asStateFlow()

    private val _flash = MutableStateFlow(FlashUiState())
    val flash: StateFlow<FlashUiState> = _flash.asStateFlow()

    private val _log = MutableStateFlow<List<FlashLine>>(emptyList())
    val log: StateFlow<List<FlashLine>> = _log.asStateFlow()

    val firmwareUrl: String
        get() = "https://github.com/$firmwareRepo/releases/latest/download/Bruce-esp32-headless.bin"

    fun refreshPorts() {
        _ports.value = runCatching { link.listPorts() }.getOrDefault(emptyList())
    }

    fun cancel() {
        cancelFlag = true
    }

    fun startFlash(
        portName: String,
        choice: FirmwareChoice,
        flashBaud: Int = DesktopSerialLink.LINK_BAUD,
        verify: Boolean = true,
        allowChipMismatch: Boolean = false,
    ) {
        if (job?.isActive == true) return
        cancelFlag = false
        _log.value = emptyList()
        _flash.value = FlashUiState(running = true)
        job = scope.launch {
            var opened = false
            try {
                val image = withContext(Dispatchers.IO) { loadImage(choice) }
                val check = FirmwareImage.inspect(image, FLASH_SIZE)
                check.warnings.forEach { logLine("! $it", LineKind.WARN) }
                if (check.kind == ImageKind.UNKNOWN) throw EspException("File bukan image ESP32 yang valid")
                if (check.chipMismatch && !allowChipMismatch) {
                    throw EspException(
                        "Firmware ini untuk chip lain, bukan ESP32 klasik. Centang \"Izinkan chip beda\" kalau yakin.",
                    )
                }
                val offset = check.kind.offset
                logLine("Image: ${check.kind.label}, offset 0x${offset.toString(16)}")

                withContext(Dispatchers.IO) {
                    // Reopen holding the chip in reset so running firmware at another baud can't wedge the
                    // bridge before the loader takes over — same guard as Android.
                    link.close()
                    link.open(portName, DesktopSerialLink.ROM_BAUD, holdInReset = true)
                    opened = true
                    fun newLoader() = EspLoader(io = link.blockingIo(), log = { logLine(it) }, isCancelled = { cancelFlag })
                    var loader = newLoader()
                    stage(FlashStage.CONNECT)

                    var chip: ChipInfo? = null
                    for (round in 1..AUTO_CONNECT_ROUNDS) {
                        if (cancelFlag) throw FlashCancelled()
                        try {
                            chip = loader.connect()
                            break
                        } catch (e: BootloaderUnreachable) {
                            logLine("Auto-reset gagal: ${e.message}", LineKind.WARN)
                            runCatching { link.close() }
                            Thread.sleep(300)
                            // Last round leaves lines released, ready for the BOOT-button fallback.
                            link.open(portName, DesktopSerialLink.ROM_BAUD, holdInReset = round < AUTO_CONNECT_ROUNDS)
                            loader = newLoader()
                        }
                    }
                    if (chip == null) {
                        logLine("Beralih ke mode BOOT manual: tahan tombol BOOT di board", LineKind.WARN)
                        _flash.update { it.copy(waitingBoot = true) }
                        try {
                            chip = loader.connectManual(MANUAL_WAIT_MS)
                        } finally {
                            _flash.update { it.copy(waitingBoot = false) }
                        }
                    }
                    val chipOk = chip ?: throw EspException("Gagal masuk mode bootloader")
                    _flash.update { it.copy(chip = chipOk) }
                    stage(FlashStage.DETECT)

                    if (flashBaud != DesktopSerialLink.ROM_BAUD) {
                        try {
                            loader.changeBaud(flashBaud)
                        } catch (e: EspException) {
                            logLine("Baud $flashBaud gagal, lanjut di ${DesktopSerialLink.ROM_BAUD}", LineKind.WARN)
                            link.blockingIo().setBaudRate(DesktopSerialLink.ROM_BAUD)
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
                    if (verify) {
                        stage(FlashStage.VERIFY)
                        loader.verifyMd5(image, offset)
                    }
                    stage(FlashStage.REBOOT)
                    loader.hardReset()
                }
                logLine("Selesai! BBH HCK sedang booting...", LineKind.SUCCESS)
                _flash.update { it.copy(running = false, resultOk = true, resultMessage = "Flash berhasil") }
            } catch (e: FlashCancelled) {
                logLine("Dibatalkan", LineKind.WARN)
                _flash.update { it.copy(running = false, resultOk = false, resultMessage = "Dibatalkan") }
            } catch (e: Exception) {
                logLine("ERROR: ${e.message}", LineKind.ERROR)
                _flash.update { it.copy(running = false, resultOk = false, resultMessage = e.message ?: "Gagal") }
            } finally {
                if (opened) withContext(Dispatchers.IO) {
                    if (_flash.value.resultOk != true) {
                        // Pulse EN so whatever firmware is on the chip runs again instead of sitting in ROM.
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
        }
    }

    private fun loadImage(choice: FirmwareChoice): ByteArray = when (choice) {
        FirmwareChoice.Release -> {
            stage(FlashStage.DOWNLOAD)
            logLine("Download $firmwareUrl")
            val bytes = FirmwareDownloader.download(firmwareUrl, { cancelFlag }) { done, total ->
                _flash.update { it.copy(doneBytes = done, totalBytes = if (total > 0) total else done) }
            }
            logLine("Download selesai (${bytes.size / 1024} KB)")
            bytes
        }
        is FirmwareChoice.LocalFile -> {
            stage(FlashStage.DOWNLOAD)
            val bytes = choice.file.readBytes()
            logLine("File ${choice.file.name} (${bytes.size / 1024} KB)")
            bytes
        }
    }

    private fun stage(s: FlashStage) = _flash.update {
        it.copy(stage = s, doneBytes = if (s == FlashStage.WRITE) 0 else it.doneBytes, speedKBps = 0f)
    }

    private fun logLine(text: String, kind: LineKind = LineKind.NORMAL) {
        _log.update { (it + FlashLine(lineId.incrementAndGet(), text, kind)).takeLast(400) }
    }

    companion object {
        const val DEFAULT_FIRMWARE_REPO = "pratomobowo/bbh-bruce-remote"
        const val FLASH_SIZE = 4 * 1024 * 1024
        const val AUTO_CONNECT_ROUNDS = 2
        const val MANUAL_WAIT_MS = 45_000L
    }
}

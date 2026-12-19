package com.bruceremote.desktop.serial

import com.bruceremote.serial.RxQueue
import com.bruceremote.serial.SerialIo
import com.fazecast.jSerialComm.SerialPort
import com.fazecast.jSerialComm.SerialPortDataListener
import com.fazecast.jSerialComm.SerialPortEvent
import java.io.IOException

/** A COM port the user can pick, with a best-effort chip label like the Android device list shows. */
data class DesktopPortInfo(
    val systemName: String,   // "COM5" on Windows, "/dev/ttyUSB0" on Linux
    val description: String,
    val chip: String,
    val vid: Int,
    val pid: Int,
) {
    /** True for the USB-serial bridges an ESP32 DevKit ships with, so the UI can preselect it. */
    val looksLikeEsp: Boolean
        get() = chip != "Serial" || vid == 0x10C4 || vid == 0x1A86 || vid == 0x0403 || vid == 0x303A
}

/**
 * Desktop twin of the Android UsbSerialLink: owns one jSerialComm port, feeds a continuous data
 * listener into an RxQueue (never short-timeout polling, which loses mid-packet bytes), and exposes a
 * blocking [SerialIo] for the shared flasher. Same reset semantics: RTS asserted => EN low on the DevKit
 * auto-reset circuit, so [open] with holdInReset keeps running firmware from flooding the bridge.
 */
class DesktopSerialLink {
    private var port: SerialPort? = null
    private var rx: RxQueue? = null
    private var flashIo: SerialIo? = null

    var baudRate: Int = ROM_BAUD
        private set

    val isOpen: Boolean get() = port?.isOpen == true

    fun listPorts(): List<DesktopPortInfo> = SerialPort.getCommPorts().map { it.toInfo() }

    private fun SerialPort.toInfo(): DesktopPortInfo {
        val vid = runCatching { vendorID }.getOrDefault(-1)
        val pid = runCatching { productID }.getOrDefault(-1)
        val desc = listOf(descriptivePortName, portDescription).firstOrNull { !it.isNullOrBlank() }
            ?: systemPortName
        return DesktopPortInfo(systemPortName, desc, chipFor(vid, desc), vid, pid)
    }

    private fun portByName(name: String): SerialPort =
        SerialPort.getCommPorts().firstOrNull { it.systemPortName == name }
            ?: throw IOException("Port $name tidak ada (dicabut?)")

    /**
     * Open [name] at [baud]. With [holdInReset] the chip is pulled into reset the moment the port opens
     * (RTS asserted => EN low), so firmware already running at another baud can't wedge the bridge before
     * the flasher takes over. Leave it false for the remote link.
     */
    fun open(name: String, baud: Int = ROM_BAUD, holdInReset: Boolean = false) {
        close()
        val p = portByName(name)
        p.setComPortParameters(baud, 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY)
        // Writes block until flushed (flashing needs that); reads come through the data listener.
        p.setComPortTimeouts(SerialPort.TIMEOUT_WRITE_BLOCKING, 0, WRITE_TIMEOUT_MS)
        // Set the control lines to the desired state before opening so the chip sees them from t=0.
        if (holdInReset) p.setRTS() else p.clearRTS()
        p.clearDTR()
        if (!p.openPort()) throw IOException("Tidak bisa membuka $name (dipakai app lain / butuh driver CP210x?)")
        // openPort can reset line state on some backends; reassert.
        if (holdInReset) p.setRTS() else p.clearRTS()
        p.clearDTR()
        port = p
        baudRate = baud
    }

    fun close() {
        flashIo = null
        rx?.fail(IOException("port closed"))
        rx = null
        port?.let { p ->
            runCatching { p.removeDataListener() }
            runCatching { p.closePort() }
        }
        port = null
    }

    /**
     * Blocking access for the shared flasher, one instance per open port. Reads are served from the
     * continuous listener through an RxQueue, matching the Android path so EspLoader behaves identically.
     */
    fun blockingIo(): SerialIo {
        flashIo?.let { return it }
        val p = port ?: throw IOException("Belum terhubung")
        val q = RxQueue()
        rx = q
        p.addDataListener(object : SerialPortDataListener {
            override fun getListeningEvents() = SerialPort.LISTENING_EVENT_DATA_RECEIVED
            override fun serialEvent(event: SerialPortEvent) {
                event.receivedData?.let { if (it.isNotEmpty()) q.offer(it) }
            }
        })

        val io = object : SerialIo {
            override fun write(data: ByteArray, timeoutMs: Int) {
                val n = p.writeBytes(data, data.size)
                if (n < 0) throw IOException("Serial write gagal")
            }

            override fun read(buf: ByteArray, timeoutMs: Int): Int = q.read(buf, timeoutMs)

            override fun setBaudRate(baud: Int) {
                p.baudRate = baud
                baudRate = baud
            }

            // jSerialComm has no single-call for both lines, so these are sequential: EspLoader's
            // non-tight reset strategies and the BOOT-button fallback cover the glitch window.
            override fun setDtr(on: Boolean) { if (on) p.setDTR() else p.clearDTR() }
            override fun setRts(on: Boolean) { if (on) p.setRTS() else p.clearRTS() }

            override fun purgeInput() {
                runCatching { p.flushIOBuffers() }
                q.clear()
            }
        }
        flashIo = io
        return io
    }

    companion object {
        const val ROM_BAUD = 115200
        const val LINK_BAUD = 460800
        private const val WRITE_TIMEOUT_MS = 2000

        /** Best-effort USB-serial chip label from VID and the OS port description. Pure, so it's tested. */
        fun chipFor(vid: Int, description: String): String = when {
            vid == 0x10C4 || description.contains("CP210", true) -> "CP210x"
            vid == 0x1A86 || description.contains("CH340", true) || description.contains("CH910", true) -> "CH34x"
            vid == 0x0403 || description.contains("FTDI", true) -> "FTDI"
            vid == 0x303A || description.contains("JTAG", true) -> "ESP USB-JTAG"
            description.contains("USB", true) && description.contains("Serial", true) -> "USB-Serial"
            else -> "Serial"
        }
    }
}

package com.bruceremote.serial

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.CdcAcmSerialDriver
import com.hoho.android.usbserial.driver.ProbeTable
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.hoho.android.usbserial.util.SerialInputOutputManager
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import java.util.EnumSet
import kotlin.coroutines.resume

data class UsbDeviceInfo(
    val deviceId: Int,
    val name: String,
    val chip: String,
    val vid: Int,
    val pid: Int,
)

/** Owns one USB serial port: permission, open/close, streaming reads, and blocking access for flashing. */
class UsbSerialLink(private val context: Context) {
    private val usb = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val prober: UsbSerialProber = run {
        val table = UsbSerialProber.getDefaultProbeTable()
        table.addProduct(0x303A, 0x1001, CdcAcmSerialDriver::class.java) // Espressif USB-Serial/JTAG
        table.addProduct(0x303A, 0x0002, CdcAcmSerialDriver::class.java)
        UsbSerialProber(table)
    }

    private var port: UsbSerialPort? = null
    private var ioManager: SerialInputOutputManager? = null
    private var flashIo: SerialIo? = null
    var connectedDevice: UsbDeviceInfo? = null
        private set
    var baudRate: Int = ROM_BAUD
        private set

    val isOpen: Boolean get() = port?.isOpen == true

    fun listDevices(): List<UsbDeviceInfo> =
        prober.findAllDrivers(usb).map { it.toInfo() }

    private fun UsbSerialDriver.toInfo(): UsbDeviceInfo {
        val d = device
        val chip = when (this::class.java.simpleName) {
            "Cp21xxSerialDriver" -> "CP210x"
            "Ch34xSerialDriver" -> "CH34x"
            "FtdiSerialDriver" -> "FTDI"
            "CdcAcmSerialDriver" -> if (d.vendorId == 0x303A) "ESP USB-JTAG" else "CDC-ACM"
            "ProlificSerialDriver" -> "PL2303"
            else -> "Serial"
        }
        val name = d.productName?.takeIf { it.isNotBlank() } ?: "USB ${"%04X:%04X".format(d.vendorId, d.productId)}"
        return UsbDeviceInfo(d.deviceId, name, chip, d.vendorId, d.productId)
    }

    private fun driverFor(info: UsbDeviceInfo): UsbSerialDriver =
        prober.findAllDrivers(usb).firstOrNull { it.device.deviceId == info.deviceId }
            ?: throw IOException("Device sudah dicabut")

    fun hasPermission(info: UsbDeviceInfo): Boolean = usb.hasPermission(driverFor(info).device)

    suspend fun requestPermission(info: UsbDeviceInfo): Boolean {
        val device = driverFor(info).device
        if (usb.hasPermission(device)) return true
        return suspendCancellableCoroutine { cont ->
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent) {
                    if (intent.action != ACTION_USB_PERMISSION) return
                    runCatching { context.unregisterReceiver(this) }
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (cont.isActive) cont.resume(granted || usb.hasPermission(device))
                }
            }
            ContextCompat.registerReceiver(
                context, receiver, IntentFilter(ACTION_USB_PERMISSION), ContextCompat.RECEIVER_NOT_EXPORTED
            )
            cont.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
            usb.requestPermission(device, PendingIntent.getBroadcast(context, 0, intent, flags))
        }
    }

    /**
     * Open the port. With [holdInReset] the chip is pulled into reset (EN low) the instant the port
     * opens, so firmware already running at a different baud cannot flood — and wedge — the USB-serial
     * bridge before the flasher takes over. Use it for flashing; leave it false for the remote link.
     */
    fun open(info: UsbDeviceInfo, baud: Int = ROM_BAUD, holdInReset: Boolean = false) {
        close()
        val driver = driverFor(info)
        val connection = usb.openDevice(driver.device) ?: throw IOException("Tidak bisa membuka USB (izin ditolak?)")
        val p = driver.ports.first()
        p.open(connection)
        p.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
        // RTS alone → EN low on the DevKit auto-reset circuit: the chip is held in reset.
        // Both lines released → EN high, IO0 high: the chip runs (or stays in the bootloader it is in).
        runCatching { setLines(p, dtr = false, rts = holdInReset) }
        port = p
        baudRate = baud
        connectedDevice = info
    }

    fun close() {
        val m = ioManager
        ioManager = null
        runCatching { m?.setListener(null) }
        runCatching { m?.stop() }
        // Closing the port cancels the reader's pending USB request, unblocking its thread.
        runCatching { port?.close() }
        // Wait for that thread to actually finish before the port can be reopened: a stray read
        // racing the next open() is enough to corrupt the flash handshake and wedge the bridge.
        if (m != null) {
            val deadline = System.currentTimeMillis() + 800
            while (m.state != SerialInputOutputManager.State.STOPPED &&
                System.currentTimeMillis() < deadline
            ) {
                try {
                    Thread.sleep(5)
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }
        port = null
        flashIo = null
        connectedDevice = null
    }

    fun startReading(onData: (ByteArray) -> Unit, onError: (Exception) -> Unit) {
        val p = port ?: return
        stopReading()
        val manager = SerialInputOutputManager(p, object : SerialInputOutputManager.Listener {
            override fun onNewData(data: ByteArray) = onData(data)
            override fun onRunError(e: Exception) = onError(e)
        })
        manager.readBufferSize = 4096
        ioManager = manager
        manager.start()
    }

    fun stopReading() {
        ioManager?.let { m ->
            m.setListener(null)
            m.stop()
        }
        ioManager = null
    }

    fun write(data: ByteArray) {
        val p = port ?: throw IOException("Belum terhubung")
        p.write(data, WRITE_TIMEOUT_MS)
    }

    /**
     * Blocking access for the flasher, one instance per opened port.
     *
     * Reads come from the same continuous reader the remote link uses, through a queue, instead of
     * short-timeout bulk transfers: Android drops data when such a transfer times out mid-packet.
     * The port must be freshly opened (close + open) so no streaming reader is attached to it.
     */
    fun blockingIo(): SerialIo {
        flashIo?.let { return it }
        val p = port ?: throw IOException("Belum terhubung")
        check(ioManager == null) { "Port masih dipakai reader remote; buka ulang port sebelum flash" }
        val rx = RxQueue()
        val manager = SerialInputOutputManager(p, object : SerialInputOutputManager.Listener {
            override fun onNewData(data: ByteArray) = rx.offer(data)
            override fun onRunError(e: Exception) = rx.fail(e)
        })
        manager.readBufferSize = 4096
        ioManager = manager
        manager.start()

        val io = object : SerialIo {
            override fun write(data: ByteArray, timeoutMs: Int) = p.write(data, timeoutMs)

            override fun read(buf: ByteArray, timeoutMs: Int): Int = rx.read(buf, timeoutMs)

            override fun setBaudRate(baud: Int) {
                p.setParameters(baud, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
                baudRate = baud
            }

            override fun setDtr(on: Boolean) = p.setDTR(on)
            override fun setRts(on: Boolean) = p.setRTS(on)
            override fun setDtrRts(dtr: Boolean, rts: Boolean): Boolean = setLines(p, dtr, rts)

            override fun purgeInput() {
                runCatching { p.purgeHwBuffers(false, true) }
                rx.clear()
            }
        }
        flashIo = io
        return io
    }

    /** Sets DTR and RTS in one USB request when the driver can; returns false if it took two. */
    private fun setLines(p: UsbSerialPort, dtr: Boolean, rts: Boolean): Boolean {
        val lines = EnumSet.noneOf(UsbSerialPort.ControlLine::class.java)
        if (dtr) lines.add(UsbSerialPort.ControlLine.DTR)
        if (rts) lines.add(UsbSerialPort.ControlLine.RTS)
        return try {
            p.setControlLines(lines)
            true
        } catch (_: UnsupportedOperationException) {
            p.setDTR(dtr)
            p.setRTS(rts)
            false
        }
    }

    fun isDevice(device: UsbDevice?): Boolean = device != null && device.deviceId == connectedDevice?.deviceId

    companion object {
        /** ESP32 ROM bootloader sync and boot-log baud; also the initial flash baud before CHANGE_BAUDRATE. */
        const val ROM_BAUD = 115200

        /**
         * Baud for the running firmware's serial CLI and screen mirror. The headless Bruce build raises
         * Serial.begin() to this (see firmware/boards/esp32-headless), so the remote link must match.
         * Stock Bruce uses 115200; keep these in step if you change one.
         */
        const val LINK_BAUD = 460800

        @Deprecated("Use ROM_BAUD for flashing or LINK_BAUD for the remote link")
        const val DEFAULT_BAUD = ROM_BAUD
        private const val WRITE_TIMEOUT_MS = 2000
        private const val ACTION_USB_PERMISSION = "com.bruceremote.USB_PERMISSION"
    }
}

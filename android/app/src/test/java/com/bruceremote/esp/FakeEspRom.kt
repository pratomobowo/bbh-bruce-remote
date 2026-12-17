package com.bruceremote.esp

import com.bruceremote.serial.SerialIo
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.Inflater

/** Minimal ESP32 ROM bootloader simulator: enough of the protocol to flash and verify an image. */
class FakeEspRom(
    flashSize: Int = 4 * 1024 * 1024,
    private val magic: Long = EspLoader.ESP32_MAGIC,
) : SerialIo {
    val flash = ByteArray(flashSize) { 0xFF.toByte() }
    var baud = 115200
        private set
    var inBootloader = false
        private set
    var resets = 0
        private set
    val commands = mutableListOf<Int>()

    private var dtr = false
    private var rts = false
    private val rx = ArrayDeque<Byte>()
    private val decoder = SlipDecoder()

    private var inflater: Inflater? = null
    private var writeOffset = 0
    private var writePos = 0
    private var expectedSeq = 0

    override fun write(data: ByteArray, timeoutMs: Int) {
        for (b in data) decoder.feed(b.toInt())?.let { handle(it) }
    }

    override fun read(buf: ByteArray, timeoutMs: Int): Int {
        var n = 0
        while (n < buf.size && rx.isNotEmpty()) buf[n++] = rx.removeFirst()
        return n
    }

    override fun setBaudRate(baud: Int) { this.baud = baud }

    override fun setDtr(on: Boolean) { dtr = on }

    override fun setRts(on: Boolean) {
        val wasInReset = rts
        rts = on
        if (wasInReset && !on) {
            // EN released: IO0 (DTR) low selects the serial bootloader.
            resets++
            inBootloader = dtr
            if (!inBootloader) emitBootLog()
        }
    }

    override fun purgeInput() { rx.clear() }

    private fun emitBootLog() {
        "ets Jun  8 2016 00:22:57\r\nrst:0x1 (POWERON_RESET)\r\n".toByteArray().forEach { rx.addLast(it) }
    }

    private fun handle(frame: ByteArray) {
        if (!inBootloader) return
        val bb = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
        require(frame[0].toInt() == 0x00) { "not a request" }
        val op = frame[1].toInt() and 0xFF
        val size = bb.getShort(2).toInt() and 0xFFFF
        val chk = bb.getInt(4)
        val data = frame.copyOfRange(8, 8 + size)
        val d = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        commands += op

        when (op) {
            EspLoader.CMD_SYNC -> repeat(8) { respond(op) }
            EspLoader.CMD_READ_REG -> {
                val addr = d.getInt(0).toLong() and 0xFFFFFFFFL
                val value = when (addr) {
                    EspLoader.CHIP_DETECT_MAGIC_REG -> magic
                    EspLoader.EFUSE_RD_REG_BASE + 4 -> 0x8C4B1234L
                    EspLoader.EFUSE_RD_REG_BASE + 8 -> 0x00A1240AL
                    else -> 0L
                }
                respond(op, value)
            }
            EspLoader.CMD_CHANGE_BAUDRATE -> {
                respond(op)
                baud = d.getInt(0)
            }
            EspLoader.CMD_SPI_ATTACH, EspLoader.CMD_SPI_SET_PARAMS -> respond(op)
            EspLoader.CMD_FLASH_DEFL_BEGIN -> {
                val eraseSize = d.getInt(0)
                writeOffset = d.getInt(12)
                writePos = writeOffset
                expectedSeq = 0
                inflater = Inflater()
                for (i in writeOffset until writeOffset + eraseSize) flash[i] = 0xFF.toByte()
                respond(op)
            }
            EspLoader.CMD_FLASH_DEFL_DATA -> {
                val len = d.getInt(0)
                val seq = d.getInt(4)
                val block = data.copyOfRange(16, 16 + len)
                if (seq != expectedSeq || EspLoader.checksum(block) != chk) {
                    respond(op, status = 1, error = 0x07)
                    return
                }
                expectedSeq++
                val inf = inflater!!
                inf.setInput(block)
                val out = ByteArray(64 * 1024)
                while (true) {
                    val n = inf.inflate(out)
                    if (n == 0) break
                    System.arraycopy(out, 0, flash, writePos, n)
                    writePos += n
                }
                respond(op)
            }
            EspLoader.CMD_SPI_FLASH_MD5 -> {
                val addr = d.getInt(0)
                val len = d.getInt(4)
                val md5 = MessageDigest.getInstance("MD5").digest(flash.copyOfRange(addr, addr + len))
                val hex = md5.joinToString("") { "%02x".format(it) }.toByteArray(Charsets.US_ASCII)
                respond(op, body = hex)
            }
            else -> respond(op, status = 1, error = 0x05)
        }
    }

    private fun respond(op: Int, value: Long = 0, body: ByteArray = ByteArray(0), status: Int = 0, error: Int = 0) {
        val payload = body + byteArrayOf(status.toByte(), error.toByte(), 0, 0)
        val header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .put(0x01).put(op.toByte()).putShort(payload.size.toShort()).putInt(value.toInt()).array()
        Slip.encode(header + payload).forEach { rx.addLast(it) }
    }
}

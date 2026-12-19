package com.bruceremote.esp

import com.bruceremote.serial.SerialIo
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.Deflater

open class EspException(message: String) : Exception(message)

/** No sync with the ROM bootloader; the message says what the chip was seen doing instead. */
class BootloaderUnreachable(message: String) : EspException(message)
class FlashCancelled : Exception("Dibatalkan")

data class ChipInfo(val name: String, val magic: Long, val mac: String?)

enum class FlashStage { DOWNLOAD, CONNECT, DETECT, ERASE, WRITE, VERIFY, REBOOT }

fun interface Sleeper { fun sleep(ms: Long) }

/**
 * Talks to the ESP32 ROM serial bootloader (the protocol esptool uses with --no-stub).
 * Only the classic ESP32 is supported: its ROM takes 4-word FLASH_BEGIN and returns 4 status bytes.
 */
class EspLoader(
    private val io: SerialIo,
    private val log: (String) -> Unit = {},
    private val sleeper: Sleeper = Sleeper { Thread.sleep(it) },
    private val isCancelled: () -> Boolean = { false },
) {
    private val decoder = SlipDecoder()
    private val readBuf = ByteArray(4096)
    private val pending = ArrayDeque<Byte>()

    var chip: ChipInfo? = null
        private set

    // ---------------------------------------------------------------- connect

    private val sniffer = BootSniffer()
    private var sniffing = false
    private var sawDownloadMode = false
    private var sawNormalBoot: String? = null
    private var sawNoise = false

    /**
     * Reaches the bootloader by driving EN and IO0 through the adapter's DTR/RTS lines.
     * Throws [BootloaderUnreachable] with a diagnosis when no reset strategy works; [connectManual] is
     * the fallback.
     */
    fun connect(attempts: Int = RESET_STRATEGIES.size): ChipInfo {
        log("Masuk mode bootloader (auto-reset)...")
        io.purgeInput()
        sniffing = true
        try {
            for (attempt in 0 until attempts) {
                checkCancel()
                val strategy = RESET_STRATEGIES[attempt % RESET_STRATEGIES.size]
                sniffer.reset()
                resetToBootloader(strategy.tight, strategy.extraDelay)
                if (trySync(SYNC_TRIES)) {
                    log("Sync OK")
                    return detectChip()
                }
                noteAttempt()
                log("Sync gagal (${attempt + 1}/$attempts, reset ${strategy.label}): ${attemptSummary()}")
            }
        } finally {
            sniffing = false
        }
        throw BootloaderUnreachable(diagnosis())
    }

    /**
     * Waits for the user to put the chip in download mode with the BOOT button, the way web flashers do.
     * The lines stay released so a chip that is already waiting is left alone. With [pulseEn] the chip is
     * also reset every few seconds, so simply holding BOOT is enough when the adapter can drive EN.
     */
    fun connectManual(waitMs: Long = MANUAL_WAIT_MS, pulseEn: Boolean = true): ChipInfo {
        io.setDtrRts(false, false)
        log("Tahan tombol BOOT di board, jangan dilepas sampai muncul \"Sync OK\".")
        log("Kalau 5 detik belum nyambung: sambil BOOT tetap ditahan, pencet tombol EN sekali.")
        sniffing = true
        try {
            sniffer.reset()
            val start = nowMs()
            var lastPulse = start - EN_PULSE_EVERY_MS
            var lastNote = start
            var announced = false
            while (true) {
                checkCancel()
                if (trySync(1)) {
                    log("Sync OK. Tombol BOOT boleh dilepas sekarang.")
                    return detectChip()
                }
                noteAttempt()
                if (!announced && sniffer.sawDownloadMode) {
                    announced = true
                    log("ESP sudah di mode download, menyambung...")
                }
                val now = nowMs()
                if (now - start >= waitMs) break
                if (now - lastNote >= 5000) {
                    lastNote = now
                    log("Menunggu tombol BOOT... sisa ${(waitMs - (now - start)) / 1000} detik")
                }
                if (pulseEn && now - lastPulse >= EN_PULSE_EVERY_MS) {
                    lastPulse = now
                    // Reset with IO0 untouched: BOOT held down makes this land in download mode.
                    sniffer.reset()
                    io.setDtrRts(false, true)
                    sleeper.sleep(100)
                    io.setDtrRts(false, false)
                    sleeper.sleep(60)
                } else {
                    sleeper.sleep(120)
                }
            }
        } finally {
            sniffing = false
        }
        throw BootloaderUnreachable(diagnosis())
    }

    /**
     * EN and IO0 hang off RTS and DTR through the DevKit's two-transistor circuit: RTS alone pulls EN
     * low, DTR alone pulls IO0 low. Going from "EN low" to "IO0 low" one line at a time passes through
     * a state where both are released, and a chip that leaves reset there boots its firmware instead of
     * the bootloader. [tight] switches both lines in one USB request (esptool's UnixTightReset).
     */
    fun resetToBootloader(tight: Boolean, extraDelay: Boolean) {
        val hold = if (extraDelay) 550L else 50L
        if (tight) {
            io.setDtrRts(false, true)
            sleeper.sleep(100)
            io.setDtrRts(true, false)
            sleeper.sleep(hold)
            io.setDtrRts(false, false)
        } else {
            io.setDtr(false)
            io.setRts(true)
            sleeper.sleep(100)
            io.setDtr(true)
            io.setRts(false)
            sleeper.sleep(hold)
            io.setDtr(false)
        }
    }

    fun hardReset() {
        io.setDtrRts(false, true)
        sleeper.sleep(100)
        io.setDtrRts(false, false)
    }

    private fun trySync(tries: Int): Boolean {
        val payload = byteArrayOf(0x07, 0x07, 0x12, 0x20) + ByteArray(32) { 0x55 }
        repeat(tries) {
            checkCancel()
            drainNoise()
            try {
                command(CMD_SYNC, payload, timeoutMs = SYNC_TIMEOUT_MS)
                // The ROM answers SYNC several times; swallow the extras.
                drainResponses(150)
                return true
            } catch (_: EspException) {
                sleeper.sleep(30)
            }
        }
        return false
    }

    /** Reads away what arrived before we speak (boot log, a running firmware), keeping it for the diagnosis. */
    private fun drainNoise() {
        clearPending()
        val deadline = nowMs() + NOISE_DRAIN_MS
        while (nowMs() < deadline) {
            val n = io.read(readBuf, 10)
            if (n <= 0) break
            sniffer.feed(readBuf, n)
        }
    }

    private fun noteAttempt() {
        when (sniffer.verdict) {
            BootSniffer.Verdict.DOWNLOAD_MODE -> sawDownloadMode = true
            BootSniffer.Verdict.NORMAL_BOOT -> sawNormalBoot = sniffer.bootMode
            BootSniffer.Verdict.NOISE -> sawNoise = true
            BootSniffer.Verdict.SILENT -> Unit
        }
    }

    private fun attemptSummary(): String = when (sniffer.verdict) {
        BootSniffer.Verdict.DOWNLOAD_MODE -> "ESP di mode download tapi tidak membalas"
        BootSniffer.Verdict.NORMAL_BOOT -> "ESP boot normal (boot:0x${sniffer.bootMode}), bukan mode download"
        BootSniffer.Verdict.NOISE -> "${sniffer.bytes} byte masuk, bukan dari bootloader"
        BootSniffer.Verdict.SILENT -> "ESP diam"
    }

    /** What the failed attempts showed, most specific first, with the step that fixes it. */
    private fun diagnosis(): String = when {
        sawDownloadMode ->
            "ESP sudah masuk mode download tapi tidak membalas. Data dari HP tidak sampai ke ESP: " +
                "ganti kabel data / adaptor OTG, lalu coba lagi."
        sawNormalBoot != null ->
            "ESP ter-reset tapi boot normal (boot:0x$sawNormalBoot), bukan mode download: pin BOOT tidak " +
                "tertahan. Tahan tombol BOOT di board saat CONNECT, atau nyalakan \"BOOT manual\"."
        sawNoise ->
            "ESP terus mengirim data tapi tidak pernah masuk bootloader (firmware masih jalan, reset tidak " +
                "sampai ke chip). Tahan BOOT lalu pencet EN di board. Kalau tetap gagal: cabut ESP32, " +
                "tunggu 10 detik, colok lagi."
        else ->
            "Tidak ada data sama sekali dari ESP. Cek kabel (harus kabel data, bukan kabel charge) dan " +
                "adaptor OTG, lalu tahan BOOT dan pencet EN di board."
    }

    private fun drainResponses(timeoutMs: Int) {
        repeat(MAX_EXTRA_RESPONSES) {
            checkCancel()
            readFrame(timeoutMs) ?: return
        }
    }

    private fun detectChip(): ChipInfo {
        val magic = readReg(CHIP_DETECT_MAGIC_REG)
        val name = KNOWN_MAGIC[magic]
        if (magic != ESP32_MAGIC) {
            throw EspException(
                "Chip terdeteksi: ${name ?: "tidak dikenal"} (magic 0x${magic.toString(16)}). " +
                    "Flasher ini khusus ESP32 klasik (WROOM-32/32U)."
            )
        }
        val mac = runCatching { readMac() }.getOrNull()
        val info = ChipInfo("ESP32", magic, mac)
        chip = info
        log("Chip: ESP32" + (mac?.let { "  MAC $it" } ?: ""))
        return info
    }

    private fun readMac(): String {
        val w2 = readReg(EFUSE_RD_REG_BASE + 8)
        val w1 = readReg(EFUSE_RD_REG_BASE + 4)
        val bytes = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
            .putInt(w2.toInt()).putInt(w1.toInt()).array()
        return bytes.copyOfRange(2, 8).joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
    }

    // ---------------------------------------------------------------- setup

    fun changeBaud(newBaud: Int) {
        command(CMD_CHANGE_BAUDRATE, le(newBaud, 0))
        log("Baud -> $newBaud")
        io.setBaudRate(newBaud)
        sleeper.sleep(50)
        io.purgeInput()
        clearPending()
    }

    fun spiAttach() {
        command(CMD_SPI_ATTACH, ByteArray(8))
    }

    fun spiSetParams(flashSize: Int) {
        command(CMD_SPI_SET_PARAMS, le(0, flashSize, 64 * 1024, 4 * 1024, 256, 0xFFFF))
    }

    fun readReg(address: Long): Long = command(CMD_READ_REG, le(address.toInt())).value

    // ---------------------------------------------------------------- flash

    /**
     * Writes [image] at [offset] using deflate-compressed blocks, which the ESP32 ROM inflates itself.
     * [onProgress] receives (bytesWritten, totalBytes) of the uncompressed image.
     */
    fun flashCompressed(
        image: ByteArray,
        offset: Int,
        onStage: (FlashStage) -> Unit = {},
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ) {
        val compressed = deflate(image)
        val blockSize = ROM_FLASH_WRITE_SIZE
        val numBlocks = (compressed.size + blockSize - 1) / blockSize
        val eraseBlocks = (image.size + blockSize - 1) / blockSize
        val writeSize = eraseBlocks * blockSize
        log("Image ${image.size / 1024} KB -> terkompres ${compressed.size / 1024} KB")

        onStage(FlashStage.ERASE)
        log("Menghapus flash 0x${offset.toString(16)}..0x${(offset + writeSize).toString(16)}")
        command(
            CMD_FLASH_DEFL_BEGIN,
            le(writeSize, numBlocks, blockSize, offset),
            timeoutMs = timeoutPerMb(ERASE_TIMEOUT_PER_MB_MS, writeSize),
        )

        onStage(FlashStage.WRITE)
        for (seq in 0 until numBlocks) {
            checkCancel()
            val start = seq * blockSize
            val end = minOf(start + blockSize, compressed.size)
            val block = compressed.copyOfRange(start, end)
            val packet = le(block.size, seq, 0, 0) + block
            command(CMD_FLASH_DEFL_DATA, packet, checksum = checksum(block), timeoutMs = BLOCK_TIMEOUT_MS)
            val written = ((end.toLong() * image.size) / compressed.size).toInt()
            onProgress(written, image.size)
        }
        onProgress(image.size, image.size)
        log("Tulis selesai ($numBlocks blok)")
    }

    fun verifyMd5(image: ByteArray, offset: Int) {
        val expected = MessageDigest.getInstance("MD5").digest(image).joinToString("") { "%02x".format(it) }
        val resp = command(
            CMD_SPI_FLASH_MD5,
            le(offset, image.size, 0, 0),
            timeoutMs = timeoutPerMb(MD5_TIMEOUT_PER_MB_MS, image.size),
        )
        val actual = String(resp.body.copyOfRange(0, minOf(32, resp.body.size)), Charsets.US_ASCII).lowercase()
        if (actual != expected) {
            throw EspException("Verifikasi MD5 gagal: flash=$actual file=$expected")
        }
        log("MD5 cocok ($actual)")
    }

    // ---------------------------------------------------------------- protocol core

    data class Response(val value: Long, val body: ByteArray)

    fun command(op: Int, data: ByteArray, checksum: Int = 0, timeoutMs: Int = DEFAULT_TIMEOUT_MS): Response {
        val header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .put(0x00).put(op.toByte()).putShort(data.size.toShort()).putInt(checksum).array()
        io.write(Slip.encode(header + data))

        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        repeat(100) {
            val remaining = ((deadline - System.nanoTime()) / 1_000_000L).toInt()
            if (remaining <= 0) throw EspException("Timeout menunggu respon cmd 0x${op.toString(16)}")
            val frame = readFrame(remaining)
                ?: throw EspException("Timeout menunggu respon cmd 0x${op.toString(16)}")
            if (frame.size < 8 || frame[0].toInt() != 0x01 || (frame[1].toInt() and 0xFF) != op) return@repeat
            val buf = ByteBuffer.wrap(frame).order(ByteOrder.LITTLE_ENDIAN)
            val value = buf.getInt(4).toLong() and 0xFFFFFFFFL
            val body = frame.copyOfRange(8, frame.size)
            val statusLen = if (body.size >= 4) 4 else 2
            if (body.size < statusLen) throw EspException("Respon cmd 0x${op.toString(16)} terlalu pendek")
            val status = body[body.size - statusLen].toInt() and 0xFF
            if (status != 0) {
                val err = body[body.size - statusLen + 1].toInt() and 0xFF
                throw EspException("Cmd 0x${op.toString(16)} gagal: ${ROM_ERRORS[err] ?: "error 0x${err.toString(16)}"}")
            }
            return Response(value, body.copyOfRange(0, body.size - statusLen))
        }
        throw EspException("Terlalu banyak respon tak terduga untuk cmd 0x${op.toString(16)}")
    }

    private fun readFrame(timeoutMs: Int): ByteArray? {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (true) {
            while (pending.isNotEmpty()) {
                decoder.feed(pending.removeFirst().toInt())?.let { return it }
            }
            val remaining = ((deadline - System.nanoTime()) / 1_000_000L).toInt()
            if (remaining <= 0) return null
            val n = io.read(readBuf, minOf(remaining, 100))
            if (sniffing && n > 0) sniffer.feed(readBuf, n)
            for (i in 0 until n) pending.addLast(readBuf[i])
        }
    }

    private fun clearPending() {
        pending.clear()
        decoder.reset()
    }

    private fun checkCancel() {
        if (isCancelled()) throw FlashCancelled()
    }

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L

    private class ResetStrategy(val label: String, val tight: Boolean, val extraDelay: Boolean)

    companion object {
        const val CMD_FLASH_BEGIN = 0x02
        const val CMD_SYNC = 0x08
        const val CMD_READ_REG = 0x0A
        const val CMD_SPI_SET_PARAMS = 0x0B
        const val CMD_SPI_ATTACH = 0x0D
        const val CMD_CHANGE_BAUDRATE = 0x0F
        const val CMD_FLASH_DEFL_BEGIN = 0x10
        const val CMD_FLASH_DEFL_DATA = 0x11
        const val CMD_FLASH_DEFL_END = 0x12
        const val CMD_SPI_FLASH_MD5 = 0x13

        const val CHIP_DETECT_MAGIC_REG = 0x40001000L
        const val EFUSE_RD_REG_BASE = 0x3FF5A000L
        const val ESP32_MAGIC = 0x00F01D83L
        const val ROM_FLASH_WRITE_SIZE = 0x400

        const val DEFAULT_TIMEOUT_MS = 3000
        const val SYNC_TIMEOUT_MS = 120
        const val SYNC_TRIES = 5
        const val NOISE_DRAIN_MS = 120
        const val MANUAL_WAIT_MS = 30_000L
        const val EN_PULSE_EVERY_MS = 3_000L

        /** Tried in order, as esptool does: the glitch-free reset first, then the classic sequence. */
        private val RESET_STRATEGIES = listOf(
            ResetStrategy("serentak", tight = true, extraDelay = false),
            ResetStrategy("serentak+tunda", tight = true, extraDelay = true),
            ResetStrategy("klasik", tight = false, extraDelay = false),
            ResetStrategy("klasik+tunda", tight = false, extraDelay = true),
        )
        const val MAX_EXTRA_RESPONSES = 32
        const val BLOCK_TIMEOUT_MS = 10_000
        const val ERASE_TIMEOUT_PER_MB_MS = 30_000
        const val MD5_TIMEOUT_PER_MB_MS = 8_000

        val KNOWN_MAGIC = mapOf(
            0x00F01D83L to "ESP32",
            0x000007C6L to "ESP32-S2",
            0x00000009L to "ESP32-S3",
            0x6921506FL to "ESP32-C3",
            0x1B31506FL to "ESP32-C3",
            0xFFF0C101L to "ESP8266",
        )

        val ROM_ERRORS = mapOf(
            0x05 to "pesan tidak valid",
            0x06 to "gagal eksekusi",
            0x07 to "CRC salah",
            0x08 to "flash write error",
            0x09 to "flash read error",
            0x0A to "flash read length error",
            0x0B to "deflate error",
        )

        fun checksum(data: ByteArray): Int {
            var c = 0xEF
            for (b in data) c = c xor (b.toInt() and 0xFF)
            return c
        }

        fun deflate(data: ByteArray): ByteArray {
            val deflater = Deflater(Deflater.BEST_COMPRESSION)
            deflater.setInput(data)
            deflater.finish()
            val out = ByteArrayOutputStream(data.size / 2)
            val buf = ByteArray(64 * 1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                out.write(buf, 0, n)
            }
            deflater.end()
            return out.toByteArray()
        }

        fun le(vararg words: Int): ByteArray {
            val bb = ByteBuffer.allocate(words.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            words.forEach { bb.putInt(it) }
            return bb.array()
        }

        private fun timeoutPerMb(perMbMs: Int, size: Int): Int =
            maxOf(DEFAULT_TIMEOUT_MS, ((perMbMs.toLong() * size) / 1_000_000L).toInt())
    }
}

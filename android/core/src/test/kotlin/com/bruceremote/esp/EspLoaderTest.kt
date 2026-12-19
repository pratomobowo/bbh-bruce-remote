package com.bruceremote.esp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class EspLoaderTest {
    private fun mergedImage(size: Int): ByteArray {
        val rnd = Random(42)
        val img = ByteArray(size) { if (it % 7 == 0) rnd.nextInt(256).toByte() else (it % 13).toByte() }
        for (i in 0 until 0x1000) img[i] = 0xFF.toByte()
        img[0x1000] = 0xE9.toByte()
        img[0x1000 + 12] = 0
        img[0x1000 + 13] = 0
        return img
    }

    @Test
    fun flashesAndVerifiesMergedImage() {
        val rom = FakeEspRom()
        val loader = EspLoader(rom, sleeper = rom)
        val chip = loader.connect()
        assertEquals("ESP32", chip.name)
        assertEquals("24:0A:8C:4B:12:34", chip.mac)

        loader.changeBaud(460800)
        assertEquals(460800, rom.baud)
        loader.spiAttach()
        loader.spiSetParams(4 * 1024 * 1024)

        val image = mergedImage(300_123)
        var lastProgress = 0
        val stages = mutableListOf<FlashStage>()
        loader.flashCompressed(image, 0, onStage = { stages += it }) { done, total ->
            assertTrue(done >= lastProgress)
            assertEquals(image.size, total)
            lastProgress = done
        }
        assertEquals(image.size, lastProgress)
        assertEquals(listOf(FlashStage.ERASE, FlashStage.WRITE), stages)
        assertArrayEquals(image, rom.flash.copyOfRange(0, image.size))

        loader.verifyMd5(image, 0)
        loader.hardReset()
        assertTrue(!rom.inBootloader)
    }

    @Test
    fun flashesAtAppOffset() {
        val rom = FakeEspRom()
        val loader = EspLoader(rom, sleeper = rom)
        loader.connect()
        val image = ByteArray(70_000) { (it * 31).toByte() }
        loader.flashCompressed(image, 0x10000)
        assertArrayEquals(image, rom.flash.copyOfRange(0x10000, 0x10000 + image.size))
        loader.verifyMd5(image, 0x10000)
    }

    @Test
    fun md5MismatchIsReported() {
        val rom = FakeEspRom()
        val loader = EspLoader(rom, sleeper = rom)
        loader.connect()
        val image = ByteArray(5000) { 1 }
        loader.flashCompressed(image, 0)
        rom.flash[10] = 9
        try {
            loader.verifyMd5(image, 0)
            fail("expected MD5 mismatch")
        } catch (e: EspException) {
            assertTrue(e.message!!.contains("MD5"))
        }
    }

    @Test
    fun rejectsNonClassicChip() {
        val rom = FakeEspRom(magic = 0x9L)
        val loader = EspLoader(rom, sleeper = rom)
        try {
            loader.connect()
            fail("expected rejection")
        } catch (e: EspException) {
            assertTrue(e.message!!.contains("ESP32-S3"))
        }
    }

    @Test
    fun cancelStopsWrite() {
        val rom = FakeEspRom()
        var cancel = false
        val loader = EspLoader(rom, sleeper = rom, isCancelled = { cancel })
        loader.connect()
        val image = ByteArray(200_000) { (it xor (it shr 3)).toByte() }
        try {
            loader.flashCompressed(image, 0) { done, _ -> if (done > 0) cancel = true }
            fail("expected cancel")
        } catch (_: FlashCancelled) {
        }
    }

    @Test
    fun switchingBothLinesAtOnceSurvivesAResetCircuitWithoutCapacitor() {
        val rom = FakeEspRom(enCapacitor = false, atomicLines = true)
        EspLoader(rom, sleeper = rom).connect()
        assertTrue(rom.inBootloader)
        assertEquals(1, rom.resets)
    }

    @Test
    fun oneLineAtATimeOnThatCircuitIsDiagnosedAsNormalBoot() {
        val rom = FakeEspRom(enCapacitor = false, atomicLines = false)
        try {
            EspLoader(rom, sleeper = rom).connect(attempts = 2)
            fail("expected the bootloader to be unreachable")
        } catch (e: BootloaderUnreachable) {
            assertTrue(e.message!!, e.message!!.contains("boot:0x13"))
        }
    }

    @Test
    fun linesThatReachNothingAreDiagnosedAsSilence() {
        val rom = FakeEspRom(linesConnected = false)
        try {
            EspLoader(rom, sleeper = rom).connect(attempts = 1)
            fail("expected the bootloader to be unreachable")
        } catch (e: BootloaderUnreachable) {
            assertTrue(e.message!!, e.message!!.contains("Tidak ada data"))
        }
    }

    @Test
    fun runningFirmwareFloodIsDiagnosedInsteadOfAbortingOrHanging() {
        val rom = FakeEspRom(linesConnected = false, firmwareNoise = true)
        try {
            EspLoader(rom, sleeper = rom).connect(attempts = 1)
            fail("expected the bootloader to be unreachable")
        } catch (e: BootloaderUnreachable) {
            assertTrue(e.message!!, e.message!!.contains("terus mengirim data"))
        }
    }

    @Test
    fun noisyFirmwareDoesNotPreventAutoReset() {
        val rom = FakeEspRom(firmwareNoise = true)
        assertEquals("ESP32", EspLoader(rom, sleeper = rom).connect().name)
        assertEquals(1, rom.resets)
    }

    @Test
    fun classicSequenceStillWorksOnAnAdapterThatCannotSwitchBothLines() {
        val rom = FakeEspRom(atomicLines = false)
        EspLoader(rom, sleeper = rom).connect()
        assertEquals(1, rom.resets)
    }

    @Test
    fun bootAndEnButtonsConnectWhenTheLinesDoNothing() {
        val rom = FakeEspRom(linesConnected = false)
        var sleeps = 0
        val user = Sleeper {
            rom.sleep(it)
            // The user reacts a little after the prompt: hold BOOT, tap EN.
            if (++sleeps == 3) {
                rom.bootButton = true
                rom.pressEn()
            }
        }
        val log = mutableListOf<String>()
        val chip = EspLoader(rom, log = { log += it }, sleeper = user).connectManual(waitMs = 20_000)
        assertEquals("ESP32", chip.name)
        assertTrue(log.any { it.contains("BOOT") })
    }

    @Test
    fun holdingBootIsEnoughWhenTheAdapterCanResetTheChip() {
        val rom = FakeEspRom()
        rom.bootButton = true
        EspLoader(rom, sleeper = rom).connectManual(waitMs = 20_000)
        assertTrue(rom.inBootloader)
    }

    @Test
    fun chipAlreadyInDownloadModeIsNotResetByManualConnect() {
        val rom = FakeEspRom()
        rom.bootButton = true
        rom.pressEn()
        rom.bootButton = false
        EspLoader(rom, sleeper = rom).connectManual(waitMs = 20_000)
        assertEquals(1, rom.resets)
    }

    @Test
    fun manualConnectGivesUpAfterTheWait() {
        val rom = FakeEspRom(linesConnected = false)
        try {
            EspLoader(rom, sleeper = rom).connectManual(waitMs = 300)
            fail("expected the bootloader to be unreachable")
        } catch (_: BootloaderUnreachable) {
        }
    }

    @Test
    fun wrongChipIsNotReportedAsUnreachable() {
        try {
            val rom = FakeEspRom(magic = 0x9L)
            EspLoader(rom, sleeper = rom).connect()
            fail("expected rejection")
        } catch (e: EspException) {
            assertTrue(e !is BootloaderUnreachable)
        }
    }

    @Test
    fun noiseContainingAnEndByteDoesNotSwallowTheNextFrame() {
        val payload = byteArrayOf(0x01, 0x08, 0x04, 0x00, 0x07, 0x07, 0x12, 0x20)
        val decoder = SlipDecoder()
        val frames = mutableListOf<ByteArray>()
        val noise = byteArrayOf(0x41, 0xC0.toByte(), 0x42, 0x43)
        (noise + Slip.encode(payload)).forEach { b -> decoder.feed(b.toInt())?.let { frames += it } }
        assertArrayEquals(payload, frames.last())
    }

    @Test
    fun sniffsTheBootModeTheRomAnnounces() {
        fun sniff(text: String) = BootSniffer().apply { text.toByteArray().let { feed(it, it.size) } }

        val download = sniff("rst:0x1 (POWERON_RESET),boot:0x3 (DOWNLOAD_BOOT(UART0/UART1/SDIO_REI_REO_V2))\r\nwaiting for download\r\n")
        assertEquals(BootSniffer.Verdict.DOWNLOAD_MODE, download.verdict)

        val normal = sniff("rst:0x1 (POWERON_RESET),boot:0x13 (SPI_FAST_FLASH_BOOT)\r\n")
        assertEquals(BootSniffer.Verdict.NORMAL_BOOT, normal.verdict)
        assertEquals("13", normal.bootMode)

        val noise = BootSniffer().apply { feed(ByteArray(200) { (it * 37 or 0x80).toByte() }, 200) }
        assertEquals(BootSniffer.Verdict.NOISE, noise.verdict)

        assertEquals(BootSniffer.Verdict.SILENT, BootSniffer().verdict)
    }

    @Test
    fun slipRoundTripWithSpecialBytes() {
        val payload = byteArrayOf(0x01, 0xC0.toByte(), 0xDB.toByte(), 0x7F, 0xC0.toByte())
        val decoder = SlipDecoder()
        var out: ByteArray? = null
        (byteArrayOf(0x41, 0x42) + Slip.encode(payload)).forEach { b -> decoder.feed(b.toInt())?.let { out = it } }
        assertArrayEquals(payload, out)
    }

    @Test
    fun inspectsImageKinds() {
        val merged = mergedImage(0x20000)
        assertEquals(ImageKind.MERGED, FirmwareImage.inspect(merged, 4 shl 20).kind)
        val app = ByteArray(0x20000).also { it[0] = 0xE9.toByte() }
        assertEquals(ImageKind.APP, FirmwareImage.inspect(app, 4 shl 20).kind)
        val s3app = ByteArray(0x20000).also { it[0] = 0xE9.toByte(); it[12] = 9 }
        val s3check = FirmwareImage.inspect(s3app, 4 shl 20)
        assertTrue(s3check.warnings.any { it.contains("chip lain") })
        assertTrue(s3check.chipMismatch)
        assertTrue(!FirmwareImage.inspect(merged, 4 shl 20).chipMismatch)
        val junk = ByteArray(100)
        assertEquals(ImageKind.UNKNOWN, FirmwareImage.inspect(junk, 4 shl 20).kind)
        val tooBig = mergedImage(5 shl 20)
        assertTrue(FirmwareImage.inspect(tooBig, 4 shl 20).warnings.any { it.contains("melebihi") })
    }
}

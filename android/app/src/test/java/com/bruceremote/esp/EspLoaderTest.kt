package com.bruceremote.esp

import com.bruceremote.serial.SerialIo
import com.bruceremote.serial.StuckBridgeException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

class EspLoaderTest {
    private val noSleep = Sleeper { }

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
        val loader = EspLoader(rom, sleeper = noSleep)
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
        val loader = EspLoader(rom, sleeper = noSleep)
        loader.connect()
        val image = ByteArray(70_000) { (it * 31).toByte() }
        loader.flashCompressed(image, 0x10000)
        assertArrayEquals(image, rom.flash.copyOfRange(0x10000, 0x10000 + image.size))
        loader.verifyMd5(image, 0x10000)
    }

    @Test
    fun md5MismatchIsReported() {
        val rom = FakeEspRom()
        val loader = EspLoader(rom, sleeper = noSleep)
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
        val loader = EspLoader(rom, sleeper = noSleep)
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
        val loader = EspLoader(rom, sleeper = noSleep, isCancelled = { cancel })
        loader.connect()
        val image = ByteArray(200_000) { (it xor (it shr 3)).toByte() }
        try {
            loader.flashCompressed(image, 0) { done, _ -> if (done > 0) cancel = true }
            fail("expected cancel")
        } catch (_: FlashCancelled) {
        }
    }

    @Test
    fun stuckBridgeStopsConnectInsteadOfHanging() {
        val rom = object : SerialIo by FakeEspRom() {
            override fun purgeInput(): Unit = throw StuckBridgeException()
        }
        try {
            EspLoader(rom, sleeper = noSleep).connect()
            fail("expected stuck bridge")
        } catch (_: StuckBridgeException) {
        }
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

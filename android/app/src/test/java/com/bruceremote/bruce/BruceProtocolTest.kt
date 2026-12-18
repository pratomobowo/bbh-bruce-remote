package com.bruceremote.bruce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BruceProtocolTest {

    private fun packet(fn: Int, vararg words: Int, tail: ByteArray = ByteArray(0)): ByteArray {
        val size = 3 + words.size * 2 + tail.size
        val out = ByteArray(size)
        out[0] = 0xAA.toByte(); out[1] = size.toByte(); out[2] = fn.toByte()
        words.forEachIndexed { i, w ->
            out[3 + 2 * i] = (w shr 8).toByte()
            out[4 + 2 * i] = w.toByte()
        }
        tail.copyInto(out, 3 + words.size * 2)
        return out
    }

    @Test
    fun splitsTextAndPackets() {
        val lines = mutableListOf<String>()
        val packets = mutableListOf<ByteArray>()
        val parser = BruceStreamParser({ lines += it }, { packets += it })

        val rect = packet(2, 10, 20, 30, 40, 0xF800)
        val text = packet(16, 5, 6, 2, 0xFFFF, 0x0000, tail = "WiFi".toByteArray())
        val stream = "hello\r\n".toByteArray() + rect + "wor".toByteArray() + text + "ld\n".toByteArray()

        // Feed in awkward chunks to exercise state carried across calls.
        stream.toList().chunked(3).forEach { parser.feed(it.toByteArray()) }

        assertEquals(listOf("hello", "wor", "ld"), lines)
        assertEquals(2, packets.size)
        val r = DrawOp.decode(packets[0]) as DrawOp.Rect
        assertEquals(DrawOp.Rect(10, 20, 30, 40, DrawOp.rgb565(0xF800), true), r)
        val t = DrawOp.decode(packets[1]) as DrawOp.Text
        assertEquals("WiFi", t.text)
        assertEquals(2, t.size)
        assertEquals(DrawOp.Align.LEFT, t.align)
        assertEquals(DrawOp.rgb565(0), t.bg)
    }

    @Test
    fun strayHeaderByteStaysText() {
        val lines = mutableListOf<String>()
        val packets = mutableListOf<ByteArray>()
        val parser = BruceStreamParser({ lines += it }, { packets += it })
        // 0xAA followed by an implausible size/fn combo is just text.
        parser.feed(byteArrayOf('a'.code.toByte(), 0xAA.toByte(), 'b'.code.toByte(), 'c'.code.toByte(), '\n'.code.toByte()))
        assertTrue(packets.isEmpty())
        assertEquals(1, lines.size)
        assertTrue(lines[0].endsWith("bc"))
    }

    @Test
    fun decodesScreenInfoAndNegativeCoords() {
        val info = byteArrayOf(0xAA.toByte(), 8, 99, 0x01, 0x40, 0x00, 0xF0.toByte(), 1)
        assertEquals(DrawOp.ScreenInfo(320, 240, 1), DrawOp.decode(info))
        val line = packet(11, 0xFFFF, 5, 10, 5, 0x07E0)
        assertEquals(-1, (DrawOp.decode(line) as DrawOp.Line).x0)
    }

    @Test
    fun transparentTextBackground() {
        val p = packet(14, 100, 50, 1, 0x07E0, 0x07E0, tail = "OK".toByteArray())
        val t = DrawOp.decode(p) as DrawOp.Text
        assertNull(t.bg)
        assertEquals(DrawOp.Align.CENTER, t.align)
    }

    @Test
    fun rgb565Conversion() {
        assertEquals(0xFFFFFFFF.toInt(), DrawOp.rgb565(0xFFFF))
        assertEquals(0xFF000000.toInt(), DrawOp.rgb565(0))
        assertEquals(0xFFFF0000.toInt(), DrawOp.rgb565(0xF800))
    }

    @Test
    fun parsesMenuJson() {
        val line = "# {\"width\":240, \"height\":135,\"menu\":\"main_menu\",\"menu_title\":\"Main Menu\", " +
            "\"options\":[{\"n\":0,\"label\":\"WiFi\"},{\"n\":1,\"label\":\"BLE\"},{\"n\":2,\"label\":\"RF\"}], \"active\":1}"
        val json = BruceMenu.extract(line)
        assertNotNull(json)
        val menu = BruceMenu.parse(json!!)!!
        assertEquals(listOf("WiFi", "BLE", "RF"), menu.options)
        assertEquals(1, menu.active)
        assertEquals("MAIN", menu.typeLabel)
        assertEquals(240, menu.width)
    }

    @Test
    fun menuVisibleIsNullForOldFirmwareAndDrivesInFeature() {
        val old = BruceMenu.parse(
            "{\"width\":240,\"height\":135,\"menu\":\"sub_menu\",\"menu_title\":\"WiFi\",\"options\":[],\"active\":0}"
        )!!
        assertNull(old.menuVisible)
        assertTrue(old.inFeature) // no options -> assume a feature is running
    }

    @Test
    fun menuVisibleFalseMeansFeatureEvenWithStaleOptions() {
        val line = "{\"width\":240,\"height\":135,\"menu\":\"sub_menu\",\"menu_title\":\"WiFi\"," +
            "\"options\":[{\"n\":0,\"label\":\"Scan\"}],\"active\":0,\"menu_visible\":false}"
        val menu = BruceMenu.parse(line)!!
        assertEquals(false, menu.menuVisible)
        assertTrue(menu.inFeature)
    }

    @Test
    fun menuVisibleTrueShowsMenu() {
        val line = "{\"width\":240,\"height\":135,\"menu\":\"main_menu\",\"menu_title\":\"Main Menu\"," +
            "\"options\":[{\"n\":0,\"label\":\"WiFi\"}],\"active\":0,\"menu_visible\":true}"
        val menu = BruceMenu.parse(line)!!
        assertEquals(true, menu.menuVisible)
        assertFalse(menu.inFeature)
    }

    @Test
    fun keyboardIsNullWhenAbsent() {
        val menu = BruceMenu.parse(
            "{\"width\":240,\"height\":135,\"menu\":\"main_menu\",\"menu_title\":\"Main\"," +
                "\"options\":[{\"n\":0,\"label\":\"WiFi\"}],\"active\":0,\"menu_visible\":true}"
        )!!
        assertNull(menu.keyboard)
    }

    @Test
    fun parsesOpenPasswordKeyboard() {
        // Firmware appends the keyboard object after menu_visible while a text entry is on screen.
        val line = "{\"width\":240,\"height\":135,\"menu\":\"sub_menu\",\"menu_title\":\"WiFi\"," +
            "\"options\":[{\"n\":0,\"label\":\"Scan\"}],\"active\":0,\"menu_visible\":true," +
            "\"keyboard\":{\"active\":true,\"mask\":true,\"max\":63,\"title\":\"Network Password:\"}}"
        val kb = BruceMenu.parse(line)!!.keyboard
        assertNotNull(kb)
        assertTrue(kb!!.mask)
        assertEquals(63, kb.max)
        assertEquals("Network Password:", kb.title)
    }

    @Test
    fun parsesOpenPlainKeyboard() {
        val line = "{\"width\":240,\"height\":135,\"menu\":\"sub_menu\",\"menu_title\":\"WiFi\"," +
            "\"options\":[],\"active\":0,\"menu_visible\":false," +
            "\"keyboard\":{\"active\":true,\"mask\":false,\"max\":32,\"title\":\"SSID:\"}}"
        val kb = BruceMenu.parse(line)!!.keyboard
        assertNotNull(kb)
        assertFalse(kb!!.mask)
        assertEquals(32, kb.max)
        assertEquals("SSID:", kb.title)
    }

    @Test
    fun keyboardSurvivesUnescapedQuoteFallback() {
        // An unescaped quote in a label forces the loose path; the keyboard must still be read.
        val line = "{\"width\":240,\"height\":135,\"menu\":\"sub_menu\",\"menu_title\":\"Files\"," +
            "\"options\":[{\"n\":0,\"label\":\"a \"b\" c\"}],\"active\":0,\"menu_visible\":true," +
            "\"keyboard\":{\"active\":true,\"mask\":true,\"max\":20,\"title\":\"Password:\"}}"
        val menu = BruceMenu.parse(line)!!
        val kb = menu.keyboard
        assertNotNull(kb)
        assertTrue(kb!!.mask)
        assertEquals(20, kb.max)
        assertEquals("Password:", kb.title)
    }

    @Test
    fun inactiveKeyboardObjectIsNull() {
        val line = "{\"width\":240,\"height\":135,\"menu\":\"main_menu\",\"menu_title\":\"Main\"," +
            "\"options\":[{\"n\":0,\"label\":\"WiFi\"}],\"active\":0,\"menu_visible\":true," +
            "\"keyboard\":{\"active\":false,\"mask\":false,\"max\":0,\"title\":\"\"}}"
        assertNull(BruceMenu.parse(line)!!.keyboard)
    }

    @Test
    fun parsesMenuJsonWithUnescapedQuote() {
        val json = "{\"width\":320, \"height\":240,\"menu\":\"sub_menu\",\"menu_title\":\"Files\", " +
            "\"options\":[{\"n\":0,\"label\":\"my \"cool\" file\"},{\"n\":1,\"label\":\"Back\"}], \"active\":0}"
        val menu = BruceMenu.parse(json)!!
        assertEquals(listOf("my \"cool\" file", "Back"), menu.options)
        assertEquals("Files", menu.title)
    }

    @Test
    fun filtersRemoteNoise() {
        assertTrue(BruceLines.isRemoteNoise("COMMAND: optionsJSON"))
        assertTrue(BruceLines.isRemoteNoise(">1 - BLE"))
        assertTrue(BruceLines.isRemoteNoise("Pressed Next and Released after 12ms"))
        assertFalse(BruceLines.isRemoteNoise("COMMAND: wifi scan"))
        assertEquals("COMMAND: nav up", BruceLines.clean("# COMMAND: nav up"))
        assertEquals(LineKind.ERROR, BruceLines.kindOf("ERR: no SD"))
    }
}

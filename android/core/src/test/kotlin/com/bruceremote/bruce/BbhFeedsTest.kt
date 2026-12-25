package com.bruceremote.bruce

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BbhFeedsTest {

    // ---------- WIDS ----------

    @Test
    fun widsDevAndDetMerge() {
        var s: WidsState? = null
        s = WidsFeed.fold(s, "WIDS count=1")!!
        s = WidsFeed.fold(s, "WIDS dev\tAA:BB:CC:DD:EE:FF\tEspressif\t-62\t14\tap")!!
        s = WidsFeed.fold(s, "WIDS det\tAA:BB:CC:DD:EE:FF\tKosanKu\tch6\tknown,evil-twin?")!!
        val st = s!!
        assertEquals(1, st.reportedCount)
        assertEquals(1, st.entries.size)
        val e = st.entries[0]
        assertEquals("AA:BB:CC:DD:EE:FF", e.mac)
        assertEquals("Espressif", e.vendor)
        assertEquals(-62, e.rssi)
        assertEquals(14, e.count)
        assertEquals("KosanKu", e.ssid)
        assertEquals(6, e.channel)
        assertTrue(e.known)
        assertTrue(e.evilTwin)
        assertEquals("KosanKu", e.label)
    }

    @Test
    fun widsDevUpdatesInsteadOfDuplicating() {
        var s: WidsState? = null
        s = WidsFeed.fold(s, "WIDS dev\tAA:BB:CC:DD:EE:01\t\t-80\t1\tap")!!
        s = WidsFeed.fold(s, "WIDS dev\tAA:BB:CC:DD:EE:01\t\t-55\t9\tap")!!
        assertEquals(1, s!!.entries.size)
        assertEquals(-55, s.entries[0].rssi)
        assertEquals(9, s.entries[0].count)
    }

    // ---------- JAM ----------

    @Test
    fun jamTracksCountdownAndEnd() {
        var s: JamState? = null
        s = JamFeed.fold(s, "JAM state=combo remaining=60000")!!
        assertTrue(s!!.running)
        assertEquals(60000L, s.remainingMs)
        s = JamFeed.fold(s, "JAM state=combo remaining=1000")!!
        assertEquals(1000L, s.remainingMs)
        s = JamFeed.fold(s, "JAM state=idle remaining=0 cycles=412")!!
        assertFalse(s.running)
        assertEquals(412L, s.cycles)
    }

    // ---------- CAPTURE ----------

    @Test
    fun captureSavedAndList() {
        var s: CaptureState? = null
        s = CaptureFeed.fold(s, "CAPTURE saved /BrucePCAP/handshakes/KosanKu.hc22000 handshake KosanKu")!!
        assertEquals(1, s!!.entries.size)
        assertEquals("/BrucePCAP/handshakes/KosanKu.hc22000", s.entries[0].path)
        assertEquals("KosanKu", s.entries[0].ssid)
        // list header resets, rec lines fill
        s = CaptureFeed.fold(s, "CAPTURE list (1)")!!
        assertEquals(0, s.entries.size)
        assertEquals(1, s.reportedCount)
        s = CaptureFeed.fold(s, "CAPTURE rec\t/p/cap.hc22000\tCafe\tAA:CC:DD\tch1\tpending\t1735")!!
        assertEquals(1, s.entries.size)
        assertEquals("Cafe", s.entries[0].ssid)
        assertEquals("pending", s.entries[0].status)
        assertEquals(1735L, s.entries[0].tsMs)
    }

    // ---------- SENTRY ----------

    @Test
    fun sentryFoldsCensus() {
        var s: SentryState? = null
        s = SentryFeed.fold(s, "SENTRY start durationMs=30000 channels=12")!!
        assertEquals(30000L, s!!.durationMs)
        assertFalse(s.done)
        s = SentryFeed.fold(s, "SENTRY ch=1 frames=42 ssids=3 best=-40")!!
        s = SentryFeed.fold(s, "SENTRY ch=6 frames=17 ssids=1 best=-71")!!
        assertEquals(2, s.channels.size)
        assertEquals(42, s.channels[0].frames)
        assertEquals(-71, s.channels[1].bestRssi)
        s = SentryFeed.fold(s, "SENTRY done channels=2")!!
        assertTrue(s.done)
    }

    // ---------- PROFILE ----------

    @Test
    fun profileProgressAndResult() {
        var s: ProfileState? = null
        s = ProfileFeed.fold(s, "PROFILE start sweep-kosan")!!
        assertTrue(s!!.running)
        assertEquals("sweep-kosan", s.name)
        s = ProfileFeed.fold(s, "PROFILE step=1/3 do=scan state=running")!!
        assertEquals(1, s.stepIndex)
        assertEquals(3, s.stepCount)
        assertEquals("scan", s.currentStep)
        assertEquals(1f / 3f, s.progress, 0.001f)
        s = ProfileFeed.fold(s, "PROFILE step=3/3 do=report state=done")!!
        s = ProfileFeed.fold(s, "PROFILE end sweep-kosan done")!!
        assertTrue(s.done)
        assertEquals(true, s.allOk)
        assertFalse(s.running)
    }

    @Test
    fun profileFailedEnd() {
        var s: ProfileState? = null
        s = ProfileFeed.fold(s, "PROFILE start x")!!
        s = ProfileFeed.fold(s, "PROFILE end x failed")!!
        assertEquals(false, s.allOk)
    }

    // ---------- KARMA ----------

    @Test
    fun karmaAddDelClear() {
        var s: KarmaState? = null
        s = KarmaFeed.fold(s, "KARMA known add KosanKu (1 total)")!!
        assertEquals(listOf("KosanKu"), s!!.known)
        assertEquals(1, s.lastCount)
        s = KarmaFeed.fold(s, "KARMA known add CafeWiFi (2 total)")!!
        assertEquals(2, s.known.size)
        s = KarmaFeed.fold(s, "KARMA known del KosanKu (1 left)")!!
        assertEquals(listOf("CafeWiFi"), s.known)
        assertEquals("del:KosanKu", s.lastAction)
        s = KarmaFeed.fold(s, "KARMA known cleared")!!
        assertTrue(s.known.isEmpty())
        assertEquals("clear", s.lastAction)
    }

    // ---------- JOURNAL ----------

    @Test
    fun journalCollectsBetweenMarkers() {
        var s: JournalState? = null
        s = JournalFeed.fold(s, "JOURNAL start")!!
        assertTrue(s!!.collecting)
        s = JournalFeed.fold(s, "# BBH HCK — Engagement Report")!!
        s = JournalFeed.fold(s, "- Total events: 42")!!
        s = JournalFeed.fold(s, "noise line before start")!! // not collecting yet? collecting=true now
        assertEquals(3, s.lines.size)
        s = JournalFeed.fold(s, "JOURNAL end")!!
        assertTrue(s.done)
        assertFalse(s.collecting)
        s = JournalFeed.fold(s, "after end")!! // ignored
        assertEquals(3, s.lines.size)
    }

    // ---------- PROFILE list ----------

    @Test
    fun profileListItems() {
        var s: ProfileState? = null
        s = ProfileFeed.fold(s, "PROFILE list (1)")!!
        assertEquals(1, s!!.listedCount)
        s = ProfileFeed.fold(s, "PROFILE item sweep | 3 steps | Deauth top-3 | /profiles/sweep.json")!!
        assertEquals(1, s.available.size)
        assertEquals("sweep", s.available[0].name)
        assertEquals(3, s.available[0].steps)
        assertEquals("/profiles/sweep.json", s.available[0].path)
    }

    // ---------- combined ----------

    @Test
    fun combinedPrefixDetection() {
        assertTrue(BbhFeeds.isFeedLine("WIDS dev\tx"))
        assertTrue(BbhFeeds.isFeedLine("  JAM state=idle"))
        assertTrue(BbhFeeds.isFeedLine("CAPTURE rec\tx"))
        assertTrue(BbhFeeds.isFeedLine("SENTRY done"))
        assertTrue(BbhFeeds.isFeedLine("PROFILE start x"))
        assertTrue(BbhFeeds.isFeedLine("KARMA known (0)"))
        assertTrue(BbhFeeds.isFeedLine("JOURNAL start"))
        assertFalse(BbhFeeds.isFeedLine("BLESCAN dev\t-42\tx"))
        assertFalse(BbhFeeds.isFeedLine("# "))
    }
}

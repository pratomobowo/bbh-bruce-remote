package com.bruceremote.serial

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import kotlin.concurrent.thread

class RxQueueTest {
    @Test
    fun emptyQueueTimesOutWithZero() {
        val started = System.nanoTime()
        assertEquals(0, RxQueue().read(ByteArray(8), 40))
        assertTrue((System.nanoTime() - started) / 1_000_000 >= 35)
    }

    @Test
    fun readsAcrossChunksInOrder() {
        val q = RxQueue()
        q.offer(byteArrayOf(1, 2, 3))
        q.offer(byteArrayOf(4, 5))
        val a = ByteArray(2)
        assertEquals(2, q.read(a, 10))
        assertArrayEquals(byteArrayOf(1, 2), a)
        val b = ByteArray(8)
        assertEquals(3, q.read(b, 10))
        assertArrayEquals(byteArrayOf(3, 4, 5), b.copyOf(3))
        assertEquals(0, q.read(b, 1))
    }

    @Test
    fun waitingReadWakesWhenDataArrives() {
        val q = RxQueue()
        val feeder = thread {
            Thread.sleep(30)
            q.offer(byteArrayOf(9))
        }
        val buf = ByteArray(4)
        assertEquals(1, q.read(buf, 5_000))
        assertEquals(9, buf[0].toInt())
        feeder.join()
    }

    @Test
    fun clearDropsEverythingAndReportsHowMuch() {
        val q = RxQueue()
        q.offer(ByteArray(10))
        q.offer(ByteArray(5))
        q.read(ByteArray(4), 10)
        assertEquals(11, q.clear())
        assertEquals(0, q.read(ByteArray(4), 1))
    }

    @Test
    fun keepsOnlyTheNewestBytesWhenNobodyReads() {
        val q = RxQueue(capacity = 8)
        q.offer(byteArrayOf(1, 2, 3, 4, 5))
        q.offer(byteArrayOf(6, 7, 8, 9, 10))
        val buf = ByteArray(16)
        assertEquals(5, q.read(buf, 10))
        assertArrayEquals(byteArrayOf(6, 7, 8, 9, 10), buf.copyOf(5))
    }

    @Test
    fun deadReaderIsReportedAfterQueuedBytesAreRead() {
        val q = RxQueue()
        q.offer(byteArrayOf(1))
        q.fail(IOException("unplugged"))
        assertEquals(1, q.read(ByteArray(4), 10))
        try {
            q.read(ByteArray(4), 10)
            fail("expected the dead reader to be reported")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("unplugged"))
        }
    }
}

package com.bruceremote.serial

import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Bytes delivered by the continuous USB reader, waiting for the flasher to take them.
 *
 * The flasher used to poll the port with short-timeout bulk transfers. Android cancels such a transfer
 * when its timeout fires, and whatever was arriving at that moment is lost, which is enough to drop a
 * bootloader reply. Here the reader thread never times out; only this queue does.
 */
class RxQueue(private val capacity: Int = 1 shl 20) {
    private val lock = ReentrantLock()
    private val arrived = lock.newCondition()
    private val chunks = ArrayDeque<ByteArray>()
    private var headPos = 0
    private var size = 0
    private var failure: Exception? = null

    /** Adds bytes from the reader. [data] must not be reused by the caller. */
    fun offer(data: ByteArray) {
        if (data.isEmpty()) return
        lock.withLock {
            // Nobody is reading (a firmware flooding the line while we wait): keep only the newest bytes.
            while (size + data.size > capacity && chunks.isNotEmpty()) dropHead()
            chunks.addLast(data)
            size += data.size
            arrived.signalAll()
        }
    }

    /** The reader died (cable pulled, permission lost); pending and future reads report it. */
    fun fail(e: Exception) = lock.withLock {
        failure = e
        arrived.signalAll()
    }

    /** Copies up to [buf].size bytes, waiting at most [timeoutMs] for the first one. Returns 0 on timeout. */
    fun read(buf: ByteArray, timeoutMs: Int): Int = lock.withLock {
        var remaining = TimeUnit.MILLISECONDS.toNanos(timeoutMs.toLong())
        while (size == 0) {
            failure?.let { throw IOException("Koneksi USB putus: ${it.message ?: it.javaClass.simpleName}") }
            if (remaining <= 0) return 0
            remaining = arrived.awaitNanos(remaining)
        }
        var n = 0
        while (n < buf.size && size > 0) {
            val head = chunks.first()
            val take = minOf(buf.size - n, head.size - headPos)
            System.arraycopy(head, headPos, buf, n, take)
            n += take
            headPos += take
            size -= take
            if (headPos == head.size) {
                chunks.removeFirst()
                headPos = 0
            }
        }
        n
    }

    /** Drops everything queued and returns how many bytes that was. */
    fun clear(): Int = lock.withLock {
        val dropped = size
        chunks.clear()
        headPos = 0
        size = 0
        dropped
    }

    private fun dropHead() {
        val head = chunks.removeFirst()
        size -= head.size - headPos
        headPos = 0
    }
}

package com.bruceremote.esp

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object FirmwareDownloader {
    /** Downloads [url] fully into memory (firmware images are a few MB), following redirects. */
    fun download(url: String, isCancelled: () -> Boolean, onProgress: (Long, Long) -> Unit): ByteArray {
        var current = URL(url)
        repeat(6) {
            val conn = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "BruceRemote")
                setRequestProperty("Accept", "application/octet-stream")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: throw IOException("Redirect tanpa Location")
                    current = URL(current, location)
                    return@repeat
                }
                if (code == 404) throw IOException("File firmware tidak ditemukan (404). Cek URL / release.")
                if (code !in 200..299) throw IOException("HTTP $code")
                val total = conn.contentLengthLong
                val out = ByteArrayOutputStream(if (total > 0) total.toInt() else 4 shl 20)
                val buf = ByteArray(32 * 1024)
                conn.inputStream.use { input ->
                    var done = 0L
                    while (true) {
                        if (isCancelled()) throw FlashCancelled()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
                return out.toByteArray()
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Terlalu banyak redirect")
    }
}

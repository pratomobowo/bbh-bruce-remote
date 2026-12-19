package com.bruceremote.serial

/** Blocking serial primitives the ESP32 loader needs. Implemented over USB and by test fakes. */
interface SerialIo {
    fun write(data: ByteArray, timeoutMs: Int = 2000)

    /** Reads up to [buf].size bytes, waiting at most [timeoutMs]. Returns 0 on timeout. */
    fun read(buf: ByteArray, timeoutMs: Int): Int

    fun setBaudRate(baud: Int)
    fun setDtr(on: Boolean)
    fun setRts(on: Boolean)

    /**
     * Sets both control lines, in a single step when the adapter can do that.
     * Returns false when they had to be changed one after the other (DTR first).
     */
    fun setDtrRts(dtr: Boolean, rts: Boolean): Boolean {
        setDtr(dtr)
        setRts(rts)
        return false
    }

    /** Drops whatever is waiting in the receive path. */
    fun purgeInput()
}

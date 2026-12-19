package com.bruceremote.esp

enum class ImageKind(val label: String, val offset: Int) {
    MERGED("Merged (bootloader+partisi+app)", 0x0),
    BOOTLOADER("Bootloader saja", 0x1000),
    APP("App (firmware.bin)", 0x10000),
    UNKNOWN("Tidak dikenal", 0x0),
}

data class ImageCheck(val kind: ImageKind, val warnings: List<String>, val chipMismatch: Boolean = false)

object FirmwareImage {
    private const val ESP_IMAGE_MAGIC = 0xE9
    private const val ESP32_CHIP_ID = 0x0000

    fun inspect(bytes: ByteArray, flashSize: Int): ImageCheck {
        val warnings = mutableListOf<String>()
        var chipMismatch = false
        val kind = when {
            bytes.size > 0x1000 && u8(bytes, 0x1000) == ESP_IMAGE_MAGIC && u8(bytes, 0) == 0xFF -> ImageKind.MERGED
            bytes.isNotEmpty() && u8(bytes, 0) == ESP_IMAGE_MAGIC && bytes.size <= 0x8000 -> ImageKind.BOOTLOADER
            bytes.isNotEmpty() && u8(bytes, 0) == ESP_IMAGE_MAGIC -> ImageKind.APP
            else -> ImageKind.UNKNOWN
        }
        if (kind == ImageKind.UNKNOWN) warnings += "Header image ESP (0xE9) tidak ditemukan. Yakin ini file firmware?"

        val headerAt = if (kind == ImageKind.MERGED) 0x1000 else 0
        if (kind != ImageKind.UNKNOWN && bytes.size > headerAt + 14) {
            val chipId = u8(bytes, headerAt + 12) or (u8(bytes, headerAt + 13) shl 8)
            if (chipId != ESP32_CHIP_ID) {
                chipMismatch = true
                warnings += "Firmware ini dibuat untuk chip lain (chip id $chipId), bukan ESP32 klasik."
            }
        }
        if (bytes.size + kind.offset > flashSize) {
            warnings += "Ukuran file (${bytes.size / 1024} KB) melebihi flash ${flashSize / (1024 * 1024)} MB."
        }
        return ImageCheck(kind, warnings, chipMismatch)
    }

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
}

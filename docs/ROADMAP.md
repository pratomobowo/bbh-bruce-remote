# Roadmap / ide yang disimpan

Catatan ide yang sudah dibahas tapi belum dikerjakan. Urutan bukan prioritas.

## Board baru: Seeed XIAO ESP32S3
- Spek: ESP32-S3 dual-core 240 MHz, PSRAM 8 MB (octal), flash 8 MB, USB-C native, antena eksternal.
- Bruce sudah punya env resmi headless `seeedstudio-xiao-esp32s3` (USE_DUMMY_TFT, BOARD_HAS_PSRAM,
  USB CDC on boot, USB_as_HID untuk BadUSB). Pin default: I2C D4/D5, UART D6/D7, SPI D8/D9/D10.
- Yang perlu dikerjakan:
  1. Firmware CI: build target XIAO S3 + jalankan `firmware/patches/apply.py` (menu_visible, keyboard).
  2. Flasher app: support ESP32-S3 (deteksi chip, bootloader di offset 0x0, reset lewat USB-Serial/JTAG).
     Flash pertama mungkin lebih aman lewat Bruce Web Flasher dari PC.
  3. Remote: USB-Serial/JTAG (VID 0x303A PID 0x1001) sudah dikenali app; tinggal dites.
- Kekurangan: cuma 11 pin GPIO.

## Board alternatif: ESP32-WROVER (PSRAM, tetap ESP32 classic)
- WROVER-IE N16R8 atau TTGO T-Energy (WROVER-B + holder 18650).
- Firmware: varian dengan `BOARD_HAS_PSRAM` + partisi lebih besar. GPIO16/17 dipakai PSRAM,
  jadi pin default UART/GPS harus dipindah.

## Support chip USB CH9102 / CH343
- Sudah ada di `device_filter.xml`, tapi belum di probe table `UsbSerialLink`.
- Tambahkan VID 0x1A86 PID 0x55D4 dan 0x55D3 sebagai `CdcAcmSerialDriver`.

## Remote lewat Bluetooth (BLE)
- Bruce sudah punya `BLESerialService` (Nordic UART Service) yang masuk ke command handler yang sama,
  jadi protokol remote (optionsJSON, nav, display, kb) bisa dipakai ulang.
- Firmware: nyalakan `enableBLEAPI()` otomatis di headless, atau tambah command `ble on`.
- App: transport BLE GATT (NUS) di samping USB, dengan pilihan USB / Bluetooth.
- Catatan: BLE API makan banyak RAM (lebih aman di board ber-PSRAM), bentrok dengan fitur serangan BLE,
  dan flashing tetap harus lewat USB.

## Lanjutan "full native" (stage 1)
- Dialog native untuk info/error/sukses.
- Perbaiki opsi submenu yang basi (submenu memakai vector lokal, `optionsJSON` membaca vector global).
  Sejak v1.6.0, fitur yang menggambar daftarnya sendiri (mis. BLE Spam) tampil sebagai "fitur aktif"
  di app, jadi daftar basi tidak bisa diketuk lagi. Daftar submenu biasa yang memakai vector lokal
  masih perlu dikirim ke app.

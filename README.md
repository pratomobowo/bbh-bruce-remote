# Bruce Remote

App Android buat **flash** dan **remote** firmware [Bruce](https://github.com/pr3y/Bruce) di ESP32 tanpa layar/tombol, lewat kabel USB OTG.

```
[HP / Tablet] ──USB OTG── [ESP32 DevKit (CP2102)] ── Bruce headless
```

## Isi repo

| Folder | Isi |
|---|---|
| `android/` | App Android (Kotlin + Jetpack Compose, UI tema cyber) |
| `firmware/boards/esp32-headless/` | Board config Bruce untuk ESP32 klasik tanpa layar |
| `firmware/BRUCE_REF` | Commit Bruce yang di-build |
| `.github/workflows/` | CI: build APK dan firmware, rilis otomatis saat push tag `v*` |

## Fitur app

- **Link**: deteksi device USB serial (CP210x, CH34x, FTDI, CDC), izin USB, connect otomatis saat dicolok.
- **Remote**: daftar menu Bruce (`optionsJSON`) yang bisa di-tap, D-pad (`nav up/down/prev/next/sel/esc`), dan mirror layar Bruce (`display start`) dengan efek CRT.
- **Flash**: download firmware dari GitHub Release atau pilih file `.bin`. Masuk bootloader otomatis lewat DTR/RTS, flash terkompres, ganti baud (115200/460800/921600), verifikasi MD5, lalu reboot.
- **Terminal**: kirim command Bruce manual. Output polling dan navigasi disaring biar ga berisik.

## Build

GitHub Actions yang build semuanya:

- Push ke `main` menghasilkan artifact `BruceRemote-apk` dan `Bruce-esp32-headless`.
- Push tag (misal `git tag v1.0.0 && git push --tags`) bikin GitHub Release berisi `BruceRemote.apk` dan `Bruce-esp32-headless.bin`. App mendownload firmware dari `releases/latest`.

Build APK lokal (butuh Android SDK):

```bash
cd android && ./gradlew assembleDebug
```

## Pin default (ESP32 headless)

| Fungsi | Pin |
|---|---|
| I2C | SDA 21, SCL 22 |
| SPI | SCK 18, MISO 19, MOSI 23 |
| CC1101 | CS 5, GDO0 32 |
| NRF24 | CS 33, CE 25 |
| SD card | CS 13 |
| PN532 | CS 27 |
| IR | TX 26, RX 35 |
| RF 1-pin | TX 14, RX 34 |
| UART/GPS | RX 16, TX 17 |
| BOOT (GPIO0) | Select |

Semua pin bisa diubah dari menu Bruce: Config › Set Device pins. UART0 (GPIO1/3) dipakai untuk link USB ke app.

## Catatan

- Flasher khusus **ESP32 klasik** (WROOM-32/32U, flash 4 MB).
- WROOM-32U butuh antena eksternal (u.FL) untuk WiFi/BT.
- Tidak ada BadUSB (ESP32 klasik tidak punya USB native).
- Gunakan Bruce hanya pada perangkat dan jaringan milik sendiri atau yang sudah diberi izin.

## Lisensi pihak ketiga

- [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android) (MIT), di-vendor di `android/usbserial/`
- JetBrains Mono dan Orbitron (SIL OFL), lihat `licenses/`

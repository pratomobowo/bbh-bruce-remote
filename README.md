# Bruce Remote

App **Android** + **Windows desktop** buat **flash** dan **remote** firmware [Bruce](https://github.com/pr3y/Bruce) di ESP32 tanpa layar/tombol, lewat USB.

```
[HP / Tablet] ──USB OTG──┐
                         ├─ [ESP32 DevKit (CP2102)] ── Bruce headless
[PC Windows] ──USB COM───┘
```

Desktop pakai COM port (driver CP210x), Android pakai USB-OTG. Logic flasher + parser-nya sama (modul `:core` dipake bareng); cuma transport & UI yang beda per-platform.

## Isi repo

| Folder | Isi |
|---|---|
| `android/app/` | App Android (Kotlin + Jetpack Compose, UI tema cyber) |
| `android/core/` | Logic bersama pure-Kotlin: protokol flasher (EspLoader/Slip) + parser Bruce |
| `android/desktop/` | App Windows desktop (Compose Desktop + jSerialComm) |
| `firmware/boards/esp32-headless/` | Board config Bruce untuk ESP32 klasik tanpa layar |
| `firmware/BRUCE_REF` | Commit Bruce yang di-build |
| `.github/workflows/` | CI: build APK dan firmware, rilis otomatis saat push tag `v*` |

## Fitur app

- **Link**: deteksi device USB serial (CP210x, CH34x, FTDI, CDC), izin USB, connect otomatis saat dicolok.
- **Remote**: daftar menu Bruce (`optionsJSON`) yang bisa di-tap, D-pad (`nav up/down/prev/next/sel/esc`), dan mirror layar Bruce (`display start`) dengan efek CRT.
- **Remote HID native**: Media Cmds tampil sebagai pad tombol (prev/play/next, volume, mute), Presenter mode jadi pad slide (◀ PREV / ● SEL / NEXT ▶) ke device yang kepair ke ESP.
- **BLE Scan native**: hasil scan BLE tampil sebagai daftar device (nama, MAC, RSSI + bar sinyal), diurut dari sinyal terkuat, bukan cuma teks layar.
- **iBeacon native**: panel status broadcast (UUID yang dipancarkan + tombol STOP). Read-only — UUID/major/minor-nya fixed di firmware Bruce, app tidak mengeditnya (sengaja tidak ada editor UUID).
- **Flash**: download firmware dari GitHub Release atau pilih file `.bin`. Masuk bootloader otomatis lewat DTR/RTS (kalau gagal, app menunggu tombol **BOOT** seperti web flasher), flash terkompres, ganti baud (115200/460800/921600), verifikasi MD5, lalu reboot.
- **Terminal**: kirim command Bruce manual. Output polling dan navigasi disaring biar ga berisik.

## Build

GitHub Actions yang build semuanya:

- Push ke `main` menghasilkan artifact `BruceRemote-apk` dan `Bruce-esp32-headless`.
- Push tag (misal `git tag v1.0.0 && git push --tags`) bikin GitHub Release berisi `BruceRemote.apk` dan `Bruce-esp32-headless.bin`. App mendownload firmware dari `releases/latest`.

Build APK lokal (butuh Android SDK):

```bash
cd android && ./gradlew assembleDebug
```

### Windows desktop

- Download dari GitHub Release terbaru: `BruceRemote-windows-portable.zip` (portable, tinggal extract & jalanin `BruceRemote.exe` — JRE udah bundled), atau `BruceRemote-setup.msi` kalau ada (installer).
- Build lokal (butuh JDK 17): `cd android && ./gradlew :desktop:packageMsi` (installer) atau `:desktop:runDistributable` (jalanin langsung). Windows: pastiin driver **CP210x VCP** keinstal (Win10/11 biasanya auto).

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

## Baud / link serial

- **Remote (firmware jalan):** 460800. Firmware headless di-build dengan `Serial.begin(460800)` (di-patch di CI) dan app connect di baud yang sama (`UsbSerialLink.LINK_BAUD`). Ini bikin screen mirror nggak lagi lag di 115200.
- **Flash (ROM bootloader):** selalu mulai 115200 untuk sync, lalu naik ke baud flash (default 460800). Jadi flashing nggak terpengaruh patch di atas.
- Monitor serial biasa di 115200 akan lihat "sampah" dari firmware yang jalan — itu normal, bukan error.

## Troubleshooting

Apa arti tiap kondisi dan apa yang harus dilakukan:

| Gejala / pesan | Artinya | Tindakan |
|---|---|---|
| Flash berhenti di **CONNECT**, muncul kotak **"TAHAN TOMBOL BOOT"** | Auto-reset DTR/RTS nggak berhasil di kombinasi HP/kabel/board ini | Tahan **BOOT** di board sampai log menulis "Sync OK". Kalau 5 detik belum nyambung, sambil BOOT ditahan pencet **EN** sekali |
| Error **"boot normal (boot:0x13)"** | ESP ter-reset tapi pin BOOT nggak tertahan | Tahan **BOOT** saat CONNECT, atau nyalakan opsi **BOOT manual** di Flash |
| Error **"sudah masuk mode download tapi tidak membalas"** | Data dari HP nggak sampai ke ESP | Ganti kabel data / adaptor OTG |
| Error **"terus mengirim data tapi tidak pernah masuk bootloader"** | Reset nggak sampai ke chip, firmware lama masih jalan | Tahan **BOOT** lalu pencet **EN**; kalau tetap gagal cabut ESP32 10 detik lalu colok lagi |
| Error **"Tidak ada data sama sekali dari ESP"** | Kabel charge-only atau adaptor OTG bermasalah | Pakai kabel data, cek adaptor OTG |
| **"Firmware ini untuk chip lain..."** | File .bin bukan untuk ESP32 klasik | Pakai file ESP32 yang benar; override hanya kalau yakin (toggle *Izinkan chip beda*) |
| Banner **"ESP32 tidak membalas"** di Remote | Firmware crash/bootloop, kabel longgar, atau baud nggak cocok | Cabut-colok → Connect ulang; kalau berulang cek daya/antena/kabel |
| Serangan WiFi (mis. **Funny SSID**) "jalan" tapi SSID nggak muncul di HP | Biasanya antena: **WROOM-32U wajib antena u.FL** | Pasang antena; scan pakai WiFi Analyzer, Lokasi HP nyala, jarak ~1 m |
| Tool serangan tiba-tiba berhenti sendiri | Firmware Bruce keluar dari tool begitu menerima perintah **selain** `nav`/`option` | Jangan kirim perintah lain / jangan toggle mirror saat tool jalan |
| Display mirror lag/kepotong | Bandwidth serial | Pastikan pakai firmware baud 460800 (rilis terbaru); atau matikan mirror |
| Flash berhenti karena HP sleep | Bus USB mati saat layar mati | App sudah menahan layar tetap nyala saat flash; jangan pindah/tutup app |

**Catatan proses:** saat **Flash** berjalan, link remote (poll menu, mirror, kirim perintah) otomatis dihentikan supaya nggak tabrakan di port yang sama. Jangan tutup aplikasi atau cabut kabel selama proses flash.

## Lisensi pihak ketiga

- [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android) (MIT), di-vendor di `android/usbserial/`
- JetBrains Mono dan Orbitron (SIL OFL), lihat `licenses/`

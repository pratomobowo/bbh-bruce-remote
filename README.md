<div align="center">

```
██████╗ ██████╗ ██╗   ██╗ ██████╗███████╗   ██████╗ ███████╗███╗   ███╗ ██████╗ ████████╗███████╗
██╔══██╗██╔══██╗██║   ██║██╔════╝██╔════╝   ██╔══██╗██╔════╝████╗ ████║██╔═══██╗╚══██╔══╝██╔════╝
██████╔╝██████╔╝██║   ██║██║     █████╗     ██████╔╝█████╗  ██╔████╔██║██║   ██║   ██║   █████╗
██╔══██╗██╔══██╗██║   ██║██║     ██╔══╝     ██╔══██╗██╔══╝  ██║╚██╔╝██║██║   ██║   ██║   ██╔══╝
██████╔╝██║  ██║╚██████╔╝╚██████╗███████╗   ██║  ██║███████╗██║ ╚═╝ ██║╚██████╔╝   ██║   ███████╗
╚═════╝ ╚═╝  ╚═╝ ╚═════╝  ╚═════╝╚══════╝   ╚═╝  ╚═╝╚══════╝╚═╝     ╚═╝ ╚═════╝    ╚═╝   ╚══════╝
```

### ⟡ flash & remote-control [Bruce](https://github.com/pr3y/Bruce) on a headless ESP32 — from your phone or your PC ⟡

![Platform](https://img.shields.io/badge/target-ESP32__classic-00F0FF?style=for-the-badge&labelColor=05070B)
![Android](https://img.shields.io/badge/android-USB__OTG-3DFF8C?style=for-the-badge&labelColor=05070B)
![Windows](https://img.shields.io/badge/windows-COM__port-FF2BD6?style=for-the-badge&labelColor=05070B)
![Kotlin](https://img.shields.io/badge/kotlin-compose-8B5CFF?style=for-the-badge&labelColor=05070B)

[![Release](https://img.shields.io/github/v/release/pratomobowo/bbh-bruce-remote?style=flat-square&color=00F0FF&labelColor=05070B&label=latest)](https://github.com/pratomobowo/bbh-bruce-remote/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/pratomobowo/bbh-bruce-remote/android.yml?style=flat-square&labelColor=05070B&label=android)](../../actions/workflows/android.yml)
[![Desktop CI](https://img.shields.io/github/actions/workflow/status/pratomobowo/bbh-bruce-remote/desktop.yml?style=flat-square&labelColor=05070B&label=windows)](../../actions/workflows/desktop.yml)
[![Firmware CI](https://img.shields.io/github/actions/workflow/status/pratomobowo/bbh-hck/firmware.yml?style=flat-square&labelColor=05070B&label=firmware)](https://github.com/pratomobowo/bbh-hck/actions/workflows/firmware.yml)

</div>

```
   ┌─ ANDROID ─────┐                                  ┌──────────────────────┐
   │  USB-OTG      │──┐                            ┌──│  Bruce headless fw   │
   └───────────────┘  │     ╔══════════════════╗  │  │  (WiFi · BLE · RF …) │
                      ├────▶║  ESP32 DevKitC V4 ║◀─┤  └──────────────────────┘
   ┌─ WINDOWS ─────┐  │     ║   WROOM-32U · 4MB ║  │
   │  COM port     │──┘     ╚══════════════════╝  └──  no screen · no buttons
   └───────────────┘            CP2102 USB·UART        → driven over serial
```

> **TL;DR** — ESP32 lu gak punya layar/tombol. Repo ini dua "remote" buat nyetirnya lewat USB: **app Android** (USB-OTG) dan **app Windows desktop** (COM port). Dua-duanya bisa **nge-flash** firmware headless [`bbh-hck`](https://github.com/pratomobowo/bbh-hck) (fork Bruce WiFi-first), dan **remote-control** semua menunya. Otak flasher + parser-nya **satu kode** (`:core`), dipake bareng dua platform.

---

## ▓▓ DARI MANA / LINEAGE

Semua ini berdiri di atas **[Bruce](https://github.com/pr3y/Bruce)** (by pr3y, GPL) — firmware pentest ESP32 serba-bisa. Yang repo ini lakuin:

- **Firmware-nya fork penuh: [`pratomobowo/bbh-hck`](https://github.com/pratomobowo/bbh-hck)** — fork Bruce 1.17 yang di-strip WiFi-first (board `hck`), headless, dan "ngomong" terstruktur ke app lewat UART: menu JSON, state feature, trace RAM, dan feed `BLESCAN`. Baud serial `460800` biar mirror layar gak lag. Repo ini = remote-nya aja (app Android + desktop), firmware dibangun di CI repo `bbh-hck`.
- **App-nya orisinil** — Android + desktop ditulis dari nol (Kotlin/Compose), bukan turunan Bruce.

> Bruce = firmware-nya (device). Repo ini = remote-nya (controller). Keduanya nyambung lewat **protokol serial**.

---

## ▓▓ YANG UDAH DIBANGUN / STACK

| Modul | Isi | Tech |
|---|---|---|
| **`android/app/`** | App Android — flash + remote, UI tema cyber neon | Kotlin · Jetpack Compose |
| **`android/desktop/`** | App Windows desktop — flash via COM port | Compose Desktop · jSerialComm |
| **`android/core/`** | 🧠 Otak bersama: protokol flasher (`EspLoader`/`Slip`/`RxQueue`) + semua parser Bruce | Pure Kotlin · 85 unit test |
| **`android/usbserial/`** | Driver USB-serial Android (vendored) | Java |
| **[`bbh-hck`](https://github.com/pratomobowo/bbh-hck)** | 🔧 Firmware headless (fork Bruce WiFi-first, board `hck`) — repo terpisah | PlatformIO · ESP32 |
| **`.github/workflows/`** | CI: build APK, installer Windows — auto-rilis | GitHub Actions |

**Kenapa ada `:core`?** Logika flashing (protokol ROM bootloader esptool) dan parser Bruce itu identik di HP maupun PC — jadi ditaruh di satu modul pure-Kotlin, dites 85x, dipake dua app. Yang beda cuma **transport** (USB-OTG vs COM port) dan **UI**.

---

## ▓▓ KEMAMPUAN / CAPABILITIES

**⚡ Flash**
- Download firmware dari **GitHub Release** terbaru, atau pilih file `.bin` sendiri.
- Masuk bootloader **otomatis** (DTR/RTS reset serentak, anti-glitch) — kalau gagal, app nunggu tombol **BOOT** persis kayak web flasher.
- Baca USB lewat **reader kontinu** (bukan polling timeout pendek yang bikin "sampah") → flash stabil.
- Flash **terkompres**, ganti baud, **verifikasi MD5**, reboot. Diagnosa jelas tiap kegagalan.

**🎮 Remote**
- Menu Bruce (`optionsJSON`) yang bisa di-tap, **D-pad** (`nav`), **mirror layar** Bruce dengan efek CRT.
- Keyboard HP buat ngetik (SSID/password) langsung, bukan nyundul tombol satu-satu.

**📡 Native BLE** (firmware cuma nge-emit serial; UI-nya native di app)
- **BLE Scan** → daftar device (nama/MAC/RSSI + bar sinyal), urut sinyal terkuat.
- **Media Cmds** → pad tombol (prev/play/next · vol · mute).
- **Presenter** → pad slide `◀ PREV · ● SEL · NEXT ▶`.
- **iBeacon** → panel status broadcast + tombol STOP *(read-only — gak ada editor UUID, sengaja)*.

---

## ▓▓ DEPLOY / CARA PAKAI

### 📱 Android
Download **`BruceRemote.apk`** dari [Release terbaru](https://github.com/pratomobowo/bbh-bruce-remote/releases/latest) → install → colok ESP32 via **USB-OTG**.

### 🖥️ Windows
Dari [Release terbaru](https://github.com/pratomobowo/bbh-bruce-remote/releases/latest):
- **`BruceRemote-windows-portable.zip`** → extract → jalanin `BruceRemote.exe` *(JRE udah bundled, gak perlu install apa-apa)*, **atau**
- **`BruceRemote-setup.msi`** → installer biasa.

> ⚠️ Windows butuh driver **CP210x VCP** (Silicon Labs). Win10/11 biasanya auto-install; kalau port gak kedetek, install manual dari situs Silicon Labs.

### 🔧 Build lokal
```bash
# Android (butuh Android SDK)
cd android && ./gradlew assembleDebug

# Windows desktop (butuh JDK 17)
cd android && ./gradlew :desktop:packageMsi        # installer
cd android && ./gradlew :desktop:runDistributable  # jalanin langsung
```
CI bikin semuanya otomatis: push ke `main` dengan bump `VERSION` → Release berisi APK + MSI + portable zip. Firmware `.bin` dirilis dari repo [`bbh-hck`](https://github.com/pratomobowo/bbh-hck) (app download default dari sana).

---

## ⚠️ FIELD NOTES / YANG PERLU DIPERHATIIN

```diff
! Flasher ini KHUSUS ESP32 klasik (WROOM-32 / 32U, flash 4 MB). Bukan S2/S3/C3.
! WROOM-32U WAJIB antena eksternal (u.FL) — tanpa itu WiFi/BT nyaris mati.
! ESP32 klasik gak punya USB native → gak ada fitur BadUSB.
+ Pakai Bruce HANYA di perangkat & jaringan milik sendiri atau yang udah diizinkan.
```

- **"Sampah" di serial monitor 115200 itu normal** — firmware jalan di `460800`, monitor biasa bakal liat karakter acak. Bukan error.
- **Saat flash, link remote otomatis dihentiin** (biar gak tabrakan di port yang sama). Jangan tutup app / cabut kabel selama flash.
- **Fitur serang Bruce berhenti sendiri** kalau firmware nerima perintah selain `nav`/`option` — jangan toggle mirror / kirim command lain pas tool jalan.

---

## ▓▓ SERIAL LINK / BAUD

| Mode | Baud | Kenapa |
|---|---|---|
| **Remote** (firmware jalan) | `460800` | Firmware `bbh-hck` bake `Serial.begin(460800)`; mirror layar gak lag. |
| **Flash** (ROM bootloader) | `115200` → naik | Selalu sync di 115200 dulu, baru naik ke baud flash (default 460800). |

---

> 📡 **Spec protokol serial (kanonik)**: [`docs/PROTOCOL.md`](docs/PROTOCOL.md) — mirror dari
> firmware [`bbh-hck`](https://github.com/pratomobowo/bbh-hck). Ubah protokol =
> update spec dua repo di PR yang sama.
## ▓▓ PINOUT (ESP32 headless, default)

| Fungsi | Pin | | Fungsi | Pin |
|---|---|---|---|---|
| I2C | SDA 21 · SCL 22 | | NRF24 | CS 33 · CE 25 |
| SPI | SCK 18 · MISO 19 · MOSI 23 | | SD card | CS 13 |
| CC1101 | CS 5 · GDO0 32 | | PN532 | CS 27 |
| IR | TX 26 · RX 35 | | RF 1-pin | TX 14 · RX 34 |
| UART/GPS | RX 16 · TX 17 | | BOOT (GPIO0) | Select |

Semua pin bisa diubah dari menu Bruce: **Config › Set Device pins**. UART0 (GPIO1/3) dipakai buat link USB ke app.

---

## ▓▓ DIAGNOSTICS / TROUBLESHOOTING

<details>
<summary><b>⟡ Buka tabel gejala → tindakan</b></summary>

| Gejala / pesan | Artinya | Tindakan |
|---|---|---|
| Flash berhenti di **CONNECT**, muncul **"TAHAN TOMBOL BOOT"** | Auto-reset DTR/RTS gagal di kombinasi ini | Tahan **BOOT** sampai log "Sync OK". Kalau 5 dtk belum nyambung, sambil BOOT ditahan pencet **EN** sekali |
| **"boot normal (boot:0x13)"** | ESP ter-reset tapi BOOT gak tertahan | Tahan **BOOT** saat CONNECT, atau nyalakan **BOOT manual** di Flash |
| **"sudah masuk mode download tapi tidak membalas"** | Data dari device gak sampai ke ESP | Ganti kabel data / adaptor OTG |
| **"terus mengirim data tapi tidak pernah masuk bootloader"** | Reset gak sampai ke chip | Tahan **BOOT** lalu pencet **EN**; gagal → cabut ESP 10 dtk, colok lagi |
| **"Tidak ada data sama sekali dari ESP"** | Kabel charge-only / OTG bermasalah | Pakai kabel data, cek adaptor OTG |
| **"Firmware ini untuk chip lain..."** | `.bin` bukan buat ESP32 klasik | Pakai file ESP32 yang bener; override cuma kalau yakin |
| Banner **"ESP32 tidak membalas"** di Remote | Firmware crash / kabel longgar / baud beda | Cabut-colok → Connect ulang; cek daya/antena/kabel |
| Serangan WiFi "jalan" tapi SSID gak muncul | Biasanya antena | Pasang antena u.FL; scan deket (~1 m), Lokasi nyala |
| Mirror lag / kepotong | Bandwidth serial | Pakai firmware baud 460800 (rilis terbaru), atau matiin mirror |
| Flash berhenti pas HP sleep | Bus USB mati | App nahan layar nyala saat flash; jangan pindah/tutup app |

</details>

---

## ▓▓ LICENSE / CREDITS

- **[Bruce](https://github.com/pr3y/Bruce)** (pr3y) — firmware yang di-remote. GPL. Fork-nya: [`bbh-hck`](https://github.com/pratomobowo/bbh-hck).
- [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android) (MIT) — vendored di `android/usbserial/`.
- [jSerialComm](https://github.com/Fazecast/jSerialComm) — transport COM port desktop.
- JetBrains Mono & Orbitron (SIL OFL) — lihat `licenses/`.

<div align="center">

`// built for tinkering on hardware you own //`

</div>

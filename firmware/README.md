# Bruce ESP32 headless

> **Source of truth firmware sekarang: [`pratomobowo/bbh-wifi-shark`](https://github.com/pratomobowo/bbh-wifi-shark)**
> (fork Bruce 1.17, WiFi-first, board `wifi-shark`). Overlay `esp32-headless` di bawah ini =
> jalur legacy; protokol serial dua sisi terdokumentasi di [`docs/PROTOCOL.md`](../docs/PROTOCOL.md).

`boards/esp32-headless/` is copied into a checkout of [Bruce](https://github.com/pr3y/Bruce)
at the commit in `BRUCE_REF`, then built with `pio run -e esp32-headless`.
The output `Bruce-esp32-headless.bin` is a merged image (bootloader + partitions + app)
that is flashed at offset `0x0`.

To build another Bruce version, run the "Firmware" workflow manually with `bruce_ref`
set to a commit, branch, or tag, or update `BRUCE_REF`.

# Bruce ESP32 headless

`boards/esp32-headless/` is copied into a checkout of [Bruce](https://github.com/pr3y/Bruce)
at the commit in `BRUCE_REF`, then built with `pio run -e esp32-headless`.
The output `Bruce-esp32-headless.bin` is a merged image (bootloader + partitions + app)
that is flashed at offset `0x0`.

To build another Bruce version, run the "Firmware" workflow manually with `bruce_ref`
set to a commit, branch, or tag, or update `BRUCE_REF`.

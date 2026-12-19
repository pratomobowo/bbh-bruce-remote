#!/usr/bin/env python3
"""Applies Bruce Remote's firmware patches to a pr3y/Bruce checkout.

Run from the Bruce source root (CI does `cd bruce && python ../firmware/patches/apply.py`).
Every edit asserts its anchor is present exactly once, so if upstream moves a line the build
fails loudly instead of silently producing wrong firmware. Patches are additive and designed to
be safe on the real board: they only report extra state over serial, never change menu behaviour.
"""
import sys

def edit(path, old, new, count=1):
    with open(path, encoding="utf-8") as f:
        s = f.read()
    n = s.count(old)
    if n != count:
        sys.exit(f"[patch] anchor in {path} found {n}x, expected {count}: {old[:60]!r}")
    with open(path, "w", encoding="utf-8") as f:
        f.write(s.replace(old, new))
    print(f"[patch] {path}: ok")

# --- Patch 1: menu_visible flag ------------------------------------------------
# A single bool set true while a menu (loopOptions) is on screen, false inside a running
# feature. Lets the remote tell "in a menu" from "running a feature" instead of guessing from
# an empty option list. One volatile bool, so no new cross-task data race.

edit("include/globals.h",
     "extern volatile uint8_t menuOptionType; // updates when drawing loopoptions, to send to remote controller\n",
     "extern volatile uint8_t menuOptionType; // updates when drawing loopoptions, to send to remote controller\n"
     "extern volatile bool menuActive; // true while a loopOptions menu is on screen (for the remote app)\n")

edit("src/main.cpp",
     "volatile uint8_t menuOptionType = 0;\n",
     "volatile uint8_t menuOptionType = 0;\nvolatile bool menuActive = false;\n")

# Set true on every menu redraw (handles nested menus: the outer menu re-asserts it when it
# redraws after a submenu returns).
edit("src/core/display.cpp",
     "            menuOptionType = menuType; // updates menutype to the remote controller\n"
     "            menuOptionLabel = subText;\n",
     "            menuOptionType = menuType; // updates menutype to the remote controller\n"
     "            menuOptionLabel = subText;\n"
     "            menuActive = true;\n")

# Clear it when the menu loop exits (the feature the chosen option launches runs after this).
edit("src/core/display.cpp",
     "    RotaryNetSteps = 0; // reset rotary steps to avoid unexpected jumps in the next menu\n"
     "    touchZoneOutsideFooterEnabled = prevTouchZoneOutsideFooterEnabled;\n"
     "    return index;\n",
     "    RotaryNetSteps = 0; // reset rotary steps to avoid unexpected jumps in the next menu\n"
     "    touchZoneOutsideFooterEnabled = prevTouchZoneOutsideFooterEnabled;\n"
     "    menuActive = false;\n"
     "    return index;\n")

edit("src/core/utils.cpp",
     'response += "], \\"active\\":" + String(sel) + "}";',
     'response += "], \\"active\\":" + String(sel) + ",\\"menu_visible\\":" + (menuActive ? "true" : "false") + "}";')

print("[patch] all patches applied")

# --- Patch 2: phone keyboard for text entry ------------------------------------
# Bruce's on-screen keyboard is the only way to enter text (WiFi passwords, SSIDs...),
# which on a headless board means nudging a cursor key-by-key. This lets the remote app
# send the whole string at once and submit it, and tells the app when a keyboard is open.
#
# keyboard() returns the typed string, or "\x1B" (ESC) when cancelled; callers rely on that.
# The injection sets current_text and breaks out of the input loop, so it returns through the
# normal path and every caller keeps working. Serial writes the string then raises serialKbReady;
# the keyboard task clears the flag before reading, so the string is stable when read.

edit("include/globals.h",
     "extern volatile int forceMenuOption;\n",
     "extern volatile int forceMenuOption;\n"
     "// Phone-keyboard bridge: the remote app fills these to drive Bruce's on-screen keyboard.\n"
     "extern volatile bool keyboardActive;   // a text keyboard is currently on screen\n"
     "extern String keyboardTitle;           // its prompt (e.g. \"Network Password:\")\n"
     "extern volatile int keyboardMaxSize;   // max characters it accepts\n"
     "extern volatile bool keyboardMask;     // true for password fields\n"
     "extern String serialKbText;            // text injected from the app\n"
     "extern volatile bool serialKbReady;    // set last; consumed by the keyboard loop\n"
     "extern volatile bool serialKbCancel;   // inject means cancel (return ESC)\n")

edit("src/main.cpp",
     "volatile int forceMenuOption = -1;\n",
     "volatile int forceMenuOption = -1;\n"
     "volatile bool keyboardActive = false;\n"
     "String keyboardTitle = \"\";\n"
     "volatile int keyboardMaxSize = 0;\n"
     "volatile bool keyboardMask = false;\n"
     "String serialKbText = \"\";\n"
     "volatile bool serialKbReady = false;\n"
     "volatile bool serialKbCancel = false;\n")

# Announce the keyboard when it opens (and clear any stale injection).
edit("src/core/mykeyboard.cpp",
     "    resetTftDisplay();\n    touchPoint.Clear();\n\n    /* SUPPORT VARIABLES */\n",
     "    resetTftDisplay();\n    touchPoint.Clear();\n\n"
     "    keyboardActive = true;\n"
     "    keyboardTitle = textbox_title;\n"
     "    keyboardMaxSize = max_size;\n"
     "    keyboardMask = mask_input;\n"
     "    serialKbReady = false;\n\n"
     "    /* SUPPORT VARIABLES */\n")

# Consume an injected string at the top of the input loop and finish like a normal OK/Cancel.
edit("src/core/mykeyboard.cpp",
     "    while (1) {\n        if (redraw) {\n",
     "    while (1) {\n"
     "        if (serialKbReady) {\n"
     "            serialKbReady = false;\n"
     "            if (serialKbCancel) {\n"
     "                current_text = \"\\x1B\"; // ASCII ESC: caller treats as cancelled\n"
     "            } else {\n"
     "                current_text = serialKbText;\n"
     "                if ((int)current_text.length() > max_size)\n"
     "                    current_text = current_text.substring(0, max_size);\n"
     "            }\n"
     "            break;\n"
     "        }\n"
     "        if (redraw) {\n")

edit("src/core/mykeyboard.cpp",
     "    // Resets screen when finished writing\n    tft.fillScreen(bruceConfig.bgColor);\n",
     "    keyboardActive = false;\n\n"
     "    // Resets screen when finished writing\n    tft.fillScreen(bruceConfig.bgColor);\n")

# Intercept "kb send <text>" / "kb cancel" before the CLI parses it, so it neither runs through
# the command parser nor triggers backToMenu() (which would close the keyboard we are feeding).
edit("src/core/serialcmds.cpp",
     '    String cmd_str = serialDevice->readStringUntil(\'\\n\');\n'
     '    Serial.println("COMMAND: " + cmd_str);\n'
     '    serialCli.parse(cmd_str);\n',
     '    String cmd_str = serialDevice->readStringUntil(\'\\n\');\n'
     '    Serial.println("COMMAND: " + cmd_str);\n'
     '    {\n'
     '        String _kb = cmd_str;\n'
     '        while (_kb.endsWith("\\r") || _kb.endsWith("\\n")) _kb.remove(_kb.length() - 1);\n'
     '        if (_kb == "kb cancel") {\n'
     '            serialKbText = ""; serialKbCancel = true; serialKbReady = true;\n'
     '            serialDevice->print("# ");\n'
     '            return;\n'
     '        } else if (_kb.startsWith("kb send ")) {\n'
     '            serialKbText = _kb.substring(8); serialKbCancel = false; serialKbReady = true;\n'
     '            serialDevice->print("# ");\n'
     '            return;\n'
     '        } else if (_kb == "kb send") {\n'
     '            serialKbText = ""; serialKbCancel = false; serialKbReady = true;\n'
     '            serialDevice->print("# ");\n'
     '            return;\n'
     '        }\n'
     '    }\n'
     '    serialCli.parse(cmd_str);\n')

# Add the keyboard state to optionsJSON (anchors on Patch 1's menu_visible output).
edit("src/core/utils.cpp",
     'response += "], \\"active\\":" + String(sel) + ",\\"menu_visible\\":" + (menuActive ? "true" : "false") + "}";',
     'response += "], \\"active\\":" + String(sel) + ",\\"menu_visible\\":" + (menuActive ? "true" : "false");\n'
     '    if (keyboardActive) {\n'
     '        response += ",\\"keyboard\\":{\\"active\\":true,\\"mask\\":" + String(keyboardMask ? "true" : "false") +\n'
     '                    ",\\"max\\":" + String(keyboardMaxSize) + ",\\"title\\":\\"" + keyboardTitle + "\\"}";\n'
     '    }\n'
     '    response += "}";')

print("[patch] keyboard patches applied")

# --- Patch 3: report features accurately + RAM tracing ---------------------------------
# loopOptions() runs the chosen option *inside* its own loop, so while a feature runs the menu
# that launched it still counts as "visible". Features that draw their own lists (e.g. BLE Spam)
# then looked to the app like the parent menu, with stale entries the user could tap. Clear the
# flag when a feature takes over; the next menu redraw sets it again.
#
# A selection sent while a feature ran used to stay queued and fire as soon as the user went
# back to the menu (a "random jump"). Bruce's own wifite/rf_scan already drop it; do the same
# for every feature.
#
# RAM_LOG prints a [RAMLOG] line (Bruce's platformio.ini enables ENABLE_RAM_LOGGING for every
# build): heap and the largest DMA block, which BLE needs 48 KB of on boards without PSRAM.
# Logging it at each feature start shows how much is left when BLE is opened.

edit("src/core/display.cpp",
     '#include "display.h"\n',
     '#include "display.h"\n#include "core/ram_profile.h"\n')

edit("src/core/display.cpp",
     '            Serial.println("Selected: " + String(options[chosen].label));\n'
     '            options[chosen].operation();\n'
     '            break;\n',
     '            Serial.println("Selected: " + String(options[chosen].label));\n'
     '            menuActive = false; // the feature (or its own list) owns the screen now\n'
     '            RAM_LOG("feature-start");\n'
     '            options[chosen].operation();\n'
     '            forceMenuOption = -1; // drop a selection sent while the feature ran\n'
     '            break;\n')

print("[patch] feature-state patches applied")

# --- Patch 4: structured BLE scan feed -----------------------------------------
# ble_scan() already builds a loopOptions menu whose labels are each device's name-or-address,
# so the remote sees a list but loses the MAC, RSSI and nameless entries. Emit one tab-delimited
# line per device (and start/end markers) so the app can show a real device list. Serial only;
# the on-device scan and menu are untouched.

edit("src/modules/ble/ble_common.cpp",
     '    displayTextLine("Scanning..");\n',
     '    displayTextLine("Scanning..");\n'
     '    Serial.println("BLESCAN start");\n')

edit("src/modules/ble/ble_common.cpp",
     '            bt_signal = String(advertisedDevice->getRSSI());\n',
     '            bt_signal = String(advertisedDevice->getRSSI());\n'
     '            {\n'
     '                String bscanName = advertisedDevice->getName().c_str();\n'
     '                bscanName.replace("\\t", " ");\n'
     '                bscanName.replace("\\r", " ");\n'
     '                bscanName.replace("\\n", " ");\n'
     '                Serial.print("BLESCAN dev\\t");\n'
     '                Serial.print(bt_signal);\n'
     '                Serial.print("\\t");\n'
     '                Serial.print(bt_address);\n'
     '                Serial.print("\\t");\n'
     '                Serial.println(bscanName);\n'
     '            }\n')

edit("src/modules/ble/ble_common.cpp",
     '        if (options.size() >= MAX_DISPLAY_DEVICES) { options.emplace_back("... and more devices", nullptr); }\n',
     '        if (options.size() >= MAX_DISPLAY_DEVICES) { options.emplace_back("... and more devices", nullptr); }\n'
     '        Serial.print("BLESCAN end ");\n'
     '        Serial.println(processedCount);\n')

print("[patch] ble-scan feed patch applied")

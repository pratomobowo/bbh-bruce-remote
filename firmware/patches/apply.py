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

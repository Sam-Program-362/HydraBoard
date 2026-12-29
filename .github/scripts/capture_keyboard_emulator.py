#!/usr/bin/env python3
"""Installs HydraBoard APK, enables/sets the IME, verifies mInputShown=true, and captures real keyboard screenshots."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

OUT = Path("/tmp/emulator-screenshots")
OUT.mkdir(parents=True, exist_ok=True)


def adb(*args, check=True):
    return subprocess.run(["adb", *args], check=check, capture_output=True, text=True)


def shot(name: str) -> None:
    p = OUT / name
    with p.open("wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, check=True)
    print(f"Captured {name} ({p.stat().st_size} bytes)", flush=True)


def dump_ui(save_name: str | None = None):
    adb("shell", "rm", "-f", "/sdcard/ui.xml", check=False)
    res = adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", check=False)
    if "ERROR" in (res.stdout + res.stderr) or not adb("shell", "ls", "/sdcard/ui.xml", check=False).stdout.strip():
        res2 = adb("shell", "uiautomator", "dump", "--compressed", "/sdcard/ui.xml", check=False)
        diag = f"dump: {res.stdout.strip()} | {res.stderr.strip()}\ncompressed: {res2.stdout.strip()} | {res2.stderr.strip()}"
        print(f"uiautomator warning: {diag}", flush=True)
    raw = adb("shell", "cat", "/sdcard/ui.xml", check=False).stdout
    if save_name and raw.strip():
        (OUT / save_name).write_text(raw, encoding="utf-8")
        print(f"Saved UI XML: {save_name} ({len(raw)} chars)", flush=True)
    try:
        return ET.fromstring(raw)
    except Exception:
        return None


def parse_bounds(b):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b or "")
    if not m:
        return None
    x1, y1, x2, y2 = map(int, m.groups())
    return ((x1 + x2) // 2, (y1 + y2) // 2)


def tap_match(root, predicates) -> bool:
    if root is None:
        return False
    for pred in predicates:
        for node in root.iter("node"):
            if pred(node.attrib):
                pt = parse_bounds(node.attrib.get("bounds"))
                if pt:
                    print(
                        f"UI tap ({pt[0]}, {pt[1]}) class={node.attrib.get('class')!r} "
                        f"desc={node.attrib.get('content-desc')!r} text={node.attrib.get('text')!r}",
                        flush=True,
                    )
                    adb("shell", "input", "tap", str(pt[0]), str(pt[1]))
                    return True
    return False


def tap_norm(w: int, h: int, nx: float, ny: float, label: str) -> None:
    x, y = int(round(w * nx)), int(round(h * ny))
    print(f"Fallback tap [{label}] ({x}, {y}) [norm=({nx:.3f}, {ny:.3f})]", flush=True)
    adb("shell", "input", "tap", str(x), str(y))


def is_ime_shown() -> bool:
    out = adb("shell", "dumpsys", "input_method", check=False).stdout
    return "mInputShown=true" in out


def wait_for_ime_shown(timeout_s: float = 8.0) -> bool:
    deadline = time.time() + timeout_s
    while time.time() < deadline:
        if is_ime_shown():
            time.sleep(1.5)
            return True
        time.sleep(0.5)
    return False


def screen_size():
    out = adb("shell", "wm", "size").stdout
    m = re.search(r"(\d+)x(\d+)", out)
    return (int(m.group(1)), int(m.group(2))) if m else (1080, 2400)


def focus_test_field_and_wait(w: int, h: int) -> bool:
    field_predicates = [
        lambda a: a.get("class") == "android.widget.EditText",
        lambda a: "test typing here" in (a.get("text", "") + " " + a.get("content-desc", "")).lower(),
        lambda a: "tap to test" in (a.get("text", "") + " " + a.get("content-desc", "")).lower(),
    ]
    fallback_ys = [0.255, 0.340, 0.420, 0.210]

    for attempt in range(1, 6):
        root = dump_ui(save_name="ui_settings.xml" if attempt == 1 else f"ui_settings_retry_{attempt}.xml")
        matched = tap_match(root, field_predicates)
        if not matched:
            ny = fallback_ys[(attempt - 1) % len(fallback_ys)]
            tap_norm(w, h, 0.500, ny, f"test_typing_field_attempt_{attempt}")

        if wait_for_ime_shown(timeout_s=6.0):
            print(f"IME shown confirmed on attempt {attempt}", flush=True)
            return True

        print(f"Attempt {attempt}: mInputShown=true not yet detected", flush=True)
        time.sleep(1.0)

    # Save diagnostic snapshot if IME never opened
    ime_dump = adb("shell", "dumpsys", "input_method", check=False).stdout
    (OUT / "ime_dumpsys.txt").write_text(ime_dump, encoding="utf-8")
    shot("00_failed_to_open_ime.png")
    return False


def main():
    adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")

    # Wait for Android InputMethodManagerService to index HydraBoard after install
    ime_id = "com.hydraboard.ime/.service.HydraInputMethodService"
    for _ in range(20):
        listed = adb("shell", "ime", "list", "-a", "-s", check=False).stdout
        for line in listed.splitlines():
            if "com.hydraboard.ime" in line:
                ime_id = line.strip()
                break
        else:
            time.sleep(1)
            continue
        break

    adb("shell", "ime", "enable", ime_id)
    adb("shell", "ime", "set", ime_id)
    enabled = adb("shell", "ime", "list", "-s", check=False).stdout
    (OUT / "enabled_imes.txt").write_text(enabled, encoding="utf-8")
    print(f"Active IME: {ime_id}", flush=True)

    w, h = screen_size()
    print(f"Screen size: {w}x{h}", flush=True)

    # Launch SettingsActivity in Soft Dark (default)
    adb("shell", "cmd", "uimode", "night", "yes", check=False)
    adb("shell", "am", "start", "-W", "-n", "com.hydraboard.ime/.ui.settings.SettingsActivity")
    time.sleep(3.5)

    # Retry focusing "Test typing here" until mInputShown=true is verified
    if not focus_test_field_and_wait(w, h):
        print("ERROR: HydraBoard keyboard did not report mInputShown=true; aborting Emoji/Kaomoji taps.", flush=True)
        sys.exit(1)

    shot("01_keyboard_qwerty_dark.png")

    # Open the 9-column Emoji panel via bottom-row Emoji key.
    # bottomSpaceRow weights: ?123(1.45) + ,(0.95) + emoji(1.0) + space(4.2) + .(0.95) + enter(1.45) = 10.0
    # Emoji center: (1.45 + 0.95 + 0.50) / 10.0 = 0.290
    root = dump_ui()
    opened_emoji = tap_match(root, [
        lambda a: "emoji" in a.get("content-desc", "").lower(),
    ])
    if not opened_emoji:
        tap_norm(w, h, 0.290, 0.906, "emoji_key_dark")
    time.sleep(2.0)
    shot("02_keyboard_emoji_dark.png")

    # Switch to the 4-column transparent :-) Kaomoji tab on HydraEmojiPanel bottom bar.
    # Layout: ABC(~52dp) | SpaceEvenly[EMOJI, GIF, Sticker, :-)] | Backspace(44dp)
    root = dump_ui()
    opened_kaomoji = tap_match(root, [
        lambda a: a.get("content-desc", "").lower() == "kaomoji",
        lambda a: a.get("text", "") == ":-)",
    ])
    if not opened_kaomoji:
        tap_norm(w, h, 0.780, 0.911, "kaomoji_tab_dark")
    time.sleep(2.0)
    shot("03_keyboard_kaomoji_dark.png")

    # Tap Search icon to show the in-keyboard search bar above QWERTY
    root = dump_ui()
    opened_search = tap_match(root, [
        lambda a: "search kaomoji" in a.get("content-desc", "").lower(),
        lambda a: "search emojis" in a.get("content-desc", "").lower(),
    ])
    if opened_search:
        time.sleep(1.2)
        shot("04_keyboard_inline_search_dark.png")
        tap_match(dump_ui(), [lambda a: "close search" in a.get("content-desc", "").lower()])
        time.sleep(0.8)

    # Return to QWERTY, tap Soft Light in Settings, and capture light-theme keyboard + Emoji grid
    returned_abc = tap_match(dump_ui(), [
        lambda a: "back to letters" in a.get("content-desc", "").lower(),
        lambda a: a.get("text") == "ABC",
    ])
    if not returned_abc:
        tap_norm(w, h, 0.080, 0.911, "abc_back_to_qwerty")
    time.sleep(1.2)

    root = dump_ui()
    switched_light = tap_match(root, [
        lambda a: "Soft Light" in a.get("text", ""),
        lambda a: "Soft Light" in a.get("content-desc", ""),
    ])
    if switched_light:
        time.sleep(2.0)
        shot("05_keyboard_qwerty_light.png")
        opened_emoji_light = tap_match(dump_ui(), [
            lambda a: "emoji" in a.get("content-desc", "").lower(),
        ])
        if not opened_emoji_light:
            tap_norm(w, h, 0.290, 0.906, "emoji_key_light")
        time.sleep(2.0)
        shot("06_keyboard_emoji_light.png")


if __name__ == "__main__":
    main()

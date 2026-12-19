#!/usr/bin/env python3
"""Deterministic procedural PNG poster & theme generator for examples/mcu-doomsday."""

import json
import math
import os
import struct
import zlib

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
IMG_DIR = os.path.join(ROOT, "assets", "img")
THEME_DIR = os.path.join(ROOT, "themes")

W, H = 320, 180


def write_png(path: str, rgb_bytes: bytearray) -> None:
    def chunk(tag: bytes, data: bytes) -> bytes:
        return (
            struct.pack(">I", len(data))
            + tag
            + data
            + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)
        )

    rows = []
    stride = W * 3
    for y in range(H):
        rows.append(b"\x00" + bytes(rgb_bytes[y * stride : (y + 1) * stride]))
    ihdr = struct.pack(">IIBBBBB", W, H, 8, 2, 0, 0, 0)
    idat = zlib.compress(b"".join(rows), 9)
    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", ihdr) + chunk(b"IDAT", idat) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


def clamp(v: float) -> int:
    return 0 if v < 0 else (255 if v > 255 else int(v))


def lerp(a: int, b: int, t: float) -> int:
    return clamp(a + (b - a) * t)


def render_card(kind: str, bg1, bg2, accent1, accent2) -> bytearray:
    buf = bytearray(W * H * 3)
    cx, cy = W / 2.0, H / 2.0
    for y in range(H):
        ty = y / float(H - 1)
        for x in range(W):
            tx = x / float(W - 1)
            r = lerp(bg1[0], bg2[0], ty)
            g = lerp(bg1[1], bg2[1], ty)
            b = lerp(bg1[2], bg2[2], ty)

            dx, dy = x - cx, y - cy
            dist = math.hypot(dx, dy)

            if kind == "rings":
                if abs(dist - 36) < 2.5 or abs(dist - 58) < 2.0 or dist < 14:
                    r, g, b = accent1
                elif abs(dx) < 1.5 or abs(dy) < 1.5:
                    r, g, b = accent2
            elif kind == "waves":
                wave = math.sin(dist * 0.22)
                if wave > 0.72:
                    r, g, b = accent1
                elif wave < -0.78:
                    r, g, b = accent2
            elif kind == "noir":
                if (x + y * 2) % 29 == 0 or abs(y - H * 0.72) < 2:
                    r, g, b = accent1
                elif x in (18, 22, W - 19, W - 23):
                    r, g, b = accent2
            elif kind == "hex":
                if y % 12 < 2:
                    r, g, b = lerp(r, accent2[0], 0.35), lerp(g, accent2[1], 0.35), lerp(b, accent2[2], 0.35)
                if abs(abs(dx) + abs(dy) * 0.6 - 52) < 2.2:
                    r, g, b = accent1
            elif kind == "branches":
                branch = abs(dy - math.sin(tx * 6.0) * 32.0)
                if branch < 2.2 or abs(dy) < 1.5:
                    r, g, b = accent1
                elif abs(dy + math.cos(tx * 5.0) * 26.0) < 1.8:
                    r, g, b = accent2
            elif kind == "slash":
                if abs((x - cx) - (y - cy) * 1.4) < 5 or abs((x - cx) + (y - cy) * 1.4) < 5:
                    r, g, b = accent1
                elif abs(dx + 14) < 2 or abs(dx) < 2 or abs(dx - 14) < 2:
                    if abs(dy) < 54:
                        r, g, b = accent2
            elif kind == "orbit":
                e1 = ((dx * 0.8 + dy * 0.6) / 68.0) ** 2 + ((-dx * 0.6 + dy * 0.8) / 24.0) ** 2
                e2 = ((dx * 0.8 - dy * 0.6) / 68.0) ** 2 + ((dx * 0.6 + dy * 0.8) / 24.0) ** 2
                if abs(e1 - 1.0) < 0.08 or abs(e2 - 1.0) < 0.08 or dist < 12:
                    r, g, b = accent1
                elif (x % 32 == 0) and (y % 32 == 0):
                    r, g, b = accent2
            elif kind == "monolith":
                if abs(dx) < 28 and abs(dy) < 62:
                    r, g, b = accent2
                    if abs(dx) > 24 or abs(dy) > 58:
                        r, g, b = accent1
                elif abs(dist - 74) < 2.0:
                    r, g, b = accent1
            elif kind == "tva":
                if x % 24 == 0 or y % 24 == 0:
                    r, g, b = accent2
                if abs(dy - math.sin(tx * 10.0) * 18.0) < 2.5:
                    r, g, b = accent1

            # Subtle outer frame
            if x < 3 or x >= W - 3 or y < 3 or y >= H - 3:
                r, g, b = accent1

            idx = (y * W + x) * 3
            buf[idx] = r
            buf[idx + 1] = g
            buf[idx + 2] = b
    return buf


def main() -> None:
    os.makedirs(IMG_DIR, exist_ok=True)
    os.makedirs(THEME_DIR, exist_ok=True)

    cards = {
        "cover_multiverse.png": ("branches", (12, 18, 22), (24, 38, 34), (80, 220, 150), (235, 190, 90)),
        "card_iron_man.png": ("rings", (28, 12, 12), (48, 20, 14), (95, 225, 255), (235, 175, 55)),
        "card_hulk.png": ("waves", (10, 28, 16), (22, 48, 26), (90, 235, 115), (160, 110, 220)),
        "card_daredevil.png": ("noir", (16, 16, 20), (28, 22, 26), (205, 45, 55), (130, 140, 155)),
        "card_wandavision.png": ("hex", (26, 14, 30), (42, 18, 44), (240, 75, 150), (165, 110, 230)),
        "card_loki.png": ("branches", (12, 28, 20), (22, 42, 28), (225, 185, 65), (70, 200, 120)),
        "card_agatha.png": ("waves", (20, 12, 34), (34, 18, 52), (180, 110, 255), (105, 215, 160)),
        "card_deadpool_wolverine.png": ("slash", (26, 12, 14), (34, 24, 12), (220, 40, 50), (245, 205, 45)),
        "card_fantastic_4.png": ("orbit", (14, 34, 62), (22, 54, 92), (235, 245, 255), (110, 200, 255)),
        "card_doomsday.png": ("monolith", (12, 20, 18), (20, 32, 28), (85, 230, 145), (52, 74, 66)),
        "spoiler_post_credit_1.png": ("monolith", (10, 12, 14), (18, 24, 20), (245, 195, 70), (40, 95, 65)),
        "spoiler_tva.png": ("tva", (24, 18, 10), (36, 26, 14), (245, 165, 50), (90, 65, 35)),
    }

    for fname, spec in cards.items():
        write_png(os.path.join(IMG_DIR, fname), render_card(*spec))

    themes = {
        "tech_cyan": {
            "id": "tech_cyan",
            "palette": {
                "background": "#0E1722",
                "text": "#E6F4FA",
                "accent": "#38BDF8",
                "audio_bar": "#172536",
                "border": "#0284C7",
            },
            "font_family": "sans",
            "fallback_style": "night",
        },
        "street_noir": {
            "id": "street_noir",
            "palette": {
                "background": "#16161A",
                "text": "#EAEAEA",
                "accent": "#D63846",
                "audio_bar": "#24242B",
                "border": "#6B2737",
            },
            "font_family": "serif",
            "fallback_style": "night",
        },
        "mystic_emerald": {
            "id": "mystic_emerald",
            "palette": {
                "background": "#0F1D18",
                "text": "#E5F2EC",
                "accent": "#4ADE80",
                "audio_bar": "#192E26",
                "border": "#16A34A",
            },
            "font_family": "serif",
            "fallback_style": "night",
        },
        "retro_60s": {
            "id": "retro_60s",
            "palette": {
                "background": "#F2EFE7",
                "text": "#18293D",
                "accent": "#2563EB",
                "audio_bar": "#E0E8F5",
                "border": "#60A5FA",
            },
            "font_family": "sans",
            "fallback_style": "paper",
        },
    }

    for tid, data in themes.items():
        with open(os.path.join(THEME_DIR, f"{tid}.json"), "w", encoding="utf-8") as f:
            json.dump(data, f, indent=2, ensure_ascii=False)
            f.write("\n")

    print(f"generated {len(cards)} images and {len(themes)} themes")


if __name__ == "__main__":
    main()

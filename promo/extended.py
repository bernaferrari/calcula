# /// script
# requires-python = ">=3.11"
# dependencies = ["skia-python==144.1", "numpy", "pillow"]
# ///
"""Render two eight-second inserts and join them with the original film."""

import sys
import subprocess
from pathlib import Path
from functools import lru_cache
from math import sin
import skia as s
from PIL import Image
from film import (
    c,
    surface,
    navy,
    mint,
    cream,
    gold,
    lav,
    box,
    stroke,
    circle,
    local,
    headline,
    burst,
    paint,
    pop,
    out,
    ease,
    sample,
    FPS,
)
from score import score


@lru_cache(None)
def shot(name):
    return s.Image.open("screens/" + name + ".png").makeRasterImage()


def draw(name, y=0, alpha=1):
    c.drawImage(shot(name), 0, y, sample, paint(cream, alpha))


def device(y, z, h, top):
    local(540, y, z)
    c.translate(-540, 0)
    box(540, h / 2 + 14, 1115, h + 35, 89, navy, 0.18)
    box(540, h / 2, 1104, h + 24, 82, 0xFF101127)
    c.clipRRect(s.RRect.MakeRectXY(s.Rect.MakeWH(1080, h), 72, 72), True)
    c.translate(0, -top)


def touch(x, y, q):
    if 0 <= q < 0.53:
        r = out(q / 0.53)
        a = 1 - ease((q - 0.14) / 0.39)
        c.drawCircle(x, y, 40 + 78 * r, stroke(navy, 11, a))
        c.drawCircle(x, y, 40 + 78 * r, stroke(gold, 7, a))
        circle(x, y, 36, navy, 0.72 * a)
        circle(x, y, 30, gold, 0.9 * a)


def math_scene(t):
    c.clear(mint)
    if t < 2.5:
        headline("Just 0.3.", 241, 177, navy, t + 0.07)
        for j in range(10):
            u = out((t - 0.08 - 0.037 * j) / 0.42)
            box(144 + 88 * j, 560 + 50 * (1 - u), 72, 184, 34, navy, 0.12 * u)
            if j < 3:
                v = pop((t - [0.46, 0.82, 0.94][j]) / 0.38)
                if v > 0:
                    box(144 + 88 * j, 560, 72, 184 * v, 34, navy)
        device(754 + 80 * (1 - out(t / 0.6)), 0.765 + 0.009 * sin(2 * t), 1660, 566)
        draw("decimal")
        box(540, 638, 1080, 140, 0, 0xFFFAF8FF)
        box(540, 992, 1080, 131, 0, 0xFFFAF8FF, 1 - out((t - 0.96) / 0.31))
        c.restore()
        return

    # Stay with the same calculation. The only gesture changes its representation.
    q = t - 2.5
    if q < 2.0:
        headline("1 ÷ 3", 220, 180, navy, q + 0.12)
        headline("The 3s repeat.", 418, 115, navy, q - 0.17)
    else:
        headline("Tap for the", 225, 132, navy, q - 1.93)
        headline("exact fraction.", 381, 129, navy, q - 2.02)
    device(600 + 154 * (1 - ease(q / 0.6)), 0.765 + 0.14 * ease(q / 0.62), 1750, 535)
    draw("repeating")
    # A single outline guides the eye to the fraction button before the tap.
    highlight = ease((q - 1.95) / 0.38) * (1 - ease((q - 3.08) / 0.19))
    c.drawRoundRect(
        s.Rect.MakeXYWH(817, 922, 202, 112), 56, 56, stroke(navy, 7, highlight)
    )
    if q >= 3.12:
        box(540, 814, 1080, 558, 0, 0xFFFAF8FF, ease((q - 3.12) / 0.105))
        draw("one-third", 0, ease((q - 3.225) / 0.15))
    touch(914, 977, q - 3.03)
    c.restore()


def settings(t):
    c.clear(lav)
    # Scroll through continuous content, with a fixed app bar.
    scroll = ease((t - 4.15) / 0.92)
    if t < 4.6:
        headline("Make it yours.", 234, 134, navy, t + 0.15)
    else:
        headline("Down to the", 151, 119, navy, t - 4.48)
        headline("last detail.", 284, 121, navy, t - 4.53)
    scale = 0.845 + 0.055 * ease(t / 2.8) - 0.092 * scroll
    device(452 - 60 * out(t / 0.8) + 20 * scroll, scale, 2080, 112)
    draw("system")
    for name, at, x, y in [
        ("amber", 1.25, 295, 896),
        ("vivid", 2.5, 660, 1170),
        ("night", 3.75, 875, 515),
    ]:
        if t >= at:
            c.save()
            r = 1880 * ease((t - at) / 0.55)
            path = s.Path()
            path.addCircle(x, y, r)
            c.clipPath(path, True)
            draw(name)
            c.restore()
            touch(x, y, t - at - 0.105)
    if scroll > 0:
        c.save()
        c.clipRect(s.Rect.MakeXYWH(0, 275, 1080, 1917))
        c.translate(0, -(2119 + 205 * ease((t - 6.03) / 0.74)) * scroll)
        draw("night")
        c.save()
        c.clipRect(s.Rect.MakeXYWH(0, 1860, 1080, 2600))
        draw("bridge", 1159)
        c.clipRect(s.Rect.MakeXYWH(0, 2600, 1080, 1840))
        draw("numbers", 2119)
        draw("four", 2119, ease((t - 5.5) / 0.29))
        draw("dots", 2119 - 91, ease((t - 6.98) / 0.3))
        touch(540, 2119 + 987, t - 5.4)
        touch(654, 2119 + 1856, t - 6.9)
        c.restore()
        c.restore()
    c.restore()


def insert(t):
    if t < 8:
        math_scene(t)
        col = gold
    else:
        t -= 8
        settings(t)
        col = cream
    q = (t if t < 4 else t - 8) / 0.35
    if abs(q) < 1:
        burst(540, 960 - 1260 * q, 1250 * (1 - q * q) ** 2, 0.6 * q, col)
    return surface.makeImageSnapshot()


def proof():
    sheet = Image.new("RGB", (960, 1708))
    times = [
        0.68,
        1.7,
        2.9,
        3.6,
        4.5,
        5.35,
        6.15,
        7.4,
        8.7,
        9.6,
        10.8,
        11.96,
        12.6,
        13.3,
        14.3,
        15.45,
    ]
    for j, t in enumerate(times):
        im = Image.fromarray(
            insert(t).toarray(colorType=s.ColorType.kRGBA_8888_ColorType)
        )
        sheet.paste(im.resize((240, 427)), (240 * (j % 4), 427 * (j // 4)))
    sheet.crop((0, 0, 960, 1708)).save("extended-proof.jpg", quality=94)


def render():
    if not Path("Calcula.mp4").exists():
        subprocess.run([sys.executable, "film.py"], check=True)
    score(True)
    # Splice at the fully covered frame of each wipe. Preserve 60 fps throughout.
    graph = ";".join(
        f"[{source}:v]trim=start_frame={start * 60}:end_frame={end * 60},setpts=PTS-STARTPTS,setsar=1,format=yuv420p[v{i}]"
        for i, (source, start, end) in enumerate(
            [(0, 0, 9), (1, 0, 8), (0, 9, 15), (1, 8, 16), (0, 15, 18)]
        )
    )
    graph += ";[v0][v1][v2][v3][v4]concat=n=5:v=1:a=0[v]"
    with subprocess.Popen(
        [
            "ffmpeg",
            "-loglevel",
            "error",
            "-y",
            "-i",
            "Calcula.mp4",
            "-f",
            "rawvideo",
            "-pix_fmt",
            "rgba",
            "-s",
            "1080x1920",
            "-r",
            "60",
            "-i",
            "-",
            "-i",
            "extended.wav",
            "-filter_complex",
            graph,
            "-map",
            "[v]",
            "-map",
            "2:a",
            "-c:v",
            "libx264",
            "-preset",
            "veryfast",
            "-crf",
            "16",
            "-pix_fmt",
            "yuv420p",
            "-c:a",
            "aac",
            "-b:a",
            "256k",
            "-movflags",
            "+faststart",
            "Calcula-Extended.mp4",
        ],
        stdin=subprocess.PIPE,
    ) as p:
        for i in range(FPS * 16):
            p.stdin.write(
                insert(i / FPS).toarray(colorType=s.ColorType.kRGBA_8888_ColorType)
            )
        p.stdin.close()
        if p.wait():
            raise RuntimeError("Failed to encode video")


if __name__ == "__main__":
    proof() if "--proof" in sys.argv else render()

# /// script
# requires-python = ">=3.11"
# dependencies = ["skia-python==144.1", "numpy", "pillow"]
# ///
"""Run with uv run promo/film.py. Pass --proof for a contact sheet."""

import os
import sys
import subprocess
from pathlib import Path
from math import sin, cos, pi
import skia as s
from PIL import Image
from score import score

os.chdir(Path(__file__).resolve().parent)
W, H, FPS = 1080, 1920, 60
navy = 0xFF192669
gold = 0xFFFFDB55
cream = 0xFFFFFAF0
mint = 0xFFA6E7D5
lav = 0xFFCBC7FF
ink = 0xFF0A100E
fonts = [
    s.Typeface.MakeFromFile("../shared/src/commonMain/composeResources/" + p)
    for p in [
        "font/google_sans_flex_bold.ttf",
        "font/google_sans_flex_regular.ttf",
        "files/math_fallback.ttf",
    ]
]


def load(path):
    return s.Image.MakeFromEncoded(s.Data.MakeFromFileName(path)).makeRasterImage()


dark, graph, conv = [
    load("../docs/screenshots/" + p + ".png")
    for p in ("calculator-dark", "graph", "converter")
]
icon = load("../store-listing/brand/icon.png")
sample = s.SamplingOptions(s.FilterMode.kLinear)
surface = s.Surface(W, H)
c = surface.getCanvas()


def clamp(x):
    return max(0, min(1, x))


def ease(x):
    x = clamp(x)
    return x * x * x * (10 + x * (6 * x - 15))


def out(x):
    return 1 - (1 - clamp(x)) ** 4


def pop(x):
    x = clamp(x) - 1
    return 1 + 2.5 * x**3 + 1.5 * x * x


def paint(col, a=1):
    p = s.Paint(AntiAlias=True, Color=col)
    p.setAlphaf(clamp(a))
    return p


def stroke(col, w, a=1):
    p = paint(col, a)
    p.setStyle(s.Paint.kStroke_Style)
    p.setStrokeCap(s.Paint.kRound_Cap)
    p.setStrokeWidth(w)
    return p


def box(x, y, w, h, r, col, a=1):
    c.drawRoundRect(s.Rect.MakeXYWH(x - w / 2, y - h / 2, w, h), r, r, paint(col, a))


def circle(x, y, r, col, a=1):
    c.drawCircle(x, y, r, paint(col, a))


def local(x, y, z=1, angle=0):
    c.save()
    c.translate(x, y)
    c.rotate(angle)
    c.scale(z, z)


def label(st, x, y, size, col, font=0, a=1, right=False):
    f = s.Font(fonts[font], size)
    f.setSubpixel(True)
    f.setHinting(s.FontHinting.kNone)
    w = f.measureText(st)
    c.drawString(st, x - w * (1 if right else 0.5), y + 0.35 * size, f, paint(col, a))


def headline(st, y, size, col, t):
    u = out(t / 0.55)
    label(st, 540, y + 85 * (1 - u), size, col, a=u)


def rays(x, y, t, col, r):
    for i in range(12):
        ang = i * pi / 6 + 0.15
        a = r + 37 * out(t / 0.6)
        b = a + 56 * sin(pi * clamp(t / 0.65))
        if b > a:
            c.drawLine(
                x + a * cos(ang),
                y + a * sin(ang),
                x + b * cos(ang),
                y + b * sin(ang),
                stroke(col, 12),
            )


def burst(x, y, r, ang, col):
    local(x, y, r, ang)
    path = s.Path()
    for i in range(241):
        a = i * pi / 120
        d = 1 + 0.064 * cos(10 * a)
        (path.lineTo if i else path.moveTo)(d * cos(a), d * sin(a))
    path.close()
    c.drawPath(path, paint(col))
    c.restore()


def hero(t):
    c.clear(gold)
    # Enlarged key with the two directional shortcuts
    local(
        540,
        1010 + 18 * sin(t * 3),
        0.78 + 0.22 * pop(t / 0.58),
        -11 + 7 * out(t / 0.7) + 3 * sin(t * 2),
    )
    for y, col in [(50, 0xFFE0AF32), (32, 0xFFD8B974), (18, 0xFFEDDAB2), (0, cream)]:
        box(0, y, 496, 470, 132, col)
    label("2", 0, 0, 298, navy)
    label("x²", 0, -174, 60, navy, 0, 0.62)
    label("√", 0, 174, 60, navy, 2, 0.62)
    c.restore()
    for i, (x, y, st) in enumerate([(802, 718, "x²"), (274, 1320, "√")]):
        q = t - 0.95 - 0.5 * i
        u = pop(q / 0.43)
        if q <= 0:
            continue
        local(
            540 + (x - 540) * u,
            1010 + (y - 1010) * u,
            u,
            (-10 if not i else 10) + 4 * sin(3 * t),
        )
        burst(0, 10, 142, q * 0.18, 0xFF101946)
        burst(0, 0, 142, q * 0.18, navy)
        label(st, 0, 0, 129, cream, 2 if i else 0)
        c.restore()
        rays(x, y, q, navy, 153)
    headline("One key.", 338, 179, navy, t + 0.15)
    headline("Three moves.", 1600, 135, navy, t - 0.53)


def panel(img, top, y, z, h):
    local(540, y, z)
    c.translate(-292.5, 0)
    rect = s.Rect.MakeXYWH(0, 0, 585, h)
    for d in range(20, 0, -1):
        box(292.5, h / 2 + 14, 585 + d * 2, h + d * 2, 49 + d, 0xFF101333, 0.012)
    box(292.5, h / 2, 599, h + 14, 55, 0xFF16182B)
    c.clipRRect(s.RRect.MakeRectXY(rect, 49, 49), True)
    c.translate(0, -top)
    c.drawImage(img, 0, 0, sample)


def tap(x, y, q, dy=0):
    if 0 <= q < 0.54:
        u = ease(q / 0.34)
        a = 1 - ease((q - 0.32) / 0.22)
        c.drawLine(x, y, x, y + dy * u, stroke(gold, 28, 0.48 * a))
        c.drawCircle(x, y + dy * u, 26 + 24 * out(q / 0.5), stroke(gold, 3, a))
        circle(x, y + dy * u, 23, gold, 0.9 * a)


def calc(t):
    c.clear(navy)
    down = t >= 3
    q = t % 3
    heading = "Flick down" if down else "Flick up"
    second = "for a root." if down else "to square."
    headline(heading, 210, 146, cream, q + 0.1)
    headline(second, 361, 146, mint, q - 0.07)
    panel(dark, 360, 511 + 80 * (1 - out(t / 0.58)), 1.465 + 0.018 * sin(t * 1.7), 914)
    box(292, 470, 590, 238, 0, ink)
    if not down:
        expr = "9²" if q >= 1.25 else ("9" if q >= 0.48 else "0")
        tap(362, 838, q - 0.42)
        ans = "81" if q >= 1.25 else ""
    else:
        expr = (
            "√81" if q >= 1.72 else ("√8" if q >= 1.37 else ("√" if q >= 0.78 else "0"))
        )
        ans = "9" if q >= 1.72 else ("2.82842712475" if q >= 1.37 else "")
        tap(223, 838, q - 1.3)
        tap(83, 1074, q - 1.65)
    if down and expr != "0":
        # Match RadicalDrawing.kt. The bar follows the actual width of the digits.
        digits = expr[1:]
        em = 86
        baseline = 436 + 0.35 * em
        face = s.Font(fonts[1], em)
        face.setHinting(s.FontHinting.kNone)
        face.setSubpixel(True)
        left = 546 - face.measureText(digits)
        c.drawString(digits, left, baseline, face, paint(cream))
        hook = 0.69 * em
        top = baseline - (0.85 if digits else 0.72) * em
        path = s.Path()
        path.moveTo(left - hook * .90, baseline - em * .33)
        path.lineTo(left - hook * .74, baseline - em * .39)
        path.lineTo(left - hook * .51, baseline - em * .03)
        path.lineTo(left - hook * .11, top)
        path.lineTo(546, top)
        pen = stroke(cream, em * .082)
        pen.setStrokeJoin(s.Paint.kRound_Join)
        c.drawPath(path, pen)
    else:
        label(expr, 550, 436, 92, cream, 1, right=True)
    box(556, 440, 3, 85, 0, mint)
    if ans:
        v = out((q - (1.72 if down else 1.25)) / 0.3) if len(ans) < 4 else 1
        label("= " + ans, 550, 532 + 20 * (1 - v), 53, mint, 1, v, True)
    f = q - (0.50 if down else 0.97)
    sign = 1 if down else -1
    if 0 < f < 1.03:
        u = pop((f - 0.12) / 0.31) * (1 - ease((f - 0.74) / 0.29))
        box(223, 1074, 130, 110, 50, mint, 0.19 * sin(f * pi / 1.03))
        if u > 0:
            local(223, 1074 + sign * 130 * u, u)
            box(0, 6, 148, 94, 47, ink, 0.4)
            box(0, 0, 148, 94, 47, mint)
            label("√" if down else "x²", 0, 0, 56, ink, 2 if down else 0)
            c.restore()
    tap(223, 1074, f, sign * 72)
    c.restore()


def graphing(t):
    c.clear(lav)
    headline("Graph it.", 260, 169, navy, t + 0.1)
    panel(graph, 34, 484 - 65 * out(t / 2.9), 1.545, 1050)
    c.save()
    c.clipRRect(s.RRect.MakeRectXY(s.Rect.MakeXYWH(17, 114, 550, 390), 41, 41), True)
    c.drawColor(0xFFF5F2FA)
    for i in range(-6, 7):
        for dx, dy in [(43.8, 0), (0, 43.8)]:
            x = 292.5 + dx * i
            y = 309 + dy * i
            c.drawLine(
                x - dy * 8,
                y - dx * 8,
                x + dy * 8,
                y + dx * 8,
                stroke(navy, 1 if i else 2, 0.12 if i else 0.48),
            )
            if i and i % 2 == 0:
                label(str(i), x + (13 if dy else 0), y + (0 if dy else 17), 14, navy, 1)
    for j, col in enumerate([0xFF58578C, 0xFFE96500, 0xFF138C3C]):
        p = s.Path()
        n = int(640 * ease((t - 0.18 - 0.375 * j) / 1.32))
        for k in range(n + 1):
            a = k / 640 * 4 * pi - 2 * pi
            x, y = (
                (3 * cos(a / 2), 3 * sin(a / 2))
                if j == 2
                else (a, 1.5 * sin(2 * a) if j else sin(a))
            )
            x, y = 292.5 + x * 43.8, 309 - y * 43.8
            (p.lineTo if k else p.moveTo)(x, y)
        c.drawPath(p, stroke(col, 4))
        if 0 < n < 640:
            circle(x, y, 8, col)
    if t > 2.12:
        c.drawImage(graph, 0, 0, sample, paint(cream, ease((t - 2.12) / 0.29)))
    c.restore()
    c.restore()


def convert(t):
    c.clear(mint)
    headline("Convert it.", 260, 161, navy, t + 0.1)
    panel(conv, 34, 425 - 44 * ease((t - 0.6) / 2.35), 1.29, 1260)
    if t < 1.47:
        box(372, 397, 248, 100, 0, 0xFFEAE7F1)
        box(370, 697, 251, 106, 0, 0xFFF5F2FA)
        label("2" if t >= 0.71 else "0", 489, 395, 76, 0xFF31313B, 1, right=True)
        label("35.6" if t >= 0.71 else "32", 495, 698, 76, 0xFF595987, 1, right=True)
    for at in [0.65, 1.4]:
        tap(222, 1104, t - at)
    c.restore()


def end(t):
    c.clear(gold)
    for j, txt in enumerate(["×", "π", "+", "÷", "%", "√", "−", "²"]):
        a = j * pi / 4 + 0.32 + t * 0.028
        r = 1.5 - 0.5 * out(t / 0.9)
        local(540 + 538 * r * cos(a), 960 + 810 * r * sin(a), 1, 22 * sin(a * 4 + t))
        label(txt, 0, 0, 126, navy, 2 if j in [1, 5] else 0, 0.16)
        c.restore()
    local(540, 714, 1.38 - 0.38 * pop(t / 0.62), -18 * (1 - out(t / 0.8)))
    c.clipRRect(s.RRect.MakeRectXY(s.Rect.MakeXYWH(-192, -192, 384, 384), 86, 86), True)
    c.drawImageRect(icon, s.Rect.MakeXYWH(-192, -192, 384, 384), sample)
    c.restore()
    headline("Calcula", 1080, 202, navy, t - 0.08)
    headline("Get it on Google Play", 1280, 64, navy, t - 0.37)


def frame(t):
    i = sum(t >= v for v in [3, 9, 12, 15])
    scenes = [hero, calc, graphing, convert, end]
    scenes[i](t - [0, 3, 9, 12, 15][i])
    # Wipe each cut with a growing scalloped function bubble.
    for j, b in enumerate([3, 9, 12, 15]):
        if abs(t - b) < 0.35:
            u = (t - b) / 0.35
            burst(
                540,
                960 - 1260 * u,
                1250 * (1 - u * u) ** 2,
                0.6 * u,
                [mint, gold, navy, cream][j],
            )
    return surface.makeImageSnapshot()


if __name__ == "__main__":
    c.clear(gold)
    local(540, 883, .85)
    c.translate(-540, -1010)
    c.clipRect(s.Rect.MakeXYWH(0, 520, 1080, 990))
    hero(2.36)
    c.restore()
    label("Calcula", 540, 332, 205, navy)
    label("One key.", 540, 1410, 134, navy)
    label("Three moves.", 540, 1550, 134, navy)
    Image.fromarray(
        surface.makeImageSnapshot().toarray(colorType=s.ColorType.kRGBA_8888_ColorType)
    ).save("Cover.png")
    if "--proof" in sys.argv:
        sheet = Image.new("RGB", (1350, 1920))
        for i, t in enumerate(
            [
                0.3,
                1.2,
                2.4,
                3.6,
                4.6,
                5.5,
                6.95,
                7.53,
                8.36,
                9.6,
                10.4,
                11.6,
                12.4,
                13,
                14.3,
                15.4,
                16,
                17.7,
                2.8,
                11.92,
            ]
        ):
            im = Image.fromarray(
                frame(t).toarray(colorType=s.ColorType.kRGBA_8888_ColorType)
            )
            sheet.paste(im.resize((270, 480)), (270 * (i % 5), 480 * (i // 5)))
        sheet.save("proof.jpg", quality=92)
    else:
        score()
        p = subprocess.Popen(
            "ffmpeg -loglevel error -y -f rawvideo -pix_fmt rgba -s 1080x1920 -r 60 -i - -i score.wav -c:v libx264 -preset veryfast -crf 16 -pix_fmt yuv420p -c:a aac -b:a 256k -movflags +faststart Calcula.mp4".split(),
            stdin=subprocess.PIPE,
        )
        for i in range(18 * FPS):
            p.stdin.write(
                frame(i / FPS).toarray(colorType=s.ColorType.kRGBA_8888_ColorType)
            )
        p.stdin.close()
        sys.exit(p.wait())

#!/usr/bin/env python3
"""生成 README 用的 8 款表盘合成预览图（与 Android Canvas / H5 同分层逻辑）。

用法：python tools/render_faces_preview.py
输出：docs/images/our-8-faces.png
"""

from PIL import Image, ImageDraw, ImageFont
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BASE = ROOT / "app/src/main/res/drawable-nodpi"
OUT = ROOT / "docs/images/our-8-faces.png"

N = 466
CX = CY = 233
MAX = 200
START = 135
SWEEP = 270
FB = "C:/Windows/Fonts/msyhbd.ttc"
FR = "C:/Windows/Fonts/msyh.ttc"


def f(sz, bold=False):
    return ImageFont.truetype(FB if bold else FR, sz)


def rad(d):
    return math.radians(d)


def ct(d, x, y, t, fo, c):
    d.text((x, y), t, font=fo, fill=c, anchor="mm")


def ln(d, x1, y1, x2, y2, w, c):
    d.line([x1, y1, x2, y2], fill=c, width=max(1, int(w)))


def ci(d, x, y, r, c):
    d.ellipse([x - r, y - r, x + r, y + r], fill=c)


def sc(v):
    return "#FF3B30" if v >= 160 else "#FF9500" if v >= 100 else "#34C759"


def analog():
    im = Image.open(BASE / "dial_analog_466.png").convert("RGB")
    d = ImageDraw.Draw(im)

    def hand(deg, length, w, color):
        a = rad(deg - 90)
        ln(d, CX, CY, CX + length * math.cos(a), CY + length * math.sin(a), w, color)

    hand(10 * 30 + 9 * 0.5 + 30 / 120, 106, 9, "#F5F5F7")
    hand(9 * 6 + 30 * 0.1, 150, 5, "#F5F5F7")
    hand(30 * 6, 166, 3, "#FF9500")
    ci(d, CX, CY, 9, "#F5F5F7")
    ci(d, CX, CY, 4, "#FF9500")
    return im


def digital():
    im = Image.new("RGB", (N, N), "black")
    d = ImageDraw.Draw(im)
    ct(d, CX, CY - 78, "10月22日 星期四", f(26), "#98989E")
    ct(d, CX, CY, "15:57", f(132, True), "#F5F5F7")
    ct(d, CX, CY + 82, "SYNCED", f(26), "#3ABF6E")
    return im


def speed(v):
    im = Image.open(BASE / "dial_speed_466.png").convert("RGBA")
    name = "driver_shout" if v >= 100 else "driver_frown" if v > 80 else "driver_calm"
    drv = Image.open(BASE / f"{name}.png").convert("RGBA")
    im.alpha_composite(drv, (CX - 150, CY - 140))
    im = im.convert("RGB")
    d = ImageDraw.Draw(im)
    a = rad(START + SWEEP * v / MAX)
    ln(d, CX + 168 * math.cos(a), CY + 168 * math.sin(a),
       CX + 214 * math.cos(a), CY + 214 * math.sin(a), 7, "#FF9500")
    scy = CY + 233 - 8 - 43
    ci(d, CX, scy, 43, "white")
    d.ellipse([CX - 43, scy - 43, CX + 43, scy + 43], outline="#D7D7DC", width=2)
    ct(d, CX, scy - 5, str(int(v)), f(26, True), "#3A3A40")
    ct(d, CX, scy + 9, "km/h", f(12), "#B0B0B6")
    return im


def color():
    im = Image.new("RGB", (N, N), "#09090D")
    d = ImageDraw.Draw(im)
    for o, c, ch in zip([-145, -49, 49, 145],
                        ["#A291EE", "#F1A9ED", "#7868EF", "#8187EE"], "1557"):
        ct(d, CX + o, CY - 4, ch, f(224, True), c)
    ci(d, CX, CY - 45, 20, "#E8DAF9")
    ci(d, CX, CY + 45, 20, "#E8DAF9")
    return im


def ring(v):
    im = Image.new("RGB", (N, N), "#F5F6F8")
    d = ImageDraw.Draw(im)
    box = [CX - 172, CY - 172, CX + 172, CY + 172]
    d.arc(box, START, START + SWEEP, fill="#E1E5EA", width=20)
    if v > 0:
        d.arc(box, START, START + SWEEP * v / MAX, fill=sc(v), width=20)
    for i in range(11):
        a = rad(START + SWEEP * i / 10)
        r2 = 204 if i % 5 == 0 else 198
        ln(d, CX + 192 * math.cos(a), CY + 192 * math.sin(a),
           CX + r2 * math.cos(a), CY + r2 * math.sin(a),
           3 if i % 5 == 0 else 2,
           "#FF3B30" if i >= 8 else "#6B7280" if i % 5 == 0 else "#B4BCC7")
    ct(d, CX, CY - 12, str(int(v)), f(132, True), "#1C2028")
    ct(d, CX, CY + 66, "km/h", f(26), "#8B95A3")
    ci(d, CX - 46, CY + 132, 5, "#34C759")
    ct(d, CX + 8, CY + 132, "LIVE", f(22), "#6A6A70")
    return im


def sport(v):
    im = Image.new("RGB", (N, N), "#080A0E")
    d = ImageDraw.Draw(im)
    d.arc([CX - 190, CY - 190, CX + 190, CY + 190],
          START + SWEEP * 0.8, START + SWEEP, fill="#FF3B30", width=12)
    for i in range(21):
        a = rad(START + SWEEP * i / 20)
        mj = i % 2 == 0
        r2 = 184 if mj else 174
        ln(d, CX + 162 * math.cos(a), CY + 162 * math.sin(a),
           CX + r2 * math.cos(a), CY + r2 * math.sin(a),
           4 if mj else 2,
           "#FF3B30" if i >= 16 else "#F5F5F7" if mj else "#6B7280")
    for i in [0, 4, 8, 12, 16, 20]:
        a = rad(START + SWEEP * i / 20)
        ct(d, CX + 132 * math.cos(a), CY + 132 * math.sin(a),
           str(i * 10), f(24), "#FF3B30" if i >= 16 else "#C7CDD6")
    a = rad(START + SWEEP * v / MAX)
    ln(d, CX + 26 * math.cos(a), CY + 26 * math.sin(a),
       CX + 158 * math.cos(a), CY + 158 * math.sin(a), 8, "#FF9500")
    ci(d, CX, CY, 12, "#FF9500")
    ci(d, CX, CY, 5, "#1C2028")
    ct(d, CX, CY + 62, str(int(v)), f(74, True), "#F5F5F7")
    ct(d, CX, CY + 112, "km/h", f(20), "#8A919E")
    return im


def bar(v):
    im = Image.new("RGB", (N, N), "#0A0D13")
    d = ImageDraw.Draw(im)
    ct(d, CX, CY - 78, str(int(v)), f(150, True), "#F5F5F7")
    ct(d, CX, CY + 6, "km/h", f(24), "#8A919E")
    segs, sw, gap = 20, 14, 4
    tot = segs * sw + (segs - 1) * gap
    x0, yt, h = CX - tot / 2, CY + 56, 26
    lit = min(segs, math.ceil(v / MAX * segs))
    for i in range(segs):
        c = ("#FF3B30" if i >= 16 else "#FF9500" if i >= 10 else "#34C759") if i < lit else "#1B212B"
        d.rectangle([x0 + i * (sw + gap), yt, x0 + i * (sw + gap) + sw, yt + h], fill=c)
    for x, t in [(x0 + sw / 2, "0"), (CX, "100"), (x0 + tot - sw / 2, "200")]:
        ct(d, x, yt + h + 22, t, f(18), "#8A919E")
    return im


def photo():
    im = Image.new("RGB", (N, N))
    d = ImageDraw.Draw(im)
    for y in range(N):
        for x in range(0, N, 2):
            t = (x + y) / (2 * N)
            if t <= 0.5:
                c = tuple(int(a + (b - a) * min(1, t * 2)) for a, b in zip((0x2E, 0x8C, 0x99), (0xF5, 0xD7, 0x6E)))
            else:
                c = tuple(int(a + (b - a) * (t - 0.5) * 2) for a, b in zip((0xF5, 0xD7, 0x6E), (0xC0, 0x5A, 0x4E)))
            d.line([x, y, x + 2, y], fill=c)
    ci(d, CX, CY, 88, "#F7DD72")
    ci(d, CX, CY, 44, "#FF7A29")
    return im


def main():
    items = [
        ("analog 模拟时钟", analog()),
        ("digital 数字时钟", digital()),
        ("speed 驾驶员车速", speed(88)),
        ("color 多彩时钟", color()),
        ("ring 环形时速表", ring(165)),
        ("sport 赛道时速表", sport(165)),
        ("bar 光带时速表", bar(165)),
        ("photo 照片", photo()),
    ]
    mask = Image.new("L", (N, N), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, N - 1, N - 1], fill=255)
    G, TITLE, cols, rows = 18, 44, 4, 2
    W = cols * N + (cols + 1) * G
    H = TITLE + rows * N + (rows + 1) * G
    out = Image.new("RGB", (W, H), "#111318")
    d = ImageDraw.Draw(out)
    ct(d, W / 2, TITLE / 2, "X3P SpeedOverlay - 8 faces", f(30, True), "#F5F5F7")
    for i, (name, im) in enumerate(items):
        r, c = divmod(i, cols)
        x, y = G + c * (N + G), TITLE + G + r * (N + G)
        tile = Image.new("RGBA", (N, N), (17, 19, 24, 255))
        rgba = im.convert("RGBA")
        rgba.putalpha(mask)
        tile.alpha_composite(rgba)
        out.paste(tile.convert("RGB"), (x, y))
        d.rectangle([x, y, x + N - 1, y + N - 1], outline="#3A3A40", width=2)
        label_w = len(name) * 17 + 22
        d.rounded_rectangle([x + 8, y + 8, x + 8 + label_w, y + 38], radius=8, fill=(0, 0, 0))
        ct(d, x + 8 + label_w / 2, y + 23, name, f(18), "#F5F5F7")
    OUT.parent.mkdir(parents=True, exist_ok=True)
    out.save(OUT)
    print(f"saved {OUT.relative_to(ROOT)} {out.size}")


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""把参考仓库驾驶员素材的白底改为透明（等价 ui_img_make_bg_transparent）。

输入 design/assets/images/driver_*.png（白底 RGB），输出同名透明版（RGBA）。
阈值以下判为白底，附近做 alpha 渐变以避免白边锯齿。
"""

import sys
from pathlib import Path
from PIL import Image


def convert(src: Path, dst: Path, lo=245, hi=252):
    im = Image.open(src).convert("RGBA")
    px = im.load()
    w, h = im.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            # 白度：三通道最小值越高越接近白
            whiteness = min(r, g, b)
            if whiteness >= hi:
                px[x, y] = (r, g, b, 0)
            elif whiteness > lo:
                alpha = int(255 * (hi - whiteness) / (hi - lo))
                px[x, y] = (r, g, b, alpha)
    im.save(dst)
    print(f"{src.name} -> {dst.name} ({w}x{h})")


def main():
    if len(sys.argv) < 3:
        print("usage: make_driver_transparent.py <src_dir> <dst_dir>")
        sys.exit(1)
    src_dir, dst_dir = Path(sys.argv[1]), Path(sys.argv[2])
    dst_dir.mkdir(parents=True, exist_ok=True)
    for name in ("driver_calm", "driver_frown", "driver_shout"):
        s = src_dir / f"{name}.png"
        if s.exists():
            convert(s, dst_dir / f"{name}.png")
        else:
            print(f"skip missing {s}")


if __name__ == "__main__":
    main()

#!/usr/bin/env python3
"""Generate tabBar icons. Requires Pillow only."""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TABBAR = os.path.join(ROOT, "frontend", "src", "static", "tabbar")


def icon_home(draw, size, color, scale=4):
    s = size * scale
    lw = int(s * 0.075)
    draw.line([(s * 0.18, s * 0.47), (s * 0.5, s * 0.2), (s * 0.82, s * 0.47)],
              fill=color, width=lw, joint="curve")
    draw.rounded_rectangle([s * 0.25, s * 0.44, s * 0.75, s * 0.8],
                           radius=int(s * 0.06), outline=color, width=lw)
    draw.rounded_rectangle([s * 0.43, s * 0.6, s * 0.57, s * 0.8],
                           radius=int(s * 0.02), outline=color, width=lw)


def icon_recipes(draw, size, color, scale=4):
    s = size * scale
    lw = int(s * 0.075)
    draw.arc([s * 0.2, s * 0.42, s * 0.8, s * 0.9], start=0, end=180, fill=color, width=lw)
    draw.line([(s * 0.2, s * 0.66), (s * 0.8, s * 0.66)], fill=color, width=lw)
    draw.line([(s * 0.3, s * 0.18), (s * 0.62, s * 0.56)], fill=color, width=lw)
    draw.line([(s * 0.4, s * 0.14), (s * 0.72, s * 0.52)], fill=color, width=lw)
    draw.arc([s * 0.24, s * 0.26, s * 0.42, s * 0.42], start=200, end=340, fill=color, width=lw)
    draw.arc([s * 0.44, s * 0.26, s * 0.62, s * 0.42], start=200, end=340, fill=color, width=lw)


def icon_space(draw, size, color, scale=4):
    s = size * scale
    lw = int(s * 0.075)
    draw.ellipse([s * 0.2, s * 0.22, s * 0.4, s * 0.42], outline=color, width=lw)
    draw.ellipse([s * 0.58, s * 0.22, s * 0.78, s * 0.42], outline=color, width=lw)
    draw.arc([s * 0.12, s * 0.44, s * 0.5, s * 0.82], start=180, end=360, fill=color, width=lw)
    draw.arc([s * 0.5, s * 0.44, s * 0.88, s * 0.82], start=180, end=360, fill=color, width=lw)
    draw.arc([s * 0.4, s * 0.52, s * 0.6, s * 0.7], start=180, end=360, fill=color, width=lw)
    draw.line([(s * 0.4, s * 0.61), (s * 0.5, s * 0.71), (s * 0.6, s * 0.61)],
              fill=color, width=lw)


def icon_fridge(draw, size, color, scale=4):
    s = size * scale
    lw = int(s * 0.075)
    draw.rounded_rectangle([s * 0.25, s * 0.12, s * 0.75, s * 0.86],
                           radius=int(s * 0.08), outline=color, width=lw)
    draw.line([(s * 0.25, s * 0.46), (s * 0.75, s * 0.46)], fill=color, width=lw)
    draw.line([(s * 0.62, s * 0.23), (s * 0.62, s * 0.35)], fill=color, width=lw)
    draw.line([(s * 0.62, s * 0.56), (s * 0.62, s * 0.72)], fill=color, width=lw)


def make_icon(name, draw_fn, color):
    size = 81
    scale = 4
    img = Image.new("RGBA", (size * scale, size * scale), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    draw_fn(draw, size, color, scale)
    img = img.resize((size, size), Image.LANCZOS)
    img.save(os.path.join(TABBAR, name), "PNG")


def main():
    os.makedirs(TABBAR, exist_ok=True)
    normal = (150, 145, 132, 255)
    selected = (41, 70, 52, 255)
    for key, fn in (("home", icon_home), ("recipes", icon_recipes),
                    ("space", icon_space), ("fridge", icon_fridge)):
        make_icon(key + ".png", fn, normal)
        make_icon(key + "-active.png", fn, selected)
    print("assets generated:", len(os.listdir(TABBAR)), "icons")


if __name__ == "__main__":
    main()

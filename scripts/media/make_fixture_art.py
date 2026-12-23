#!/usr/bin/env python3
"""Draws the original art of the P4-15a loader fixtures into content/intake/fixtures/files/ (reproducible, all Memix's own work).

    python3 scripts/media/make_fixture_art.py [--out content/intake/fixtures/files]

Needs Pillow (with WebP) and ffmpeg: desktop tooling only, nothing here ships in the app. Shapes are simple solid polygons.
Writes: three templates (poster .webp, muted preview .mp4, and the green screen's own template video) and two sticker packs
(8 still PNG, and 3 GIF + 3 animated WebP, with the awkward timings the app's decoder must handle: a 0 ms frame delay,
a loop count of 1, variable delays), plus a cover for each pack.
"""
import argparse
import math
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2]
BG = (27, 27, 27)


def star(cx, cy, r, turn=0.0):
    return [(cx + (r if i % 2 == 0 else r * 0.45) * math.cos(turn + i * math.pi / 5 - math.pi / 2),
             cy + (r if i % 2 == 0 else r * 0.45) * math.sin(turn + i * math.pi / 5 - math.pi / 2)) for i in range(10)]


def heart(d, cx, cy, r, color):
    d.ellipse([cx - r, cy - r, cx, cy + r * 0.1], fill=color)
    d.ellipse([cx, cy - r, cx + r, cy + r * 0.1], fill=color)
    d.polygon([(cx - r, cy - r * 0.35), (cx + r, cy - r * 0.35), (cx, cy + r * 1.1)], fill=color)


def shape(name, size, color, phase=0.0):
    """One 256 px sticker frame: a simple solid shape on transparency. phase 0..1 drives the motion of animated ones."""
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    c, r = size / 2, size * 0.36
    if name == "star":
        d.polygon(star(c, c, r, phase * 2 * math.pi), fill=color)
    elif name == "ball":
        y = c + abs(math.sin(phase * math.pi)) * -r * 0.9 + r * 0.5
        d.ellipse([c - r * 0.5, y - r * 0.5, c + r * 0.5, y + r * 0.5], fill=color)
    elif name == "heart":
        s = r * (0.8 + 0.25 * math.sin(phase * 2 * math.pi + 0.3))
        heart(d, c, c, s, color)
    elif name == "triangle":
        d.polygon([(c, c - r), (c + r, c + r * 0.8), (c - r, c + r * 0.8)], fill=color)
    elif name == "diamond":
        d.polygon([(c, c - r), (c + r * 0.7, c), (c, c + r), (c - r * 0.7, c)], fill=color)
    elif name == "cross":
        d.rectangle([c - r * 0.2, c - r, c + r * 0.2, c + r], fill=color)
        d.rectangle([c - r, c - r * 0.2, c + r, c + r * 0.2], fill=color)
    elif name == "crown":
        d.polygon([(c - r, c + r * 0.7), (c - r, c - r * 0.5), (c - r * 0.4, c), (c, c - r * 0.7), (c + r * 0.4, c), (c + r, c - r * 0.5), (c + r, c + r * 0.7)], fill=color)
    elif name == "drop":
        d.polygon([(c, c - r), (c + r * 0.6, c + r * 0.2), (c - r * 0.6, c + r * 0.2)], fill=color)
        d.ellipse([c - r * 0.6, c - r * 0.2, c + r * 0.6, c + r], fill=color)
    else:  # circle
        d.ellipse([c - r, c - r, c + r, c + r], fill=color)
    return im


STILLS = [("thumbs", "triangle", (231, 142, 64)), ("skull", "diamond", (216, 216, 216)), ("heart", "heart", (229, 56, 91)),
          ("star", "star", (255, 210, 60)), ("question", "cross", (43, 179, 243)), ("crown", "crown", (216, 174, 49)),
          ("tear", "drop", (90, 176, 240)), ("flame", "circle", (232, 126, 42))]
# file, shape, color, frame delays (ms), loop count (0 = forever), format
MOVING = [("spinning-star", "star", (255, 210, 60), [0] * 12, 0, "gif"), ("bouncing-ball", "ball", (229, 83, 83), [80] * 10, 1, "gif"),
          ("pulsing-heart", "heart", (255, 90, 138), [100] * 10, 0, "gif"), ("spinning-star", "star", (61, 174, 121), [100] * 12, 0, "webp"),
          ("bouncing-ball", "ball", (43, 179, 243), [80] * 10, 0, "webp"), ("pulsing-heart", "heart", (170, 132, 235), [60, 120] * 5, 0, "webp")]


def save_animation(path, frames, delays, loop, fmt):
    if fmt == "gif":
        # GIF has no alpha ramp: a 1-bit transparent index, the solid shapes need no more
        paletted = []
        for f in frames:
            p = f.convert("RGB").quantize(colors=15, method=Image.Quantize.MEDIANCUT)
            mask = f.getchannel("A").point(lambda a: 255 if a < 128 else 0)
            p.paste(15, mask=mask)
            paletted.append(p)
        paletted[0].save(path, save_all=True, append_images=paletted[1:], duration=delays, loop=loop, transparency=15, disposal=2)
    else:
        frames[0].save(path, save_all=True, append_images=frames[1:], duration=delays, loop=loop, lossless=True)


def poster(path, size, color, label_rows):
    im = Image.new("RGB", size, BG)
    d = ImageDraw.Draw(im)
    w, h = size
    d.rectangle([w * 0.08, h * 0.08, w * 0.92, h * 0.45], fill=color)
    for i, y in enumerate(label_rows):
        d.rectangle([w * 0.08, h * y, w * (0.92 if i % 2 == 0 else 0.6), h * (y + 0.05)], fill=(60, 60, 60))
    im.save(path, "WEBP", quality=60, method=6)


def video(path, size, seconds, color, fps=12, green=False):
    """A muted H.264 clip: a block sliding across a dark field (green screen: a flat #00B140 area in the middle)."""
    frames = int(seconds * fps)
    tmp = Path(tempfile.mkdtemp())
    try:
        for i in range(frames):
            im = Image.new("RGB", size, BG)
            d = ImageDraw.Draw(im)
            w, h = size
            if green:
                d.rectangle([w * 0.12, h * 0.25, w * 0.88, h * 0.75], fill=(0, 177, 64))
            x = w * (0.1 + 0.6 * i / frames)
            d.rectangle([x, h * 0.8, x + w * 0.2, h * 0.9], fill=color)
            im.save(tmp / f"{i:04d}.png")
        subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-y", "-framerate", str(fps), "-i", str(tmp / "%04d.png"), "-an", "-c:v", "libx264",
                        "-pix_fmt", "yuv420p", "-crf", "34", "-preset", "slow", "-movflags", "+faststart", str(path)], check=True)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", type=Path, default=ROOT / "content/intake/fixtures/files")
    out = parser.parse_args().out
    if not shutil.which("ffmpeg"):
        sys.exit("ffmpeg is required (desktop tooling only).")
    out.mkdir(parents=True, exist_ok=True)
    video_size, photo_size = (360, 640), (360, 450)  # 9:16 and 4:5
    for name, color, kind in (("two-clips", (43, 179, 243), "video"), ("green-screen", (216, 174, 49), "video"), ("photo-poster", (231, 142, 64), "photo")):
        size = video_size if kind == "video" else photo_size
        poster(out / f"{name}-poster.webp", size, color, (0.52, 0.6, 0.68))
        video(out / f"{name}-preview.mp4", size, 4, color)
    video(out / "green-screen-overlay.mp4", (360, 640), 3, (216, 174, 49), green=True)
    stickers = out / "stickers"
    stickers.mkdir(exist_ok=True)
    for name, kind, color in STILLS:
        shape(kind, 256, color).save(stickers / f"{name}.png", optimize=True)
    for name, kind, color, delays, loop, fmt in MOVING:
        frames = [shape(kind, 256, color, i / len(delays)) for i in range(len(delays))]
        save_animation(stickers / f"{name}-{fmt}.{fmt}", frames, delays, loop, fmt)
    shape("heart", 128, (229, 56, 91)).save(stickers / "cover-reactions.png", optimize=True)
    shape("star", 128, (255, 210, 60)).save(stickers / "cover-motion.png", optimize=True)
    print(f"wrote {sum(1 for p in out.rglob('*') if p.is_file())} files to {out}")


if __name__ == "__main__":
    main()

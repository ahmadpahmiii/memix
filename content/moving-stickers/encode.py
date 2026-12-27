#!/usr/bin/env python3
"""Turns the frames build.mjs drew, and the animated emoji it fetched, into the small animated WebP files the app ships.

encode.py <jobs.json> <output folder>: prints what it made as JSON: {name: {"width", "height", "delaysMs": [...]}} (no delays: a still picture).
"""

import json
import sys
from multiprocessing import Pool
from pathlib import Path

from PIL import Image, ImageSequence

OUT = Path(sys.argv[2])
LOOK = {"quality": 60, "alpha_quality": 40, "method": 4}


def drawn(job: dict) -> list[tuple[Image.Image, int]]:
    return [(Image.open(path).convert("RGBA"), round(job["ms"])) for path in sorted(Path(job["frames"]).glob("*.png"))]


def fetched(job: dict) -> list[tuple[Image.Image, int]]:
    """The emoji at the size and speed the app needs: at most one picture for each step of job["ms"], with the loop as long as it was."""
    source = Image.open(job["animation"])
    kept: list[tuple[Image.Image, int]] = []
    waiting = 0
    for frame in ImageSequence.Iterator(source):
        picture = frame.convert("RGBA")  # decodes the frame, and only then knows how long it lasts
        length = frame.info["duration"]
        if kept and waiting < job["ms"] - 1:
            kept[-1] = (kept[-1][0], kept[-1][1] + length)
        else:
            kept.append((picture.resize((job["side"], job["side"]), Image.LANCZOS), length))
            waiting = 0
        waiting += length
    # A loop that starts from nothing would be an empty tile in the sheet: it starts at its fullest picture instead.
    full = [picture.getchannel("A").resize((32, 32)).tobytes() for picture, _ in kept]
    seen = [sum(value > 40 for value in alpha) for alpha in full]
    start = seen.index(max(seen)) if seen[0] < max(seen) / 5 else 0
    return kept[start:] + kept[:start]


def encode(job: dict) -> tuple[str, dict]:
    frames = drawn(job) if "frames" in job else fetched(job)
    pictures = [picture for picture, _ in frames]
    target = OUT / f"{job['name']}.webp"
    if len(pictures) == 1:
        pictures[0].save(target, "WEBP", **{**LOOK, "quality": 90})
    else:
        pictures[0].save(target, "WEBP", save_all=True, append_images=pictures[1:], duration=[length for _, length in frames], loop=0, **LOOK)
    # What a player will really see: equal frames in a row become one.
    shown = []
    with Image.open(target) as check:
        for frame in ImageSequence.Iterator(check):
            frame.load()
            shown.append(frame.info.get("duration", 0))
        return job["name"], {"width": check.width, "height": check.height, **({"delaysMs": shown} if len(shown) > 1 else {})}


if __name__ == "__main__":
    with Pool() as pool:
        print(json.dumps(dict(pool.map(encode, json.loads(Path(sys.argv[1]).read_text())))))

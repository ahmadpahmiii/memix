#!/usr/bin/env python3
"""Makes the network behind "Make HD" (L-69, engine/video/licenses/sharp_net.md) from openly licensed photos and Memix's own drawings.

    pip install jax numpy opencv-python-headless pillow
    python3 scripts/media/make_sharp_net.py photos <folder>    # downloads the photos listed in engine/video/licenses/sharp_net_photos.csv (Open Images, CC BY 2.0)
    python3 scripts/media/make_sharp_net.py pairs <folder>     # about 20,000 pairs: a sharp piece of 192 px, and the same piece at 48 px after a meme's life
    python3 scripts/media/make_sharp_net.py train <folder>     # 16,000 steps, about an hour on four CPU cores; writes net.pkl every 1,000 steps
    python3 scripts/media/make_sharp_net.py pack <folder> engine/video/src/commonMain/composeResources/files/sharp_net.bin

The folder is a working place outside the repo; the photos are only learned from and never go into the app or the repo. A second run gives a network as good as the first, not the same bytes.

The file `SharpNet` reads: little-endian, eleven layers of 3 x 3, each: inputs and outputs (int32), what one step of a weight is worth for each output (float32), a bias for each output
(float32), then the weights, one byte each, [output][input][row][column]. The last layer's 48 outputs are the 4 x 4 pixels in red, green and blue that are added to the pixel.
"""

import csv
import os
import pickle
import random
import sys
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from multiprocessing import Pool
from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageDraw, ImageFont

REPO = Path(__file__).resolve().parents[2]
PHOTOS = REPO / "engine/video/licenses/sharp_net_photos.csv"
FILES = REPO / "platform/services/src/commonMain/composeResources/files"
FONTS = sorted((REPO / "core/designsystem/src/commonMain/composeResources/font").glob("*.ttf"))
DRAWINGS = sorted((FILES / "ready-templates").glob("*.webp")) + sorted((FILES / "moving-stickers").glob("*.webp"))
WORDS = (
    "when you finally sleep MONDAY me at 3am NOBODY: that moment BRUH kapan nikah EXAM week wait what POV the wifi dies no way literally me MOM said why always 100% real send help TOP TEXT"
).split()

WIDTH, DEPTH, FACTOR = 32, 10, 4
STEPS, BATCH, HELD_OUT = 16_000, 16, 200
SHARP_PX, AROUND_PX = 192, 256
PIECES_OF_A_PHOTO = 12


def photos(folder: Path) -> None:
    (folder / "photos").mkdir(parents=True, exist_ok=True)

    def get(image_id: str) -> None:
        target = folder / "photos" / f"{image_id}.jpg"
        if not target.exists():
            with urllib.request.urlopen(f"https://open-images-dataset.s3.amazonaws.com/validation/{image_id}.jpg", timeout=60) as answer:
                target.write_bytes(answer.read())

    with PHOTOS.open(encoding="utf-8") as listed, ThreadPoolExecutor(16) as pool:
        list(pool.map(get, [row["image_id"] for row in csv.DictReader(listed)]))


def with_words(picture: np.ndarray, pick: random.Random) -> np.ndarray:
    page = Image.fromarray(picture)
    draw = ImageDraw.Draw(page)
    height, width = picture.shape[:2]
    for _ in range(pick.randint(1, 4)):
        font = ImageFont.truetype(str(pick.choice(FONTS)), pick.randint(max(14, height // 22), height // 6))
        text = " ".join(pick.choices(WORDS, k=pick.randint(1, 4)))
        color = pick.choice([(255, 255, 255), (0, 0, 0), (255, 255, 255), tuple(pick.randint(0, 255) for _ in range(3))])
        outline = (0, 0, 0) if sum(color) > 380 else (255, 255, 255)
        x, y = pick.randint(-20, width // 2), pick.randint(0, height - 20)
        if pick.random() < 0.3:
            draw.rectangle((0, y - 6, width, y + font.size * 1.3), fill=outline)
            draw.text((x, y), text, font=font, fill=color)
        else:
            draw.text((x, y), text, font=font, fill=color, stroke_width=int(pick.choice([0, 2, 3, font.size // 12])), stroke_fill=outline)
    return np.array(page)


def with_drawing(picture: np.ndarray, pick: random.Random) -> np.ndarray:
    drawing = Image.open(pick.choice(DRAWINGS)).convert("RGBA")
    scale = pick.uniform(0.4, 1.1) * picture.shape[0] / max(drawing.size)
    drawing = drawing.resize((max(8, int(drawing.width * scale)), max(8, int(drawing.height * scale))), Image.LANCZOS)
    page = Image.fromarray(picture).convert("RGBA")
    page.alpha_composite(drawing, (pick.randint(0, max(1, page.width - drawing.width // 2)), pick.randint(0, max(1, page.height - drawing.height // 2))))
    return np.array(page.convert("RGB"))


def saved_as_jpeg(picture: np.ndarray, quality: int) -> np.ndarray:
    return cv2.imdecode(cv2.imencode(".jpg", picture, [cv2.IMWRITE_JPEG_QUALITY, quality])[1], cv2.IMREAD_COLOR)


def after_a_memes_life(sharp: np.ndarray, pick: random.Random) -> np.ndarray:
    """A quarter of the size: blurred, sometimes sent around once more, made small, noisy, saved as a JPEG."""
    picture = sharp.astype(np.float32)
    if pick.random() < 0.6:
        picture = cv2.GaussianBlur(picture, (0, 0), pick.uniform(0.3, 2.2))
    way = pick.choice([cv2.INTER_AREA, cv2.INTER_AREA, cv2.INTER_LINEAR, cv2.INTER_CUBIC])
    if pick.random() < 0.35:
        scale = pick.uniform(0.3, 0.6)
        picture = cv2.resize(picture, None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA)
        picture = saved_as_jpeg(np.clip(picture, 0, 255).astype(np.uint8), pick.randint(45, 95)).astype(np.float32)
    picture = cv2.resize(picture, (sharp.shape[1] // FACTOR, sharp.shape[0] // FACTOR), interpolation=way)
    if pick.random() < 0.3:
        noise = np.random.default_rng(pick.randint(0, 1 << 30))
        picture = picture + noise.normal(0, pick.uniform(1, 7), picture.shape[:2] + (pick.choice([1, 3]),))
    picture = np.clip(picture, 0, 255).astype(np.uint8)
    return saved_as_jpeg(picture, pick.randint(35, 96)) if pick.random() < 0.85 else picture


def a_touch_crisper(picture: np.ndarray) -> np.ndarray:
    """What the network should come up with: people like it a little crisper than the photo."""
    exact = picture.astype(np.float32)
    detail = exact - cv2.GaussianBlur(exact, (0, 0), 2.0)
    return np.clip(exact + 0.5 * detail * (np.abs(detail) > 3), 0, 255).astype(np.uint8)


def pairs_of(photo: str) -> list[tuple[np.ndarray, np.ndarray]]:
    pick = random.Random(Path(photo).name)
    picture = cv2.imread(photo)
    if picture is None:
        return []
    scale = pick.uniform(0.42, 0.62)  # half the size: what is left of the photo's own blur and JPEG squares is gone
    picture = cv2.resize(cv2.cvtColor(picture, cv2.COLOR_BGR2RGB), None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA)
    if min(picture.shape[:2]) < AROUND_PX + 4:
        return []
    if pick.random() < 0.25:
        picture = with_drawing(picture, pick)
    if pick.random() < 0.45:
        picture = with_words(picture, pick)
    wanted = a_touch_crisper(picture)
    edge = (AROUND_PX - SHARP_PX) // 2
    pairs = []
    for _ in range(PIECES_OF_A_PHOTO):
        for _ in range(4):  # a flat piece teaches nothing: look again
            y, x = pick.randint(0, picture.shape[0] - AROUND_PX), pick.randint(0, picture.shape[1] - AROUND_PX)
            piece = picture[y : y + AROUND_PX, x : x + AROUND_PX]
            if piece.std() > 12:
                break
        small = after_a_memes_life(piece, pick)[edge // FACTOR : -(edge // FACTOR), edge // FACTOR : -(edge // FACTOR)]
        pairs.append((small.copy(), wanted[y + edge : y + edge + SHARP_PX, x + edge : x + edge + SHARP_PX].copy()))
    return pairs


def pairs(folder: Path) -> None:
    with Pool(4) as pool:
        made = [pair for some in pool.imap_unordered(pairs_of, sorted(map(str, (folder / "photos").glob("*.jpg"))), 8) for pair in some]
    random.Random(1).shuffle(made)
    np.save(folder / "small.npy", np.stack([small for small, _ in made]))
    np.save(folder / "sharp.npy", np.stack([sharp for _, sharp in made]))
    print(len(made), "pairs")


def train(folder: Path) -> None:
    import jax
    import jax.numpy as jnp

    small, sharp = np.load(folder / "small.npy", mmap_mode="r"), np.load(folder / "sharp.npy", mmap_mode="r")
    known = len(small) - HELD_OUT
    sizes = [3] + [WIDTH] * DEPTH + [FACTOR * FACTOR * 3]
    key = jax.random.PRNGKey(2)
    layers = [
        (jax.random.normal(jax.random.fold_in(key, at), (3, 3, a, b)) * np.sqrt(2 / (9 * a)) * (1.0 if at < DEPTH else 0.1), jnp.zeros(b))
        for at, (a, b) in enumerate(zip(sizes, sizes[1:]))
    ]

    def run(layers, x):
        now = x - 0.5
        for at, (weights, bias) in enumerate(layers):
            now = jax.lax.conv_general_dilated(now, weights, (1, 1), "SAME", dimension_numbers=("NHWC", "HWIO", "NHWC")) + bias
            if at < DEPTH:
                now = jnp.maximum(now, 0.1 * now)
        count, height, width, _ = now.shape
        added = now.reshape(count, height, width, FACTOR, FACTOR, 3).transpose(0, 1, 3, 2, 4, 5).reshape(count, height * FACTOR, width * FACTOR, 3)
        return added + jnp.repeat(jnp.repeat(x, FACTOR, 1), FACTOR, 2)

    def loss(layers, x, wanted):
        off = (run(layers, x) - wanted)[:, 16:-16, 16:-16]
        return jnp.mean(jnp.abs(off)) + 0.5 * (jnp.mean(jnp.abs(off[:, 1:] - off[:, :-1])) + jnp.mean(jnp.abs(off[:, :, 1:] - off[:, :, :-1])))

    @jax.jit
    def step(layers, first, second, kept, x, wanted, at, rate):
        slopes = jax.grad(loss)(layers, x / 255.0, wanted / 255.0)
        first = jax.tree.map(lambda m, g: 0.9 * m + 0.1 * g, first, slopes)
        second = jax.tree.map(lambda v, g: 0.999 * v + 0.001 * g * g, second, slopes)
        layers = jax.tree.map(lambda p, m, v: p - rate * (m / (1 - 0.9**at)) / (jnp.sqrt(v / (1 - 0.999**at)) + 1e-8), layers, first, second)
        return layers, first, second, jax.tree.map(lambda e, p: 0.999 * e + 0.001 * p, kept, layers)

    measure = jax.jit(loss)
    first = second = jax.tree.map(jnp.zeros_like, layers)
    kept, pick, start = layers, np.random.default_rng(3), time.time()
    for at in range(1, STEPS + 1):
        some = np.sort(pick.integers(0, known, BATCH))
        x, wanted, turn = small[some], sharp[some], pick.integers(0, 8)
        if turn & 1:
            x, wanted = x[:, ::-1], wanted[:, ::-1]
        if turn & 2:
            x, wanted = x[:, :, ::-1], wanted[:, :, ::-1]
        if turn & 4:
            x, wanted = x.transpose(0, 2, 1, 3), wanted.transpose(0, 2, 1, 3)
        rate = 2e-3 * min(1, at / 500) * 0.5 * (1 + np.cos(np.pi * at / STEPS)) + 1e-6
        layers, first, second, kept = step(layers, first, second, kept, np.ascontiguousarray(x).astype(np.float32), np.ascontiguousarray(wanted).astype(np.float32), float(at), rate)
        if at % 1000 == 0:
            held = [range(known + n, known + n + 20) for n in range(0, HELD_OUT, 20)]
            off = np.mean([float(measure(kept, small[part].astype(np.float32) / 255, sharp[part].astype(np.float32) / 255)) for part in held])
            with open(folder / "net.tmp", "wb") as out:
                pickle.dump([(np.array(weights), np.array(bias)) for weights, bias in kept], out)
            os.replace(folder / "net.tmp", folder / "net.pkl")
            print(at, round(float(off), 5), int(time.time() - start), "s", flush=True)


def pack(folder: Path, target: str) -> None:
    layers = pickle.loads((folder / "net.pkl").read_bytes())
    with open(target, "wb") as out:
        for weights, bias in layers:
            weights = weights.transpose(3, 2, 0, 1)
            step = np.abs(weights).max(axis=(1, 2, 3)) / 127
            out.write(np.array([weights.shape[1], weights.shape[0]], "<i4").tobytes())
            out.write(step.astype("<f4").tobytes())
            out.write(bias.astype("<f4").tobytes())
            out.write(np.round(weights / step[:, None, None, None]).astype(np.int8).tobytes())


if __name__ == "__main__":
    jobs = {"photos": photos, "pairs": pairs, "train": train, "pack": pack}
    if len(sys.argv) < 3 or sys.argv[1] not in jobs or (sys.argv[1] == "pack") != (len(sys.argv) == 4):
        sys.exit(__doc__)
    jobs[sys.argv[1]](Path(sys.argv[2]), *sys.argv[3:])

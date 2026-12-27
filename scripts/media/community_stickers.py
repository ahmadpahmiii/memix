#!/usr/bin/env python3
"""Community stickers (L-33): brings what people sent into a normal intake folder, and closes them afterwards.

    community_stickers.py pull   content/intake/<name>     download the waiting stickers (at most 50) into the folder
    intake_catalog.py     check / approve / load <same folder>    as for any batch: look at each one moving, read its name, decide, upload
    community_stickers.py finish content/intake/<name>     after load.sql ran: mark them done, delete them from the inbox, drop the refused ones

Before `approve`, open every file in files/ in a browser, so that it moves: the bad picture can be the tenth one. Refuse (approve --reject <id8>, or do
not approve) anything that shows: a character, logo or picture from a film, show, game or cartoon; a private person or a child; sexual content, slurs,
strong swearing or hate; or fast flashing (more than three times a second over much of the picture). The person confirmed they made it or may share it;
proofs/community-<id>.json records that. It does not make a picture theirs.

The files stay on this computer (.gitignore: community-*), because the repo is public and a sticker may have to be taken down later.
Needs SUPABASE_URL and SUPABASE_SECRET_KEY in .env (owner's Mac), and Pillow (python3 -m pip install pillow). Desktop tool.
"""
import argparse
import importlib.util
import json
import sys
from datetime import date
from pathlib import Path

from PIL import Image, ImageSequence


def load(name):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).resolve().parent / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


inbox = load("community_sounds")  # the same inbox and server calls
catalog = load("intake_catalog")
intake = inbox.intake

FORMATS = {"gif": "GIF", "webp": "WEBP", "png": "PNG"}
# (long side, WebP quality): the first whose file is small enough. The tile's file is drawn about 100 dp wide.
STICKER_SIZES = ((512, 75), (384, 65), (320, 50), (256, 40))
TILE_SIZES = ((192, 60), (160, 45), (128, 35))
STICKER_BYTES, TILE_BYTES = 700_000, 90_000
MAX_SIDE, STEP_MS = 2048, 60
Image.MAX_IMAGE_PIXELS = MAX_SIDE * MAX_SIDE  # a file that is small but huge once it is open is refused


def frames_of(path, file_format):
    """The pictures and how long each shows, read as the format its row names and nothing else. At most one picture every 60 ms: phones play it smoothly
    and the file stays small."""
    kept = []
    with Image.open(path, formats=[file_format]) as source:
        if max(source.size) > MAX_SIDE or getattr(source, "n_frames", 1) > catalog.STICKER_MAX_FRAMES:
            raise ValueError("too big or too many pictures")
        waiting = 0
        for frame in ImageSequence.Iterator(source):
            picture = frame.convert("RGBA")  # decodes the frame, and only then knows how long it lasts
            length = max(20, int(frame.info.get("duration") or 100))
            if kept and waiting < STEP_MS:
                kept[-1] = (kept[-1][0], kept[-1][1] + length)
            else:
                # Kept no bigger than the biggest size made: 300 pictures of 2048 x 2048 would fill 5 GB.
                picture.thumbnail((STICKER_SIZES[0][0],) * 2, Image.LANCZOS)
                kept.append((picture, length))
                waiting = 0
            waiting += length
    return kept


def make(frames, target, sizes, max_bytes):
    """A new file made from the pixels, so nothing else in a stranger's file comes along."""
    for side, quality in sizes:
        scale = min(1, side / max(frames[0][0].size))
        size = tuple(max(1, round(length * scale)) for length in frames[0][0].size)
        pictures = [picture.resize(size, Image.LANCZOS) for picture, _ in frames]
        moving = {"save_all": True, "append_images": pictures[1:], "duration": [length for _, length in frames], "loop": 0} if len(frames) > 1 else {}
        pictures[0].save(target, "WEBP", quality=quality, alpha_quality=60, method=4, **moving)
        if target.stat().st_size <= max_bytes:
            return
    raise ValueError("still too big at the smallest size")


def item_of(sent, files):
    sid = sent["id"]
    return {
        "type": "sticker_pack",
        "slug": f"community-{sid[:8]}",
        "title": {"en": sent["title"]},  # as typed, in whatever language: the app shows it to everyone
        "category_id": "sticker_community",
        "regions": ["global"],
        "tags": [],
        "cover": files["tile"],
        "stickers": [files["sticker"]],
        "source_url": f"community:{sid}",
        "license_type": "licensed",
        "license_proof": files["proof"],
        "credit": None,
        "added_by": "community",
        "revision": 0,
    }


def pull(folder):
    for sub in ("items", "files", "proofs"):
        (folder / sub).mkdir(parents=True, exist_ok=True)
    manifest = folder / "manifest.json"
    if not manifest.exists():
        manifest.write_text(json.dumps({"batch": folder.name, "month": date.today().strftime("%Y/%m"), "categories": []}, indent=2) + "\n", encoding="utf-8")
    waiting = json.loads(inbox.api("/rest/v1/sticker_submissions?status=eq.pending&order=created_at&limit=50"
                                   "&select=id,title,format,content_sha256,language,terms_version,created_at"))
    added = 0
    for sent in waiting:
        sid, kind = sent["id"], sent["format"]
        if not intake.UUID.match(sid) or kind not in FORMATS:  # they become a file name
            sys.exit(f"Unexpected row {sid!r}")
        item_file = folder / "items" / f"community-{sid}.json"
        if item_file.exists():
            continue
        data = inbox.api(f"/storage/v1/object/community-inbox/{sid}/sticker.{kind}", missing_ok=True)
        if not data:
            print(f"skipped {sid}: its file is not there (yet). If it is still skipped tomorrow, delete its row in sticker_submissions.")
            continue
        files = {"sticker": f"files/community-{sid}.webp", "tile": f"files/community-{sid}-tile.webp",
                 "proof": str((folder / "proofs" / f"community-{sid}.json").relative_to(intake.ROOT))}
        original = folder / "files" / f"community-{sid}-sent.{kind}"
        original.write_bytes(data)
        try:
            frames = frames_of(original, FORMATS[kind])
            make(frames, folder / files["sticker"], STICKER_SIZES, STICKER_BYTES)
            make(frames, folder / files["tile"], TILE_SIZES, TILE_BYTES)
        except Exception as problem:  # whatever a stranger's file makes Pillow say: the next one goes on
            for name in ("sticker", "tile"):
                (folder / files[name]).unlink(missing_ok=True)
            print(f"skipped {sid}: it can't be used ({type(problem).__name__}: {problem}). Delete its row in sticker_submissions.")
            continue
        finally:
            original.unlink()
        (intake.ROOT / files["proof"]).write_text(json.dumps({"statement": "docs/ux/specs/L-29-stickers-that-move.md (L-33)", **sent}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        item_file.write_text(json.dumps(item_of(sent, files), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        added += 1
    print(f"{added} new stickers in {folder}. Next: intake_catalog.py check {folder}, open every file in files/ in a browser and read the names, then approve and "
          "load. Commit only after finish: until then the folder still holds what you refuse.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=("pull", "finish"))
    parser.add_argument("batch_dir", type=Path)
    parser.add_argument("--refuse-rest", action="store_true", help="finish: refuse and delete every sticker that was not approved")
    parser.add_argument("--env-file", type=Path, default=intake.ROOT / ".env")
    args = parser.parse_args()
    folder = inbox.connect(args)
    if args.command == "pull":
        pull(folder)
    else:
        catalog.finish_community(folder, args.refuse_rest, inbox.api, "sticker_submissions", ("sticker.gif", "sticker.webp", "sticker.png"))

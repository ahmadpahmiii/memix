#!/usr/bin/env python3
"""Community templates (L-27): brings what people sent into a normal intake folder, and closes them afterwards.

    community_templates.py pull   content/intake/<name>     download the waiting templates (at most 50) into the folder
    intake_catalog.py      check / approve / load <same folder>    as for any batch: look at each picture, read the words, decide, upload
    community_templates.py finish content/intake/<name>     after load.sql ran: mark them done, delete them from the inbox, drop the refused ones

The sender made the poster, so it can hide what the template brings. Before `approve`, open every picture in files/ (a photo template has two: they must
show the same meme) and read the words `check` lists. Refuse (approve --reject <id8>, or do not approve) anything that shows:
a character, logo or picture from a film, show, game or cartoon; a photo of a private person or a child; sexual content, slurs, strong swearing or
hate; or one of our own templates with nothing new. The person confirmed they made it or may share it; proofs/community-<id>.json records that.
It does not make a picture theirs.

The pictures stay on this computer (.gitignore: community-*), because the repo is public and a picture may have to be taken down later.
Needs SUPABASE_URL and SUPABASE_SECRET_KEY in .env (owner's Mac), and ffmpeg. Desktop tool, standard library only.
"""
import argparse
import importlib.util
import json
import subprocess
import sys
from datetime import date
from pathlib import Path


def load(name):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).resolve().parent / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


inbox = load("community_sounds")  # the same inbox and server calls
catalog = load("intake_catalog")
intake = inbox.intake

CATEGORY = {"photo_template": "template_photo_community", "video_preset": "template_video_community"}
POSTER = {"photo_template": (540, 675), "video_preset": (540, 960)}
# The app sends no names for the slots: "Text 1", "Clip 2", in every app language.
SLOT_NAMES = {
    "captionSlots": {"en": "Text", "id": "Teks", "es": "Texto", "pt": "Texto", "hi": "टेक्स्ट"},
    "mediaSlots": {"en": "Clip", "id": "Klip", "es": "Clip", "pt": "Clipe", "hi": "क्लिप"},
}


def convert(source, target, *options):
    """Makes a new picture from the pixels, so nothing else in a stranger's file comes along. Read as JPEG whatever it claims to be, and never a picture
    that is small as a file but huge once it is open."""
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "jpeg_pipe", "-max_pixels", "17000000", "-i", str(source), "-frames:v", "1",
                    "-map_metadata", "-1", "-c:v", "libwebp", *options, str(target)], check=True, timeout=60)


def make_poster(source, target, size):
    width, height = size
    fit = f"scale={width}:{height}:force_original_aspect_ratio=decrease,pad={width}:{height}:(ow-iw)/2:(oh-ih)/2:black"
    for quality in ("82", "65", "45", "25"):
        convert(source, target, "-vf", fit, "-quality", quality)
        if target.stat().st_size <= catalog.POSTER_MAX_BYTES:
            return


def item_of(sent, files):
    sid, kind, preset = sent["id"], sent["kind"], sent["preset"]
    for name, words in SLOT_NAMES.items():
        for number, slot in enumerate(preset.get(name) or [], 1):
            slot["label"] = {language: f"{word} {number}" for language, word in words.items()}
    return {
        "type": "template",
        "slug": f"community-{sid[:8]}",
        "kind": kind,
        "title": {"en": sent["title"]},  # as typed, in whatever language: the app shows it to everyone
        "category_id": CATEGORY[kind],
        "regions": ["global"],
        "tags": [],
        "poster": files["poster"],
        "assets": [files["picture"]] if "picture" in files else [],
        "preset": preset,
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
    waiting = json.loads(inbox.api("/rest/v1/template_submissions?status=eq.pending&order=created_at&limit=50"
                                   "&select=id,kind,title,preset,content_sha256,language,terms_version,created_at"))
    added = 0
    for sent in waiting:
        sid = sent["id"]
        if not intake.UUID.match(sid) or sent["kind"] not in CATEGORY:  # it becomes a file name
            sys.exit(f"Unexpected row {sid!r}")
        item_file = folder / "items" / f"community-{sid}.json"
        if item_file.exists():
            continue
        files = {"proof": str((folder / "proofs" / f"community-{sid}.json").relative_to(intake.ROOT))}
        for name in ("poster", "picture") if sent["kind"] == "photo_template" else ("poster",):
            data = inbox.api(f"/storage/v1/object/community-inbox/{sid}/{name}.jpg", missing_ok=True)
            if not data or not data.startswith(b"\xff\xd8\xff"):
                print(f"skipped {sid}: its {name} is not there (yet), or is not a JPEG. If it is still skipped tomorrow, delete its row in template_submissions.")
                break
            original = folder / "files" / f"community-{sid}-{name}-sent.jpg"
            original.write_bytes(data)
            made = folder / "files" / f"community-{sid}{'-poster' if name == 'poster' else ''}.webp"
            try:
                make_poster(original, made, POSTER[sent["kind"]]) if name == "poster" else convert(original, made, "-quality", "88")
            except subprocess.SubprocessError:
                print(f"skipped {sid}: its {name} can't be read. Delete its row in template_submissions.")
                break
            finally:
                original.unlink()
            files[name] = f"files/{made.name}"
        else:
            proof = {key: value for key, value in sent.items() if key != "preset"}
            (intake.ROOT / files["proof"]).write_text(json.dumps({"statement": "docs/ux/specs/L-23-fast-memes.md (L-27)", **proof}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
            item_file.write_text(json.dumps(item_of(sent, files), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
            added += 1
    print(f"{added} new templates in {folder}. Next: intake_catalog.py check {folder}, open every picture in files/ and read the words, then approve and load. "
          "Commit only after finish: until then the folder still holds what you refuse.")


def finish(folder, refuse_rest):
    approved = {key for key in catalog.read_approvals(folder) if not key.startswith("_")}
    good, bad = [], []
    for path in sorted((folder / "items").glob("community-*.json")):
        sid = path.stem.removeprefix("community-")
        item = json.loads(path.read_text(encoding="utf-8"))
        (good if catalog.item_id(item) in approved else bad).append((sid, item["title"]["en"]))
    if bad and not refuse_rest:
        sys.exit("Not approved:\n" + "\n".join(f"  {sid[:8]} {title}" for sid, title in bad) + "\nApprove and load them, or run finish again with --refuse-rest: it refuses and deletes them.")
    if good and not (folder / "load.sql").is_file():
        sys.exit(f"{folder / 'load.sql'} is not there: run intake_catalog.py load {folder} and apply it first.")
    for rows, status in ((good, "approved"), (bad, "rejected")):
        for sid, _ in rows:
            inbox.api(f"/rest/v1/template_submissions?id=eq.{sid}", "PATCH", {"status": status})
            inbox.api("/storage/v1/object/community-inbox", "DELETE", {"prefixes": [f"{sid}/poster.jpg", f"{sid}/picture.jpg"]})
    for sid, _ in bad:
        for file in folder.glob(f"*/community-{sid}*"):
            file.unlink()
    if bad:  # review.md still names what was refused, and the folder is committed next
        catalog.cmd_check(argparse.Namespace(folder=folder, dry_run=False))
    print(f"{len(good)} approved, {len(bad)} refused; all deleted from the inbox.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=("pull", "finish"))
    parser.add_argument("batch_dir", type=Path)
    parser.add_argument("--refuse-rest", action="store_true", help="finish: refuse and delete every template that was not approved")
    parser.add_argument("--env-file", type=Path, default=intake.ROOT / ".env")
    args = parser.parse_args()
    folder = inbox.connect(args)
    pull(folder) if args.command == "pull" else finish(folder, args.refuse_rest)

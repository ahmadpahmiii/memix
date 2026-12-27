#!/usr/bin/env python3
"""Community sounds (L-22): brings what people sent into a normal intake batch, and closes them afterwards.

    community_sounds.py pull   content/intake/<name>     download the waiting sounds (at most 50) into the batch
    intake_sounds.py    prepare / approve / load <same folder>    as for any batch: loudness, waveform, listen, decide, upload
    community_sounds.py finish content/intake/<name>     after load.sql ran: mark them done, delete them from the inbox, drop the refused ones

Listen to every one and look at its picture before `approve`. Refuse (approve --reject <id8>) anything that is or contains:
a song, film, show, game or cartoon clip or character; a voice of a private person or a child; sexual content or slurs.
Swearing is OK. The person confirmed they made it or may share it; proofs/<id>.json records that. It does not make a clip theirs.

Needs SUPABASE_URL and SUPABASE_SECRET_KEY in .env (owner's Mac). Desktop tool, standard library only.
"""
import argparse
import importlib.util
import json
import sys
from pathlib import Path

spec = importlib.util.spec_from_file_location("intake_sounds", Path(__file__).resolve().parent / "intake_sounds.py")
intake = importlib.util.module_from_spec(spec)
spec.loader.exec_module(intake)
uploader = intake.load_uploader()


def api(path, method="GET", body=None, missing_ok=False):
    status, _, answer = uploader.request(BASE + path, method, {"apikey": SECRET, "Content-Type": "application/json"},
                                         json.dumps(body).encode() if body is not None else None)
    if missing_ok and status in (400, 404):  # Storage answers 400 for a file that isn't there
        return None
    if status not in (200, 201, 204):
        sys.exit(f"{method} {path.split('?')[0]} answered {status}: {answer[:200].decode(errors='replace')}")
    return answer


def row_of(sent, proof):
    sid = sent["id"]
    return {
        "id": sid,
        "source": f"source/{sid}.m4a",
        "title": {"en": sent["title"]},  # as typed, in whatever language: the app shows it to everyone
        "category_id": intake.COMMUNITY_CATEGORY,
        "regions": ["global"],
        "tags": [],
        "source_url": f"community:{sid}",
        "license_type": "licensed",
        "license_proof": proof,
        "credit": None,
        "added_by": "community",
        # The length is what stops a small file that unpacks into hours of audio.
        "trim": {"start": 0, "duration": intake.MAX_SECONDS, "fade_in": 0, "fade_out": 0},
        "picture": {"file": f"source/{sid}.png", "license_type": "own", "source_url": f"own:community {sid}", "license_proof": proof},
    }


PNG_192 = bytes.fromhex("89504e470d0a1a0a0000000d49484452000000c0000000c0")


def pull(folder):
    for sub in ("source", "proofs"):
        (folder / sub).mkdir(parents=True, exist_ok=True)
    if not intake.batch_path(folder).exists():
        intake.save_batch(folder, {"batch": folder.name, "month": intake.month_folder(), "rows": []})
    batch = intake.load_batch(folder)
    have = {row["id"] for row in batch["rows"]}
    waiting = json.loads(api("/rest/v1/sound_submissions?status=eq.pending&order=created_at&limit=50"
                             "&select=id,title,audio_sha256,language,terms_version,created_at"))
    new = [sent for sent in waiting if sent["id"] not in have]
    added = 0
    for sent in new:
        sid = sent["id"]
        if not intake.UUID.match(sid):  # it becomes a file name
            sys.exit(f"Unexpected id {sid!r}")
        sound, picture = (api(f"/storage/v1/object/community-inbox/{sid}/{name}", missing_ok=True) for name in ("sound.m4a", "picture.png"))
        # The server checks this too; a file that is no sound must never reach ffmpeg.
        if not (sound and sound[:2] == b"\0\0" and sound[4:8] == b"ftyp" and picture and picture.startswith(PNG_192)):
            print(f"skipped {sid}: its files are not there (yet), or are not a sound and a picture. If it is still skipped tomorrow, delete its row in sound_submissions.")
            continue
        (folder / "source" / f"{sid}.m4a").write_bytes(sound)
        (folder / "source" / f"{sid}.png").write_bytes(picture)
        added += 1
        proof = folder / "proofs" / f"{sid}.json"
        proof.write_text(json.dumps({"statement": "docs/ux/specs/L-22-community-sounds.md", **sent}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        batch["rows"].append(row_of(sent, str(proof.relative_to(intake.ROOT))))
    intake.save_batch(folder, batch)
    print(f"{added} new sounds in {folder}. Next: intake_sounds.py prepare {folder}, listen to each, then approve and load. Commit only after finish: until then the folder still holds what you refuse.")


def finish(folder):
    decided = {"loaded": "approved", "rejected": "rejected"}
    batch = intake.load_batch(folder)
    rows = [row for row in batch["rows"] if row["source_url"].startswith("community:")]
    # What prepare refused by itself (a word on the lists, a broken file) needs a decision too, or it would be committed and come back.
    open_rows = [row["id"][:8] for row in rows if row.get("status") not in decided]
    if open_rows:
        sys.exit(f"Not decided yet: {', '.join(open_rows)}. Approve and load them, or refuse them: intake_sounds.py approve {folder} --reject {','.join(open_rows)}")
    for row in rows:
        api(f"/rest/v1/sound_submissions?id=eq.{row['id']}", "PATCH", {"status": decided[row["status"]]})
    if rows:
        api("/storage/v1/object/community-inbox", "DELETE", {"prefixes": [f"{row['id']}/{name}" for row in rows for name in ("sound.m4a", "picture.png")]})
    refused = [row for row in rows if row["status"] == "rejected"]
    batch["rows"] = [row for row in batch["rows"] if row not in refused]
    for row in refused:  # deleted here as well, and the batch is committed to a public repo: what was refused stays out of it
        (intake.ROOT / row["license_proof"]).unlink(missing_ok=True)
        for sub in ("source", "out"):
            for file in (folder / sub).glob(f"{row['id']}.*"):
                file.unlink()
    intake.save_batch(folder, batch)
    intake.write_review(folder, batch, [])
    print(f"{len(rows) - len(refused)} approved, {len(refused)} refused; all deleted from the inbox.")


def connect(args):
    """Reads the server's address and key (community_templates.py calls this too), and checks the folder. -> the folder"""
    global BASE, SECRET
    env = uploader.read_env(args.env_file)
    BASE, SECRET = env.get("SUPABASE_URL", "").rstrip("/"), env.get("SUPABASE_SECRET_KEY", "")
    if not uploader.SUPABASE_URL_PATTERN.match(BASE) or not SECRET:
        sys.exit("Set SUPABASE_URL (https://<project-ref>.supabase.co) and SUPABASE_SECRET_KEY in .env (docs/CREDENTIALS.md).")
    folder = args.batch_dir.resolve()
    if not intake.inside(folder, intake.ROOT / "content" / "intake"):
        sys.exit("Use a folder in content/intake/.")
    return folder


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=("pull", "finish"))
    parser.add_argument("batch_dir", type=Path)
    parser.add_argument("--env-file", type=Path, default=intake.ROOT / ".env")
    args = parser.parse_args()
    {"pull": pull, "finish": finish}[args.command](connect(args))

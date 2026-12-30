#!/usr/bin/env python3
"""The meme hub (L-73): the owner's look at each post before anyone else sees it, and again after a report.

    hub_posts.py review     shows the waiting posts one after the other (reported ones first) and asks: yes, no and why, or later
    hub_posts.py clean      deletes files no post uses any more, public ones and ones that waited
    hub_posts.py open ID    opens the hub in a country (two letters); `shut ID` closes it, and with no country left it is off everywhere

Say no to anything that shows: a character, logo or picture from a film, show, game or cartoon (r); a private person, or any child (p); sexual content,
slurs or hate (o); something else that doesn't belong, an advert for one (x). Swearing is OK. Read the words too: they can say what the picture doesn't.
If it looks like child abuse: answer nothing, copy or send it nowhere, stop, and follow the lawyer's written steps.
The sender agreed to the sharing statement (docs/ux/specs/L-73-meme-hub.md); terms_version, created_at and content_sha256 of the row record it.
It does not make a picture theirs.

Needs SUPABASE_URL and SUPABASE_SECRET_KEY in .env (owner's Mac), and ffmpeg. Desktop tool, standard library only.
"""
import argparse
import importlib.util
import json
import re
import subprocess
import sys
import tempfile
import uuid
from pathlib import Path

spec = importlib.util.spec_from_file_location("upload_media", Path(__file__).resolve().parent / "upload_media.py")
uploader = importlib.util.module_from_spec(spec)
spec.loader.exec_module(uploader)

UUID = re.compile(r"[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
REASONS = {"r": "rights", "p": "person", "o": "offensive", "x": "other"}
PAGE = 1000


def api(path, method="GET", body=None, missing_ok=False, content_type="application/json"):
    data = body if isinstance(body, bytes) or body is None else json.dumps(body).encode()
    headers = {"apikey": SECRET, "Content-Type": content_type}
    if isinstance(body, bytes):
        headers["Cache-Control"] = "max-age=3600"  # short, so a deleted picture is soon gone everywhere
    status, _, answer = uploader.request(BASE + path, method, headers, data)
    if missing_ok and status in (400, 404):
        return None
    if status not in (200, 201, 204):
        sys.exit(f"{method} {path.split('?')[0]} answered {status}: {answer[:200].decode(errors='replace')}")
    return answer


def redraw(data, target):
    """A new picture from the pixels, so nothing else in a stranger's file comes along. Never one that is small as a file but huge once it is open."""
    with tempfile.NamedTemporaryFile(suffix=".jpg") as sent:
        sent.write(data)
        sent.flush()
        subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "jpeg_pipe", "-max_pixels", "17000000", "-i", sent.name, "-frames:v", "1",
                        "-map_metadata", "-1", "-q:v", "3", str(target)], check=True, timeout=60)


def show(path):
    if sys.platform == "darwin":
        subprocess.run(["open", "-g", str(path)], check=False)
    print(f"  {path}")


def picture_of(post, name, folder):
    """The post's picture on this computer, drawn anew; None when it isn't there."""
    path = post["picture_path"] if name == "picture" else post["base_path"]
    data = api(f"/storage/v1/object/media/{path}" if path else f"/storage/v1/object/community-inbox/{post['id']}/{name}.jpg", missing_ok=True)
    if not data or not data.startswith(b"\xff\xd8\xff"):
        return None
    target = folder / f"{post['id']}-{name}.jpg"
    redraw(data, target)
    return target


def decide(post, ok, reason, files):
    paths = {"picture": None, "base": None}
    if ok and not post["picture_path"]:
        for name, file in files.items():
            if file:
                paths[name] = f"hub/{uuid.uuid4()}.jpg"
                api(f"/storage/v1/object/media/{paths[name]}", "POST", file.read_bytes(), content_type="image/jpeg")
    said = json.loads(api("/rest/v1/rpc/hub_decide", "POST", {"p_post": post["id"], "p_ok": ok, "p_reason": reason, "p_picture": paths["picture"], "p_base": paths["base"]}))
    if not post["picture_path"]:
        api("/storage/v1/object/community-inbox", "DELETE", {"prefixes": [f"{post['id']}/picture.jpg", f"{post['id']}/base.jpg"]})
    unused = [path for path in (paths.values() if said != "ok" else () if ok else (post["picture_path"], post["base_path"])) if path]
    if unused:
        api("/storage/v1/object/media", "DELETE", {"prefixes": unused})
    if said != "ok":
        print("  its maker deleted it meanwhile")


def review():
    fields = "id,name,words,preset,language,status,picture_path,base_path,parent,created_at,hub_reports(reason)"
    waiting = json.loads(api(f"/rest/v1/hub_posts?status=in.(hidden,pending)&order=status,created_at&limit=200&select={fields}"))
    print(f"{len(waiting)} waiting")
    with tempfile.TemporaryDirectory() as folder:
        for number, post in enumerate(waiting, 1):
            if not UUID.fullmatch(post["id"]):  # it becomes a file name
                sys.exit(f"Unexpected row {post['id']!r}")
            reports = ", ".join(sorted(report["reason"] for report in post["hub_reports"]))
            print(f"\n{number}/{len(waiting)}  {post['language']}  {post['created_at'][:16]}{'  a version' if post['parent'] else ''}{f'  REPORTED: {reports}' if reports else ''}")
            print(f"  words: {post['words']!r}")
            # The words others find in their version come from here, and someone could have written different ones by hand.
            slots = [text for slot in (post["preset"] or {}).get("captionSlots", []) for text in (slot.get("sample") or {}).values() if " ".join(str(text).split()) not in post["words"]]
            if slots:
                print(f"  BUT its version says: {slots!r}")
            try:
                files = {name: picture_of(post, name, Path(folder)) for name in ("picture", "base")}
            except subprocess.SubprocessError:
                files = {"picture": None}
            if not files["picture"]:
                print("  its picture is not there (yet) or can't be read; say x if it still is so tomorrow")
            # Two pictures: the second is what others get for their own version, and must be the same meme without its words.
            for file in files.values():
                if file:
                    show(file)
            while True:
                said = input("  y = yes, r = rights, p = private person or child, o = offensive, x = other, Enter = later, q = stop > ").strip().lower()
                if said in ("", "q") or said in REASONS or (said == "y" and files["picture"]):
                    break
            if said == "q":
                return
            if said:
                decide(post, said == "y", REASONS.get(said), files)


def names_in(bucket, prefix):
    found, start = [], 0
    while True:
        files = json.loads(api(f"/storage/v1/object/list/{bucket}", "POST", {"prefix": prefix, "limit": PAGE, "offset": start, "sortBy": {"column": "name", "order": "asc"}}))
        found += [file["name"] for file in files]
        start += PAGE
        if len(files) < PAGE:
            return found


def clean():
    clean_inbox()
    clean_public()


def clean_inbox():
    """The inbox is shared with sounds, templates and stickers: only a folder that holds a meme's two pictures and nothing else, and has no row anywhere, goes.
    A row is always there before its files."""
    unused = []
    for folder in filter(UUID.fullmatch, names_in("community-inbox", "")):
        inside = set(names_in("community-inbox", folder))
        if not inside or not inside <= {"picture.jpg", "base.jpg"}:
            continue
        if not any(json.loads(api(f"/rest/v1/{table}?id=eq.{folder}&select=id")) for table in ("hub_posts", "template_submissions", "sticker_submissions", "sound_submissions")):
            unused += [f"{folder}/{name}" for name in sorted(inside)]
    if unused:
        api("/storage/v1/object/community-inbox", "DELETE", {"prefixes": unused})
    print(f"{len(unused)} files that waited deleted")


def clean_public():
    used, start = set(), 0
    while True:
        rows = json.loads(api(f"/rest/v1/hub_posts?status=neq.rejected&order=id&limit={PAGE}&offset={start}&select=picture_path,base_path"))
        used.update(path for row in rows for path in row.values() if path)
        start += PAGE
        if len(rows) < PAGE:
            break
    stored = [f"hub/{name}" for name in names_in("media", "hub")]
    unused = [path for path in stored if path not in used]
    for at in range(0, len(unused), 100):
        api("/storage/v1/object/media", "DELETE", {"prefixes": unused[at:at + 100]})
    print(f"{len(unused)} of {len(stored)} files deleted")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=("review", "clean", "open", "shut"))
    parser.add_argument("country", nargs="?", help="open, shut: two letters, ID for Indonesia")
    parser.add_argument("--env-file", type=Path, default=Path(__file__).resolve().parents[2] / ".env")
    args = parser.parse_args()
    env = uploader.read_env(args.env_file)
    BASE, SECRET = env.get("SUPABASE_URL", "").rstrip("/"), env.get("SUPABASE_SECRET_KEY", "")
    if not uploader.SUPABASE_URL_PATTERN.match(BASE) or not SECRET:
        sys.exit("Set SUPABASE_URL (https://<project-ref>.supabase.co) and SUPABASE_SECRET_KEY in .env (docs/CREDENTIALS.md).")
    if args.command in ("open", "shut"):
        if not re.fullmatch("[A-Z]{2}", args.country or ""):
            parser.error("name the country with two capital letters, ID for Indonesia")
        if args.command == "open":
            api("/rest/v1/hub_countries", "POST", {"country": args.country})
        else:
            api(f"/rest/v1/hub_countries?country=eq.{args.country}", "DELETE")
        print(f"{args.country}: {'open' if args.command == 'open' else 'shut'}")
    else:
        {"review": review, "clean": clean}[args.command]()

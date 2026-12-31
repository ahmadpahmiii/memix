#!/usr/bin/env python3
"""The meme hub (L-73 to L-75): the owner's look at each username, photo, post and written comment before anyone else sees it, and again after a report.

    hub_posts.py review     shows the waiting usernames and photos of people (L-77), then the posts, then the comments, one after the other (reported ones first) and asks:
                            yes, no and why, or later
    hub_posts.py clean      deletes files no post uses any more, public ones and ones that waited
    hub_posts.py open ID    opens the hub in a country (two letters); `shut ID` closes it, and with no country left it is off everywhere
                            (nothing is open while the flag `meme_hub` is off: docs/runbooks/community-flags.md)

Say no to anything that shows: a character, logo or picture from a film, show, game or cartoon (r); a private person, or any child (p); sexual content,
slurs or hate (o); something else that doesn't belong, an advert for one (x). Swearing is OK. Read the words too: they can say what the picture doesn't.
Watch a video to its end, with the sound on: music that isn't theirs is a no (r).
A comment: no to hurting someone (o), naming or finding a private person (p), an address, a number or an advert (x).
A username: no to hurting someone, a full real name, a number or an address, and to passing for somebody famous, a brand or Memix. A photo: no to a child, to somebody famous
or a character, to anything sexual or hateful; the person's own face is fine.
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
ENDINGS = {"picture": "jpg", "base": "jpg", "video": "mp4"}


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


def redraw(data, target, most=4096):
    """A new picture from the pixels, so nothing else in a stranger's file comes along. Never one that is small as a file but huge once it is open, nor with a side over [most]."""
    with tempfile.NamedTemporaryFile(suffix=".jpg") as sent:
        sent.write(data)
        sent.flush()
        subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "jpeg_pipe", "-max_pixels", "17000000", "-i", sent.name, "-frames:v", "1",
                        "-vf", f"scale='min(iw,{most})':'min(ih,{most})':force_original_aspect_ratio=decrease", "-map_metadata", "-1", "-q:v", "3", str(target)], check=True, timeout=60)


def redraw_video(data, target):
    """As redraw, for a video: new pictures and new sound, no other track, no data about where or with what it was filmed, and never longer than the app allows."""
    with tempfile.NamedTemporaryFile(suffix=".mp4") as sent:
        sent.write(data)
        sent.flush()
        subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-f", "mov", "-enable_drefs", "0", "-protocol_whitelist", "file", "-max_pixels", "17000000", "-i", sent.name,
                        "-t", "31", "-map", "0:v:0", "-map", "0:a:0?", "-map_metadata", "-1", "-map_chapters", "-1", "-vf", "scale='min(iw,1280)':'min(ih,1280)':force_original_aspect_ratio=decrease:force_divisible_by=2",
                        "-r", "30", "-c:v", "libx264", "-preset", "slow", "-crf", "24", "-maxrate", "2M", "-bufsize", "4M", "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "128k", "-ac", "2",
                        "-movflags", "+faststart", str(target)], check=True, timeout=600)


def show(path):
    if sys.platform == "darwin":
        subprocess.run(["open", "-g", str(path)], check=False)
    print(f"  {path}")


def file_of(post, name, folder):
    """The post's picture or video on this computer, drawn anew; None when it isn't there."""
    path, kind = post[f"{name}_path"], ENDINGS[name]
    data = api(f"/storage/v1/object/media/{path}" if path else f"/storage/v1/object/community-inbox/{post['id']}/{name}.{kind}", missing_ok=True)
    if not data or not (data.startswith(b"\xff\xd8\xff") if kind == "jpg" else data[4:8] == b"ftyp"):
        return None
    target = folder / f"{post['id']}-{name}.{kind}"
    (redraw if kind == "jpg" else redraw_video)(data, target)
    return target


def decide(post, ok, reason, files):
    paths = dict.fromkeys(ENDINGS)
    if ok and not post["picture_path"]:
        for name, file in files.items():
            if file:
                paths[name] = f"hub/{uuid.uuid4()}.{ENDINGS[name]}"
                api(f"/storage/v1/object/media/{paths[name]}", "POST", file.read_bytes(), content_type="video/mp4" if name == "video" else "image/jpeg")
    said = json.loads(api("/rest/v1/rpc/hub_decide", "POST", {"p_post": post["id"], "p_ok": ok, "p_reason": reason, "p_picture": paths["picture"], "p_base": paths["base"], "p_video": paths["video"]}))
    if not post["picture_path"]:
        api("/storage/v1/object/community-inbox", "DELETE", {"prefixes": [f"{post['id']}/{name}.{kind}" for name, kind in ENDINGS.items()]})
    unused = [path for path in (paths.values() if said != "ok" else () if ok else [post[f"{name}_path"] for name in ENDINGS]) if path]
    if unused:
        api("/storage/v1/object/media", "DELETE", {"prefixes": unused})
    if said != "ok":
        print("  its maker deleted it meanwhile")


def ask(may_say_yes=True):
    """What the owner says to one post or comment: y, a letter of REASONS, "" for later, q to stop."""
    while True:
        said = input("  y = yes, r = rights, p = private person or child, o = offensive, x = other, Enter = later, q = stop > ").strip().lower()
        if said in ("", "q") or said in REASONS or (said == "y" and may_say_yes):
            return said


def reports_of(rows):
    return f"  REPORTED: {', '.join(sorted(row['reason'] for row in rows))}" if rows else ""


def yes_or_no(question):
    while (said := input(f"  {question} y = yes, n = no, Enter = later, q = stop > ").strip().lower()) not in ("", "q", "y", "n"):
        pass
    return said


def review_people():
    """False when the owner stopped."""
    fields = "id,username,photo_path,next_username,next_photo,hidden,hub_person_reports(created_at)"
    people = json.loads(api(f"/rest/v1/hub_people?or=(hidden.is.true,next_username.not.is.null,next_photo.not.is.null)&order=hidden.desc,created_at&limit=500&select={fields}"))
    print(f"{len(people)} people waiting")
    with tempfile.TemporaryDirectory() as folder:
        for number, person in enumerate(people, 1):
            if not all(UUID.fullmatch(one) for one in (person["id"], person["next_photo"]) if one):  # they become file names
                sys.exit(f"Unexpected row {person['id']!r}")
            print(f"\n{number}/{len(people)}  now: {person['username'] or 'no username yet'}")
            for step in (look_again, look_at_change):
                if step(person, Path(folder)) == "q":
                    return False
    return True


def look_again(person, folder):
    """A username and a photo that everyone saw, until three people reported them."""
    if not person["hidden"]:
        return ""
    print(f"  REPORTED by {len(person['hub_person_reports'])} people")
    photo = person["photo_path"] and api(f"/storage/v1/object/media/{person['photo_path']}", missing_ok=True)
    if photo:
        (folder / f"{person['id']}-now.jpg").write_bytes(photo)  # drawn by this script when it was accepted
        show(folder / f"{person['id']}-now.jpg")
    said = yes_or_no("May both stay?")
    if said in ("y", "n"):
        api("/rest/v1/rpc/hub_person_checked", "POST", {"p_person": person["id"], "p_ok": said == "y"})
    if said == "n" and person["photo_path"]:
        api("/storage/v1/object/media", "DELETE", {"prefixes": [person["photo_path"]]})
        person["photo_path"] = None
    return said


def look_at_change(person, folder):
    username, photo = person["next_username"], person["next_photo"]
    name_said = yes_or_no(f"New username {username!r}?") if username else "n"
    if name_said in ("", "q"):
        return name_said
    waiting, path = f"people/{photo}.jpg", None
    if photo:
        file = folder / f"{person['id']}-new.jpg"
        try:
            redraw(api(f"/storage/v1/object/community-inbox/{waiting}", missing_ok=True) or b"", file, most=512)
        except subprocess.SubprocessError:
            print("  its photo is not there or can't be read, so it goes")
            file = None
        if file:
            show(file)
            said = yes_or_no("New photo?")
            if said in ("", "q"):
                return said
            if said == "y":
                path = f"hub/{uuid.uuid4()}.jpg"
                api(f"/storage/v1/object/media/{path}", "POST", file.read_bytes(), content_type="image/jpeg")
    if not username and not photo:
        return ""
    done = json.loads(api("/rest/v1/rpc/hub_person_decide", "POST", {"p_person": person["id"], "p_ok": name_said == "y", "p_username": username, "p_photo": photo, "p_path": path})) == "ok"
    if not done:
        print("  they changed it meanwhile: it comes again in the next review")
    # Nobody needs these any more. A photo that was exchanged meanwhile is already gone.
    if photo:
        api("/storage/v1/object/community-inbox", "DELETE", {"prefixes": [waiting]})
    unused = path if not done else person["photo_path"] if path else None
    if unused:
        api("/storage/v1/object/media", "DELETE", {"prefixes": [unused]})
    return ""


def review():
    if review_people() and review_posts():
        review_comments()


def review_comments():
    fields = "id,words,language,created_at,hub_comment_reports(reason),hub_posts(words)"
    waiting = json.loads(api(f"/rest/v1/hub_comments?status=in.(hidden,pending)&words=not.is.null&order=status,created_at&limit=500&select={fields}"))
    print(f"\n{len(waiting)} comments waiting")
    for number, comment in enumerate(waiting, 1):
        print(f"\n{number}/{len(waiting)}  {comment['language']}  {comment['created_at'][:16]}{reports_of(comment['hub_comment_reports'])}")
        print(f"  under: {comment['hub_posts']['words']!r}\n  comment: {comment['words']!r}")
        said = ask()
        if said == "q":
            return
        if said:
            json.loads(api("/rest/v1/rpc/hub_decide_comment", "POST", {"p_comment": comment["id"], "p_ok": said == "y", "p_reason": REASONS.get(said)}))


def review_posts():
    """False when the owner stopped."""
    fields = "id,name,words,preset,language,status,kind,duration_ms,picture_path,base_path,video_path,is_version,is_answer,created_at,hub_reports(reason)"
    waiting = json.loads(api(f"/rest/v1/hub_posts?status=in.(hidden,pending)&order=status,created_at&limit=200&select={fields}"))
    print(f"{len(waiting)} waiting")
    with tempfile.TemporaryDirectory() as folder:
        for number, post in enumerate(waiting, 1):
            if not UUID.fullmatch(post["id"]):  # it becomes a file name
                sys.exit(f"Unexpected row {post['id']!r}")
            what = "  a version" if post["is_version"] else "  an answer" if post["is_answer"] else ""
            print(f"\n{number}/{len(waiting)}  {post['language']}  {post['created_at'][:16]}{'  VIDEO' if post['kind'] == 'video' else ''}{what}{reports_of(post['hub_reports'])}")
            print(f"  words: {post['words']!r}")
            # The words others find in their version come from here, and someone could have written different ones by hand.
            slots = [text for slot in (post["preset"] or {}).get("captionSlots", []) for text in (slot.get("sample") or {}).values() if " ".join(str(text).split()) not in post["words"]]
            if slots:
                print(f"  BUT its version says: {slots!r}")
            try:
                files = {name: file_of(post, name, Path(folder)) for name in (("picture", "video") if post["kind"] == "video" else ("picture", "base"))}
            except subprocess.SubprocessError:
                files = {"picture": None}
            complete = files["picture"] and (post["kind"] == "photo" or files["video"])
            if not complete:
                print("  its picture or video is not there (yet) or can't be read; say x if it still is so tomorrow")
            # Two pictures of a photo meme: the second is what others get for their own version, and must be the same meme without its words.
            for file in files.values():
                if file:
                    show(file)
            said = ask(complete)
            if said == "q":
                return False
            if said:
                decide(post, said == "y", REASONS.get(said), files)
    return True


def names_in(bucket, prefix):
    found, start = [], 0
    while True:
        files = json.loads(api(f"/storage/v1/object/list/{bucket}", "POST", {"prefix": prefix, "limit": PAGE, "offset": start, "sortBy": {"column": "name", "order": "asc"}}))
        found += [file["name"] for file in files]
        start += PAGE
        if len(files) < PAGE:
            return found


def every(table, fields):
    found = []
    while True:
        rows = json.loads(api(f"/rest/v1/{table}&order=id&limit={PAGE}&offset={len(found)}&select={fields}"))
        found += rows
        if len(rows) < PAGE:
            return found


def clean():
    clean_inbox()
    clean_public()


def clean_inbox():
    """The inbox is shared with sounds, templates and stickers: only a folder that holds a meme's files and nothing else, and has no row anywhere, goes.
    A row is always there before its files."""
    unused = []
    for folder in filter(UUID.fullmatch, names_in("community-inbox", "")):
        inside = set(names_in("community-inbox", folder))
        if not inside or not inside <= {f"{name}.{kind}" for name, kind in ENDINGS.items()}:
            continue
        if not any(json.loads(api(f"/rest/v1/{table}?id=eq.{folder}&select=id")) for table in ("hub_posts", "template_submissions", "sticker_submissions", "sound_submissions")):
            unused += [f"{folder}/{name}" for name in sorted(inside)]
    # A photo is there a moment before its row. The names first: what is saved meanwhile is in the list of rows.
    photos = names_in("community-inbox", "people")
    wanted = {f"{row['next_photo']}.jpg" for row in every("hub_people?next_photo=not.is.null", "next_photo")}
    unused += [f"people/{name}" for name in photos if name not in wanted]
    for at in range(0, len(unused), 100):
        api("/storage/v1/object/community-inbox", "DELETE", {"prefixes": unused[at:at + 100]})
    print(f"{len(unused)} files that waited deleted")


def clean_public():
    rows = every("hub_posts?status=neq.rejected", "picture_path,base_path,video_path") + every("hub_people?photo_path=not.is.null", "photo_path")
    used = {path for row in rows for path in row.values() if path}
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

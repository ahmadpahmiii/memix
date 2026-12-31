#!/usr/bin/env python3
"""The Google accounts that post to the meme hub or share templates (L-76): who sent something, and deleting an account for somebody who asks by mail.

    accounts.py who ID         which account sent this post or template (the id is in the names of the files hub_posts.py and community_templates.py show)
    accounts.py who EMAIL      everything this account sent that is still in the log
    accounts.py who USERNAME   the account behind a username of the meme hub (L-77), and everything it sent
    accounts.py delete EMAIL   deletes the account with its username and photo, the memes it posted, what it said under its username and the templates that
                               still wait; asks first

Only look somebody up for a reason: a report, a question from the person, or an official request that the lawyer has read. What it prints is personal data: don't copy it
anywhere it doesn't have to be. Before a deletion, make sure the mail came from that address. A template that was accepted stays, with nobody's name; the line of
something reported or refused stays for 90 days (docs/pm/policy/privacy-policy.md).

Needs SUPABASE_URL and SUPABASE_SECRET_KEY in .env (owner's Mac). Desktop tool, standard library only.
"""
import argparse
import importlib.util
import json
import re
import sys
from pathlib import Path

spec = importlib.util.spec_from_file_location("upload_media", Path(__file__).resolve().parent / "upload_media.py")
uploader = importlib.util.module_from_spec(spec)
spec.loader.exec_module(uploader)

UUID = re.compile(r"[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
USERNAME = re.compile(r"[a-z0-9_]{3,20}")
EMAIL = re.compile(r"[^\s@]+@[^\s@]+\.[^\s@]+")
PAGE = 200
WAITING = {"posts": ("picture.jpg", "base.jpg", "video.mp4"), "templates": ("poster.jpg", "picture.jpg")}


def api(path, method="GET", body=None, missing_ok=False):
    status, _, answer = uploader.request(BASE + path, method, {"apikey": SECRET, "Content-Type": "application/json"}, None if body is None else json.dumps(body).encode())
    if status == 404 and missing_ok:
        return None
    if status not in (200, 201, 204):
        sys.exit(f"{method} {path.split('?')[0]} answered {status}: {answer[:200].decode(errors='replace')}")
    return json.loads(answer) if answer else None


def who(asked):
    if UUID.fullmatch(asked):
        lines = api(f"/rest/v1/sent_log?item=eq.{asked}")
    elif USERNAME.fullmatch(asked):
        people = api(f"/rest/v1/hub_people?or=(username.eq.{asked},next_username.eq.{asked})&select=account")
        if not people:
            return print("Nobody has this username.")
        account = people[0]["account"]
        print(f"account {account}  {', '.join(google_addresses(account)) or 'no address'}")
        lines = api(f"/rest/v1/sent_log?account=eq.{account}&order=sent_at.desc")
    else:
        lines = api("/rest/v1/rpc/sent_by", "POST", {"p_email": asked})
    for line in lines:
        notes = [f"{word} {line[column][:16]}" for word, column in (("reported or refused", "flagged_at"), ("deleted", "gone_at")) if line[column]]
        print(f"{line['sent_at'][:16]}  {line['kind']:8}  {line['item']}  {line['email']}  account {line['account']}{'  ' if notes else ''}{', '.join(notes)}")
    if not lines:
        print("Nothing in the log. A line goes when its sender deletes the post, or 90 days later when it was reported or refused.")


def account_of(email):
    """Its id. The accounts themselves are asked too, not only the log: somebody can have signed in and never sent a thing."""
    found, page = {line["account"] for line in api("/rest/v1/rpc/sent_by", "POST", {"p_email": email})}, 1
    while users := api(f"/auth/v1/admin/users?page={page}&per_page={PAGE}")["users"]:
        found.update(user["id"] for user in users if (user.get("email") or "").lower() == email)
        page += 1
    # Only the address Google gave counts: an account's own could have been changed to somebody else's. The list above may leave it out, so each account is asked for alone.
    accounts = [one for one in sorted(found) if email in google_addresses(one)]
    if len(accounts) != 1:
        sys.exit("No account found with this address. If the person is sure, look for it in the dashboard." if not accounts else f"{len(accounts)} accounts have this address: {', '.join(accounts)}. Nothing deleted; look at them in the dashboard.")
    return accounts[0]


def google_addresses(account):
    """What Google said, not the account's own address, which its owner could have changed."""
    user = api(f"/auth/v1/admin/users/{account}", missing_ok=True) or {}
    return [one["identity_data"]["email"].lower() for one in user.get("identities") or [] if one.get("provider") == "google" and (one.get("identity_data") or {}).get("email")]


def delete(email):
    account = account_of(email)
    who(email)
    if input(f"Delete the account of {email}, its username, memes, comments and waiting templates? This can't be undone. Type yes > ").strip().lower() != "yes":
        return print("Nothing deleted.")
    found = api("/rest/v1/rpc/account_files", "POST", {"p_account": account})
    waiting = [f"people/{photo}.jpg" for photo in found["photos"]] + [f"{one}/{name}" for kind in WAITING for one in found[kind] for name in WAITING[kind]]
    # The files first: when that fails, everything is still there to try again.
    for bucket, files in (("media", found["live"]), ("community-inbox", waiting)):
        for at in range(0, len(files), 1000):
            api(f"/storage/v1/object/{bucket}", "DELETE", {"prefixes": files[at:at + 1000]})
    api("/rest/v1/rpc/account_delete", "POST", {"p_account": account})
    api(f"/auth/v1/admin/users/{account}", "DELETE")
    print(f"Deleted, with {len(found['live']) + len(waiting)} files.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=("who", "delete"))
    parser.add_argument("target", help="an id, an email address or a username")
    args = parser.parse_args()
    target = args.target.strip().lower()
    if not (EMAIL.fullmatch(target) or (args.command == "who" and (UUID.fullmatch(target) or USERNAME.fullmatch(target)))):
        sys.exit("Give an email address" + (", a username, or the id of a post or template." if args.command == "who" else "."))
    env = uploader.read_env(Path(__file__).resolve().parents[2] / ".env")
    BASE, SECRET = env.get("SUPABASE_URL", "").rstrip("/"), env.get("SUPABASE_SECRET_KEY", "")
    if not uploader.SUPABASE_URL_PATTERN.match(BASE) or not SECRET:
        sys.exit("Set SUPABASE_URL (https://<project-ref>.supabase.co) and SUPABASE_SECRET_KEY in .env (docs/CREDENTIALS.md).")
    (who if args.command == "who" else delete)(target)

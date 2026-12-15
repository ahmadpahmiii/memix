#!/usr/bin/env python3
"""Checks that a media base URL serves the catalog files correctly, before Remote Config `media_base_url` points at it (P6-07a).

    python3 scripts/media/verify_media_base.py https://media.example.com --listing listing.json [--sample 60 | --all]
    python3 scripts/media/verify_media_base.py https://media.example.com                  # reads the catalog keys live (.env)

For each sampled catalog key it sends HEAD <base>/<key> (no redirects followed) and checks:
- status 200;
- Content-Type equals the one in the listing, else the one for the file extension (upload_media.CONTENT_TYPES);
- Cache-Control has max-age=31536000, and `immutable` unless the base is a supabase.co address (Storage cannot send it);
- Content-Length equals the listing's size when the listing has one;
- Accept-Ranges: bytes on audio and video (Media3 seeks with range requests); a warning, not a failure;
- one made-up key answers 404 (a custom domain that answers 200 for everything would hide missing files).
The sample is every file when the catalog is small, else --sample N spread evenly over the sorted keys, always including one key
of each folder (sounds, waveforms, templates, stickers). Exit 0 only when every check passes. Reads nothing secret from the
network and sends no credentials to the base URL. --listing comes from `migrate_to_r2.py --save-listing`.
Python 3.9 or newer, standard library only.
"""
import argparse
import importlib.util
import re
import sys
import urllib.parse
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]


def _load(name):
    spec = importlib.util.spec_from_file_location(name, HERE / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


migrate = _load("migrate_to_r2")
up = migrate.up
WANTED_MAX_AGE = "max-age=31536000"


def pick(keys, count):
    keys = sorted(keys)
    if count is None or count >= len(keys):
        return keys
    chosen = {keys[int(i * len(keys) / count)] for i in range(count)}
    for folder in sorted({k.split("/")[0] for k in keys}):
        chosen.add(next(k for k in keys if k.startswith(folder + "/")))
    return sorted(chosen)


def check_one(base, key, listed):
    problems, warnings = [], []
    status, headers, _ = up.request(f"{base}/{urllib.parse.quote(key, safe='/-_.~')}", "HEAD", {})
    if status != 200:
        return [f"HTTP {status}"], warnings
    expected = (listed or {}).get("content_type") or up.CONTENT_TYPES.get(Path(key).suffix.lower())
    served = (headers.get("Content-Type") or "").split(";")[0].strip()
    if expected and served != expected:
        problems.append(f"Content-Type {served!r}, expected {expected!r}")
    cache = headers.get("Cache-Control") or ""
    if WANTED_MAX_AGE not in cache:
        problems.append(f"Cache-Control {cache!r} lacks {WANTED_MAX_AGE}")
    elif "immutable" not in cache and not re.search(r"\.supabase\.co$", urllib.parse.urlsplit(base).netloc):
        problems.append(f"Cache-Control {cache!r} lacks immutable")
    size = (listed or {}).get("size")
    if size is not None and int(headers.get("Content-Length", -1)) != size:
        problems.append(f"Content-Length {headers.get('Content-Length')}, expected {size}")
    if served.startswith(("audio/", "video/")) and "bytes" not in (headers.get("Accept-Ranges") or ""):
        warnings.append("no Accept-Ranges: bytes (seeking and preview looping may re-download)")
    return problems, warnings


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("base_url", help="for example https://media.example.com (no trailing slash needed)")
    parser.add_argument("--listing", type=Path, help="listing file from migrate_to_r2.py --save-listing (else the catalog is read live with .env)")
    parser.add_argument("--sample", type=int, default=60)
    parser.add_argument("--all", action="store_true", help="check every catalog key")
    parser.add_argument("--env-file", type=Path, default=ROOT / ".env")
    args = parser.parse_args()
    base = args.base_url.strip().rstrip("/")
    parts = urllib.parse.urlsplit(base)
    local = parts.hostname in ("127.0.0.1", "localhost")
    if not ((parts.scheme == "https" or (parts.scheme == "http" and local)) and parts.hostname):
        sys.exit("The base URL must be an https address (the app refuses cleartext).")
    if parts.username or parts.password or parts.query or parts.fragment or "@" in parts.netloc:
        sys.exit("The base URL must not carry credentials, a query or a fragment.")

    if args.listing:
        bucket, catalog = migrate.read_listing(args.listing)
    else:
        env = up.read_env(args.env_file)
        url, secret = env.get("SUPABASE_URL", "").rstrip("/"), env.get("SUPABASE_SECRET_KEY", "")
        if not up.SUPABASE_URL_PATTERN.match(url) or not secret:
            sys.exit("Give --listing FILE, or set SUPABASE_URL and SUPABASE_SECRET_KEY in .env to read the catalog.")
        bucket, catalog = {}, migrate.list_catalog(url, secret)
    keys = pick(catalog, None if args.all else args.sample)
    print(f"Checking {len(keys)} of {len(catalog)} catalog keys on {base}")

    failures = 0
    for key in keys:
        problems, warnings = check_one(base, key, bucket.get(key))
        for w in warnings:
            print(f"  warning {key}: {w}")
        if problems:
            failures += 1
            print(f"FAIL {key}: {'; '.join(problems)}")
    status, _, _ = up.request(f"{base}/sounds/0000/00/verify-media-base-does-not-exist.m4a", "HEAD", {})
    if status == 200:
        failures += 1
        print("FAIL a made-up key answered 200: the domain must answer 404 for files that are not there")
    elif status != 404:
        print(f"  warning: a made-up key answered HTTP {status} (404 expected)")
    print("All checks pass." if not failures else f"{failures} problem(s) found; do not switch media_base_url yet.")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""Copies every catalog media file from the Supabase Storage bucket 'media' to a Cloudflare R2 bucket, same keys (P6-07a).

    python3 scripts/media/migrate_to_r2.py --save-listing listing.json   # read-only: lists the bucket and the catalog rows
    python3 scripts/media/migrate_to_r2.py --dry-run --listing listing.json   # plan from the file, NO network calls at all
    python3 scripts/media/migrate_to_r2.py                                # the real copy (resumable: run it again after any stop)
    python3 scripts/media/migrate_to_r2.py --deep                         # also re-download every file and compare SHA-256 (after the copy)

What it does
- Lists every object in the bucket (Storage API, secret key) and every key the catalog rows name (sounds.file_path and
  waveform_path, picture_path, templates.poster_path, preview_path and asset_paths, sticker_packs.cover_path, stickers.file_path; inactive rows
  included, read with the secret key), and reconciles them:
    copied      in both: copied
    missing     in the catalog, not in the bucket: reported, never invented (the run exits 1)
    orphans     in the bucket, in no row: listed and not copied, unless --include-orphans
- Copies each file with the SAME key, the Content-Type Storage lists for it, and `Cache-Control: public, max-age=31536000, immutable`
  (keys are immutable: a changed file has a new key). The SHA-256 is stored as the object metadata x-amz-meta-sha256.
- Verifies each copy: bytes received equal the size in the listing, the R2 ETag equals the MD5 of the bytes sent, and a HEAD
  shows the same size, Content-Type and Cache-Control. A key already in R2 is skipped after a HEAD check of size (and header drift is
  reported); a key present with another SIZE is reported as a mismatch and never overwritten. Same-size different content is only
  caught by --deep. So an interrupted run is simply run again.
- --deep: for every key already in R2 it downloads BOTH sides and compares SHA-256 (the stored metadata is ignored).
- --fix-headers: rewrites a present key whose Content-Type or Cache-Control drifted, only after the R2 bytes hash equal to the source.
- Content-Type written: the type listed by Storage, else the extension's, else the served header; compared without any charset suffix.
- Bucket-only keys that do not look like catalog keys (.emptyFolderPlaceholder) are listed as skippedOdd and never fail the run;
  a catalog key of a bad shape does (refused).
- Writes a JSON report (--report, default r2-migration-report.json, gitignored): counts, bytes, mismatches, missing, orphans.
  Exit 0 only when nothing is missing, mismatched, failed or refused.

Rules
- Credentials come from .env only (SUPABASE_URL, SUPABASE_SECRET_KEY for the listing; R2_* for the copy) and are never printed.
  The files are fetched from the anonymous public URL, so the secret key is only ever sent to the Supabase API host.
- --dry-run needs --listing and makes no network call (no .env needed). Make the listing with --save-listing on the owner's Mac.
Python 3.9 or newer, standard library only.
"""
import argparse
import hashlib
import importlib.util
import json
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent


def _load(name):
    spec = importlib.util.spec_from_file_location(name, HERE / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


r2 = _load("r2_client")
up = _load("upload_media")

BUCKET = up.BUCKET
CACHE_CONTROL = r2.IMMUTABLE_CACHE_CONTROL
PAGE = 1000
CATALOG_COLUMNS = {  # table -> (columns holding one key, columns holding a list of keys)
    "sounds": (("file_path", "waveform_path", "picture_path"), ()),
    "templates": (("poster_path", "preview_path"), ("asset_paths",)),
    "sticker_packs": (("cover_path",), ()),
    "stickers": (("file_path",), ()),
}


# ---------------------------------------------------------------- listing (the only part that reads Supabase)

def http_json(url, method, secret, body=None, extra=None):
    headers = {"Authorization": f"Bearer {secret}", "apikey": secret, "Content-Type": "application/json", **(extra or {})}
    status, response_headers, data = up.request(url, method, headers, json.dumps(body).encode() if body is not None else None)
    if status not in (200, 206):
        sys.exit(f"{method} {urllib.parse.urlsplit(url).path}: HTTP {status}")
    return json.loads(data or b"null"), response_headers


def list_bucket(base_url, secret):
    """Every object under the bucket, walking folders (the Storage list call is one level at a time)."""
    found, folders = {}, [""]
    while folders:
        prefix = folders.pop()
        offset = 0
        while True:
            rows, _ = http_json(f"{base_url}/storage/v1/object/list/{BUCKET}", "POST", secret,
                                {"prefix": prefix, "limit": 100, "offset": offset, "sortBy": {"column": "name", "order": "asc"}})
            for row in rows:
                name = prefix + row["name"]
                if row.get("id") is None:  # a folder
                    folders.append(name + "/")
                else:
                    meta = row.get("metadata") or {}
                    found[name] = {"size": meta.get("size"), "content_type": meta.get("mimetype")}
            if len(rows) < 100:
                break
            offset += 100
    return found


def list_catalog(base_url, secret):
    """{key: [table.column, ...]} for every path any catalog row names, active or not."""
    keys = {}
    for table, (single, many) in CATALOG_COLUMNS.items():
        columns = ",".join(single + many)
        start = 0
        while True:
            rows, _ = http_json(f"{base_url}/rest/v1/{table}?select={columns}&order=id", "GET", secret,
                                extra={"Range-Unit": "items", "Range": f"{start}-{start + PAGE - 1}"})
            for row in rows:
                for column in single:
                    if row.get(column):
                        keys.setdefault(row[column], []).append(f"{table}.{column}")
                for column in many:
                    for value in row.get(column) or []:
                        keys.setdefault(value, []).append(f"{table}.{column}")
            if len(rows) < PAGE:
                break
            start += PAGE
    return keys


def read_listing(path):
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    bucket = data.get("bucket")
    catalog = data.get("catalog")
    if isinstance(bucket, list):  # the hand-written form: [{"key": "...", "size": 1, "content_type": "..."}]
        bucket = {o["key"]: {"size": o.get("size"), "content_type": o.get("content_type")} for o in bucket}
    if isinstance(catalog, list):
        catalog = {k: ["listing"] for k in catalog}
    if not isinstance(bucket, dict) or not isinstance(catalog, dict):
        sys.exit(f"{path}: expected {{\"bucket\": [...], \"catalog\": [...]}} (see --save-listing)")
    return bucket, catalog


# ---------------------------------------------------------------- planning

def base_type(value):
    return (value or "").split(";")[0].strip().lower()


def content_type_of(key, listed):
    """The type to write: the listed one, else the extension's; the served header only when neither is known (see copy_one)."""
    return base_type(listed.get("content_type")) or up.CONTENT_TYPES.get(Path(key).suffix.lower())


def key_is_ok(key):
    """The intake key rule without sys.exit: fullmatch, no '..', '//', '/./' or trailing '/'."""
    return bool(up.KEY_PATTERN.fullmatch(key)) and ".." not in key and "//" not in key and "/./" not in key and not key.endswith("/")


def reconcile(bucket, catalog, include_orphans):
    """(to_copy, missing, orphans, refused, skipped_odd). refused: catalog keys the key rule rejects (fails the run).
    skipped_odd: bucket-only keys the rule rejects, such as .emptyFolderPlaceholder (reported, never copied, no effect on the exit code)."""
    refused = sorted(k for k in catalog if not key_is_ok(k))
    skipped_odd = sorted(k for k in bucket if k not in catalog and not key_is_ok(k))
    missing = sorted(k for k in catalog if k not in bucket and key_is_ok(k))
    orphans = sorted(k for k in bucket if k not in catalog and key_is_ok(k))
    to_copy = sorted(k for k in bucket if key_is_ok(k) and (k in catalog or include_orphans))
    return to_copy, missing, orphans, refused, skipped_odd


# ---------------------------------------------------------------- the copy

def fetch_source(base_url, key):
    status, headers, data = up.request(f"{base_url}/storage/v1/object/public/{BUCKET}/{urllib.parse.quote(key, safe='/-_.~')}", "GET", {})
    if status != 200:
        return None, None, f"source GET HTTP {status}"
    return data, headers.get("Content-Type"), None


def copy_one(key, listed, client, base_url, args, report):
    expected_type = content_type_of(key, listed)
    existing = client.head(key)
    size = listed.get("size")
    if existing is not None:
        if size is not None and existing["size"] != size:
            report["mismatches"].append({"key": key, "problem": f"already in R2 with {existing['size']} bytes, source has {size}; not overwritten"})
            return
        drift = base_type(existing["content_type"]) != expected_type or existing["cache_control"] != CACHE_CONTROL
        if args.deep:  # real bytes on both sides, never the stored metadata
            data, _, error = fetch_source(base_url, key)
            if error or hashlib.sha256(data).hexdigest() != hashlib.sha256(client.get(key)).hexdigest():
                report["mismatches"].append({"key": key, "problem": error or "SHA-256 differs between Supabase Storage and R2"})
                return
        if drift and args.fix_headers:
            data, _, error = fetch_source(base_url, key)  # same bytes: a rewrite only fixes the headers
            same = not error and (existing["sha256"] or hashlib.sha256(client.get(key)).hexdigest()) == hashlib.sha256(data).hexdigest()
            if not same:
                report["mismatches"].append({"key": key, "problem": error or "content differs from the source; headers not rewritten"})
                return
        else:
            if drift:
                report["headerDrift"].append({"key": key, "contentType": existing["content_type"], "cacheControl": existing["cache_control"]})
            report["skipped"] += 1
            return
    else:
        data, served_type, error = fetch_source(base_url, key)
        if error:
            report["failed"].append({"key": key, "problem": error})
            return
    if size is not None and len(data) != size:
        report["mismatches"].append({"key": key, "problem": f"downloaded {len(data)} bytes, the listing says {size}"})
        return
    content_type = expected_type or (base_type(served_type) if base_type(served_type) != "application/octet-stream" else None)
    if not content_type:
        report["failed"].append({"key": key, "problem": "no Content-Type listed, none for the extension, none served"})
        return
    etag = client.put(key, data, content_type, CACHE_CONTROL)
    if not etag or ("-" not in etag and etag != hashlib.md5(data).hexdigest()):
        report["mismatches"].append({"key": key, "problem": "R2 ETag is empty or differs from the MD5 of the bytes sent"})
        return
    after = client.head(key)
    if after is None or after["size"] != len(data) or base_type(after["content_type"]) != content_type or after["cache_control"] != CACHE_CONTROL:
        report["mismatches"].append({"key": key, "problem": f"after the copy R2 answers {after}"})
        return
    report["copied"] += 1
    report["bytesCopied"] += len(data)


# ---------------------------------------------------------------- main

def new_report():
    return {"copied": 0, "skipped": 0, "bytesCopied": 0, "mismatches": [], "failed": [], "headerDrift": [], "missing": [], "orphans": [],
            "refused": [], "skippedOdd": [], "planned": 0, "bytesPlanned": 0, "interrupted": False}


def write_report(report, path):
    Path(path).write_text(json.dumps(report, indent=2, sort_keys=True) + "\n", encoding="utf-8")


def print_summary(report, dry_run):
    print(f"\n{'DRY RUN, no network: ' if dry_run else ''}"
          + (f"{report['planned']} files ({report['bytesPlanned']} bytes) would be checked and copied if absent"
             if dry_run else f"copied {report['copied']} ({report['bytesCopied']} bytes), already there {report['skipped']}")
          + f"; missing {len(report['missing'])}, orphans {len(report['orphans'])}, refused keys {len(report['refused'])}, odd bucket-only keys skipped {len(report['skippedOdd'])}"
          + f", mismatches {len(report['mismatches'])}, failed {len(report['failed'])}, header drift {len(report['headerDrift'])}")
    for label in ("missing", "refused", "mismatches", "failed", "headerDrift"):
        for item in report[label][:20]:
            print(f"  {label}: {item}")
    for key in report["skippedOdd"][:20]:
        print(f"  skipped (bucket-only, not a catalog key shape): {key}")
    for key in report["orphans"][:20]:
        print(f"  orphan (in the bucket, in no catalog row): {key}")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--dry-run", action="store_true", help="plan from --listing; makes no network call")
    parser.add_argument("--listing", type=Path, help="read the bucket and catalog listing from this file instead of the network")
    parser.add_argument("--save-listing", type=Path, help="read-only: write the live listing to this file and stop (no R2 needed)")
    parser.add_argument("--include-orphans", action="store_true", help="also copy bucket files no catalog row names")
    parser.add_argument("--deep", action="store_true", help="for files already in R2, re-download both sides and compare SHA-256")
    parser.add_argument("--fix-headers", action="store_true", help="rewrite present keys whose Content-Type or Cache-Control differ")
    parser.add_argument("--report", type=Path, default=ROOT / "r2-migration-report.json")
    parser.add_argument("--env-file", type=Path, default=ROOT / ".env")
    args = parser.parse_args()
    if args.dry_run and not args.listing:
        parser.error("--dry-run makes no network calls, so it needs --listing FILE (make one with --save-listing)")

    report = new_report()
    base_url = ""
    if not args.listing:
        env = up.read_env(args.env_file)
        base_url, secret = env.get("SUPABASE_URL", "").rstrip("/"), env.get("SUPABASE_SECRET_KEY", "")
        if not up.SUPABASE_URL_PATTERN.match(base_url) or not secret:
            sys.exit("Set SUPABASE_URL (https://<project-ref>.supabase.co) and SUPABASE_SECRET_KEY in .env (docs/CREDENTIALS.md).")
        bucket, catalog = list_bucket(base_url, secret), list_catalog(base_url, secret)
        if args.save_listing:
            args.save_listing.write_text(json.dumps({"bucket": bucket, "catalog": catalog}, indent=1, sort_keys=True) + "\n", encoding="utf-8")
            print(f"Listing of {len(bucket)} bucket objects and {len(catalog)} catalog keys written to {args.save_listing}")
            return 0
    else:
        bucket, catalog = read_listing(args.listing)
        if not args.dry_run:  # a saved listing for a real run still needs the source host
            base_url = up.read_env(args.env_file).get("SUPABASE_URL", "").rstrip("/")
            if not up.SUPABASE_URL_PATTERN.match(base_url):
                sys.exit("Set SUPABASE_URL in .env (the files are fetched from its public Storage URL).")

    to_copy, missing, orphans, refused, skipped_odd = reconcile(bucket, catalog, args.include_orphans)
    report.update(missing=[{"key": k, "usedBy": catalog[k]} for k in missing], orphans=orphans, refused=refused, skippedOdd=skipped_odd)
    print(f"bucket {len(bucket)} objects, catalog {len(catalog)} keys: {len(to_copy)} to copy, {len(missing)} missing, "
          f"{len(orphans)} orphans{' (copied)' if args.include_orphans else ' (left)'}, {len(refused)} refused, {len(skipped_odd)} odd bucket-only keys skipped")

    if args.dry_run:
        for key in to_copy:
            listed = bucket[key]
            size = listed.get("size")
            report["planned"] += 1
            report["bytesPlanned"] += size or 0
            print(f"DRY RUN {key}  {size if size is not None else '?'} bytes  {content_type_of(key, listed) or 'NO CONTENT TYPE'}  {CACHE_CONTROL}")
            if content_type_of(key, listed) is None:
                report["failed"].append({"key": key, "problem": "no Content-Type known"})
        print_summary(report, True)
        write_report(report, args.report)
        return 1 if (report["missing"] or report["refused"] or report["failed"]) else 0

    try:
        client = r2.from_env(args.env_file)
    except r2.R2Error as error:
        sys.exit(str(error))
    try:
        for index, key in enumerate(to_copy, 1):
            try:
                copy_one(key, bucket[key], client, base_url, args, report)
            except r2.R2Error as error:
                report["failed"].append({"key": key, "problem": str(error)})
            if index % 25 == 0 or index == len(to_copy):
                print(f"  {index}/{len(to_copy)}  copied {report['copied']}  skipped {report['skipped']}", flush=True)
    except KeyboardInterrupt:
        report["interrupted"] = True
        print("\nInterrupted. Nothing is half-written (each file is one PUT); run the same command again to continue.")
    write_report(report, args.report)
    print_summary(report, False)
    print(f"Report: {args.report}")
    if report["interrupted"]:
        return 130
    return 1 if (report["missing"] or report["mismatches"] or report["failed"] or report["refused"]) else 0


if __name__ == "__main__":
    sys.exit(main())

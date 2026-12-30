#!/usr/bin/env python3
"""Content intake for templates and sticker packs (P4-15a): license gate, preset and file checks, review table, upload, SQL.

Desktop tool, Python 3.9+, standard library only (ffprobe is used to read the preview videos; it never ships in the app).
It follows scripts/media/intake_sounds.py and reuses its license helpers; sounds are not touched by this script.

    intake_catalog.py check    <dir> [--dry-run]        gate every item, print the license table, write review.md
    intake_catalog.py approve  <dir> --all | --ids <id8>,.. --content-ok [--reject <id8>,..] [--by NAME]
    intake_catalog.py approve  <dir> --allow <id8>:<lang>:<masked term> --reason "..."   (owner: a refused term that is a false positive)
    (option for every command, before its name: --extra-list FILE, a test-only refuse list)
    intake_catalog.py sql      <dir> [--dry-run] [-o FILE]   SQL for the approved items (no network); --dry-run prints it only
    intake_catalog.py load     <dir> [--dry-run]        upload the approved items' files, then write load.sql

A folder (content/intake/<name>/, inside the repo) holds:
    manifest.json   {"batch": "<name>", "month": "2026/12", "fixture": false, "categories": [{"id","kind","name":{"en":..},"sort"}]}
    items/*.json    one template or sticker pack each (examples: content/intake/fixtures/items/)
    files/          the media files the items name, paths relative to the folder
    proofs/         license proofs (an https URL or a file under content/ in the repo)
    approvals.json  written by approve: who approved which item, and a hash of everything the approval covered
    review.md, load.sql   written by check and sql / load (committed with the items)

Template item: {"type":"template", "slug", "kind": video_preset|video_overlay|video_cutout|photo_format|photo_template,
  "title", "category_id", "regions", "tags", "poster": "files/x-poster.webp", "preview": "files/x-preview.mp4", "assets": [...],
  "preset": {...}, + license fields, "added_by", "revision"}.
Sticker pack item: {"type":"sticker_pack", "slug", "title", "category_id" (or null), "regions", "tags", "cover": "files/cover.png",
  "stickers": ["files/a.png", "files/b.gif", ...] (this order is the sticker order), + license fields, "added_by", "revision"}.
License fields on every item: source_url, license_type, license_proof, credit. All four are required (the ticket's rule, stricter
than the database, where credit is only required for CC-BY), and all four are listed in the review table.
Community templates (L-27) and stickers (L-33) are written into a folder by community_templates.py pull and community_stickers.py pull: "licensed" by the statement their sender agreed to, with
no credit and no preview video. Look at each as its docstring says, then check, approve and load as any other item.

Rules
- License gate: as the sounds (PRD, Content and licensing policy, owner 11 Nov 2026): CC0, CC-BY (credit names the author and
  source) and own are accepted; royalty-free and licensed need the owner's separate approval and are refused here. Every item
  needs source_url, license_type, license_proof (https URL or a file under content/) and a credit line ("Memix" for the
  project's own work; a CC-BY credit names the author and source). The gate runs at check, approve, sql and load, so an item edited after approval is
  refused. No YouTube rips: a source_url on youtube.com or youtu.be is refused.
- Template preset: version 1; at most 8 entries per list; slots have an id and an English label; whole-number times of at most 7
  digits (the same rules as template_preset_valid in the 20261201100000 migration, plus what the app's TemplateSpec reads:
  accepts video|photo|any, keying and photoFormat only on the kinds that read them, known effect and style ids, 0 to 1 fractions).
- Files: poster .webp up to 60 KB (9:16 for video kinds, 4:5 for photo kinds); preview .mp4 up to 2 MB, 3 to 6 s, muted H.264;
  template assets up to 10 MB (the bucket limit); stickers PNG, GIF or WebP by their real bytes (never the name), up to 2 MB each
  (catalog choice), still long side up to 2048 px, animated up to 1024 px, 300 frames, one loop up to 30 s (the app's limits,
  StickerAnimationCatalog), no APNG; the cover is a still PNG or WebP up to 512 px and 256 KB.
- Keys (immutable, under media_base_url): templates/<yyyy>/<mm>/<id>-poster.webp, -preview.mp4, -asset-<n>.<ext>;
  stickers/<yyyy>/<mm>/<packid>/cover.<ext> and <stickerid>.<ext>. id = uuid5(source_url, plus #r<revision> when set).
- A fixture folder ("fixture": true) is for tests: sql works (banner on top), load refuses it (load --dry-run still prints the plan), so fixtures never reach the live bucket.
- Content rule (P6-09, Play content-rating flag F5; scripts/media/content_rules.py): sexual terms, slurs and strong profanity are
  refused in every text field (titles in all languages, tags, category names, caption labels and samples, credit, source_url), from one list
  per language in scripts/media/content_rules/. Mild crude humor is allowed. A hit shows the masked term and the field. A false
  positive: `approve <dir> --allow <id8>:<lang>:<masked> --reason "..."` (owner; recorded in approvals.json "_allow"). The script cannot
  judge pictures or video: review.md has a checklist line per item and `approve` needs `--content-ok` (the owner looked). `--extra-list
  FILE` adds a test list (scripts/media/content_rules/test-extra.txt), used by the fixtures-broken check.
- Hook for later rules: RULE_HOOKS (below). L-05 (flash check, CC-BY credit line in the app, Report pack) is a proposal the owner has
  not approved, so no rule is registered.
- Insert-only: load.sql is `on conflict do nothing`, and upload_media skips a key that exists without comparing contents. An edited item
  needs a `revision` bump (new id, new keys); the old row is set inactive by hand.
- Proofs are text snapshots (URL, license text, date, author) or cropped images with no account names, emails or browser tabs; no browser
  screenshots of logged-in pages; keep a folder's files under about 20 MB and never commit raw originals.
- Secrets: .env only, through upload_media.py, never printed. check, approve and sql need none; --dry-run sends nothing.
"""
import argparse
import datetime
import hashlib
import importlib.util
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent


def _load(name):
    spec = importlib.util.spec_from_file_location(name, HERE / f"{name}.py")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


content_rules = _load("content_rules")  # P6-09: the refuse lists
sounds = _load("intake_sounds")  # license helpers, the shared SQL quoting, the uploader loader
TEMPLATE_CATALOG = ROOT / "core/model/src/commonMain/kotlin/app/memix/core/model/template/TemplateCatalog.kt"
EFFECT_CATALOG = ROOT / "core/model/src/commonMain/kotlin/app/memix/core/model/project/EffectCatalog.kt"
PANEL_CELLS = range(2, 7)  # PhotoFormatCatalog.PANELS_MIN_CELLS..PANELS_MAX_CELLS
STARTER_MANIFEST = ROOT / "content/starter-sounds/manifest.json"

VIDEO_KINDS = ("video_preset", "video_overlay", "video_cutout")
PHOTO_KINDS = ("photo_format", "photo_template")
KEYED_KINDS = ("video_overlay", "video_cutout")
TITLE_LANGS = sounds.TITLE_LANGS
MAX_LIST = 8  # template_preset_valid
TIME_FIELDS = ("lengthMs", "startMs", "durationMs", "atMs")
MAX_TIME = 9_999_999
POSTER_MAX_BYTES = 60 * 1024
PREVIEW_MAX_BYTES = 2 * 1024 * 1024
PREVIEW_SECONDS = (3.0, 6.0)
POSTER_WIDTH = (240, 1080)  # catalog choice, so a poster is neither a thumbnail nor a photo
ASPECT = {"video": 9 / 16, "photo": 4 / 5}
ASSET_EXT = (".mp4", ".webp", ".png", ".jpg", ".jpeg")
STICKER_MAX_BYTES = 2 * 1024 * 1024  # catalog choice (the app takes 15 MB from a user's own file)
STICKER_STILL_SIDE, STICKER_ANIMATED_SIDE, STICKER_MAX_FRAMES, STICKER_MAX_LOOP_MS = 2048, 1024, 300, 30_000
SHORT_DELAY_MS, DEFAULT_DELAY_MS = 20, 100  # StickerAnimationCatalog.SHORT/DEFAULT_FRAME_DELAY
COVER_MAX_SIDE, COVER_MAX_BYTES = 512, 256 * 1024
PACK_MAX_STICKERS = 40  # catalog choice
SLUG = re.compile(r"^[a-z0-9][a-z0-9-]*$")
HEX_COLOR = re.compile(r"^#[0-9A-Fa-f]{6}$")
BANNED_HOSTS = re.compile(r"^https?://([a-z0-9-]+\.)*(youtube\.com|youtu\.be|youtube-nocookie\.com)(/|$)", re.I)
TEMPLATE_CATEGORY = {"video": re.compile(r"^template_video_[a-z0-9_]+$"), "photo": re.compile(r"^template_photo_[a-z0-9_]+$")}
STICKER_CATEGORY = re.compile(r"^sticker_[a-z0-9_]+$")
# L-27, L-33: their items come from community_templates.py and community_stickers.py
COMMUNITY_CATEGORIES = ("template_photo_community", "template_video_community", "sticker_community")

# Later content rules (L-05, not approved): each hook is called as hook(item, files) and returns a list of problem strings.
# `files` maps a file role ("poster", "preview", "asset", "sticker", "cover") to the list of Paths of that item.
EXTRA_LIST = None  # --extra-list FILE: a test-only refuse list, read only when passed
ALLOWED = {}  # item id -> {(field, "lang:masked:hash6"), ...}: terms the owner allowed for that item (approvals.json "_allow")
ALLOW_RECORDS = {}  # item id -> the raw "_allow" entries; they are part of the approval hash, so a hand edit voids the approval


def content_rule_hook(item, files):
    """P6-09: refuse sexual terms, slurs and strong profanity in any text field (titles in every language, tags, captions, credit, source_url)."""
    return content_rules.problems(item, ALLOWED.get(item.get("id"), ()), EXTRA_LIST, item.get("id", "?")[:8])


RULE_HOOKS = [content_rule_hook]


# ---------------------------------------------------------------- values read from the app's own sources

def const_values(path, pattern):
    return set(re.findall(pattern, path.read_text(encoding="utf-8"))) if path.is_file() else set()


def known_styles():
    return const_values(TEMPLATE_CATALOG, r'const val \w+_STYLE = "([a-z_]+)"')


def known_effects():
    return const_values(EFFECT_CATALOG, r'\bdef\("([a-z_0-9]+)"')


def known_photo_formats():
    formats = const_values(TEMPLATE_CATALOG, r'const val PHOTO_FORMAT_\w+ = "([a-z_]+)"')
    for count in PANEL_CELLS:
        formats |= {f"cols-{count}", f"rows-{count}"} | ({f"grid-{count}"} if count >= 3 else set())
    return formats


def starter_sound_ids():
    if not STARTER_MANIFEST.is_file():
        return set()
    return {s["id"] for s in json.loads(STARTER_MANIFEST.read_text(encoding="utf-8"))["sounds"]}


# ---------------------------------------------------------------- file facts (bytes only)

def png_facts(data):
    if data[:8] != b"\x89PNG\r\n\x1a\n" or data[12:16] != b"IHDR" or len(data) < 33:
        return None
    width, height = struct.unpack(">II", data[16:24])
    return {"format": "png", "width": width, "height": height, "delays": [], "loop": None, "apng": b"acTL" in data[:512]}


def gif_facts(data):
    if data[:6] not in (b"GIF87a", b"GIF89a") or len(data) < 14:
        return None
    width, height = struct.unpack("<HH", data[6:10])
    flags, pos, delays, loop, delay = data[10], 13, [], None, 0
    if flags & 0x80:
        pos += 3 * (2 << (flags & 7))
    try:
        while pos < len(data):
            block = data[pos]
            if block == 0x3B:
                break
            if block == 0x21:
                label = data[pos + 1]
                if label == 0xF9:
                    delay = struct.unpack("<H", data[pos + 4:pos + 6])[0] * 10
                elif label == 0xFF and data[pos + 3:pos + 14] == b"NETSCAPE2.0" and data[pos + 14:pos + 16] == b"\x03\x01":
                    loop = struct.unpack("<H", data[pos + 16:pos + 18])[0]
                pos += 2
            elif block == 0x2C:
                local = data[pos + 9]
                delays.append(delay)
                delay = 0
                pos += 10 + (3 * (2 << (local & 7)) if local & 0x80 else 0) + 1
            else:
                return None
            while data[pos] != 0:  # sub-blocks
                pos += data[pos] + 1
            pos += 1
    except IndexError:
        return None
    return {"format": "gif", "width": width, "height": height, "delays": delays, "loop": loop, "apng": False} if delays else None


def webp_facts(data):
    if len(data) < 20 or data[:4] != b"RIFF" or data[8:12] != b"WEBP" or struct.unpack("<I", data[4:8])[0] + 8 > len(data):
        return None
    pos, width, height, delays, loop, animated = 12, 0, 0, [], None, False
    while pos + 8 <= len(data):
        tag, size = data[pos:pos + 4], struct.unpack("<I", data[pos + 4:pos + 8])[0]
        body = data[pos + 8:pos + 8 + size]
        if tag == b"VP8X" and len(body) >= 10:
            animated = bool(body[0] & 2)
            width, height = int.from_bytes(body[4:7], "little") + 1, int.from_bytes(body[7:10], "little") + 1
        elif tag == b"VP8 " and len(body) >= 10 and not width:
            width, height = struct.unpack("<HH", body[6:10])
            width, height = width & 0x3FFF, height & 0x3FFF
        elif tag == b"VP8L" and len(body) >= 5 and not width:
            bits = int.from_bytes(body[1:5], "little")
            width, height = (bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1
        elif tag == b"ANIM" and len(body) >= 6:
            loop = struct.unpack("<H", body[4:6])[0]
        elif tag == b"ANMF" and len(body) >= 16:
            delays.append(int.from_bytes(body[12:15], "little"))
        pos += 8 + size + (size & 1)
    if not width or (animated and not delays):
        return None
    return {"format": "webp", "width": width, "height": height, "delays": delays if animated else [], "loop": loop, "apng": False}


def image_facts(data):
    return png_facts(data) or gif_facts(data) or webp_facts(data)


def loop_ms(delays):
    """One loop as the app plays it: a delay of 20 ms or less counts as 100 ms."""
    return sum(DEFAULT_DELAY_MS if d <= SHORT_DELAY_MS else d for d in delays)


def probe_video(path):
    """(duration seconds, [codec types], video codec) of an mp4 with ffprobe, or None when it can't be read."""
    if not shutil.which("ffprobe"):
        sys.exit("ffprobe is required to check preview videos (desktop intake only; it never ships in the app).")
    try:
        out = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_type,codec_name:format=duration", "-of", "json", str(path)],
                             check=True, capture_output=True, text=True).stdout
        info = json.loads(out)
        streams = info.get("streams", [])
        return float(info["format"]["duration"]), [s.get("codec_type") for s in streams], next((s.get("codec_name") for s in streams if s.get("codec_type") == "video"), None)
    except (subprocess.CalledProcessError, ValueError, KeyError, TypeError):
        return None


# ---------------------------------------------------------------- the license gate

def license_problems(item):
    """The license fields of any catalog item. Mirrors the sound gate (same constants and helpers)."""
    problems = []

    def text(name):
        value = item.get(name)
        if not isinstance(value, str) or not value.strip() or sounds.PLACEHOLDER.match(value):
            problems.append(f"{name} is missing")
            return None
        return value.strip()

    source_url, license_type, proof = text("source_url"), text("license_type"), text("license_proof")
    # L-27 (owner, 27 Dec 2026): what a person sent in and said they may share is "licensed", and only such an item is. Nobody is named, so it has no credit.
    community = item.get("category_id") in COMMUNITY_CATEGORIES
    if community or str(source_url).startswith("community:"):
        if not (community and license_type == "licensed" and re.fullmatch(r"community:[0-9a-f-]{36}", str(source_url)) and proof and sounds.proof_ok(proof)):
            problems.append(f"a community template or sticker comes from community_templates.py or community_stickers.py: category one of {', '.join(COMMUNITY_CATEGORIES)}, "
                            "license_type licensed, source_url community:<id>, and its proof file")
        return problems
    if license_type is not None and license_type not in sounds.ACCEPTED_LICENSES:
        if license_type in sounds.NEEDS_OWNER_APPROVAL:
            problems.append(f"license_type '{license_type}' needs the owner's separate approval; this script accepts only {', '.join(sounds.ACCEPTED_LICENSES)}")
        else:
            problems.append(f"license_type '{license_type}' is outside the accepted set {', '.join(sounds.ACCEPTED_LICENSES)}")
    if source_url:
        if BANNED_HOSTS.match(source_url):
            problems.append("a YouTube source is refused (no rips)")
        elif license_type != "own" and not sounds.URL.match(source_url):
            problems.append("source_url must be the http(s) page where the item and its license are shown")
        elif license_type == "own" and not (sounds.URL.match(source_url) or source_url.startswith("own:")):
            problems.append("source_url for own work is a page URL or 'own:<where it was made>'")
    if proof and not sounds.proof_ok(proof):
        problems.append(f"license_proof '{proof}' is neither an https URL nor a file under content/ in this repo (path from the repo root)")
    credit = item.get("credit")
    credit = credit.strip() if isinstance(credit, str) else None
    if not credit:
        problems.append("credit is missing (own work: 'Memix' or the maker's name; CC-BY: author and source)")
    if credit is not None and sounds.PLACEHOLDER.match(credit):
        problems.append("credit is a placeholder")
    title = item.get("title")
    title_values = [str(v).strip().lower() for v in title.values()] if isinstance(title, dict) else []
    if license_type == "CC-BY" and credit and (credit.lower() in title_values or not sounds.CC_BY_CREDIT.search(credit)):
        problems.append("a CC-BY credit must be more than the title: name the author and source, e.g. 'Title by Author, Source (CC BY 4.0)'")
    license_url = item.get("license_url")
    if license_url and license_type in ("CC0", "CC-BY"):
        found = sounds.license_url_type(license_url)
        if found is None:
            problems.append(f"license_url '{license_url}' is not CC0 or CC-BY (NC, SA and ND bar redistribution)")
        elif found != license_type:
            problems.append(f"license_url says {found} but license_type is {license_type}")
    return problems


def common_problems(item, categories):
    problems = license_problems(item)
    if not isinstance(item.get("slug"), str) or not SLUG.match(item["slug"]):
        problems.append("slug must be lower-case letters, digits and -")
    title = item.get("title")
    if not isinstance(title, dict) or not str(title.get("en", "")).strip():
        problems.append("title.en is missing")
    else:
        if any(not isinstance(v, str) for v in title.values()):
            problems.append("every title must be text")
        elif any(len(v) > 60 for v in title.values()):
            problems.append("a title is longer than 60 characters")
        if set(title) - set(TITLE_LANGS):
            problems.append(f"title languages must be {', '.join(TITLE_LANGS)}; found {', '.join(sorted(set(title) - set(TITLE_LANGS)))}")
    regions = item.get("regions", ["global"])
    if not isinstance(regions, list) or not regions or not all(isinstance(r, str) and sounds.REGION.match(r) for r in regions):
        problems.append("regions must be a list of 'global' or two-letter upper-case country codes")
    tags = item.get("tags", [])
    if not isinstance(tags, list) or not all(isinstance(t, str) and t.strip() for t in tags) or len(tags) > 10:
        problems.append("tags must be a list of at most 10 non-empty strings")
    if not str(item.get("added_by", "")).strip():
        problems.append("added_by is missing")
    revision = item.get("revision", 0)
    if not isinstance(revision, int) or isinstance(revision, bool) or revision < 0:
        problems.append("revision must be a whole number, 0 or more")
    return problems


# ---------------------------------------------------------------- template preset

def is_int(value):
    return isinstance(value, int) and not isinstance(value, bool)


def fraction_problem(label, value, low=0.0, high=1.0):
    ok = isinstance(value, (int, float)) and not isinstance(value, bool) and low <= value <= high
    return None if ok else f"{label} must be a number from {low} to {high}"


def localized_problem(label, value, required=True):
    if not isinstance(value, dict) or not all(isinstance(k, str) and isinstance(v, str) for k, v in value.items()):
        return f"{label} must be an object of language to text"
    if required and not str(value.get("en", "")).strip():
        return f"{label}.en is required (English is the fallback)"
    if set(value) - set(TITLE_LANGS):
        return f"{label} languages must be {', '.join(TITLE_LANGS)}"
    return None


def preset_problems(preset, kind):
    """The shape template_preset_valid accepts and TemplateSpec reads, and what each kind needs (TECHNICAL_DESIGN, Template preset)."""
    if not isinstance(preset, dict):
        return ["preset must be an object"]
    problems = []
    if not (is_int(preset.get("version")) and preset["version"] == 1):
        problems.append("preset.version must be 1 (the newest version the app reads, TemplateSpec.SUPPORTED_VERSION)")
    duration = preset.get("durationMs")
    if duration is not None and not (is_int(duration) and 1 <= duration <= MAX_TIME):
        problems.append("preset.durationMs must be a whole number of milliseconds, 1 or more, at most 7 digits")
    lists = {}
    for name in ("mediaSlots", "captionSlots", "soundCues", "effects"):
        value = preset.get(name, [])
        if not isinstance(value, list) or len(value) > MAX_LIST or not all(isinstance(x, dict) for x in value):
            problems.append(f"preset.{name} must be a list of at most {MAX_LIST} objects")
            value = []
        lists[name] = value
        for entry in value:
            for field in TIME_FIELDS:
                if field in entry and not (is_int(entry[field]) and 0 <= entry[field] <= MAX_TIME):
                    problems.append(f"{name}[{entry.get('id', entry.get('soundId', entry.get('effectId', '?')))}].{field} must be a whole number of ms (0 to {MAX_TIME})")
    if not lists["mediaSlots"] and not (kind == "photo_template" and lists["captionSlots"]):
        problems.append("a template needs at least one media slot, or a caption slot on its own picture (photo_template)")
    for name in ("mediaSlots", "captionSlots"):
        ids = [s.get("id") for s in lists[name]]
        if not all(isinstance(i, str) and i.strip() for i in ids):
            problems.append(f"every {name} entry needs a string id")
        elif len(set(ids)) != len(ids):
            problems.append(f"{name} ids must be unique")
        for slot in lists[name]:
            where = f"{name}[{slot.get('id')}]"
            if (p := localized_problem(f"{where}.label", slot.get("label"))):
                problems.append(p)
            if "sample" in slot and (p := localized_problem(f"{where}.sample", slot["sample"])):
                problems.append(p)
    for slot in lists["mediaSlots"]:
        accepts = slot.get("accepts", "any")
        if accepts not in ("video", "photo", "any"):
            problems.append(f"mediaSlots[{slot.get('id')}].accepts must be video, photo or any (the app reads anything else as any)")
        elif kind in PHOTO_KINDS and accepts == "video":
            problems.append(f"mediaSlots[{slot.get('id')}]: a photo template takes photos, not video")
    styles, effects, sound_ids = known_styles(), known_effects(), starter_sound_ids()
    for slot in lists["captionSlots"]:
        where = f"captionSlots[{slot.get('id')}]"
        if "maxLength" in slot and not (is_int(slot["maxLength"]) and 1 <= slot["maxLength"] <= 100):
            problems.append(f"{where}.maxLength must be a whole number from 1 to 100 (TemplateCatalog.CAPTION_MAX_CHARACTERS)")
        for field in ("centerX", "centerY"):
            if field in slot and (p := fraction_problem(f"{where}.{field}", slot[field])):
                problems.append(p)
        for field, low, high in (("scale", 0.1, 10), ("rotation", -360, 360)):
            if field in slot and (p := fraction_problem(f"{where}.{field}", slot[field], low, high)):
                problems.append(p)
        style = slot.get("style")
        if style is not None and not (isinstance(style, dict) and isinstance(style.get("fontId"), str) and is_int(style.get("color"))
                                      and "outlineColor" in style and (style["outlineColor"] is None or is_int(style["outlineColor"]))):
            problems.append(f"{where}.style must be a caption style as the app writes it (fontId, color, outlineColor)")
        if slot.get("styleId") is not None and slot["styleId"] not in styles:
            problems.append(f"{where}.styleId '{slot['styleId']}' is not a style the app has ({', '.join(sorted(styles))}); an unknown id would read as the default")
    for cue in lists["soundCues"]:
        if not isinstance(cue.get("soundId"), str) or not sounds.UUID.match(cue["soundId"]):
            problems.append("soundCues[].soundId must be a catalog sound's lower-case UUID")
        if "volume" in cue and (p := fraction_problem("soundCues[].volume", cue["volume"])):
            problems.append(p)
    for cue in lists["effects"]:
        if not isinstance(cue.get("effectId"), str) or cue["effectId"] not in effects:
            problems.append(f"effects[].effectId '{cue.get('effectId')}' is not an effect of the app's registry (EffectCatalog)")
    if kind in PHOTO_KINDS:
        for name in ("soundCues", "effects"):
            if lists[name]:
                problems.append(f"a photo template has no {name} (a photo build ignores them)")
        if "keying" in preset:
            problems.append("keying belongs to video_overlay and video_cutout")
    if kind in KEYED_KINDS and not isinstance(preset.get("keying"), dict):
        problems.append(f"{kind} needs preset.keying (the color that becomes see-through)")
    if kind not in KEYED_KINDS and "keying" in preset:
        problems.append("keying belongs to video_overlay and video_cutout")
    keying = preset.get("keying")
    if isinstance(keying, dict):
        if not isinstance(keying.get("color"), str) or not HEX_COLOR.match(keying["color"]):
            problems.append("keying.color must look like #00B140")
        for field in ("strength", "softness", "centerX", "centerY"):
            if field in keying and (p := fraction_problem(f"keying.{field}", keying[field])):
                problems.append(p)
        if "widthFraction" in keying and (p := fraction_problem("keying.widthFraction", keying["widthFraction"], 0.05, 1.0)):
            problems.append(p)
    photo_format = preset.get("photoFormat")
    if photo_format is not None:
        if kind not in PHOTO_KINDS:
            problems.append("photoFormat belongs to the photo kinds")
        elif photo_format not in known_photo_formats():
            problems.append(f"photoFormat '{photo_format}' is not one of {', '.join(sorted(known_photo_formats()))} (missing means plain)")
    if duration and kind in VIDEO_KINDS:
        for cue in lists["soundCues"] + lists["effects"]:
            if is_int(cue.get("atMs")) and cue["atMs"] >= duration:
                problems.append("a sound cue or effect starts at or after the end of the template (durationMs)")
    return problems


def preset_warnings(preset, kind):
    warns = []
    if isinstance(preset, dict):
        if kind == "photo_format" and "photoFormat" not in preset:
            warns.append("photo_format without preset.photoFormat opens a plain photo project")
        known = starter_sound_ids()
        for cue in preset.get("soundCues", []) if isinstance(preset.get("soundCues"), list) else []:
            if isinstance(cue, dict) and cue.get("soundId") not in known:
                warns.append(f"sound {cue.get('soundId')} is not a starter sound: it must be live in the sounds table before the template is")
        for slot in (preset.get("captionSlots") or []) + (preset.get("mediaSlots") or []):
            if isinstance(slot, dict) and isinstance(slot.get("label"), dict):
                missing = [l for l in TITLE_LANGS if not str(slot["label"].get(l, "")).strip()]
                if missing:
                    warns.append(f"slot {slot.get('id')} label has no {', '.join(missing)} (falls back to English)")
                    break
    return warns


# ---------------------------------------------------------------- files

def item_file(folder, relative, problems, label):
    """The file as a path inside the folder, or None (with a problem added)."""
    if not isinstance(relative, str) or not relative or Path(relative).is_absolute():
        problems.append(f"{label} must be a relative path inside the folder")
        return None
    path = folder / relative
    if not sounds.inside(path, folder):
        problems.append(f"{label} '{relative}' leaves the folder")
        return None
    if not path.is_file():
        problems.append(f"{label} '{relative}' not found")
        return None
    return path


def poster_problems(path, kind):
    problems = []
    data = path.read_bytes()
    facts = webp_facts(data)
    if path.suffix.lower() != ".webp" or facts is None or facts["delays"]:
        return [f"poster {path.name} must be a still WebP (checked by its bytes, not its name)"]
    if len(data) > POSTER_MAX_BYTES:
        problems.append(f"poster is {len(data)} bytes; the limit is {POSTER_MAX_BYTES} (60 KB)")
    side = "video" if kind in VIDEO_KINDS else "photo"
    ratio = facts["width"] / facts["height"]
    if abs(ratio - ASPECT[side]) > 0.01:
        problems.append(f"poster is {facts['width']} x {facts['height']}; a {side} template poster is {'9:16' if side == 'video' else '4:5'}")
    if not POSTER_WIDTH[0] <= facts["width"] <= POSTER_WIDTH[1]:
        problems.append(f"poster width {facts['width']} px is outside {POSTER_WIDTH[0]} to {POSTER_WIDTH[1]}")
    return problems


def preview_problems(path):
    data = path.read_bytes()
    if path.suffix.lower() != ".mp4" or data[4:8] != b"ftyp":
        return [f"preview {path.name} must be an .mp4 file (checked by its bytes)"]
    problems = []
    if len(data) > PREVIEW_MAX_BYTES:
        problems.append(f"preview is {len(data)} bytes; the limit is {PREVIEW_MAX_BYTES} (2 MB)")
    probed = probe_video(path)
    if probed is None:
        return problems + [f"ffprobe cannot read {path.name}"]
    seconds, kinds, codec = probed
    if "audio" in kinds:
        problems.append("preview must be muted (it has an audio track)")
    if codec != "h264":
        problems.append(f"preview video is {codec}; the app's players take H.264")
    if not PREVIEW_SECONDS[0] <= seconds <= PREVIEW_SECONDS[1]:
        problems.append(f"preview is {seconds:.1f} s; it must be {PREVIEW_SECONDS[0]:.0f} to {PREVIEW_SECONDS[1]:.0f} s")
    return problems


def asset_problems(path):
    data = path.read_bytes()
    if path.suffix.lower() not in ASSET_EXT:
        return [f"asset {path.name}: extension must be one of {', '.join(ASSET_EXT)} (the bucket's allowed types)"]
    problems = []
    if len(data) > 10 * 1024 * 1024:
        problems.append(f"asset {path.name} is over the bucket's 10 MB limit")
    if path.suffix.lower() == ".mp4":
        if data[4:8] != b"ftyp" or probe_video(path) is None:
            problems.append(f"asset {path.name} is not a readable mp4")
    elif (facts := image_facts(data)) is None or facts["format"] == "gif":
        problems.append(f"asset {path.name} is not a readable WebP, PNG or JPEG picture")
    return problems


def sticker_problems(path, cover=False):
    data = path.read_bytes()
    facts = image_facts(data)
    if facts is None:
        return [f"{path.name} is not a readable PNG, GIF or WebP"], None
    expected = {".png": "png", ".gif": "gif", ".webp": "webp"}.get(path.suffix.lower())
    problems = []
    if expected != facts["format"]:
        problems.append(f"{path.name} is a {facts['format'].upper()} inside, but its extension says {path.suffix}")
    if facts["apng"]:
        problems.append(f"{path.name} is an animated PNG; the app plays GIF and WebP animations only")
    frames, side = len(facts["delays"]), max(facts["width"], facts["height"])
    animated = frames > 1
    if cover:
        if facts["format"] == "gif":
            problems.append("the cover must be a PNG or WebP (a WebP may move: the tile of a community sticker does)")
        if side > COVER_MAX_SIDE or len(data) > COVER_MAX_BYTES:
            problems.append(f"cover is {facts['width']} x {facts['height']}, {len(data)} bytes; the limit is {COVER_MAX_SIDE} px and {COVER_MAX_BYTES} bytes")
        return problems, facts
    if len(data) > STICKER_MAX_BYTES:
        problems.append(f"{path.name} is {len(data)} bytes; the catalog limit is {STICKER_MAX_BYTES}")
    if side > (STICKER_ANIMATED_SIDE if animated else STICKER_STILL_SIDE):
        problems.append(f"{path.name} is {side} px on its long side; the limit is {STICKER_ANIMATED_SIDE if animated else STICKER_STILL_SIDE} px")
    if frames > STICKER_MAX_FRAMES:
        problems.append(f"{path.name} has {frames} frames; the limit is {STICKER_MAX_FRAMES}")
    if animated and loop_ms(facts["delays"]) > STICKER_MAX_LOOP_MS:
        problems.append(f"{path.name} loops for {loop_ms(facts['delays']) / 1000:.1f} s; the limit is {STICKER_MAX_LOOP_MS // 1000} s")
    return problems, {**facts, "animated": animated}


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


# ---------------------------------------------------------------- items

def item_id(item):
    """Always derived (uuid5 of source_url, plus #r<revision>); a hand-set id is reported by evaluate, never used."""
    revision = item.get("revision")
    seed = str(item.get("source_url") or "") + (f"#r{revision}" if is_int(revision) and revision else "")
    return str(uuid.uuid5(uuid.NAMESPACE_URL, seed))


def month_of(manifest):
    return manifest["month"]


def keys_of(item, manifest, files):
    """(local path, storage key) for every file of the item, in upload order."""
    month, rid = month_of(manifest), item["id"]
    pairs = []
    if item["type"] == "template":
        pairs.append((files["poster"][0], f"templates/{month}/{rid}-poster.webp"))
        if files["preview"]:
            pairs.append((files["preview"][0], f"templates/{month}/{rid}-preview.mp4"))
        for n, path in enumerate(files["asset"], 1):
            pairs.append((path, f"templates/{month}/{rid}-asset-{n}{path.suffix.lower()}"))
    else:
        pairs.append((files["cover"][0], f"stickers/{month}/{rid}/cover{files['cover'][0].suffix.lower()}"))
        for path in files["sticker"]:
            pairs.append((path, f"stickers/{month}/{rid}/{sticker_id(rid, path)}{path.suffix.lower()}"))
    return pairs


def sticker_id(pack_id, path):
    return str(uuid.uuid5(uuid.NAMESPACE_URL, f"{pack_id}/{path.name}"))


def check_item(item, folder, manifest, declared_categories):
    """-> (problems, warnings, files by role, facts). Everything an item needs to be accepted."""
    problems, warns, files, facts = common_problems(item, declared_categories), [], {}, {}
    kind = item.get("kind")
    if item.get("type") == "template":
        if kind not in VIDEO_KINDS + PHOTO_KINDS:
            problems.append(f"kind must be one of {', '.join(VIDEO_KINDS + PHOTO_KINDS)}")
        side = "video" if kind in VIDEO_KINDS else "photo"
        category = item.get("category_id")
        if not isinstance(category, str) or not TEMPLATE_CATEGORY[side].match(category):
            problems.append(f"category_id must look like template_{side}_<name> for a {kind} (the chips sort by it)")
        elif category not in declared_categories:
            warns.append(f"category {category} is not in manifest.json categories: it must already exist in the categories table")
        if kind in VIDEO_KINDS + PHOTO_KINDS:
            problems += preset_problems(item.get("preset"), kind)
            warns += preset_warnings(item.get("preset"), kind)
        poster = item_file(folder, item.get("poster"), problems, "poster")
        # A community template has no preview video (L-27): its Template screen shows the poster.
        preview = None if "preview" not in item and category in COMMUNITY_CATEGORIES else item_file(folder, item.get("preview"), problems, "preview")
        assets = [item_file(folder, a, problems, "asset") for a in item.get("assets", [])]
        files = {"poster": [poster] if poster else [], "preview": [preview] if preview else [], "asset": [a for a in assets if a]}
        if poster and kind in VIDEO_KINDS + PHOTO_KINDS:
            problems += poster_problems(poster, kind)
        if preview:
            problems += preview_problems(preview)
        for path in files["asset"]:
            problems += asset_problems(path)
        if kind in KEYED_KINDS and not any(p.suffix.lower() == ".mp4" for p in files["asset"]):
            problems.append(f"{kind} needs the template's own video (an .mp4) in assets")
        if kind == "photo_template" and not any(p.suffix.lower() in (".webp", ".png", ".jpg", ".jpeg") for p in files["asset"]):
            problems.append("photo_template needs the template picture in assets")
    elif item.get("type") == "sticker_pack":
        category = item.get("category_id")
        if category is not None and (not isinstance(category, str) or not STICKER_CATEGORY.match(category)):
            problems.append("category_id is null or looks like sticker_<name>")
        elif category and category not in declared_categories:
            warns.append(f"category {category} is not in manifest.json categories: it must already exist in the categories table")
        cover = item_file(folder, item.get("cover"), problems, "cover")
        listed = item.get("stickers")
        paths = []
        if not isinstance(listed, list) or not 1 <= len(listed) <= PACK_MAX_STICKERS:
            problems.append(f"stickers must be a list of 1 to {PACK_MAX_STICKERS} files")
        else:
            paths = [item_file(folder, s, problems, "sticker") for s in listed]
        files = {"cover": [cover] if cover else [], "sticker": [p for p in paths if p]}
        if cover:
            cover_problems, _ = sticker_problems(cover, cover=True)
            problems += cover_problems
        seen = {}
        for path in files["sticker"]:
            sticker_issues, info = sticker_problems(path)
            problems += sticker_issues
            facts[str(path)] = info
            digest = sha(path)
            if digest in seen:
                problems.append(f"{path.name} is the same picture as {seen[digest]}")
            seen[digest] = path.name
        if len({p.name for p in files["sticker"]}) != len(files["sticker"]):
            problems.append("two stickers share a file name (the sticker ids come from it)")
    else:
        problems.append("type must be 'template' or 'sticker_pack'")
    for hook in RULE_HOOKS:
        problems += hook(item, files)
    return list(dict.fromkeys(problems)), warns, files, facts


def canonical_hash(item, files, manifest):
    """What the owner approved: the whole item, every file's bytes in order, the proof file, and the manifest's month and categories."""
    proof = sounds.proof_file(item.get("license_proof") or "")
    parts = {"item": item, "month": manifest.get("month"), "categories": manifest.get("categories", []), "files": [[role, sha(p)] for role in sorted(files) for p in files[role]],
             "allow": ALLOW_RECORDS.get(item.get("id"), []), "content_rule_checked": True,
             "proof": sha(proof) if proof else None}
    return hashlib.sha256(json.dumps(parts, sort_keys=True, ensure_ascii=False).encode()).hexdigest()


# ---------------------------------------------------------------- folder

def load_folder(folder):
    if not (folder / "manifest.json").is_file():
        sys.exit(f"{folder / 'manifest.json'} not found (see the docstring: python3 scripts/media/intake_catalog.py --help)")
    if not sounds.inside(folder, ROOT / "content"):
        sys.exit(f"{folder} must be inside content/ in the repo (content/intake/<name>), so proof paths stay repo-relative.")
    manifest = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
    if not isinstance(manifest.get("batch"), str) or not sounds.SAFE_NAME.match(manifest["batch"]):
        sys.exit("manifest.json: 'batch' must use only letters, digits, _ and -")
    if not isinstance(manifest.get("month"), str) or not re.fullmatch(r"[0-9]{4}/(0[1-9]|1[0-2])", manifest["month"]):
        sys.exit("manifest.json: 'month' must look like 2026/12")
    items = []
    for path in sorted((folder / "items").glob("*.json")):
        item = json.loads(path.read_text(encoding="utf-8"))
        item["_file"] = path.name
        for name in sounds.STRIPPED:
            if isinstance(item.get(name), str):
                item[name] = (item[name].strip() or None) if name == "credit" else item[name].strip()
        if isinstance(item.get("title"), dict):
            item["title"] = {k: sounds.unicodedata.normalize("NFC", v) if isinstance(v, str) else v for k, v in item["title"].items()}
        if "id" in item:
            item["_given_id"] = item["id"]
        item["id"] = item_id(item)
        items.append(item)
    return manifest, items


def clean(item):
    return {k: v for k, v in item.items() if k not in ("_file", "_given_id")}


def approvals_path(folder):
    return folder / "approvals.json"


def read_approvals(folder):
    path = approvals_path(folder)
    return json.loads(path.read_text(encoding="utf-8")) if path.is_file() else {}


def evaluate(folder):
    """-> manifest, [(item, problems, warnings, files, facts)] with duplicate ids and missing categories folded in."""
    manifest, items = load_folder(folder)
    categories = manifest.get("categories", [])
    declared = {c["id"] for c in categories if isinstance(c, dict) and isinstance(c.get("id"), str)} if isinstance(categories, list) else set()
    up = sounds.load_uploader()
    ALLOWED.clear()
    records = read_approvals(folder).get("_allow") or {}
    ALLOW_RECORDS.clear()
    ALLOW_RECORDS.update(records)
    ALLOWED.update({i: {(a.get("field"), a["key"]) for a in v if isinstance(a, dict) and "key" in a} for i, v in records.items()})
    results, seen = [], {}
    for item in items:
        problems, warns, files, facts = check_item(clean(item), folder, manifest, declared)
        if "_given_id" in item:
            problems.append("id is derived from source_url (and revision); remove it from the item")
        if not manifest.get("fixture") and (item.get("added_by") == "fixture" or "fixture" in (item.get("tags") if isinstance(item.get("tags"), list) else [])
                                            or any(isinstance(item.get(f), str) and ("own:memix/fixtures" in item[f] or "content/intake/fixtures" in item[f])
                                                   for f in ("source_url", "license_proof"))):
            problems.append("this is fixture content (added_by, tag, source_url or proof says fixture) in a folder that is not a fixture set; it must never reach the live catalog")
        if not problems:
            for path, key in keys_of(clean(item), manifest, files):  # the same key rule upload_media applies, so sql and load refuse the same things
                try:
                    up.check_key(key, path)
                except SystemExit as error:
                    problems.append(str(error.code))
                    break
        if item["id"] in seen:
            problems.append(f"same id as {seen[item['id']]} (same source_url); use another source or a 'revision'")
        seen[item["id"]] = item["_file"]
        results.append((item, problems, warns, files, facts))
    for problem in category_problems(manifest):
        results.append(({"id": "manifest", "_file": "manifest.json", "type": "manifest", "title": {"en": "manifest.json"}}, [problem], [], {}, {}))
    return manifest, results


def category_problems(manifest):
    cats = manifest.get("categories", [])
    if not isinstance(cats, list):
        return ["manifest.json: categories must be a list"]
    problems = []
    for cat in cats:
        ok = isinstance(cat, dict) and isinstance(cat.get("id"), str) and cat.get("kind") in ("template", "sticker")
        if ok:
            prefix_ok = (TEMPLATE_CATEGORY["video"].match(cat["id"]) or TEMPLATE_CATEGORY["photo"].match(cat["id"])) if cat["kind"] == "template" \
                else STICKER_CATEGORY.match(cat["id"])
            ok = bool(prefix_ok) and isinstance(cat.get("name"), dict) and bool(str(cat["name"].get("en", "")).strip()) \
                and all(isinstance(v, str) for v in cat["name"].values()) and not set(cat["name"]) - set(TITLE_LANGS) \
                and (cat.get("sort", 0) == 0 or is_int(cat["sort"])) and not isinstance(cat.get("sort", 0), bool)
        if not ok:
            problems.append(f"categories entry {cat!r:.80}: needs an id (template_video_* or template_photo_* with kind template; sticker_* with kind sticker), "
                            "name.en (languages en, id, es, pt, hi) and a whole-number sort")
    problems += content_rules.problems([c.get("name") for c in cats if isinstance(c, dict)], (), EXTRA_LIST)
    return problems


def short(item):
    return item["id"][:8]


def title_of(item):
    return (item.get("title") or {}).get("en", "?") if isinstance(item.get("title"), dict) else "?"


def md(text):
    return sounds.md(text)


def table(results, approvals, folder, manifest):
    """The license table: every license field of every item, plus what the owner needs to open (proof, files)."""
    lines = ["| # | Type | id | Title (en) | source_url | license_type | license_proof | credit | Files | Status |",
             "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |"]
    n = 0
    for item, problems, _, files, _ in results:
        if item.get("type") == "manifest":
            continue
        n += 1
        count = sum(len(v) for v in files.values())
        size = sum(p.stat().st_size for v in files.values() for p in v)
        approved = approvals.get(item["id"], {}).get("hash") == canonical_hash(clean(item), files, manifest) if not problems and files else False
        status = "REFUSED" if problems else ("approved" if approved else "pending")
        lines.append(f"| {n} | {item.get('kind', item.get('type'))} | {short(item)} | {md(title_of(item))} | {md(item.get('source_url'))} | "
                     f"{md(item.get('license_type'))} | {md(item.get('license_proof'))} | {md(item.get('credit'))} | {count} files, {size / 1024:.1f} KB | {status} |")
    return lines


def to_look_at(item):
    """What a template brings besides its poster, which doesn't have to match it: its files and its words."""
    preset = item.get("preset") if isinstance(item.get("preset"), dict) else {}
    slots = [s for s in preset.get("captionSlots") or [] if isinstance(s, dict)]
    return [("also open", path) for path in item.get("assets") or []] + [
        ("words", " / ".join(dict.fromkeys(str(t) for t in slot["sample"].values()))) for slot in slots if isinstance(slot.get("sample"), dict)]


def checklist(results, approvals):
    """One line per item for the owner: the script cannot judge pictures or video (P6-09)."""
    lines = ["", "## Content rule checklist (owner, by eye)", "",
             "Sexual content, slurs and strong profanity are refused; mild crude humor is OK. The script scanned the text only. Look at the poster, "
             "preview and every sticker, then approve with `--content-ok`.", ""]
    for item, problems, _, files, _ in results:
        if item.get("type") == "manifest":
            continue
        done = approvals.get(item["id"], {}).get("content_rule_checked") is True
        line = content_rules.checklist_line(f"{short(item)} {md(title_of(item))}", "poster, preview or stickers")
        lines.append(line.replace("[ ]", "[x]") if done else line)
        lines += [f"  - {what}: {md(value)}" for what, value in to_look_at(item)]
    return lines


def cmd_check(args):
    manifest, results = evaluate(args.folder)
    approvals = read_approvals(args.folder)
    refused = 0
    for item, problems, warns, _, _ in results:
        label = f"{item.get('_file', '?')} {short(item) if item['id'] != 'manifest' else ''} {title_of(item)}".replace("  ", " ")
        if problems:
            refused += 1
            print(f"REFUSED {label}")
            for p in problems:
                print(f"    - {p}")
        else:
            print(f"ok      {label}")
        for w in warns:
            print(f"warning {label}: {w}")
    lines = table(results, approvals, args.folder, manifest) + checklist(results, approvals)
    print("\n" + "\n".join(lines))
    head = [f"# Review table: {manifest['batch']}", "",
            f"{len(results) - refused} items pass, {refused} refused." + (" FIXTURES: original test art, never uploaded to the live bucket." if manifest.get("fixture") else ""),
            "Accepted licenses: CC0, CC-BY with a credit, own (owner rule, 11 Nov 2026). Open each source and proof, look at the poster, preview and stickers, then approve with "
            f"`python3 scripts/media/intake_catalog.py approve {args.folder.relative_to(ROOT)} --all` (or `--ids`, `--reject`).", ""]
    if refused:
        head2 = ["", "## Refused (fix the item, then run check again)", ""]
        for item, problems, _, _, _ in results:
            if problems:
                head2.append(f"- {item.get('_file')}: {md('; '.join(problems))}")
        lines += head2
    if args.dry_run:
        print(f"\ndry run: {len(results) - refused} pass, {refused} refused; nothing written")
    else:
        (args.folder / "review.md").write_text("\n".join(head + lines) + "\n", encoding="utf-8")
        print(f"\n{len(results) - refused} pass, {refused} refused. Review table: {args.folder / 'review.md'}")
    return 1 if refused else 0


def pick(items, prefixes):
    chosen = []
    for prefix in prefixes:
        found = [i for i in items if i["id"].startswith(prefix)]
        if len(found) != 1:
            sys.exit(f"'{prefix}' matches {len(found)} items; give a longer id prefix.")
        chosen.append(found[0])
    return chosen


def cmd_approve(args):
    if not (args.all or args.ids or args.reject or args.allow):
        sys.exit("Say what to approve: --all, --ids <id8>,..., --reject <id8>,... or --allow <id8>:<lang>:<masked term> --reason ...")
    if args.allow and not args.reason:
        sys.exit("--allow needs --reason \"why this hit is a false positive\" (it is recorded in approvals.json)")
    if (args.all or args.ids) and not args.content_ok:
        sys.exit("Look at the posters, previews and stickers and listen where there is audio: " + content_rules.CHECKLIST.format(what="picture or sound")
                 + ". Then run approve again with --content-ok (it is recorded). Allow a false positive with --allow.")
    manifest, results = evaluate(args.folder)
    approvals = read_approvals(args.folder)
    if args.allow:
        record_allowances(args, results, approvals)
        manifest, results = evaluate_with(args.folder, approvals)
    by_id = {item["id"]: (problems, files) for item, problems, _, files, _ in results}
    items = [r[0] for r in results if r[0].get("type") != "manifest"]
    rejected = set(approvals.get("_rejected", []))  # a refusal stays until approve --ids takes it back
    chosen = [i for i in items if i["id"] not in rejected] if args.all else pick(items, sounds.ids_arg(args.ids))
    skipped = 0
    now = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    for item in chosen:
        problems, files = by_id[item["id"]]
        if problems:
            skipped += 1
            print(f"NOT approved {short(item)} {title_of(item)}: {'; '.join(problems)}")
            continue
        approvals[item["id"]] = {"by": args.by, "at": now, "hash": canonical_hash(clean(item), files, manifest), "content_rule_checked": True}
        rejected.discard(item["id"])
        print(f"approved {short(item)} {title_of(item)}")
    for item in pick(items, sounds.ids_arg(args.reject)):
        approvals.pop(item["id"], None)
        approvals.get("_allow", {}).pop(item["id"], None)  # its allowances go with it
        rejected.add(item["id"])
        print(f"rejected {short(item)} {title_of(item)}")
    if rejected or "_rejected" in approvals:
        approvals["_rejected"] = sorted(rejected)
    if approvals or approvals_path(args.folder).exists():
        approvals_path(args.folder).write_text(json.dumps(approvals, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    return 1 if skipped else 0


def record_allowances(args, results, approvals):
    """--allow <id8>:<lang>:<masked term> --reason: the owner's call on a false positive; kept in approvals.json under "_allow"."""
    now = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    for spec in args.allow.split(","):
        prefix, _, wanted = spec.strip().partition(":")
        found = [r for r in results if r[0].get("type") != "manifest" and r[0]["id"].startswith(prefix.lower())]
        if len(found) != 1 or not wanted:
            sys.exit(f"--allow '{spec}': use <id8>:<lang>:<masked term> (the id prefix must match one item)")
        item = found[0][0]
        hits = [(path, key) for path, _, matched, key in content_rules.findings(clean(item), EXTRA_LIST) if content_rules.matches_allow(wanted, matched, key)]
        if not hits:
            sys.exit(f"--allow '{spec}': {short(item)} has no refused term '{wanted}'")
        entries = approvals.setdefault("_allow", {}).setdefault(item["id"], [])
        for path, key in hits:
            if not any(e.get("key") == key and e.get("field") == path for e in entries):
                entries.append({"key": key, "field": path, "reason": args.reason, "by": args.by, "at": now})
            print(f"allowed {short(item)} {key} in {path}: {args.reason}")


def evaluate_with(folder, approvals):
    """Re-run the gate after the allowances changed (they are read from approvals.json, so write it first)."""
    approvals_path(folder).write_text(json.dumps(approvals, indent=2, sort_keys=True) + "\n", encoding="utf-8")
    return evaluate(folder)


def approved_items(folder, manifest, results, approvals):
    """Items that pass the gate now and carry a matching approval; refused ones are reported."""
    passing, failures = [], 0
    for item, problems, _, files, facts in results:
        if item.get("type") == "manifest":
            if problems:
                failures += 1
                print(f"REFUSED manifest.json: {'; '.join(problems)}")
            continue
        if not problems and approvals.get(item["id"], {}).get("hash") != canonical_hash(clean(item), files, manifest):
            problems = ["not approved, or changed after it was approved; run approve"]
        elif not problems and approvals[item["id"]].get("content_rule_checked") is not True:
            problems = ["the content rule was not confirmed by eye; run approve --content-ok"]
        if problems:
            failures += 1
            print(f"REFUSED {short(item)} {title_of(item)}: {'; '.join(problems)}")
            continue
        passing.append((item, files, facts))
    if any(r[0].get("type") == "manifest" and r[1] for r in results):
        return [], failures  # a damaged manifest means no SQL and no upload at all
    return passing, failures


# ---------------------------------------------------------------- SQL

def q(text):
    return sounds.sql_text(text)


def text_array(values):
    return "array[" + ", ".join(q(v) for v in values) + "]::text[]"


def json_sql(value):
    return q(json.dumps(value, ensure_ascii=False, separators=(",", ":"))) + "::jsonb"


def shared_sql(item):
    return (f"{json_sql(item['title'])}, {q(item['category_id']) if item.get('category_id') else 'null'}, "
            f"{text_array(item.get('regions', ['global']))}, {text_array(item.get('tags', []))}")


def license_sql(item, approval):
    credit = q(item["credit"].strip()) if item.get("credit") else "null"
    return f"{q(item['source_url'])}, {q(item['license_type'])}, {q(item['license_proof'])}, {credit}, {q(item['added_by'])}, {q(approval['by'])}, {q(approval['at'])}, true"


def write_sql(manifest, passing, approvals):
    templates = [(i, f) for i, f, _ in passing if i["type"] == "template"]
    packs = [(i, f, facts) for i, f, facts in passing if i["type"] == "sticker_pack"]
    head = [f"-- Catalog batch {manifest['batch']} (P4-15a): {len(templates)} templates, {len(packs)} sticker packs, owner-approved, generated by scripts/media/intake_catalog.py."]
    if manifest.get("fixture"):
        head += ["-- FIXTURES: original test art for the loader. For a local or throwaway database only; never run on the live project."]
    head += ["-- Needs migration 20261230230000_publishing_rules.sql.",
             "-- Apply AFTER the files are uploaded (load does that first): the rows are active as soon as they exist.",
             "-- INSERT-ONLY: every statement is `on conflict do nothing`, so re-running is safe but an edited item changes nothing. To change a loaded item,",
             "-- bump its `revision` (new id, new keys, new row) and set the old row inactive. Takedown: update public.templates|sticker_packs set is_active = false where id = '...';", "begin;"]
    out = list(head)
    cats = manifest.get("categories", [])
    if cats:
        out.append("insert into public.categories (id, kind, name, sort) values\n" + ",\n".join(
            f"  ({q(c['id'])}, {q(c['kind'])}, {json_sql(c['name'])}, {int(c.get('sort', 0))})" for c in cats) + "\non conflict (id) do nothing;")
    if templates:
        rows = []
        for item, files in templates:
            keys = dict((str(p), k) for p, k in keys_of(item, manifest, files))
            poster = keys[str(files["poster"][0])]
            preview = q(keys[str(files["preview"][0])]) if files["preview"] else "null"
            assets = [keys[str(p)] for p in files["asset"]]
            rows.append(f"  ({q(item['id'])}, {q(item['kind'])}, {shared_sql(item)},\n   {q(poster)}, {preview}, {text_array(assets)},\n"
                        f"   {json_sql(item['preset'])},\n   {license_sql(item, approvals[item['id']])})")
        out.append("insert into public.templates (id, kind, title, category_id, regions, tags, poster_path, preview_path, asset_paths, preset,\n"
                   "                              source_url, license_type, license_proof, credit, added_by, approved_by, approved_at, is_active)\nvalues\n" + ",\n".join(rows) + "\non conflict (id) do nothing;")
    if packs:
        rows = [f"  ({q(item['id'])}, {shared_sql(item)},\n   {q(dict((str(p), k) for p, k in keys_of(item, manifest, files))[str(files['cover'][0])])},\n   {license_sql(item, approvals[item['id']])})"
                for item, files, _ in packs]
        out.append("insert into public.sticker_packs (id, title, category_id, regions, tags, cover_path, source_url, license_type, license_proof, credit, added_by, approved_by, approved_at, is_active)\nvalues\n"
                   + ",\n".join(rows) + "\non conflict (id) do nothing;")
        stickers = []
        for item, files, facts in packs:
            keys = dict((str(p), k) for p, k in keys_of(item, manifest, files))
            for order, path in enumerate(files["sticker"]):
                stickers.append(f"  ({q(sticker_id(item['id'], path))}, {q(item['id'])}, {q(keys[str(path)])}, {'true' if facts[str(path)]['animated'] else 'false'}, {order})")
        out.append("insert into public.stickers (id, pack_id, file_path, animated, sort)\nvalues\n" + ",\n".join(stickers) + "\non conflict (id) do nothing;")
    out.append("commit;")
    return "\n".join(out) + "\n"


def cmd_sql(args):
    manifest, results = evaluate(args.folder)
    approvals = read_approvals(args.folder)
    passing, failures = approved_items(args.folder, manifest, results, approvals)
    if not passing:
        sys.exit("No approved items. Run check, then approve.")
    sql = write_sql(manifest, passing, approvals)
    if args.dry_run:
        print(sql)
        print(f"-- dry run: {len(passing)} items, {failures} refused; nothing written")
    else:
        target = args.output or args.folder / "load.sql"
        target.write_text(sql, encoding="utf-8")
        print(f"{len(passing)} items in {target} ({failures} refused).")
    return 1 if failures else 0


def cmd_load(args):
    manifest, results = evaluate(args.folder)
    if manifest.get("fixture") and not args.dry_run:
        sys.exit("This folder is a fixture set (manifest.json: fixture true): it is never uploaded (--dry-run shows the plan). Use `sql` for a local database.")
    up = sounds.load_uploader()
    env = up.read_env(args.env_file)
    base_url, secret = env.get("SUPABASE_URL", "").rstrip("/"), env.get("SUPABASE_SECRET_KEY", "")
    target = getattr(args, "target", "supabase")  # "r2" after the P6-07 move: same keys, R2_* from .env
    if target == "r2":
        args.r2 = up.open_r2(args)
    elif not args.dry_run and (not up.SUPABASE_URL_PATTERN.match(base_url) or not secret):
        sys.exit("Set SUPABASE_URL (https://<project-ref>.supabase.co) and SUPABASE_SECRET_KEY in .env (docs/CREDENTIALS.md).")
    base_url = base_url or "https://<project-ref>.supabase.co"
    approvals = read_approvals(args.folder)
    passing, failures = approved_items(args.folder, manifest, results, approvals)
    if not passing:
        sys.exit("No approved items. Run check, then approve.")
    upload_args = argparse.Namespace(dry_run=args.dry_run, cache_control=up.DEFAULT_CACHE_CONTROL, target=target, r2=getattr(args, "r2", None))
    done = []
    for item, files, facts in passing:
        ok = True
        for path, key in keys_of(item, manifest, files):
            up.check_key(key, path)
            ok = ok and up.upload(path, key, upload_args, base_url, secret)
        if ok:
            done.append((item, files, facts))
        else:
            failures += 1
    if args.dry_run:
        print(f"\ndry run: {len(done)} items planned; nothing uploaded or written. The SQL would be:\n")
        print(write_sql(manifest, done, approvals))
    elif done:
        (args.folder / "load.sql").write_text(write_sql(manifest, done, approvals), encoding="utf-8")
        print(f"\n{len(done)} items in {args.folder / 'load.sql'}. Apply it in the Supabase SQL editor of project drnhpnixnewqjfmrchrr "
              f"or copy it to supabase/migrations/<yyyymmddhhmm>_catalog_{manifest['batch']}.sql.")
    return 1 if failures else 0


# ---------------------------------------------------------------- entry

def finish_community(folder, refuse_rest, api, table, inbox_files):
    """The last step for what people sent (community_templates.py, community_stickers.py): marks each one decided and deletes it from the inbox, and what was
    refused from this computer too. [api] calls the server, [table] holds the rows, [inbox_files] are the names a file can have there."""
    approved = {key for key in read_approvals(folder) if not key.startswith("_")}
    good, bad = [], []
    for path in sorted((folder / "items").glob("community-*.json")):
        sid = path.stem.removeprefix("community-")
        item = json.loads(path.read_text(encoding="utf-8"))
        (good if item_id(item) in approved else bad).append((sid, item["title"]["en"]))
    if bad and not refuse_rest:
        sys.exit("Not approved:\n" + "\n".join(f"  {sid[:8]} {title}" for sid, title in bad) + "\nApprove and load them, or run finish again with --refuse-rest: it refuses and deletes them.")
    if good and not (folder / "load.sql").is_file():
        sys.exit(f"{folder / 'load.sql'} is not there: run intake_catalog.py load {folder} and apply it first.")
    for rows, status in ((good, "approved"), (bad, "rejected")):
        for sid, _ in rows:
            api(f"/rest/v1/{table}?id=eq.{sid}", "PATCH", {"status": status})
            api("/storage/v1/object/community-inbox", "DELETE", {"prefixes": [f"{sid}/{name}" for name in inbox_files]})
    for sid, _ in bad:
        for file in folder.glob(f"*/community-{sid}*"):
            file.unlink()
    if bad:  # review.md still names what was refused, and the folder is committed next
        cmd_check(argparse.Namespace(folder=folder, dry_run=False))
    print(f"{len(good)} approved, {len(bad)} refused; all deleted from the inbox.")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--env-file", type=Path, default=ROOT / ".env")
    parser.add_argument("--extra-list", type=Path, help="a test-only refuse list added to the five language lists (read only when passed)")
    sub = parser.add_subparsers(dest="command", required=True)

    def add(name, fn):
        p = sub.add_parser(name)
        p.add_argument("folder", type=Path)
        p.set_defaults(fn=fn)
        return p

    p = add("check", cmd_check)
    p.add_argument("--dry-run", action="store_true", help="print the table, write no review.md")
    p = add("approve", cmd_approve)
    p.add_argument("--all", action="store_true")
    p.add_argument("--ids")
    p.add_argument("--reject")
    p.add_argument("--by", default="owner")
    p.add_argument("--content-ok", action="store_true", help="the owner looked: no sexual content, slurs or strong profanity (mild crude humor is OK)")
    p.add_argument("--allow", help="<id8>:<lang>:<masked term>[,...]: a refused term that is a false positive (needs --reason)")
    p.add_argument("--reason")
    p = add("sql", cmd_sql)
    p.add_argument("--dry-run", action="store_true", help="print the SQL, write nothing")
    p.add_argument("-o", "--output", type=Path)
    p = add("load", cmd_load)
    p.add_argument("--dry-run", action="store_true", help="plan the uploads and print the SQL; send nothing")
    p.add_argument("--target", choices=("supabase", "r2"), default="supabase", help="r2 after the P6-07 move (R2_* in .env)")
    args = parser.parse_args()
    args.folder = args.folder.resolve()
    global EXTRA_LIST
    EXTRA_LIST = args.extra_list.resolve() if args.extra_list else None
    try:
        return args.fn(args)
    except BrokenPipeError:  # piped into head: stop quietly
        os.dup2(os.open(os.devnull, os.O_WRONLY), sys.stdout.fileno())
        return 0


if __name__ == "__main__":
    sys.exit(main())

"""Content rule for catalog intake (P6-09, Play content-rating flag F5): refuse sexual content, slurs and strong profanity; mild crude humor is allowed.

Shared by intake_sounds.py and intake_catalog.py. It scans the *text* metadata of an item against one refuse list per app
language (scripts/media/content_rules/<lang>.txt, one term or pattern per line). It cannot judge audio, video or pictures: the
owner confirms those by eye and ear (the review.md checklist, `approve --content-ok`).

List format: `#` starts a comment; a blank line is skipped; `re:<pattern>` is a regular expression on the folded text (letters
a-z and digits only, lower case); anything else is a literal word or phrase. Matching is on whole words, case-insensitive and
accent-insensitive (NFKD fold) for Latin text; a term written in Devanagari is matched as-is (NFC). Hits show the term masked
("f***") and the field they were found in.

A false positive is allowed only by the owner: `approve <dir> --allow <id8>:<lang>:<masked term> --reason "..."` (the masked key is
printed with the refusal), recorded with the reason in approvals.json (templates and packs) or on the row (sounds).
`--extra-list FILE` adds a test list (scripts/media/content_rules/test-extra.txt); it is read only when passed.
"""
import re
import unicodedata
from pathlib import Path

RULES_DIR = Path(__file__).resolve().parent / "content_rules"
LANGS = ("en", "id", "es", "pt", "hi")
CHECKLIST = "no sexual content, slurs or strong profanity in the {what}; mild crude humor is OK"

# Item keys that are structure, not text a user reads (ids, enums, file paths, URLs of proofs).
SKIP_KEYS = {"id", "_file", "_given_id", "type", "kind", "category_id", "poster", "preview", "assets", "stickers", "cover", "license_type",
             "license_proof", "regions", "revision", "added_by", "accepts", "styleId", "effectId", "soundId", "color", "version",
             "source", "processed", "trim", "status", "approvedBy", "approvedAt", "approvedHash", "contentAllow", "contentRuleChecked", "license_url"}

_cache = {}


def _is_word_char(ch):
    return unicodedata.category(ch)[0] in "LMN"


def _tokens(text):
    return "".join(ch if _is_word_char(ch) else " " for ch in text)


def fold_latin(text):
    text = unicodedata.normalize("NFKD", text)
    text = "".join(ch for ch in text if unicodedata.category(ch) != "Mn").casefold()
    return " ".join(_tokens(text).split())


def fold_raw(text):
    return " ".join(_tokens(unicodedata.normalize("NFC", text)).split())


def _is_devanagari(text):
    return any("\u0900" <= ch <= "\u097f" for ch in text)


def mask(text):
    text = text.strip()
    return text[:1] + "*" * (len(text) - 1) if text else "*"


def _compile(line):
    if line.startswith("re:"):
        return ("re", re.compile(r"(?<![a-z0-9])(?:" + line[3:].strip() + r")(?![a-z0-9])"), False)
    raw = _is_devanagari(line)
    folded = fold_raw(line) if raw else fold_latin(line)
    return ("lit", folded, raw) if folded else None


def load_list(path):
    entries = []
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith("#"):
            entry = _compile(line)
            if entry:
                entries.append(entry)
    return entries


def lists(extra_list=None):
    key = str(extra_list)
    if key not in _cache:
        found = {lang: load_list(RULES_DIR / f"{lang}.txt") for lang in LANGS}
        if extra_list:
            found["extra"] = load_list(Path(extra_list))
        _cache[key] = found
    return _cache[key]


def find_hits(text, langs, extra_list=None):
    """-> [(lang, matched text)] for one string, against the given languages' lists (plus the extra list when set)."""
    if not isinstance(text, str) or not text.strip():
        return []
    all_lists = lists(extra_list)
    latin, raw = " " + fold_latin(text) + " ", " " + fold_raw(text) + " "
    hits = []
    for lang in list(langs) + (["extra"] if "extra" in all_lists else []):
        for kind, body, is_raw in all_lists.get(lang, []):
            haystack = raw if is_raw else latin
            if kind == "lit":
                if f" {body} " in haystack:
                    hits.append((lang, body))
            else:
                match = body.search(haystack)
                if match:
                    hits.append((lang, match.group(0).strip()))
    return list(dict.fromkeys(hits))


def walk(value, path="", lang=None):
    """Yield (field path, text, language of the field or None) for every text in a JSON value, skipping structural keys."""
    if isinstance(value, str):
        yield path, value, lang
    elif isinstance(value, list):
        for i, v in enumerate(value):
            yield from walk(v, f"{path}[{i}]", lang)
    elif isinstance(value, dict):
        localized = bool(value) and all(k in LANGS for k in value)  # {"en": .., "id": ..}: "id" here is Indonesian, not an id field
        for k, v in value.items():
            if not localized and k in SKIP_KEYS:
                continue
            yield from walk(v, f"{path}.{k}" if path else str(k), k if localized else lang)


def findings(fields, extra_list=None):
    """fields: any JSON-like value. -> [(field path, lang of list, matched text, key)]; key is 'lang:masked' for --allow."""
    found = []
    for path, text, lang in walk(fields):
        langs = (lang, "en") if lang in LANGS else LANGS
        for hit_lang, matched in find_hits(text, langs, extra_list):
            found.append((path, hit_lang, matched, f"{hit_lang}:{mask(matched)}"))
    return found


def problems(fields, allowed_keys=(), extra_list=None, owner_id=None):
    out = []
    for path, hit_lang, matched, key in findings(fields, extra_list):
        if key in allowed_keys:
            continue
        hint = f"; a false positive: owner runs approve --allow {owner_id}:{key} --reason \"...\"" if owner_id else ""
        out.append(f"content rule: {path} has the refused term '{mask(matched)}' ({hit_lang} list){hint}")
    return out


def checklist_line(label, what):
    return f"- [ ] {label}: " + CHECKLIST.format(what=what)

"""Content rule for catalog intake (P6-09, Play content-rating flag F5): refuse sexual content, slurs and strong profanity; mild crude humor is allowed.
Sounds may swear (owner, 27 Dec 2026): intake_sounds.py sets SWEARING_OK, which skips the `swear:` terms; slurs and sexual terms stay refused.

Shared by intake_sounds.py and intake_catalog.py. It scans the *text* metadata of an item against one refuse list per app
language (scripts/media/content_rules/<lang>.txt, one term or pattern per line). It cannot judge audio, video or pictures: the
owner confirms those by eye and ear (the review.md checklist, `approve --content-ok`).

List format: `#` starts a comment; a blank line is skipped; `re:<pattern>` is a regular expression on the folded text (letters
a-z and digits only, lower case); `swear:` before a term marks a swear word; anything else is a literal word or phrase. Matching is on whole words, case-insensitive and
accent-insensitive (NFKD fold) for Latin text; a term written in Devanagari is matched as-is (NFC). Hits show the term masked
("f***") and the field they were found in.

A false positive is allowed only by the owner: `approve <dir> --allow <id8>:<lang>:<masked term> --reason "..."` (the masked key is
printed with the refusal), recorded with the reason in approvals.json (templates and packs) or on the row (sounds).
`--extra-list FILE` adds a test list (scripts/media/content_rules/test-extra.txt); it is read only when passed.
"""
import hashlib
import re
import unicodedata
from pathlib import Path

RULES_DIR = Path(__file__).resolve().parent / "content_rules"
SWEARING_OK = False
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


def _drop_invisible(text):
    """Zero-width space/joiners and the soft hyphen (category Cf) split a word for the eye only: delete them before tokenizing."""
    return "".join(ch for ch in text if unicodedata.category(ch) != "Cf")


def fold_latin(text):
    text = unicodedata.normalize("NFKD", _drop_invisible(text))
    text = "".join(ch for ch in text if unicodedata.category(ch) != "Mn").casefold()
    return " ".join(_tokens(text).split())


def fold_raw(text):
    """Devanagari: NFC, invisible characters and the nukta (U+093C) removed on both sides, so a term written with or without it matches.
    The anusvara and chandrabindu are NOT folded (they change words: लंड vs लड); list each spelling instead."""
    text = unicodedata.normalize("NFC", _drop_invisible(text)).replace("\u093c", "")
    return " ".join(_tokens(text).split())


def _is_devanagari(text):
    return any("\u0900" <= ch <= "\u097f" for ch in text)


def mask(text):
    text = text.strip()
    return text[:1] + "*" * (len(text) - 1) if text else "*"


def key_of(lang, matched):
    """The --allow key: lang:masked:sha1(folded term)[:6]. The hash tells apart terms with the same first letter and length."""
    return f"{lang}:{mask(matched)}:{hashlib.sha1(matched.encode('utf-8')).hexdigest()[:6]}"


def _compile(line):
    if line.startswith("re:"):
        body = line[3:].strip()
        if _is_devanagari(body):  # a Devanagari pattern runs on the Devanagari fold, whole tokens only
            return ("re", re.compile(r"(?<= )(?:" + fold_raw(body) + r")(?= )"), True)
        return ("re", re.compile(r"(?<![a-z0-9])(?:" + body + r")(?![a-z0-9])"), False)
    raw = _is_devanagari(line)
    folded = fold_raw(line) if raw else fold_latin(line)
    return ("lit", folded, raw) if folded else None


def load_list(path):
    entries = []
    for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        line = line.strip()
        if line.startswith("swear:"):
            if SWEARING_OK:
                continue
            line = line[len("swear:"):].strip()
        if line and not line.startswith("#"):
            try:
                entry = _compile(line)
            except re.error as error:
                raise SystemExit(f"{path}:{number}: bad pattern '{line}': {error}")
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
    """fields: any JSON-like value. -> [(field path, lang of list, matched text, key)]; key is 'lang:masked:hash6' for --allow."""
    found = []
    for path, text, lang in walk(fields):
        # English (the fallback language of every title, label and sample) is checked against all five lists; another language against its own and en
        langs = (lang, "en") if lang in LANGS and lang != "en" else LANGS
        for hit_lang, matched in find_hits(text, langs, extra_list):
            found.append((path, hit_lang, matched, key_of(hit_lang, matched)))
    return found


def matches_allow(wanted, matched, key):
    """--allow accepts the printed key or the unmasked term itself."""
    return wanted == key or fold_latin(wanted) == matched or fold_raw(wanted) == matched


def problems(fields, allowed=(), extra_list=None, owner_id=None):
    """allowed: set of (field path, key) pairs the owner allowed."""
    out = []
    for path, hit_lang, matched, key in findings(fields, extra_list):
        if (path, key) in allowed:
            continue
        hint = f"; a false positive: owner runs approve --allow {owner_id}:{key} --reason \"...\"" if owner_id else ""
        out.append(f"content rule: {path} has the refused term '{mask(matched)}' ({hit_lang} list){hint}")
    return out


def checklist_line(label, what):
    return f"- [ ] {label}: " + CHECKLIST.format(what=what)

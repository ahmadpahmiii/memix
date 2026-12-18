#!/usr/bin/env python3
"""Builds the native-reviewer packages: docs/ux/localization/review/<lang>.csv and <lang>.md (P5-06a, rebuilt in P5-06b).

Usage, from anywhere inside the repository:
    python3 -I scripts/l10n/build_review_packages.py            # write the files
    python3 -I scripts/l10n/build_review_packages.py --check    # write nothing; exit 1 if a file would change
    python3 -I scripts/l10n/build_review_packages.py --root /path/to/memix

Reads only repository files:
  - every module's English `values/strings.xml` and its `values-id|in|es|pt|hi` siblings (Compose resources and Android res);
  - docs/ux/specs/*.md   (Copy tables: budget and note per key);
  - docs/ux/localization/{GLOSSARY,known-fixes}.md and l10n/allow-same-as-english.txt;
  - docs/ux/reviews/   (which ticket folders hold renders).
Re-run it after a reviewer's edits or any spec or glossary change, then commit the result. Budgets that a spec states only in prose
live in budgetlib.py in this folder. A new module with strings is found by itself; its screen name defaults to the module path
(add it to SCREENS for a better one).
"""
import argparse
import collections
import csv
import glob
import io
import os
import re
import sys
import xml.etree.ElementTree as ET

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import budgetlib  # noqa: E402

LANGUAGES = {"id": "Indonesian", "es": "Spanish (Mexico)", "pt": "Portuguese (Brazil)", "hi": "Hindi"}
FOLDERS = {"id": ("values-id", "values-in"), "es": ("values-es",), "pt": ("values-pt",), "hi": ("values-hi",)}
# Module path -> screen name shown in the package. Order is the row order.
SCREENS = collections.OrderedDict([
    ("core/ui", "Shared (both editors)"),
    ("core/designsystem", "Design system"),
    ("composeApp", "App shell and Create sheet"),
    ("feature/home", "Home and About"),
    ("feature/onboarding", "Region and language sheet"),
    ("feature/credits", "Credits and licenses"),
    ("feature/drafts", "Drafts"),
    ("feature/export", "Export and result screens"),
    ("feature/media-import", "Adding media"),
    ("feature/templates", "Templates"),
    ("feature/sticker-pack", "WhatsApp sticker packs"),
    ("feature/sounds", "Sounds"),
    ("feature/video-editor", "Video editor"),
    ("feature/photo-editor", "Photo editor"),
    ("platform/services", "Export notification (Android)"),
])
COVER_NAMES = {"id": "Indonesian (id), kamu", "es": "Spanish, Mexico (es), tú", "pt": "Portuguese, Brazil (pt), você", "hi": "Hindi (hi), Devanagari, आप"}
GLOSSARY_HEADINGS = {"id": "## Indonesian", "es": "## Spanish", "pt": "## Portuguese", "hi": "## Hindi"}
OPEN_CHOICE = {
    "id": r"[Pp]ersingkat|[Pp]layhead|[Rr]ekam suara|[Kk]ehalusan",
    "es": r"[Aa]cort|hueco|[Rr]ecorte|[Gg]lobo",
    "pt": r"[Aa]par[ae]|[Cc]ursor|[Rr]esplendor|Fade",
    "hi": r"ओपेसिटी|रिप्लेस|आवाज़",
}
HINDI_NAMES = {"hi", "id", "es", "pt"}


def resource_path(root, module, folder):
    base = "src/androidMain/res" if module == "platform/services" else "src/commonMain/composeResources"
    return os.path.join(root, module, base, folder, "strings.xml")


def modules(root):
    found = set()
    for path in glob.glob(os.path.join(root, "**", "values", "strings.xml"), recursive=True):
        rel = os.path.relpath(path, root)
        if "/build/" in "/" + rel or rel.startswith("androidApp"):
            continue
        found.add(rel.split("/src/")[0])
    return [m for m in SCREENS if m in found] + sorted(found - set(SCREENS))


def parse(path):
    """key (plural items as key[quantity]) -> text."""
    out = {}
    if not os.path.exists(path):
        return out
    for element in ET.parse(path).getroot():
        name = element.get("name")
        if element.tag == "string":
            out[name] = element.text or ""
        elif element.tag == "plurals":
            for item in element:
                out[name + "[" + item.get("quantity") + "]"] = item.text or ""
    return out


def translation(root, module, language):
    merged = {}
    for folder in FOLDERS[language]:
        merged.update(parse(resource_path(root, module, folder)))
    return merged


def read_specs(root):
    """key -> {spec, budget, note}; a row with several keys and 'a / b / c' budgets maps them in order."""
    info = {}
    for path in sorted(glob.glob(os.path.join(root, "docs/ux/specs/*.md"))):
        spec = os.path.basename(path)
        header = None
        for line in open(path, encoding="utf-8"):
            if not line.startswith("|"):
                header = None
                continue
            cells = [c.strip() for c in line.strip().strip("|").split("|")]
            if cells and cells[0] == "Key":
                header = cells
                continue
            if set(line.strip()) <= set("|- ") or not header or len(cells) < 2:
                continue
            keys = re.findall(r"`([a-z0-9_]+)`", cells[0])
            if not keys:
                continue
            row = dict(zip(header, cells))
            budget_cell = row.get("Budget", "").strip()
            first = re.match(r"(\d+)", budget_cell)
            budget = int(first.group(1)) if first else None
            positional = re.match(r"^(\d+(?: / \d+)+)", budget_cell)
            numbers = [int(x) for x in positional.group(1).split(" / ")] if positional else None
            note = row.get("Note") or row.get("Notes") or ""
            for index, key in enumerate(keys):
                key_budget = numbers[index] if numbers and len(numbers) == len(keys) else budget
                info.setdefault(key, {"spec": spec, "budget": key_budget, "note": note})
    return info


def read_fix_ids(root):
    """(language, key) -> set of fix ids (H1, I17, E10, P6...) from known-fixes.md headings and tables."""
    ids = collections.defaultdict(set)
    language = current = None
    names = {"Hindi": "hi", "Indonesian": "id", "Spanish": "es", "Portuguese": "pt"}
    for line in open(os.path.join(root, "docs/ux/localization/known-fixes.md"), encoding="utf-8"):
        match = re.match(r"#+ (Hindi|Indonesian|Spanish|Portuguese)", line)
        if match:
            language = names[match.group(1)]
            continue
        match = re.match(r"#{3,4} ([HIEP]\d+)[.\sto]", line)
        if match:
            current = match.group(1)
        if line.startswith("|") and language and current:
            for key in re.findall(r"`([a-z0-9_]+)`", " ".join(line.split("|")[1:3])):
                ids[(language, key)].add(current)
        if line.startswith("Keys that change"):
            for key in re.findall(r"`([a-z0-9_]+)`", line):
                ids[("es", key)].add("E1")
        row = re.match(r"\| (I\d+) \| `([a-z0-9_]+)`", line)
        if row:
            ids[("id", row.group(2))].add(row.group(1))
    return ids


def read_allow(root):
    allow = collections.defaultdict(set)
    for line in open(os.path.join(root, "l10n/allow-same-as-english.txt"), encoding="utf-8"):
        parts = line.split(" ", 1)
        if len(parts) == 2 and parts[0] in LANGUAGES:
            allow[parts[0]].add(parts[1].strip())
    return allow


def fill(value):
    value = re.sub(r"%\d\$d", "00", value)
    value = re.sub(r"%\d\$s", "xxxxx", value)
    return value.replace("\\u00A0", " ")


def renders(root, spec):
    if not spec:
        return ""
    match = re.match(r"(P\d-\d+[ab]?)", spec)
    if match is None:  # a spec named for a phase, like P7-ios-adaptations.md, has no ticket folder of its own
        return ""
    ticket = match.group(1)
    folders = sorted(glob.glob(os.path.join(root, "docs/ux/reviews", ticket + "*/")))
    return " ".join(os.path.relpath(f, root) + "/" for f in folders)


def build_rows(root):
    specs = read_specs(root)
    fix_ids = read_fix_ids(root)
    allow = read_allow(root)
    rows = {lang: [] for lang in LANGUAGES}
    for module in modules(root):
        english = parse(resource_path(root, module, "values"))
        screen = SCREENS.get(module, module)
        for lang in LANGUAGES:
            translated = translation(root, module, lang)
            for key, english_text in english.items():
                base = key.split("[")[0]
                text = translated.get(key)
                if text is None and "[" in key:
                    continue
                info = specs.get(base, {})
                budget = budgetlib.budget_for(base, lang, info.get("budget"))
                notes = []
                if info.get("note"):
                    notes.append("Spec note: " + info["note"])
                if text is not None and budget:
                    length = budgetlib.effective_length(base, lang, len(fill(text)))
                    if length > budget:
                        notes.append("OVER BUDGET: %d chars against %d (counted with placeholders filled); designer to approve or enlarge the slot" % (length, budget))
                if text == english_text and text in allow[lang]:
                    notes.append("Same as English on purpose (cognate or loan word)")
                if fix_ids.get((lang, base)):
                    notes.append("Known fix: " + ", ".join(sorted(fix_ids[(lang, base)])))
                if text and re.search(OPEN_CHOICE[lang], text):
                    notes.append("Open choice for the reviewer (see the cover note)")
                if "a11y" in base:
                    notes.append("Spoken by the screen reader, not shown")
                rows[lang].append([key, screen, info.get("spec", "").replace(".md", ""), english_text, text or "", budget if budget else "",
                                   len(text or ""), " | ".join(notes), renders(root, info.get("spec", ""))])
    return rows


def csv_text(rows):
    out = io.StringIO(newline="")
    writer = csv.writer(out)
    writer.writerow(["key", "screen", "spec", "english", "translation", "budget", "chars", "note", "renders"])
    writer.writerows(rows)
    return out.getvalue()


def cover_text(root, lang, rows):
    glossary = open(os.path.join(root, "docs/ux/localization/GLOSSARY.md"), encoding="utf-8").read()
    fixes = open(os.path.join(root, "docs/ux/localization/known-fixes.md"), encoding="utf-8").read()
    tail = fixes[fixes.index("## Open for the native reviewers"):]
    start = glossary.index(GLOSSARY_HEADINGS[lang])
    end = glossary.find("\n---", start)
    terms = glossary[start:end if end > 0 else None].split("\n", 1)[1].strip()
    choices = [r for r in tail.split("\n") if r.startswith("| %s |" % lang) or r.startswith("| all |")]
    over = [r for r in rows if "OVER BUDGET" in r[7] and "Spoken" not in r[7]]
    over_lines = "\n".join("| `%s` | %s | %s | %s |" % (r[0], r[1], r[6], r[5]) for r in over) or "| none | | | |"
    return f'''# Review package: {COVER_NAMES[lang]}

For the paid native reviewer (P5-06b). Written by Claude in P5-06a, 16 Dec 2026. Nobody who speaks {lang} natively has read these strings yet; your job is to make them sound right to a 13 to 25 year old who makes memes on a phone.

## What to review

- **`{lang}.csv`** (open in any spreadsheet): all {len(rows)} strings of the app, one per row. Columns: `key`, `screen`, `spec` (the design spec the string comes from), `english`, `translation`, `budget` (the longest it may be, in characters, with placeholders filled in), `chars`, `note`, `renders` (folder of screenshots of that screen in `docs/ux/reviews/`; not every screen has one).
- Put your corrected text in a new column `reviewer` and a short reason in `reason`. Leave a row empty if it is fine. Please keep `%1$s`, `%1$d` and the order marks as they are; the build checks them.
- A `note` that says "Known fix: H3" refers to a decision in `docs/ux/localization/known-fixes.md`, with the reason. "Open choice" means a word we picked by reasoning and want you to confirm or replace (the table below).
- Spoken-only strings (`a11y_*`) are read by the screen reader; check that they sound natural when read aloud.

## Rules that apply (full text in `docs/ux/localization/TONE.md`)

Sentence case, verb first, one verb form per screen, no "please", no exclamation marks, no emoji. Errors say what happened, then what to do. Brand and file-type names (Memix, TikTok, WhatsApp, GIF, MP4 and so on) stay in Latin script. Credit lines in the Credits screen are legal text and are never translated.

## Chosen terms (the glossary for this language)

{terms}

## Choices we want you to confirm

| Language | Choice | Alternative |
| --- | --- | --- |
{chr(10).join(choices)}

## Strings over their character budget

After the designer's budget changes (P5-06a review) these are the strings still over. Lengths count placeholders filled in (about 5 characters for a name, 2 for a number); Hindi counts 0.7 of its code points, except Teko headlines, as in TONE.md. Please suggest a shorter wording if you have one.

| Key | Screen | Characters | Budget |
| --- | --- | --- | --- |
{over_lines}

## Long-string renders

Screens with the longest strings at 200% font size are in `docs/ux/reviews/P5-06a/`.
'''


def find_root(start):
    here = os.path.abspath(start)
    while here != os.path.dirname(here):
        if os.path.isdir(os.path.join(here, "docs/ux/localization")) and os.path.isdir(os.path.join(here, "l10n")):
            return here
        here = os.path.dirname(here)
    sys.exit("Cannot find the repository root; pass --root.")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--root", help="repository root (default: found from this script's folder)")
    parser.add_argument("--check", action="store_true", help="write nothing; exit 1 when a file would change")
    args = parser.parse_args()
    root = os.path.abspath(args.root) if args.root else find_root(os.path.dirname(os.path.abspath(__file__)))
    all_rows = build_rows(root)
    target = os.path.join(root, "docs/ux/localization/review")
    os.makedirs(target, exist_ok=True)
    changed = []
    for lang, rows in all_rows.items():
        for name, content in ((lang + ".csv", csv_text(rows)), (lang + ".md", cover_text(root, lang, rows))):
            path = os.path.join(target, name)
            old = open(path, encoding="utf-8", newline="").read() if os.path.exists(path) else None
            if old != content:
                changed.append(name)
                if not args.check:
                    with open(path, "w", encoding="utf-8", newline="") as handle:
                        handle.write(content)
        over = sum(1 for r in rows if "OVER BUDGET" in r[7] and "Spoken" not in r[7])
        print("%s: %d rows, %d visible strings over budget" % (lang, len(rows), over))
    print("changed: " + (", ".join(changed) if changed else "none"))
    if args.check and changed:
        sys.exit(1)


if __name__ == "__main__":
    main()
